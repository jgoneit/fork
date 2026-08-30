package io.github.jgoneit.fork.places.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "place_registration_requests")
public class PlaceRegistrationRequest {

    @Id
    @Column(name = "idempotency_key", nullable = false, updatable = false, length = 128)
    private String idempotencyKey;

    @Column(name = "request_hash", nullable = false, updatable = false, length = 64)
    private String requestHash;

    @Column(name = "target_place_id", nullable = false, updatable = false)
    private UUID targetPlaceId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected PlaceRegistrationRequest() {
    }

    public PlaceRegistrationRequest(
            String idempotencyKey,
            String requestHash,
            UUID targetPlaceId,
            Instant createdAt
    ) {
        this.idempotencyKey = Objects.requireNonNull(
                idempotencyKey,
                "idempotencyKey must not be null"
        );
        this.requestHash = Objects.requireNonNull(requestHash, "requestHash must not be null");
        this.targetPlaceId = Objects.requireNonNull(targetPlaceId, "targetPlaceId must not be null");
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt must not be null");
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public String getRequestHash() {
        return requestHash;
    }

    public UUID getTargetPlaceId() {
        return targetPlaceId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
