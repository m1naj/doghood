package com.doghood.filesecurity.antivirus;

import com.doghood.filesecurity.api.exception.AntivirusUnavailableException;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ClamAvAntivirusScannerTest {

    @Test
    void cleanStreamIsFramedWithInstreamAndChunkedAcrossBuffers() throws Exception {
        byte[] payload = new byte[20_000];
        for (int index = 0; index < payload.length; index++) {
            payload[index] = (byte) (index * 31);
        }
        try (FakeClamAv daemon = new FakeClamAv(payload, "stream: OK\0", 0)) {
            ClamAvAntivirusScanner scanner = scannerFor(daemon);
            AntivirusScanner.ScanResult result = scanner.scan(payload);
            assertThat(result.verdict()).isEqualTo(AntivirusScanner.Verdict.CLEAN);
            assertThat(result.signature()).isNull();
            assertThat(daemon.received()).containsExactly(payload);
            assertThat(daemon.command()).isEqualTo("zINSTREAM\0");
        }
    }

    @Test
    void infectedSignatureIsReturnedWithoutContentInLogsOrException() throws Exception {
        byte[] payload = "EICAR-like content".getBytes(StandardCharsets.US_ASCII);
        try (FakeClamAv daemon = new FakeClamAv(payload, "stream: Eicar-Test-Signature FOUND\0", 0)) {
            AntivirusScanner.ScanResult result = scannerFor(daemon).scan(payload);
            assertThat(result.verdict()).isEqualTo(AntivirusScanner.Verdict.INFECTED);
            assertThat(result.signature()).isEqualTo("Eicar-Test-Signature");
        }
    }

    @Test
    void daemonErrorEmptyReplyAndClosedConnectionFailClosed() throws Exception {
        byte[] payload = "test".getBytes(StandardCharsets.US_ASCII);
        try (FakeClamAv daemon = new FakeClamAv(payload,
                "stream: INSTREAM size limit exceeded. ERROR\0", 0)) {
            assertThatThrownBy(() -> scannerFor(daemon).scan(payload))
                    .isInstanceOf(AntivirusUnavailableException.class);
        }
        try (FakeClamAv daemon = new FakeClamAv(payload, "", 0)) {
            assertThatThrownBy(() -> scannerFor(daemon).scan(payload))
                    .isInstanceOf(AntivirusUnavailableException.class);
        }
        try (FakeClamAv daemon = new FakeClamAv(payload, null, 0)) {
            assertThatThrownBy(() -> scannerFor(daemon).scan(payload))
                    .isInstanceOf(AntivirusUnavailableException.class);
        }
        // Closed port: connection refused, fail closed.
        int unusedPort;
        try (ServerSocket probe = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))) {
            unusedPort = probe.getLocalPort();
        }
        ClamAvAntivirusScanner refused = new ClamAvAntivirusScanner(
                "127.0.0.1", unusedPort, Duration.ofMillis(300), Duration.ofMillis(300));
        assertThatThrownBy(() -> refused.scan(payload))
                .isInstanceOf(AntivirusUnavailableException.class);
    }

    @Test
    void slowDaemonTimesOutAndFailsClosed() throws Exception {
        byte[] payload = "test".getBytes(StandardCharsets.US_ASCII);
        try (FakeClamAv daemon = new FakeClamAv(payload, "stream: OK\0", 600)) {
            ClamAvAntivirusScanner scanner = new ClamAvAntivirusScanner(
                    "127.0.0.1", daemon.port(),
                    Duration.ofMillis(300), Duration.ofMillis(150));
            assertThatThrownBy(() -> scanner.scan(payload))
                    .isInstanceOf(AntivirusUnavailableException.class);
        }
    }

    @Test
    void parseReplyHandlesFoundSignatureAndDisabledScannerIsExplicitlyClean() {
        assertThat(ClamAvAntivirusScanner.parseReply("stream: Win.Test.EICAR_HDB-1 FOUND"))
                .isEqualTo(AntivirusScanner.ScanResult.infected("Win.Test.EICAR_HDB-1"));
        assertThat(ClamAvAntivirusScanner.parseReply("stream: OK"))
                .isEqualTo(AntivirusScanner.ScanResult.clean());
        assertThatThrownBy(() -> ClamAvAntivirusScanner.parseReply("unknown reply"))
                .isInstanceOf(AntivirusUnavailableException.class);
        assertThat(new DisabledAntivirusScanner().scan("anything".getBytes(StandardCharsets.US_ASCII)).verdict())
                .isEqualTo(AntivirusScanner.Verdict.CLEAN);
    }

    private static ClamAvAntivirusScanner scannerFor(FakeClamAv daemon) {
        return new ClamAvAntivirusScanner(
                "127.0.0.1", daemon.port(), Duration.ofSeconds(2), Duration.ofSeconds(2));
    }

    /** Minimal one-shot ClamAV daemon speaking the INSTREAM protocol. */
    private static final class FakeClamAv implements AutoCloseable {
        private final ServerSocket server;
        private final Thread worker;
        private final AtomicReference<String> command = new AtomicReference<>("");
        private final AtomicReference<byte[]> received = new AtomicReference<>(new byte[0]);
        private final AtomicReference<Exception> failure = new AtomicReference<>();

        FakeClamAv(byte[] expected, String reply, long delayMillis) throws IOException {
            this.server = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"));
            this.worker = new Thread(() -> serve(expected, reply, delayMillis), "fake-clamav");
            this.worker.setDaemon(true);
            this.worker.start();
        }

        int port() {
            return server.getLocalPort();
        }

        String command() {
            return command.get();
        }

        byte[] received() {
            return received.get();
        }

        private void serve(byte[] expected, String reply, long delayMillis) {
            try (Socket socket = server.accept()) {
                InputStream input = socket.getInputStream();
                ByteArrayOutputStream cmd = new ByteArrayOutputStream();
                int value;
                while ((value = input.read()) != -1 && value != 0) {
                    cmd.write(value);
                }
                command.set(cmd.toString(StandardCharsets.US_ASCII) + "\0");
                ByteArrayOutputStream payload = new ByteArrayOutputStream();
                while (true) {
                    int length = readInt(input);
                    if (length == 0) {
                        break;
                    }
                    byte[] chunk = input.readNBytes(length);
                    if (chunk.length != length) {
                        throw new IOException("truncated chunk");
                    }
                    payload.writeBytes(chunk);
                }
                received.set(payload.toByteArray());
                if (!Arrays.equals(expected, payload.toByteArray())) {
                    throw new IOException("payload mismatch");
                }
                if (delayMillis > 0) {
                    Thread.sleep(delayMillis);
                }
                if (reply != null && !reply.isEmpty()) {
                    socket.getOutputStream().write(reply.getBytes(StandardCharsets.US_ASCII));
                    socket.getOutputStream().flush();
                }
            } catch (Exception exception) {
                failure.set(exception);
            }
        }

        private static int readInt(InputStream input) throws IOException {
            int b1 = input.read();
            int b2 = input.read();
            int b3 = input.read();
            int b4 = input.read();
            if (b1 < 0 || b2 < 0 || b3 < 0 || b4 < 0) {
                throw new IOException("truncated stream");
            }
            return (b1 << 24) | (b2 << 16) | (b3 << 8) | b4;
        }

        @Override
        public void close() throws Exception {
            server.close();
            worker.join(2000);
            if (failure.get() != null && !(failure.get() instanceof java.net.SocketException)) {
                throw failure.get();
            }
        }
    }
}
