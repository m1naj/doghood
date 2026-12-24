package com.doghood.notifications.push;

/**
 * Browser-visible push message JSON stored in {@code push_outbox} and sent as
 * the aes128gcm plaintext. Bodies are short and never include secrets.
 */
public record PushPayload(
        String topic,
        String title,
        String body,
        String url,
        String tag
) {
}
