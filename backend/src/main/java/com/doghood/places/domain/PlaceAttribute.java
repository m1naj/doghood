package com.doghood.places.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "place_attributes")
public class PlaceAttribute {

    @Id
    private UUID id;

    @Column(name = "place_id", nullable = false, updatable = false)
    private UUID placeId;

    @Column(name = "attribute_key", nullable = false, length = 32, updatable = false)
    @Enumerated(EnumType.STRING)
    private PlaceAttributeKey attributeKey;

    @Column(name = "attribute_value", nullable = false, length = 32, updatable = false)
    private String attributeValue;

    @Column(nullable = false, length = 24, updatable = false)
    @Enumerated(EnumType.STRING)
    private AttributeSource source;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected PlaceAttribute() {
    }

    public PlaceAttribute(
            UUID id,
            UUID placeId,
            PlaceAttributeKey attributeKey,
            String attributeValue,
            AttributeSource source,
            Instant now
    ) {
        if (!attributeKey.allows(attributeValue)) {
            throw new IllegalArgumentException("Unsupported value for place attribute");
        }
        this.id = id;
        this.placeId = placeId;
        this.attributeKey = attributeKey;
        this.attributeValue = attributeValue;
        this.source = source;
        this.updatedAt = now;
    }

    public UUID getId() {
        return id;
    }

    public UUID getPlaceId() {
        return placeId;
    }

    public PlaceAttributeKey getAttributeKey() {
        return attributeKey;
    }

    public String getAttributeValue() {
        return attributeValue;
    }

    public AttributeSource getSource() {
        return source;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
