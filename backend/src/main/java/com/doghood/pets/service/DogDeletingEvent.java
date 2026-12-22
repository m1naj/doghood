package com.doghood.pets.service;

import java.util.UUID;

/**
 * Published inside the delete transaction before the dog is removed, so modules
 * that own external resources (private attachments) can schedule cleanup after commit.
 */
public record DogDeletingEvent(UUID dogId) {
}
