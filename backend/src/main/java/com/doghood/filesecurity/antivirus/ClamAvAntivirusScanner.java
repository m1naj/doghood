package com.doghood.filesecurity.antivirus;

import com.doghood.filesecurity.api.exception.AntivirusUnavailableException;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Locale;

/**
 * ClamAV daemon client using the INSTREAM protocol (zINSTREAM command).
 * Fails closed on connection errors, timeouts and malformed daemon replies.
 * File contents and signatures are never logged.
 */
public class ClamAvAntivirusScanner implements AntivirusScanner {

    private static final int CHUNK_SIZE = 8192;
    private static final int MAX_REPLY_BYTES = 2048;

    private final String host;
    private final int port;
    private final int connectTimeoutMillis;
    private final int readTimeoutMillis;

    public ClamAvAntivirusScanner(
            String host,
            int port,
            Duration connectTimeout,
            Duration readTimeout
    ) {
        this.host = host;
        this.port = port;
        this.connectTimeoutMillis = toSocketTimeout(connectTimeout);
        this.readTimeoutMillis = toSocketTimeout(readTimeout);
    }

    @Override
    public ScanResult scan(byte[] content) {
        if (content == null) {
            throw new AntivirusUnavailableException();
        }
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(host, port), connectTimeoutMillis);
            socket.setSoTimeout(readTimeoutMillis);
            OutputStream rawOut = socket.getOutputStream();
            DataOutputStream out = new DataOutputStream(rawOut);
            out.write("zINSTREAM\0".getBytes(StandardCharsets.US_ASCII));
            int offset = 0;
            while (offset < content.length) {
                int chunk = Math.min(CHUNK_SIZE, content.length - offset);
                out.writeInt(chunk);
                out.write(content, offset, chunk);
                offset += chunk;
            }
            out.writeInt(0);
            out.flush();

            String reply = readReply(socket.getInputStream());
            return parseReply(reply);
        } catch (AntivirusUnavailableException exception) {
            throw exception;
        } catch (IOException | RuntimeException exception) {
            // Never log content, host details or daemon exceptions with user data.
            throw new AntivirusUnavailableException();
        }
    }

    static ScanResult parseReply(String rawReply) {
        if (rawReply == null) {
            throw new AntivirusUnavailableException();
        }
        String reply = rawReply.trim();
        String prefix = "stream: ";
        if (!reply.startsWith(prefix)) {
            throw new AntivirusUnavailableException();
        }
        String result = reply.substring(prefix.length()).trim();
        if (result.equals("OK")) {
            return ScanResult.clean();
        }
        if (result.endsWith(" FOUND")) {
            String signature = result.substring(0, result.length() - " FOUND".length()).trim();
            return ScanResult.infected(signature.isEmpty() ? "unknown" : signature);
        }
        // e.g. "Heuristics.Phishing.Email.SpoofedDomain FOUND" expected; anything else is unavailable/error.
        throw new AntivirusUnavailableException();
    }

    private static String readReply(InputStream input) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        int value;
        while ((value = input.read()) != -1) {
            if (value == 0 || value == '\n') {
                break;
            }
            if (buffer.size() >= MAX_REPLY_BYTES) {
                throw new AntivirusUnavailableException();
            }
            buffer.write(value);
        }
        if (value == -1 && buffer.size() == 0) {
            throw new AntivirusUnavailableException();
        }
        return buffer.toString(StandardCharsets.US_ASCII).trim();
    }

    private static int toSocketTimeout(Duration duration) {
        long millis = Math.max(1L, Math.min(Integer.MAX_VALUE, duration.toMillis()));
        return (int) millis;
    }
}
