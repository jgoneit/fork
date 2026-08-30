package io.github.jgoneit.fork.planning.internal.persistence;

import io.github.jgoneit.fork.planning.internal.domain.PlanCreationRequest;
import io.github.jgoneit.fork.planning.internal.domain.PlanCreationRequestId;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PlanCreationRequestRepository
        extends JpaRepository<PlanCreationRequest, PlanCreationRequestId> {
}
