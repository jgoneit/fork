package io.github.jgoneit.fork.planning.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "plan_creation_requests")
public class PlanCreationRequest {

    @EmbeddedId
    private PlanCreationRequestId id;

    @Column(name = "request_hash", nullable = false, updatable = false, length = 64)
    private String requestHash;

    @Column(name = "target_plan_id", nullable = false, updatable = false)
    private UUID targetPlanId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected PlanCreationRequest() {
    }

    public PlanCreationRequest(
            PlanCreationRequestId id,
            String requestHash,
            UUID targetPlanId,
            Instant createdAt
    ) {
        this.id = Objects.requireNonNull(id, "id must not be null");
        this.requestHash = Objects.requireNonNull(requestHash, "requestHash must not be null");
        this.targetPlanId = Objects.requireNonNull(targetPlanId, "targetPlanId must not be null");
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt must not be null");
    }

    public PlanCreationRequestId getId() {
        return id;
    }

    public String getRequestHash() {
        return requestHash;
    }

    public UUID getTargetPlanId() {
        return targetPlanId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
