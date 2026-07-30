package io.github.jgoneit.fork.planning.internal;

import java.util.Objects;

public final class PlanningException extends RuntimeException {

    private final Kind kind;
    private final String code;

    public PlanningException(Kind kind, String code, String message) {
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

    public enum Kind {
        INVALID_REQUEST,
        NOT_FOUND,
        CONFLICT,
        PRECONDITION_FAILED,
        UNPROCESSABLE,
        PRECONDITION_REQUIRED
    }
}
