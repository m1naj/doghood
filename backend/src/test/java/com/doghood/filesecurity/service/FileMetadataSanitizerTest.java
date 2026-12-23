package com.doghood.filesecurity.service;

import com.doghood.filesecurity.api.exception.InvalidFileStructureException;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.zip.CRC32;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FileMetadataSanitizerTest {

    private final FileMetadataSanitizer sanitizer = new FileMetadataSanitizer();

    @Test
    void jpegStripsExifCommentsAndTrailingDataButKeepsJfifAndScanData() {
        byte[] withMetadata = jpeg(
                jfifApp0(),
                segment(0xE1, concat("Exif\0\0".getBytes(StandardCharsets.ISO_8859_1),
                        "GPS_SECRET_55.75_37.61".getBytes(StandardCharsets.ISO_8859_1))),
                segment(0xE2, "ICC_PROFILE_SECRET".getBytes(StandardCharsets.ISO_8859_1)),
                segment(0xFE, "SECRET_COMMENT".getBytes(StandardCharsets.ISO_8859_1))
        );
        byte[] upload = concat(withMetadata, "TRAILING_SECRET".getBytes(StandardCharsets.ISO_8859_1));

        FileMetadataSanitizer.SanitizedContent result = sanitizer.sanitize("image/jpeg", upload);

        byte[] expected = jpeg(jfifApp0());
        assertThat(result.metadataStripped()).isTrue();
        assertThat(result.bytes()).isEqualTo(expected);
        String asText = new String(result.bytes(), StandardCharsets.ISO_8859_1);
        assertThat(asText)
                .doesNotContain("Exif")
                .doesNotContain("GPS_SECRET")
                .doesNotContain("ICC_PROFILE_SECRET")
                .doesNotContain("SECRET_COMMENT")
                .doesNotContain("TRAILING_SECRET");
    }

    @Test
    void cleanJpegIsUnchangedAndMalformedJpegsAreRejected() {
        byte[] clean = jpeg(jfifApp0());
        FileMetadataSanitizer.SanitizedContent result = sanitizer.sanitize("image/jpeg", clean);
        assertThat(result.metadataStripped()).isFalse();
        assertThat(result.bytes()).isEqualTo(clean);

        // SOI immediately followed by EOI: no SOS scan.
        assertThatThrownBy(() -> sanitizer.sanitize("image/jpeg",
                new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xD9}))
                .isInstanceOf(InvalidFileStructureException.class);
        // Truncated APP1 segment.
        assertThatThrownBy(() -> sanitizer.sanitize("image/jpeg",
                new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE1, 0x00, 0x20, 'E', 'x'}))
                .isInstanceOf(InvalidFileStructureException.class);
        // Missing EOI after scan data.
        byte[] noEoi = concat(jpegWithoutEoi(jfifApp0()));
        assertThatThrownBy(() -> sanitizer.sanitize("image/jpeg", noEoi))
                .isInstanceOf(InvalidFileStructureException.class);
    }

    @Test
    void pngDropsTextExifTimeUnknownAncillaryAndTrailingData() {
        byte[] clean = pngWithMetadataChunks();
        byte[] upload = concat(clean, "PNG_TRAILING_SECRET".getBytes(StandardCharsets.ISO_8859_1));

        FileMetadataSanitizer.SanitizedContent result = sanitizer.sanitize("image/png", upload);

        byte[] expected = png(false);
        assertThat(result.metadataStripped()).isTrue();
        assertThat(result.bytes()).isEqualTo(expected);
        String asText = new String(result.bytes(), StandardCharsets.ISO_8859_1);
        assertThat(asText)
                .doesNotContain("SECRET_TEXT")
                .doesNotContain("SECRET_EXIF")
                .doesNotContain("SECRET_TIME")
                .doesNotContain("SECRET_UNKNOWN")
                .doesNotContain("PNG_TRAILING_SECRET");
    }

    @Test
    void cleanPngPassesUnchangedAndCorruptPngIsRejected() {
        byte[] clean = png(false);
        FileMetadataSanitizer.SanitizedContent result = sanitizer.sanitize("image/png", clean);
        assertThat(result.metadataStripped()).isFalse();
        assertThat(result.bytes()).isEqualTo(clean);

        byte[] corrupt = clean.clone();
        corrupt[corrupt.length - 1] ^= 0x01; // IEND CRC no longer matches
        assertThatThrownBy(() -> sanitizer.sanitize("image/png", corrupt))
                .isInstanceOf(InvalidFileStructureException.class);
        // Signature + IHDR only, no IDAT/IEND.
        ByteArrayOutputStream partial = new ByteArrayOutputStream();
        partial.write(clean, 0, 8 + 12 + 13);
        byte[] incomplete = partial.toByteArray();
        assertThatThrownBy(() -> sanitizer.sanitize("image/png", incomplete))
                .isInstanceOf(InvalidFileStructureException.class);
    }

    @Test
    void webpRemovesExifXmpIccAndClearsVp8xFlags() {
        byte[] withMetadata = webp(withMetadataChunks());
        FileMetadataSanitizer.SanitizedContent result = sanitizer.sanitize("image/webp", withMetadata);

        byte[] expected = webp(cleanWebpChunks());
        assertThat(result.metadataStripped()).isTrue();
        assertThat(result.bytes()).isEqualTo(expected);
        assertThat(result.bytes()[20] & 0xFF).isEqualTo(0x00); // VP8X flags cleared
        String asText = new String(result.bytes(), StandardCharsets.ISO_8859_1);
        assertThat(asText)
                .doesNotContain("EXIF")
                .doesNotContain("XMP_SECRET")
                .doesNotContain("ICC_SECRET")
                .doesNotContain("GPS_SECRET");

        FileMetadataSanitizer.SanitizedContent second = sanitizer.sanitize("image/webp", result.bytes());
        assertThat(second.metadataStripped()).isFalse();
        assertThat(second.bytes()).isEqualTo(expected);
    }

    @Test
    void cleanWebpPassesAndMalformedWebpIsRejected() {
        byte[] plain = webpWithAlphaOnly();
        FileMetadataSanitizer.SanitizedContent result = sanitizer.sanitize("image/webp", plain);
        assertThat(result.metadataStripped()).isFalse();
        assertThat(result.bytes()).isEqualTo(plain);

        byte[] truncated = Arrays.copyOf(plain, plain.length - 2);
        assertThatThrownBy(() -> sanitizer.sanitize("image/webp", truncated))
                .isInstanceOf(InvalidFileStructureException.class);
        byte[] noImage = webp(new ByteArrayOutputStream[]{chunk("VP8X", vp8xPayload(0x00))});
        assertThatThrownBy(() -> sanitizer.sanitize("image/webp", noImage))
                .isInstanceOf(InvalidFileStructureException.class);
        // Valid WebP followed by trailing bytes: trailing data is stripped and reported.
        byte[] withTrailing = concat(plain, "TRAILING".getBytes(StandardCharsets.US_ASCII));
        FileMetadataSanitizer.SanitizedContent stripped = sanitizer.sanitize("image/webp", withTrailing);
        assertThat(stripped.metadataStripped()).isTrue();
        assertThat(stripped.bytes()).isEqualTo(plain);
    }

    @Test
    void pdfIsKeptByteForByteAndOtherTypesRejected() {
        byte[] pdf = "%PDF-1.4\n% test document\n".getBytes(StandardCharsets.US_ASCII);
        FileMetadataSanitizer.SanitizedContent result = sanitizer.sanitize("application/pdf", pdf);
        assertThat(result.metadataStripped()).isFalse();
        assertThat(result.bytes()).isEqualTo(pdf);
        assertThatThrownBy(() -> sanitizer.sanitize("application/pdf", "not a pdf".getBytes(StandardCharsets.US_ASCII)))
                .isInstanceOf(InvalidFileStructureException.class);
        assertThatThrownBy(() -> sanitizer.sanitize("text/html", "hello".getBytes(StandardCharsets.US_ASCII)))
                .isInstanceOf(InvalidFileStructureException.class);
    }

    // --- fixtures ---

    private static byte[] jfifApp0() {
        return segment(0xE0, new byte[]{
                'J', 'F', 'I', 'F', 0x00, 0x01, 0x01, 0x00,
                0x00, 0x01, 0x00, 0x01, 0x00, 0x00
        });
    }

    private static byte[] jpeg(byte[]... headerSegments) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(0xFF);
        out.write(0xD8);
        for (byte[] segment : headerSegments) {
            out.write(segment, 0, segment.length);
        }
        out.write(0xFF);
        out.write(0xDA);
        out.write(0x00);
        out.write(0x08);
        out.write(new byte[]{0x01, 0x01, 0x00, 0x00, 0x3F, 0x00}, 0, 6);
        out.write(new byte[]{0x00, 0x11, 0x22, 0x33, (byte) 0xFF, 0x00, 0x55}, 0, 7);
        out.write(0xFF);
        out.write(0xD9);
        return out.toByteArray();
    }

    private static byte[] jpegWithoutEoi(byte[]... headerSegments) {
        byte[] full = jpeg(headerSegments);
        return Arrays.copyOf(full, full.length - 2);
    }

    private static byte[] segment(int marker, byte[] payload) {
        int length = payload.length + 2;
        byte[] result = new byte[4 + payload.length];
        result[0] = (byte) 0xFF;
        result[1] = (byte) marker;
        result[2] = (byte) ((length >> 8) & 0xFF);
        result[3] = (byte) (length & 0xFF);
        System.arraycopy(payload, 0, result, 4, payload.length);
        return result;
    }

    private static byte[] png(boolean withUnsafeChunks) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A}, 0, 8);
        out.writeBytes(pngChunk("IHDR", new byte[]{
                0x00, 0x00, 0x00, 0x01, 0x00, 0x00, 0x00, 0x01,
                0x08, 0x02, 0x00, 0x00, 0x00
        }));
        if (withUnsafeChunks) {
            out.writeBytes(pngChunk("tEXt", "Comment\0SECRET_TEXT".getBytes(StandardCharsets.ISO_8859_1)));
            out.writeBytes(pngChunk("eXIf", "SECRET_EXIF_GPS".getBytes(StandardCharsets.ISO_8859_1)));
            out.writeBytes(pngChunk("tIME", "SECRET_TIME".getBytes(StandardCharsets.ISO_8859_1)));
            out.writeBytes(pngChunk("vpAg", "SECRET_UNKNOWN".getBytes(StandardCharsets.ISO_8859_1)));
        }
        out.writeBytes(pngChunk("IDAT", new byte[]{0x78, (byte) 0x9C, 0x03, 0x00, 0x00, 0x00, 0x00, 0x01}));
        out.writeBytes(pngChunk("IEND", new byte[0]));
        return out.toByteArray();
    }

    private static byte[] pngWithMetadataChunks() {
        return png(true);
    }

    private static byte[] pngChunk(String type, byte[] data) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] typeBytes = type.getBytes(StandardCharsets.US_ASCII);
        writeIntBe(out, data.length);
        out.writeBytes(typeBytes);
        out.writeBytes(data);
        CRC32 crc = new CRC32();
        crc.update(typeBytes);
        crc.update(data);
        writeIntBe(out, (int) crc.getValue());
        return out.toByteArray();
    }

    private static void writeIntBe(ByteArrayOutputStream out, int value) {
        out.write((value >>> 24) & 0xFF);
        out.write((value >>> 16) & 0xFF);
        out.write((value >>> 8) & 0xFF);
        out.write(value & 0xFF);
    }

    private static ByteArrayOutputStream[] withMetadataChunks() {
        return new ByteArrayOutputStream[]{
                chunk("VP8X", vp8xPayload(0x2C)), // ICC + EXIF + XMP flags set
                chunk("VP8L", new byte[]{0x2F, 0x01, 0x02, 0x03, 0x04}),
                chunk("EXIF", "GPS_SECRET_EXIF".getBytes(StandardCharsets.ISO_8859_1)),
                chunk("XMP ", "XMP_SECRET".getBytes(StandardCharsets.ISO_8859_1)),
                chunk("ICCP", "ICC_SECRET".getBytes(StandardCharsets.ISO_8859_1))
        };
    }

    private static ByteArrayOutputStream[] cleanWebpChunks() {
        return new ByteArrayOutputStream[]{
                chunk("VP8X", vp8xPayload(0x00)),
                chunk("VP8L", new byte[]{0x2F, 0x01, 0x02, 0x03, 0x04})
        };
    }

    private static byte[] webpWithAlphaOnly() {
        return webp(new ByteArrayOutputStream[]{
                chunk("VP8X", vp8xPayload(0x10)),
                chunk("VP8L", new byte[]{0x2F, 0x01, 0x02, 0x03, 0x04})
        });
    }

    private static byte[] webp(ByteArrayOutputStream[] chunks) {
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        body.writeBytes("WEBP".getBytes(StandardCharsets.US_ASCII));
        for (ByteArrayOutputStream chunk : chunks) {
            body.writeBytes(chunk.toByteArray());
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.writeBytes("RIFF".getBytes(StandardCharsets.US_ASCII));
        int size = body.size();
        out.write(size & 0xFF);
        out.write((size >>> 8) & 0xFF);
        out.write((size >>> 16) & 0xFF);
        out.write((size >>> 24) & 0xFF);
        out.writeBytes(body.toByteArray());
        return out.toByteArray();
    }

    private static ByteArrayOutputStream chunk(String fourcc, byte[] payload) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.writeBytes(fourcc.getBytes(StandardCharsets.US_ASCII));
        int size = payload.length;
        out.write(size & 0xFF);
        out.write((size >>> 8) & 0xFF);
        out.write((size >>> 16) & 0xFF);
        out.write((size >>> 24) & 0xFF);
        out.writeBytes(payload);
        if ((size & 1) == 1) {
            out.write(0);
        }
        return out;
    }

    private static byte[] vp8xPayload(int flags) {
        return new byte[]{(byte) flags, 0x00, 0x00, 0x00, 0x4F, 0x00, 0x00, 0x4F, 0x00, 0x00};
    }

    private static byte[] concat(byte[]... parts) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (byte[] part : parts) {
            out.writeBytes(part);
        }
        return out.toByteArray();
    }
}
