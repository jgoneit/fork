package io.github.jgoneit.fork.planning;

import com.fasterxml.jackson.annotation.JsonValue;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.Objects;
import java.util.UUID;

@Schema(
        name = "PublicationId",
        description = "공유 스냅샷 발행을 식별하는 UUID입니다.",
        type = "string",
        format = "uuid",
        example = "55555555-5555-4555-8555-555555555555"
)
public record PublicationId(@JsonValue UUID value) {

    public PublicationId {
        Objects.requireNonNull(value, "value must not be null");
    }
}
