package io.github.jgoneit.fork.planning;

import com.fasterxml.jackson.annotation.JsonValue;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.Objects;
import java.util.UUID;

@Schema(
        name = "TravelPlanId",
        description = "여행 계획을 식별하는 UUID입니다.",
        type = "string",
        format = "uuid",
        example = "33333333-3333-4333-8333-333333333333"
)
public record TravelPlanId(@JsonValue UUID value) {

    public TravelPlanId {
        Objects.requireNonNull(value, "value must not be null");
    }
}
