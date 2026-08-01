package io.github.jgoneit.fork.planning.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "plan_fork_requests")
public class ForkRequest {

    @EmbeddedId
    private ForkRequestId id;

    @Column(name = "request_hash", nullable = false, updatable = false, length = 64)
    private String requestHash;

    @Column(name = "source_publication_id", nullable = false, updatable = false)
    private UUID sourcePublicationId;

    @Column(name = "target_plan_id", nullable = false, updatable = false)
    private UUID targetPlanId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected ForkRequest() {
    }

    public ForkRequest(
            ForkRequestId id,
            String requestHash,
            UUID sourcePublicationId,
            UUID targetPlanId,
            Instant createdAt
    ) {
        this.id = Objects.requireNonNull(id, "id must not be null");
        this.requestHash = Objects.requireNonNull(requestHash, "requestHash must not be null");
        this.sourcePublicationId = Objects.requireNonNull(
                sourcePublicationId,
                "sourcePublicationId must not be null"
        );
        this.targetPlanId = Objects.requireNonNull(targetPlanId, "targetPlanId must not be null");
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt must not be null");
    }

    public ForkRequestId getId() {
        return id;
    }

    public String getRequestHash() {
        return requestHash;
    }

    public UUID getSourcePublicationId() {
        return sourcePublicationId;
    }

    public UUID getTargetPlanId() {
        return targetPlanId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
