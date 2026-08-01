package io.github.jgoneit.fork.places;

import com.fasterxml.jackson.annotation.JsonValue;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.Objects;
import java.util.UUID;

@Schema(
        name = "PlaceId",
        description = "장소를 식별하는 UUID입니다.",
        type = "string",
        format = "uuid",
        example = "11111111-1111-4111-8111-111111111111"
)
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
