package com.doghood.notifications.push;

import com.doghood.notifications.domain.PushSubscription;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Locale;

/**
 * Web Push transport using JDK HttpClient and JDK crypto only. Endpoints must
 * be HTTPS on an allowlisted push-service host; plain HTTP is accepted only
 * for loopback tests. Browser push services return 201/202 on success and
 * 404/410 for expired subscriptions.
 */
@Component
public class WebPushGateway implements PushGateway {

    private final PushProperties properties;
    private final PushKeyMaterial keyMaterial;
    private final HttpClient client;

    public WebPushGateway(PushProperties properties, PushKeyMaterial keyMaterial) {
        this.properties = properties;
        this.keyMaterial = keyMaterial;
        this.client = HttpClient.newBuilder()
                .connectTimeout(properties.connectTimeout())
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    @Override
    public boolean isConfigured() {
        return keyMaterial.isConfigured();
    }

    @Override
    public void send(PushSubscription subscription, String payload) {
        if (!keyMaterial.isConfigured()) {
            throw new PushDeliveryException(false, "Push is not configured");
        }
        URI endpoint = validateEndpoint(subscription.getEndpoint());
        byte[] plaintext = payload == null ? new byte[0] : payload.getBytes(StandardCharsets.UTF_8);
        if (plaintext.length > WebPushCrypto.MAX_PLAINTEXT_BYTES) {
            throw new PushDeliveryException(true, "Push payload is too large");
        }
        byte[] recipientPublic;
        byte[] authSecret;
        try {
            recipientPublic = WebPushCrypto.decodeBase64Url(subscription.getP256dh());
            authSecret = WebPushCrypto.decodeBase64Url(subscription.getAuth());
            if (authSecret.length != 16) {
                throw new IllegalArgumentException("Invalid auth secret");
            }
            WebPushCrypto.decodePublicKey(recipientPublic);
        } catch (IllegalArgumentException exception) {
            throw new PushDeliveryException(true, "Push subscription keys are invalid");
        }

        byte[] body = WebPushCrypto.encryptAes128Gcm(plaintext, recipientPublic, authSecret);
        HttpRequest request = HttpRequest.newBuilder(endpoint)
                .timeout(properties.requestTimeout())
                .header("Authorization", keyMaterial.authorizationHeader(endpoint.toString(), Instant.now()))
                .header("TTL", Integer.toString(properties.ttlSeconds()))
                .header("Content-Encoding", "aes128gcm")
                .header("Content-Type", "application/octet-stream")
                .POST(HttpRequest.BodyPublishers.ofByteArray(body))
                .build();
        try {
            HttpResponse<Void> response = client.send(request, HttpResponse.BodyHandlers.discarding());
            int status = response.statusCode();
            if (status >= 200 && status < 300) {
                return;
            }
            boolean gone = status == 404 || status == 410;
            throw new PushDeliveryException(gone, "Push delivery rejected with status " + status);
        } catch (PushDeliveryException exception) {
            throw exception;
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new PushDeliveryException(false, "Push delivery interrupted");
        } catch (Exception exception) {
            // Never include endpoint, headers or payload in the exception message.
            throw new PushDeliveryException(false, "Push delivery failed");
        }
    }

    private URI validateEndpoint(String rawEndpoint) {
        if (rawEndpoint == null || rawEndpoint.isBlank() || rawEndpoint.length() > 2048) {
            throw new PushDeliveryException(true, "Push endpoint is invalid");
        }
        URI uri;
        try {
            uri = URI.create(rawEndpoint.trim());
        } catch (IllegalArgumentException exception) {
            throw new PushDeliveryException(true, "Push endpoint is invalid");
        }
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
        boolean loopbackHttp = scheme.equals("http")
                && (host.equals("localhost") || host.equals("127.0.0.1") || host.equals("::1"));
        if (!scheme.equals("https") && !loopbackHttp) {
            throw new PushDeliveryException(true, "Push endpoint must use HTTPS");
        }
        if (uri.getUserInfo() != null || uri.getFragment() != null || host.isEmpty()
                || !properties.allowsHost(host)) {
            throw new PushDeliveryException(true, "Push endpoint host is not allowed");
        }
        return uri;
    }
}
