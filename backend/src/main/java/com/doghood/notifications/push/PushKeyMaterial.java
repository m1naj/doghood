package com.doghood.notifications.push;

import org.springframework.stereotype.Component;

import java.net.URI;
import java.security.GeneralSecurityException;
import java.security.Signature;
import java.security.interfaces.ECPrivateKey;
import java.security.interfaces.ECPublicKey;
import java.time.Instant;
import java.util.Locale;

/**
 * Loads and validates the VAPID key pair. Keys are optional; when absent push
 * is marked unavailable and no subscription can be registered. Key material is
 * never logged or returned by the API (only the public key is exposed).
 */
@Component
public class PushKeyMaterial {

    private final boolean configured;
    private final String publicKeyBase64Url;
    private final ECPrivateKey privateKey;
    private final String subject;

    public PushKeyMaterial(PushProperties properties) {
        if (!properties.keysConfigured()) {
            this.configured = false;
            this.publicKeyBase64Url = null;
            this.privateKey = null;
            this.subject = properties.vapidSubject();
            return;
        }
        try {
            ECPublicKey publicKey = WebPushCrypto.decodePublicKey(
                    WebPushCrypto.decodeBase64Url(properties.vapidPublicKey()));
            ECPrivateKey parsedPrivate = WebPushCrypto.decodePrivateKey(
                    WebPushCrypto.decodeBase64Url(properties.vapidPrivateKey()));
            assertKeyPairMatches(publicKey, parsedPrivate);
            this.configured = true;
            this.publicKeyBase64Url = WebPushCrypto.encodePublicKey(publicKey);
            this.privateKey = parsedPrivate;
            this.subject = properties.vapidSubject();
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException(
                    "doghood.notifications.push VAPID keys are invalid or do not match");
        }
    }

    public boolean isConfigured() {
        return configured;
    }

    public String publicKeyBase64Url() {
        return publicKeyBase64Url;
    }

    public String subject() {
        return subject;
    }

    /** Returns the RFC 8292 Authorization header for the endpoint origin. */
    public String authorizationHeader(String endpoint, Instant now) {
        if (!configured) {
            throw new IllegalStateException("Push is not configured");
        }
        String audience = originOf(endpoint);
        String token = WebPushCrypto.signVapidJwt(
                privateKey,
                subject,
                audience,
                now.getEpochSecond()
        );
        return "vapid t=" + token + ", k=" + publicKeyBase64Url;
    }

    private static void assertKeyPairMatches(ECPublicKey publicKey, ECPrivateKey privateKey) {
        byte[] probe = "doghood-vapid-key-pair-check".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        try {
            Signature signer = Signature.getInstance("SHA256withECDSAinP1363Format");
            signer.initSign(privateKey);
            signer.update(probe);
            byte[] signature = signer.sign();
            Signature verifier = Signature.getInstance("SHA256withECDSAinP1363Format");
            verifier.initVerify(publicKey);
            verifier.update(probe);
            if (!verifier.verify(signature)) {
                throw new IllegalArgumentException("VAPID key pair mismatch");
            }
        } catch (GeneralSecurityException exception) {
            throw new IllegalArgumentException("VAPID key pair is invalid", exception);
        }
    }

    private static String originOf(String endpoint) {
        URI uri = URI.create(endpoint);
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
        int port = uri.getPort();
        if (port != -1 && !((scheme.equals("https") && port == 443) || (scheme.equals("http") && port == 80))) {
            return scheme + "://" + host + ":" + port;
        }
        return scheme + "://" + host;
    }
}
