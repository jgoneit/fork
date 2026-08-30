package io.github.jgoneit.fork.places.internal.application;

import java.util.Objects;

public class PlaceRegistrationException extends RuntimeException {

    public enum Kind {
        INVALID_REQUEST,
        CONFLICT
    }

    private final Kind kind;
    private final String code;

    public PlaceRegistrationException(Kind kind, String code, String message) {
        super(message);
        this.kind = Objects.requireNonNull(kind, "kind must not be null");
        this.code = Objects.requireNonNull(code, "code must not be null");
    }

    public Kind kind() {
        return kind;
    }

    public String code() {
        return code;
    }
}
