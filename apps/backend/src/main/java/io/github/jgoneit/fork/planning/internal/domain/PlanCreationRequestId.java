package io.github.jgoneit.fork.planning.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

@Embeddable
public class PlanCreationRequestId implements Serializable {

    @Column(name = "owner_id", nullable = false, updatable = false)
    private UUID ownerId;

    @Column(name = "idempotency_key", nullable = false, updatable = false, length = 128)
    private String idempotencyKey;

    protected PlanCreationRequestId() {
    }

    public PlanCreationRequestId(UUID ownerId, String idempotencyKey) {
        this.ownerId = Objects.requireNonNull(ownerId, "ownerId must not be null");
        this.idempotencyKey = Objects.requireNonNull(
                idempotencyKey,
                "idempotencyKey must not be null"
        );
    }

    public UUID getOwnerId() {
        return ownerId;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof PlanCreationRequestId that)) {
            return false;
        }
        return ownerId.equals(that.ownerId) && idempotencyKey.equals(that.idempotencyKey);
    }

    @Override
    public int hashCode() {
        return Objects.hash(ownerId, idempotencyKey);
    }
}
