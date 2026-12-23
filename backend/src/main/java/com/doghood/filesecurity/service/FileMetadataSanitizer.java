package com.doghood.filesecurity.service;

import com.doghood.filesecurity.api.exception.InvalidFileStructureException;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.zip.CRC32;

/**
 * Validates container structure and removes location/privacy metadata from
 * uploaded images. Only the returned sanitized bytes are persisted to storage.
 * JPEG scan data is copied losslessly; PNG/WebP chunks are rebuilt with valid
 * sizes and checksums.
 */
@Service
public class FileMetadataSanitizer {

    public record SanitizedContent(byte[] bytes, boolean metadataStripped) {
    }

    private record WebpChunk(String fourcc, byte[] payload) {
    }

    private static final byte[] PNG_SIGNATURE = {
            (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A
    };

    private static final Set<String> PNG_SAFE_ANCILLARY = Set.of(
            "tRNS", "gAMA", "cHRM", "sRGB", "iCCP", "sBIT", "bKGD", "pHYs", "sPLT"
    );

    public SanitizedContent sanitize(String mimeType, byte[] input) {
        if (input == null || mimeType == null) {
            throw new InvalidFileStructureException();
        }
        return switch (mimeType) {
            case "image/jpeg" -> stripJpeg(input);
            case "image/png" -> stripPng(input);
            case "image/webp" -> stripWebp(input);
            case "application/pdf" -> validatePdf(input);
            default -> throw new InvalidFileStructureException();
        };
    }

    private SanitizedContent stripJpeg(byte[] input) {
        if (input.length < 4 || (input[0] & 0xFF) != 0xFF || (input[1] & 0xFF) != 0xD8) {
            throw invalid();
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream(input.length);
        out.write(0xFF);
        out.write(0xD8);
        int pos = 2;
        boolean seenSos = false;
        boolean seenEoi = false;
        boolean stripped = false;

        while (pos < input.length) {
            if ((input[pos] & 0xFF) != 0xFF) {
                throw invalid();
            }
            while (pos < input.length && (input[pos] & 0xFF) == 0xFF) {
                pos++;
            }
            if (pos >= input.length) {
                throw invalid();
            }
            int marker = input[pos] & 0xFF;
            pos++;
            if (marker == 0x00 || marker == 0xD8) {
                throw invalid();
            }
            if (marker == 0xD9) {
                out.write(0xFF);
                out.write(0xD9);
                seenEoi = true;
                break;
            }
            if (marker == 0x01 || (marker >= 0xD0 && marker <= 0xD7)) {
                out.write(0xFF);
                out.write(marker);
                continue;
            }
            if (pos + 2 > input.length) {
                throw invalid();
            }
            int segmentLength = ((input[pos] & 0xFF) << 8) | (input[pos + 1] & 0xFF);
            if (segmentLength < 2 || pos + segmentLength > input.length) {
                throw invalid();
            }
            int dataStart = pos + 2;
            int segmentEnd = pos + segmentLength;

            if (marker == 0xFE) {
                // COM comment segment.
                stripped = true;
                pos = segmentEnd;
                continue;
            }
            if (marker >= 0xE0 && marker <= 0xEF) {
                boolean standardJfif = marker == 0xE0
                        && segmentEnd - dataStart >= 5
                        && input[dataStart] == 'J'
                        && input[dataStart + 1] == 'F'
                        && input[dataStart + 2] == 'I'
                        && input[dataStart + 3] == 'F'
                        && input[dataStart + 4] == 0x00;
                if (!standardJfif) {
                    // APP1 EXIF/XMP, APP2 ICC, APP13 IPTC, vendor APPn etc.
                    stripped = true;
                    pos = segmentEnd;
                    continue;
                }
            }

            out.write(0xFF);
            out.write(marker);
            out.write(input, pos, segmentLength);
            pos = segmentEnd;

            if (marker == 0xDA) {
                seenSos = true;
                while (true) {
                    if (pos >= input.length) {
                        throw invalid();
                    }
                    int value = input[pos] & 0xFF;
                    if (value != 0xFF) {
                        out.write(value);
                        pos++;
                        continue;
                    }
                    if (pos + 1 >= input.length) {
                        throw invalid();
                    }
                    int next = input[pos + 1] & 0xFF;
                    if (next == 0x00) {
                        out.write(0xFF);
                        out.write(0x00);
                        pos += 2;
                        continue;
                    }
                    if (next == 0xFF) {
                        // Fill byte before a marker; normalize by dropping duplicates.
                        pos++;
                        continue;
                    }
                    if (next >= 0xD0 && next <= 0xD7) {
                        out.write(0xFF);
                        out.write(next);
                        pos += 2;
                        continue;
                    }
                    // Real marker starts at pos; return to marker parsing.
                    break;
                }
            }
        }
        if (!seenSos || !seenEoi) {
            throw invalid();
        }
        if (pos < input.length) {
            // Trailing data after EOI is a common polyglot vector; strip it.
            stripped = true;
        }
        return new SanitizedContent(out.toByteArray(), stripped);
    }

    private SanitizedContent stripPng(byte[] input) {
        if (input.length < PNG_SIGNATURE.length) {
            throw invalid();
        }
        for (int index = 0; index < PNG_SIGNATURE.length; index++) {
            if (input[index] != PNG_SIGNATURE[index]) {
                throw invalid();
            }
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream(input.length);
        out.write(PNG_SIGNATURE, 0, PNG_SIGNATURE.length);
        int pos = PNG_SIGNATURE.length;
        boolean seenIhdr = false;
        boolean seenIend = false;
        boolean hasIdat = false;
        boolean stripped = false;

        while (pos < input.length) {
            if (pos + 8 > input.length) {
                throw invalid();
            }
            long lengthLong = readUInt32BE(input, pos);
            if (lengthLong > Integer.MAX_VALUE) {
                throw invalid();
            }
            int length = (int) lengthLong;
            long chunkTotal = 12L + length;
            if (pos + chunkTotal > input.length) {
                throw invalid();
            }
            String type = asciiFourcc(input, pos + 4);
            int typeStart = pos + 4;
            int dataStart = pos + 8;
            int crcPos = dataStart + length;
            verifyPngCrc(input, typeStart, length, crcPos);

            boolean critical = Character.isUpperCase(type.charAt(0));
            boolean first = !seenIhdr;
            if (first && !type.equals("IHDR")) {
                throw invalid();
            }
            boolean keep;
            if (type.equals("IHDR")) {
                if (seenIhdr || length != 13) {
                    throw invalid();
                }
                seenIhdr = true;
                keep = true;
            } else if (type.equals("IEND")) {
                if (length != 0 || !seenIhdr) {
                    throw invalid();
                }
                keep = true;
            } else if (type.equals("PLTE") || type.equals("IDAT")) {
                if (type.equals("IDAT")) {
                    hasIdat = true;
                }
                keep = true;
            } else if (PNG_SAFE_ANCILLARY.contains(type)) {
                keep = true;
            } else {
                if (critical) {
                    throw invalid();
                }
                keep = false;
                stripped = true;
            }

            if (keep) {
                out.write(input, pos, (int) chunkTotal);
            }
            pos += (int) chunkTotal;
            if (type.equals("IEND")) {
                seenIend = true;
                break;
            }
        }
        if (!seenIhdr || !hasIdat || !seenIend) {
            throw invalid();
        }
        if (pos < input.length) {
            stripped = true;
        }
        return new SanitizedContent(out.toByteArray(), stripped);
    }

    private SanitizedContent stripWebp(byte[] input) {
        if (input.length < 12 || !asciiAt(input, 0, "RIFF") || !asciiAt(input, 8, "WEBP")) {
            throw invalid();
        }
        long declaredSize = readUInt32LE(input, 4);
        if (declaredSize < 4 || declaredSize > Integer.MAX_VALUE - 8) {
            throw invalid();
        }
        int declaredEnd = (int) declaredSize + 8;
        if (declaredEnd > input.length) {
            throw invalid();
        }
        boolean stripped = declaredEnd < input.length;
        boolean metadataRemoved = false;
        List<WebpChunk> chunks = new ArrayList<>();
        boolean hasImage = false;
        int pos = 12;
        while (pos < declaredEnd) {
            if (pos + 8 > declaredEnd) {
                throw invalid();
            }
            String fourcc = asciiFourcc(input, pos);
            long sizeLong = readUInt32LE(input, pos + 4);
            if (sizeLong > Integer.MAX_VALUE) {
                throw invalid();
            }
            int size = (int) sizeLong;
            long paddedEndLong = (long) pos + 8 + size + (size & 1);
            if (paddedEndLong > declaredEnd) {
                throw invalid();
            }
            int paddedEnd = (int) paddedEndLong;
            boolean drop = fourcc.equals("EXIF") || fourcc.equals("XMP ") || fourcc.equals("ICCP");
            if (drop) {
                metadataRemoved = true;
                pos = paddedEnd;
                continue;
            }
            if (fourcc.equals("VP8X") && size != 10) {
                throw invalid();
            }
            if (fourcc.equals("VP8 ") || fourcc.equals("VP8L") || fourcc.equals("ANMF")) {
                hasImage = true;
            }
            chunks.add(new WebpChunk(fourcc, Arrays.copyOfRange(input, pos + 8, pos + 8 + size)));
            pos = paddedEnd;
        }
        if (pos != declaredEnd || !hasImage) {
            throw invalid();
        }
        if (metadataRemoved) {
            stripped = true;
            for (int index = 0; index < chunks.size(); index++) {
                WebpChunk chunk = chunks.get(index);
                if (chunk.fourcc().equals("VP8X")) {
                    byte[] payload = chunk.payload().clone();
                    payload[0] = (byte) (payload[0] & ~(0x20 | 0x08 | 0x04));
                    chunks.set(index, new WebpChunk(chunk.fourcc(), payload));
                }
            }
        }

        ByteArrayOutputStream body = new ByteArrayOutputStream(input.length);
        byte[] webp = "WEBP".getBytes(StandardCharsets.US_ASCII);
        body.write(webp, 0, webp.length);
        for (WebpChunk chunk : chunks) {
            byte[] fourcc = chunk.fourcc().getBytes(StandardCharsets.US_ASCII);
            body.write(fourcc, 0, 4);
            writeUInt32LE(body, chunk.payload().length);
            body.write(chunk.payload(), 0, chunk.payload().length);
            if ((chunk.payload().length & 1) == 1) {
                body.write(0);
            }
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream(body.size() + 8);
        byte[] riff = "RIFF".getBytes(StandardCharsets.US_ASCII);
        out.write(riff, 0, 4);
        writeUInt32LE(out, body.size());
        out.write(body.toByteArray(), 0, body.size());
        return new SanitizedContent(out.toByteArray(), stripped);
    }

    private SanitizedContent validatePdf(byte[] input) {
        if (input.length < 5 || !asciiAt(input, 0, "%PDF-")) {
            throw invalid();
        }
        // PDFs are private medical documents; they are not rewritten here
        // (rewriting could break signatures/attachments). Antivirus still scans them.
        return new SanitizedContent(input.clone(), false);
    }

    private static void verifyPngCrc(byte[] input, int typeStart, int length, int crcPos) {
        CRC32 crc = new CRC32();
        crc.update(input, typeStart, 4 + length);
        long expected = readUInt32BE(input, crcPos);
        if (crc.getValue() != expected) {
            throw invalid();
        }
    }

    private static String asciiFourcc(byte[] input, int offset) {
        if (offset < 0 || offset + 4 > input.length) {
            throw invalid();
        }
        StringBuilder builder = new StringBuilder(4);
        for (int index = 0; index < 4; index++) {
            int value = input[offset + index] & 0xFF;
            if (value < 0x20 || value > 0x7E) {
                throw invalid();
            }
            builder.append((char) value);
        }
        return builder.toString();
    }

    private static boolean asciiAt(byte[] input, int offset, String expected) {
        byte[] expectedBytes = expected.getBytes(StandardCharsets.US_ASCII);
        if (input.length < offset + expectedBytes.length) {
            return false;
        }
        for (int index = 0; index < expectedBytes.length; index++) {
            if (input[offset + index] != expectedBytes[index]) {
                return false;
            }
        }
        return true;
    }

    private static long readUInt32BE(byte[] input, int offset) {
        if (offset < 0 || offset + 4 > input.length) {
            throw invalid();
        }
        return ((long) (input[offset] & 0xFF) << 24)
                | ((long) (input[offset + 1] & 0xFF) << 16)
                | ((long) (input[offset + 2] & 0xFF) << 8)
                | (long) (input[offset + 3] & 0xFF);
    }

    private static long readUInt32LE(byte[] input, int offset) {
        if (offset < 0 || offset + 4 > input.length) {
            throw invalid();
        }
        return (long) (input[offset] & 0xFF)
                | ((long) (input[offset + 1] & 0xFF) << 8)
                | ((long) (input[offset + 2] & 0xFF) << 16)
                | ((long) (input[offset + 3] & 0xFF) << 24);
    }

    private static void writeUInt32LE(ByteArrayOutputStream out, long value) {
        out.write((int) (value & 0xFF));
        out.write((int) ((value >> 8) & 0xFF));
        out.write((int) ((value >> 16) & 0xFF));
        out.write((int) ((value >> 24) & 0xFF));
    }

    private static InvalidFileStructureException invalid() {
        return new InvalidFileStructureException();
    }
}
