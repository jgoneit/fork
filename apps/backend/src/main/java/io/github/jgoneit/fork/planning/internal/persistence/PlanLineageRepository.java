package io.github.jgoneit.fork.planning.internal.persistence;

import io.github.jgoneit.fork.planning.internal.domain.PlanLineage;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface PlanLineageRepository extends JpaRepository<PlanLineage, UUID> {
}
