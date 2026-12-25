package com.doghood.identity.telegram;

/**
 * Outbound Telegram Bot API port. Implementations must never log message
 * text, chat ids, phone numbers or the bot token.
 */
public interface TelegramBotClient {

    enum Keyboard {
        NONE,
        SHARE_CONTACT,
        REMOVE
    }

    void sendMessage(long chatId, String text, Keyboard keyboard);
}
