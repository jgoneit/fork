package io.github.jgoneit.fork.places;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;

public record PlaceDetails(
        PlaceId id,
        String name,
        String address,
        BigDecimal latitude,
        BigDecimal longitude,
        long version,
        Instant createdAt,
        Instant updatedAt
) {

    public PlaceDetails {
        Objects.requireNonNull(id, "id must not be null");
        Objects.requireNonNull(name, "name must not be null");
        Objects.requireNonNull(createdAt, "createdAt must not be null");
        Objects.requireNonNull(updatedAt, "updatedAt must not be null");
    }
}
