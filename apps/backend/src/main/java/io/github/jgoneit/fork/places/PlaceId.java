package io.github.jgoneit.fork.places;

import com.fasterxml.jackson.annotation.JsonValue;

import java.util.Objects;
import java.util.UUID;

public record PlaceId(@JsonValue UUID value) {

    public PlaceId {
        Objects.requireNonNull(value, "value must not be null");
    }

    public static PlaceId random() {
        return new PlaceId(UUID.randomUUID());
    }

    @Override
    public String toString() {
        return value.toString();
    }
}
