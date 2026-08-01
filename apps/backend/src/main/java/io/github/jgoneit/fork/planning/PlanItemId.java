package io.github.jgoneit.fork.planning;

import com.fasterxml.jackson.annotation.JsonValue;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.Objects;
import java.util.UUID;

@Schema(
        name = "PlanItemId",
        description = "여행 계획의 일정 항목을 식별하는 UUID입니다.",
        type = "string",
        format = "uuid",
        example = "44444444-4444-4444-8444-444444444444"
)
public record PlanItemId(@JsonValue UUID value) {

    public PlanItemId {
        Objects.requireNonNull(value, "value must not be null");
    }
}
