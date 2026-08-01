package io.github.jgoneit.fork.planning.internal.persistence;

import io.github.jgoneit.fork.planning.internal.domain.TravelPlan;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface TravelPlanRepository extends JpaRepository<TravelPlan, UUID> {

    Optional<TravelPlan> findByIdAndOwnerId(UUID id, UUID ownerId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select plan
            from TravelPlan plan
            where plan.id = :planId and plan.ownerId = :ownerId
            """)
    Optional<TravelPlan> findOwnedForPublication(
            @Param("planId") UUID planId,
            @Param("ownerId") UUID ownerId
    );

    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("""
            select plan
            from TravelPlan plan
            where plan.id = :planId and plan.ownerId = :ownerId
            """)
    Optional<TravelPlan> findByIdAndOwnerIdForCoherentRead(
            @Param("planId") UUID planId,
            @Param("ownerId") UUID ownerId
    );
}
