package io.github.jgoneit.fork.planning.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "plan_lineage")
public class PlanLineage {

    @Id
    @Column(name = "target_plan_id", nullable = false, updatable = false)
    private UUID targetPlanId;

    @Column(name = "source_publication_id", nullable = false, updatable = false)
    private UUID sourcePublicationId;

    @Column(name = "root_publication_id", nullable = false, updatable = false)
    private UUID rootPublicationId;

    @Column(name = "forked_at", nullable = false, updatable = false)
    private Instant forkedAt;

    protected PlanLineage() {
    }

    public PlanLineage(
            UUID targetPlanId,
            UUID sourcePublicationId,
            UUID rootPublicationId,
            Instant forkedAt
    ) {
        this.targetPlanId = Objects.requireNonNull(targetPlanId, "targetPlanId must not be null");
        this.sourcePublicationId = Objects.requireNonNull(
                sourcePublicationId,
                "sourcePublicationId must not be null"
        );
        this.rootPublicationId = Objects.requireNonNull(
                rootPublicationId,
                "rootPublicationId must not be null"
        );
        this.forkedAt = Objects.requireNonNull(forkedAt, "forkedAt must not be null");
    }

    public UUID getTargetPlanId() {
        return targetPlanId;
    }

    public UUID getSourcePublicationId() {
        return sourcePublicationId;
    }

    public UUID getRootPublicationId() {
        return rootPublicationId;
    }

    public Instant getForkedAt() {
        return forkedAt;
    }
}
