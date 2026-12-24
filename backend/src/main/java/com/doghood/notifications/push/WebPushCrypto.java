package com.doghood.notifications.push;

import javax.crypto.KeyAgreement;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.ByteArrayOutputStream;
import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.AlgorithmParameters;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.interfaces.ECPrivateKey;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECFieldFp;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.ECParameterSpec;
import java.security.spec.ECPoint;
import java.security.spec.ECPrivateKeySpec;
import java.security.spec.ECPublicKeySpec;
import java.util.Base64;

/**
 * Minimal RFC 8291 (Web Push) / RFC 8188 (aes128gcm) / RFC 8292 (VAPID)
 * primitives built only on JDK 21 crypto. No third-party web-push library is
 * required and no secrets are logged.
 */
public final class WebPushCrypto {

    public static final int MAX_PLAINTEXT_BYTES = 3800;
    public static final int RECORD_SIZE = 4096;
    public static final int VAPID_TOKEN_TTL_SECONDS = 12 * 3600;

    private static final int P256_COORDINATE_BYTES = 32;
    private static final int P256_PUBLIC_BYTES = 65;
    private static final int AUTH_SECRET_BYTES = 16;
    private static final int SALT_BYTES = 16;
    private static final byte[] KEY_INFO_PREFIX =
            "WebPush: info\0".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] CEK_INFO =
            "Content-Encoding: aes128gcm\0".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] NONCE_INFO =
            "Content-Encoding: nonce\0".getBytes(StandardCharsets.US_ASCII);
    private static final SecureRandom RANDOM = new SecureRandom();

    private WebPushCrypto() {
    }

    public static ECParameterSpec p256Parameters() {
        try {
            AlgorithmParameters parameters = AlgorithmParameters.getInstance("EC");
            parameters.init(new ECGenParameterSpec("secp256r1"));
            return parameters.getParameterSpec(ECParameterSpec.class);
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("P-256 parameters are unavailable", exception);
        }
    }

    public static KeyPair generateKeyPair() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
            generator.initialize(new ECGenParameterSpec("secp256r1"), RANDOM);
            return generator.generateKeyPair();
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("P-256 key generation failed", exception);
        }
    }

    public static String base64Url(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public static byte[] decodeBase64Url(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("value is blank");
        }
        String trimmed = value.trim();
        if (trimmed.indexOf('+') >= 0 || trimmed.indexOf('/') >= 0) {
            throw new IllegalArgumentException("value is not base64url");
        }
        int end = trimmed.length();
        while (end > 0 && trimmed.charAt(end - 1) == '=') {
            end--;
        }
        if (end == 0) {
            throw new IllegalArgumentException("value is blank");
        }
        try {
            return Base64.getUrlDecoder().decode(trimmed.substring(0, end));
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("value is not valid base64url", exception);
        }
    }

    public static byte[] encodeUncompressedPublicKey(ECPublicKey key) {
        byte[] x = unsignedFixed(key.getW().getAffineX(), P256_COORDINATE_BYTES);
        byte[] y = unsignedFixed(key.getW().getAffineY(), P256_COORDINATE_BYTES);
        byte[] out = new byte[P256_PUBLIC_BYTES];
        out[0] = 0x04;
        System.arraycopy(x, 0, out, 1, P256_COORDINATE_BYTES);
        System.arraycopy(y, 0, out, 1 + P256_COORDINATE_BYTES, P256_COORDINATE_BYTES);
        return out;
    }

    public static byte[] encodePrivateScalar(ECPrivateKey key) {
        return unsignedFixed(key.getS(), P256_COORDINATE_BYTES);
    }

    public static String encodePublicKey(PublicKey key) {
        return base64Url(encodeUncompressedPublicKey((ECPublicKey) key));
    }

    public static String encodePrivateKey(PrivateKey key) {
        return base64Url(encodePrivateScalar((ECPrivateKey) key));
    }

    public static ECPublicKey decodePublicKey(byte[] raw) {
        if (raw == null || raw.length != P256_PUBLIC_BYTES || raw[0] != 0x04) {
            throw new IllegalArgumentException("Public key must be an uncompressed P-256 point");
        }
        ECParameterSpec parameters = p256Parameters();
        BigInteger x = new BigInteger(1, java.util.Arrays.copyOfRange(raw, 1, 1 + P256_COORDINATE_BYTES));
        BigInteger y = new BigInteger(1, java.util.Arrays.copyOfRange(
                raw, 1 + P256_COORDINATE_BYTES, P256_PUBLIC_BYTES));
        if (!isPointOnCurve(x, y, parameters)) {
            throw new IllegalArgumentException("Public key is not a valid P-256 point");
        }
        try {
            return (ECPublicKey) KeyFactory.getInstance("EC")
                    .generatePublic(new ECPublicKeySpec(new ECPoint(x, y), parameters));
        } catch (GeneralSecurityException exception) {
            throw new IllegalArgumentException("Public key is invalid", exception);
        }
    }

    public static ECPrivateKey decodePrivateKey(byte[] scalar) {
        if (scalar == null || scalar.length != P256_COORDINATE_BYTES) {
            throw new IllegalArgumentException("Private key must be a 32-byte P-256 scalar");
        }
        ECParameterSpec parameters = p256Parameters();
        BigInteger d = new BigInteger(1, scalar);
        if (d.signum() <= 0 || d.compareTo(parameters.getOrder()) >= 0) {
            throw new IllegalArgumentException("Private key scalar is out of range");
        }
        try {
            return (ECPrivateKey) KeyFactory.getInstance("EC")
                    .generatePrivate(new ECPrivateKeySpec(d, parameters));
        } catch (GeneralSecurityException exception) {
            throw new IllegalArgumentException("Private key is invalid", exception);
        }
    }

    public static void validateSubscriptionKeys(String p256dh, String auth) {
        ECPublicKey publicKey = decodePublicKey(decodeBase64Url(p256dh));
        if (publicKey == null) {
            throw new IllegalArgumentException("Public key is invalid");
        }
        byte[] authBytes = decodeBase64Url(auth);
        if (authBytes.length != AUTH_SECRET_BYTES) {
            throw new IllegalArgumentException("Auth secret must be 16 bytes");
        }
    }

    /**
     * RFC 8292 VAPID JWT (ES256, raw R||S signature) for the endpoint origin.
     */
    public static String signVapidJwt(
            ECPrivateKey privateKey,
            String subject,
            String audience,
            long issuedAtEpochSeconds
    ) {
        String header = base64Url("{\"typ\":\"JWT\",\"alg\":\"ES256\"}"
                .getBytes(StandardCharsets.UTF_8));
        long expires = issuedAtEpochSeconds + VAPID_TOKEN_TTL_SECONDS;
        String claims = base64Url(("{\"aud\":\"" + jsonEscape(audience) + "\","
                + "\"exp\":" + expires + ",\"sub\":\"" + jsonEscape(subject) + "\"}")
                .getBytes(StandardCharsets.UTF_8));
        String signingInput = header + "." + claims;
        try {
            Signature signer = Signature.getInstance("SHA256withECDSAinP1363Format");
            signer.initSign(privateKey);
            signer.update(signingInput.getBytes(StandardCharsets.US_ASCII));
            return signingInput + "." + base64Url(signer.sign());
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("VAPID signing failed", exception);
        }
    }

    /**
     * Encrypts a single RFC 8188 aes128gcm record for the recipient's P-256
     * public key and 16-byte auth secret. Header: salt(16) || rs(4) || idlen(1)
     * || senderPublic(65).
     */
    public static byte[] encryptAes128Gcm(
            byte[] plaintext,
            byte[] recipientPublicRaw,
            byte[] authSecret
    ) {
        if (plaintext == null || plaintext.length > MAX_PLAINTEXT_BYTES) {
            throw new IllegalArgumentException("Push payload is too large");
        }
        if (authSecret == null || authSecret.length != AUTH_SECRET_BYTES) {
            throw new IllegalArgumentException("Auth secret must be 16 bytes");
        }
        ECPublicKey recipientPublic = decodePublicKey(recipientPublicRaw);
        KeyPair ephemeral = generateKeyPair();
        byte[] senderPublicRaw = encodeUncompressedPublicKey((ECPublicKey) ephemeral.getPublic());
        byte[] salt = new byte[SALT_BYTES];
        RANDOM.nextBytes(salt);

        try {
            KeyAgreement agreement = KeyAgreement.getInstance("ECDH");
            agreement.init(ephemeral.getPrivate());
            agreement.doPhase(recipientPublic, true);
            byte[] ecdhSecret = agreement.generateSecret();

            byte[] prkKey = hkdfExtract(authSecret, ecdhSecret);
            byte[] keyInfo = concat(KEY_INFO_PREFIX, recipientPublicRaw, senderPublicRaw);
            byte[] ikm = hkdfExpand(prkKey, keyInfo, 32);
            byte[] prk = hkdfExtract(salt, ikm);
            byte[] cek = hkdfExpand(prk, CEK_INFO, 16);
            byte[] nonce = hkdfExpand(prk, NONCE_INFO, 12);

            byte[] padded = new byte[plaintext.length + 1];
            System.arraycopy(plaintext, 0, padded, 0, plaintext.length);
            padded[plaintext.length] = 0x02;

            javax.crypto.Cipher cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(
                    javax.crypto.Cipher.ENCRYPT_MODE,
                    new SecretKeySpec(cek, "AES"),
                    new javax.crypto.spec.GCMParameterSpec(128, nonce)
            );
            byte[] ciphertext = cipher.doFinal(padded);

            ByteBuffer body = ByteBuffer.allocate(
                    SALT_BYTES + 4 + 1 + P256_PUBLIC_BYTES + ciphertext.length);
            body.put(salt);
            body.putInt(RECORD_SIZE);
            body.put((byte) P256_PUBLIC_BYTES);
            body.put(senderPublicRaw);
            body.put(ciphertext);
            return body.array();
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("Web Push payload encryption failed", exception);
        }
    }

    private static boolean isPointOnCurve(BigInteger x, BigInteger y, ECParameterSpec parameters) {
        if (x.signum() < 0 || y.signum() < 0) {
            return false;
        }
        if (!(parameters.getCurve().getField() instanceof ECFieldFp field)) {
            return false;
        }
        BigInteger prime = field.getP();
        if (x.compareTo(prime) >= 0 || y.compareTo(prime) >= 0) {
            return false;
        }
        BigInteger left = y.multiply(y).mod(prime);
        BigInteger right = x.pow(3)
                .add(parameters.getCurve().getA().multiply(x))
                .add(parameters.getCurve().getB())
                .mod(prime);
        return left.equals(right);
    }

    private static byte[] hkdfExtract(byte[] salt, byte[] ikm) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            byte[] key = salt == null || salt.length == 0 ? new byte[32] : salt;
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return mac.doFinal(ikm);
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("HKDF extract failed", exception);
        }
    }

    private static byte[] hkdfExpand(byte[] prk, byte[] info, int length) {
        try {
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
            byte[] result = out.toByteArray();
            return java.util.Arrays.copyOf(result, length);
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("HKDF expand failed", exception);
        }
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

    private static byte[] unsignedFixed(BigInteger value, int length) {
        byte[] raw = value.toByteArray();
        byte[] result = new byte[length];
        if (raw.length == length + 1 && raw[0] == 0) {
            System.arraycopy(raw, 1, result, 0, length);
            return result;
        }
        if (raw.length > length) {
            throw new IllegalArgumentException("Integer does not fit in fixed width");
        }
        System.arraycopy(raw, 0, result, length - raw.length, raw.length);
        return result;
    }

    private static String jsonEscape(String value) {
        StringBuilder out = new StringBuilder(value.length() + 8);
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            switch (ch) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> {
                    if (ch < 0x20) {
                        out.append(String.format("\\u%04x", (int) ch));
                    } else {
                        out.append(ch);
                    }
                }
            }
        }
        return out.toString();
    }
}
