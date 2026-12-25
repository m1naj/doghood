package com.doghood.blocks.service;

/** Published when an account blocks another author so follow rows can be removed. */
public record UserBlockedEvent(java.util.UUID blockerId, java.util.UUID blockedId) {
}
