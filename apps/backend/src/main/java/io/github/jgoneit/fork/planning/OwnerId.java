package io.github.jgoneit.fork.planning;

import com.fasterxml.jackson.annotation.JsonValue;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.Objects;
import java.util.UUID;

@Schema(
        name = "OwnerId",
        description = "데모 소유자를 식별하는 UUID입니다. 인증 또는 인가 수단이 아닙니다.",
        type = "string",
        format = "uuid",
        example = "22222222-2222-4222-8222-222222222222"
)
public record OwnerId(@JsonValue UUID value) {

    public OwnerId {
        Objects.requireNonNull(value, "value must not be null");
    }
}
