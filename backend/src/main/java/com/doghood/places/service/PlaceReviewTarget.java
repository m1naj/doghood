package com.doghood.places.service;

import java.util.UUID;

/**
 * Minimal place facts needed by the reviews module to verify that a card is
 * publicly readable and whether it is an explicitly synthetic demo card.
 */
public record PlaceReviewTarget(UUID id, String name, boolean demo) {
}
