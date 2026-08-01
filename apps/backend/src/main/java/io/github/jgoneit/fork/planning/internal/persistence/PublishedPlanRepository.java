package io.github.jgoneit.fork.planning.internal.persistence;

import io.github.jgoneit.fork.planning.internal.domain.PublishedPlan;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface PublishedPlanRepository extends JpaRepository<PublishedPlan, UUID> {

    Optional<PublishedPlan> findBySourcePlanIdAndSourceContentRevision(
            UUID sourcePlanId,
            long sourceContentRevision
    );

    Optional<PublishedPlan> findByShareToken(String shareToken);
}
