package com.doghood.places.api.dto;

import java.util.List;
import java.util.UUID;

/**
 * Import result summary. Contains only counters and the ids of newly created
 * pending suggestions; never importer identity or source payloads.
 */
public record PlaceImportResponse(
        int created,
        int skipped,
        List<UUID> suggestionIds
) {
}
