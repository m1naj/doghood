package com.doghood.notifications.push;

import com.doghood.notifications.domain.PushSubscription;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;

import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.ByteArrayOutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WebPushGatewayTest {

    @Test
    void encryptsRfc8291PayloadWithVapidHeadersAndPostsToEndpoint() throws Exception {
        KeyPair receiver = receiverKeyPair();
        byte[] authSecret = new byte[16];
        new SecureRandom().nextBytes(authSecret);
        String p256dh = WebPushCrypto.encodePublicKey(receiver.getPublic());
        String auth = WebPushCrypto.base64Url(authSecret);

        KeyPair vapid = WebPushCrypto.generateKeyPair();
        PushProperties properties = new PushProperties(
                WebPushCrypto.encodePublicKey(vapid.getPublic()),
                WebPushCrypto.encodePrivateKey(vapid.getPrivate()),
                "mailto:push-test@doghood.example",
                "127.0.0.1,push.example.test",
                Duration.ofSeconds(2),
                Duration.ofSeconds(2),
                Duration.ofSeconds(1),
                3600
        );
        PushKeyMaterial keyMaterial = new PushKeyMaterial(properties);
        assertThat(keyMaterial.isConfigured()).isTrue();
        WebPushGateway gateway = new WebPushGateway(properties, keyMaterial);

        record Captured(String authorization, String encoding, String ttl, String contentType, byte[] body) {
        }
        AtomicReference<Captured> captured = new AtomicReference<>();
        HttpServer server = HttpServer.create(
                new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/push", exchange -> {
            byte[] body = exchange.getRequestBody().readAllBytes();
            captured.set(new Captured(
                    exchange.getRequestHeaders().getFirst("Authorization"),
                    exchange.getRequestHeaders().getFirst("Content-Encoding"),
                    exchange.getRequestHeaders().getFirst("TTL"),
                    exchange.getRequestHeaders().getFirst("Content-Type"),
                    body
            ));
            exchange.sendResponseHeaders(201, -1);
            exchange.close();
        });
        server.start();
        try {
            int port = server.getAddress().getPort();
            String endpoint = "http://127.0.0.1:" + port + "/push";
            PushSubscription subscription = new PushSubscription(
                    UUID.randomUUID(),
                    UUID.randomUUID(),
                    endpoint,
                    p256dh,
                    auth,
                    Instant.now()
            );
            String payload = "{\"topic\":\"REMINDERS\",\"title\":\"Напоминание Doghood\","
                    + "\"body\":\"Кормление — Рекс\",\"url\":\"/dog/1/reminders\","
                    + "\"tag\":\"reminder-1\"}";
            gateway.send(subscription, payload);

            Captured received = captured.get();
            assertThat(received).isNotNull();
            assertThat(received.encoding()).isEqualTo("aes128gcm");
            assertThat(received.ttl()).isEqualTo("3600");
            assertThat(received.contentType()).isEqualTo("application/octet-stream");
            assertThat(received.authorization()).startsWith("vapid t=");
            assertThat(received.authorization()).contains(", k=" + WebPushCrypto.encodePublicKey(vapid.getPublic()));

            String jwt = received.authorization()
                    .substring("vapid t=".length(), received.authorization().indexOf(", k="));
            String[] parts = jwt.split("\\.");
            assertThat(parts).hasSize(3);
            String header = new String(Base64.getUrlDecoder().decode(parts[0]), StandardCharsets.UTF_8);
            String claims = new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8);
            assertThat(header).isEqualTo("{\"typ\":\"JWT\",\"alg\":\"ES256\"}");
            assertThat(claims)
                    .contains("\"aud\":\"http://127.0.0.1:" + port + "\"")
                    .contains("\"sub\":\"mailto:push-test@doghood.example\"");
            Signature verifier = Signature.getInstance("SHA256withECDSAinP1363Format");
            verifier.initVerify(vapid.getPublic());
            verifier.update((parts[0] + "." + parts[1]).getBytes(StandardCharsets.US_ASCII));
            assertThat(verifier.verify(Base64.getUrlDecoder().decode(parts[2]))).isTrue();

            byte[] decrypted = decrypt(
                    received.body(),
                    receiver.getPrivate(),
                    WebPushCrypto.encodeUncompressedPublicKey((ECPublicKey) receiver.getPublic()),
                    authSecret
            );
            assertThat(decrypted[decrypted.length - 1]).isEqualTo((byte) 0x02);
            assertThat(new String(Arrays.copyOf(decrypted, decrypted.length - 1), StandardCharsets.UTF_8))
                    .isEqualTo(payload);
        } finally {
            server.stop(0);
        }
    }

    @Test
    void permanentAndTransientDeliveryFailuresAreClassifiedAndBadKeysRejected() throws Exception {
        KeyPair receiver = receiverKeyPair();
        KeyPair vapid = WebPushCrypto.generateKeyPair();
        PushProperties properties = new PushProperties(
                WebPushCrypto.encodePublicKey(vapid.getPublic()),
                WebPushCrypto.encodePrivateKey(vapid.getPrivate()),
                "mailto:push-test@doghood.example",
                "127.0.0.1",
                Duration.ofSeconds(2),
                Duration.ofSeconds(2),
                Duration.ofSeconds(1),
                60
        );
        PushKeyMaterial keyMaterial = new PushKeyMaterial(properties);
        WebPushGateway gateway = new WebPushGateway(properties, keyMaterial);

        HttpServer server = HttpServer.create(
                new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/gone", exchange -> {
            exchange.getRequestBody().readAllBytes();
            exchange.sendResponseHeaders(410, -1);
            exchange.close();
        });
        server.createContext("/fail", exchange -> {
            exchange.getRequestBody().readAllBytes();
            exchange.sendResponseHeaders(503, -1);
            exchange.close();
        });
        server.start();
        try {
            int port = server.getAddress().getPort();
            String p256dh = WebPushCrypto.encodePublicKey(receiver.getPublic());
            String auth = WebPushCrypto.base64Url(new byte[16]);
            PushSubscription gone = new PushSubscription(
                    UUID.randomUUID(), UUID.randomUUID(),
                    "http://127.0.0.1:" + port + "/gone", p256dh, auth, Instant.now());
            assertThatThrownBy(() -> gateway.send(gone, "{}"))
                    .isInstanceOfSatisfying(PushDeliveryException.class,
                            exception -> assertThat(exception.isGone()).isTrue());

            PushSubscription fail = new PushSubscription(
                    UUID.randomUUID(), UUID.randomUUID(),
                    "http://127.0.0.1:" + port + "/fail", p256dh, auth, Instant.now());
            assertThatThrownBy(() -> gateway.send(fail, "{}"))
                    .isInstanceOfSatisfying(PushDeliveryException.class,
                            exception -> assertThat(exception.isGone()).isFalse());

            PushSubscription disallowed = new PushSubscription(
                    UUID.randomUUID(), UUID.randomUUID(),
                    "https://evil.example/push", p256dh, auth, Instant.now());
            assertThatThrownBy(() -> gateway.send(disallowed, "{}"))
                    .isInstanceOfSatisfying(PushDeliveryException.class,
                            exception -> assertThat(exception.isGone()).isTrue());

            PushSubscription badKeys = new PushSubscription(
                    UUID.randomUUID(), UUID.randomUUID(),
                    "http://127.0.0.1:" + port + "/gone", "not-a-key", auth, Instant.now());
            assertThatThrownBy(() -> gateway.send(badKeys, "{}"))
                    .isInstanceOfSatisfying(PushDeliveryException.class,
                            exception -> assertThat(exception.isGone()).isTrue());
        } finally {
            server.stop(0);
        }
    }

    @Test
    void validatesVapidPairAndOptionalConfiguration() {
        KeyPair first = WebPushCrypto.generateKeyPair();
        KeyPair second = WebPushCrypto.generateKeyPair();
        PushProperties mismatched = new PushProperties(
                WebPushCrypto.encodePublicKey(first.getPublic()),
                WebPushCrypto.encodePrivateKey(second.getPrivate()),
                "mailto:push-test@doghood.example",
                "fcm.googleapis.com",
                Duration.ofSeconds(2),
                Duration.ofSeconds(2),
                Duration.ofSeconds(1),
                60
        );
        assertThatThrownBy(() -> new PushKeyMaterial(mismatched))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("VAPID");

        PushProperties disabled = new PushProperties(
                "", "",
                "mailto:push-test@doghood.example",
                ".notify.windows.com,fcm.googleapis.com",
                Duration.ofSeconds(2),
                Duration.ofSeconds(2),
                Duration.ofSeconds(1),
                60
        );
        PushKeyMaterial disabledMaterial = new PushKeyMaterial(disabled);
        assertThat(disabledMaterial.isConfigured()).isFalse();
        assertThat(disabledMaterial.publicKeyBase64Url()).isNull();
        assertThat(disabled.allowsHost("wns2-bl2p.notify.windows.com")).isTrue();
        assertThat(disabled.allowsHost("fcm.googleapis.com")).isTrue();
        assertThat(disabled.allowsHost("evil.example")).isFalse();
        assertThat(disabled.allowsHost("notify.windows.com.evil.example")).isFalse();

        assertThatThrownBy(() -> new PushProperties(
                WebPushCrypto.encodePublicKey(first.getPublic()),
                "",
                "mailto:push-test@doghood.example",
                "fcm.googleapis.com",
                Duration.ofSeconds(2),
                Duration.ofSeconds(2),
                Duration.ofSeconds(1),
                60
        )).isInstanceOf(IllegalArgumentException.class);
    }

    // --- test crypto helpers (independent decryption of the produced RFC 8188/8291 body) ---

    private static KeyPair receiverKeyPair() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
        generator.initialize(new ECGenParameterSpec("secp256r1"), new SecureRandom());
        return generator.generateKeyPair();
    }

    private static byte[] decrypt(
            byte[] body,
            java.security.PrivateKey receiverPrivate,
            byte[] receiverPublicRaw,
            byte[] authSecret
    ) throws Exception {
        ByteBuffer buffer = ByteBuffer.wrap(body);
        byte[] salt = new byte[16];
        buffer.get(salt);
        int recordSize = buffer.getInt();
        int idLength = buffer.get() & 0xff;
        assertThat(recordSize).isEqualTo(4096);
        assertThat(idLength).isEqualTo(65);
        byte[] senderPublicRaw = new byte[idLength];
        buffer.get(senderPublicRaw);
        byte[] ciphertext = new byte[buffer.remaining()];
        buffer.get(ciphertext);

        ECPublicKey senderPublic = WebPushCrypto.decodePublicKey(senderPublicRaw);
        KeyAgreement agreement = KeyAgreement.getInstance("ECDH");
        agreement.init(receiverPrivate);
        agreement.doPhase(senderPublic, true);
        byte[] ecdhSecret = agreement.generateSecret();
        byte[] prkKey = hkdfExtract(authSecret, ecdhSecret);
        byte[] keyInfo = concat(
                "WebPush: info\0".getBytes(StandardCharsets.US_ASCII),
                receiverPublicRaw,
                senderPublicRaw
        );
        byte[] ikm = hkdfExpand(prkKey, keyInfo, 32);
        byte[] prk = hkdfExtract(salt, ikm);
        byte[] cek = hkdfExpand(prk, "Content-Encoding: aes128gcm\0".getBytes(StandardCharsets.US_ASCII), 16);
        byte[] nonce = hkdfExpand(prk, "Content-Encoding: nonce\0".getBytes(StandardCharsets.US_ASCII), 12);

        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(cek, "AES"), new GCMParameterSpec(128, nonce));
        return cipher.doFinal(ciphertext);
    }

    private static byte[] hkdfExtract(byte[] salt, byte[] ikm) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(salt, "HmacSHA256"));
        return mac.doFinal(ikm);
    }

    private static byte[] hkdfExpand(byte[] prk, byte[] info, int length) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(prk, "HmacSHA256"));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] previous = new byte[0];
        int counter = 1;
        while (out.size() < length) {
            mac.reset();
            mac.update(previous);
            mac.update(info);
            mac.update((byte) counter);
            previous = mac.doFinal();
            out.writeBytes(previous);
            counter++;
        }
        return Arrays.copyOf(out.toByteArray(), length);
    }

    private static byte[] concat(byte[]... parts) {
        int length = 0;
        for (byte[] part : parts) {
            length += part.length;
        }
        byte[] result = new byte[length];
        int offset = 0;
        for (byte[] part : parts) {
            System.arraycopy(part, 0, result, offset, part.length);
            offset += part.length;
        }
        return result;
    }
}
