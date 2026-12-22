package com.doghood.places.api.dto;

import com.doghood.places.domain.AttributeSource;
import com.doghood.places.domain.PlaceAttribute;
import com.doghood.places.domain.PlaceAttributeKey;

import java.time.Instant;

public record PlaceAttributeResponse(
        PlaceAttributeKey key,
        String value,
        AttributeSource source,
        Instant updatedAt
) {
    public static PlaceAttributeResponse from(PlaceAttribute attribute) {
        return new PlaceAttributeResponse(
                attribute.getAttributeKey(),
                attribute.getAttributeValue(),
                attribute.getSource(),
                attribute.getUpdatedAt()
        );
    }
}
