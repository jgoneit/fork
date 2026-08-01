package io.github.jgoneit.fork.planning;

import com.fasterxml.jackson.annotation.JsonValue;

import java.util.Objects;
import java.util.UUID;

public record PublicationId(@JsonValue UUID value) {

    public PublicationId {
        Objects.requireNonNull(value, "value must not be null");
    }
}
