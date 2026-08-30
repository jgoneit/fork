package io.github.jgoneit.fork.planning.internal.persistence;

import io.github.jgoneit.fork.planning.internal.domain.TravelPlan;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TravelPlanRepository extends JpaRepository<TravelPlan, UUID> {

    Optional<TravelPlan> findByIdAndOwnerId(UUID id, UUID ownerId);

    @Query("""
            select new io.github.jgoneit.fork.planning.internal.persistence.TravelPlanSummaryRow(
                plan.id,
                plan.title,
                plan.destination,
                plan.startDate,
                size(plan.days),
                plan.updatedAt,
                case when lineage.targetPlanId is null then false else true end
            )
            from TravelPlan plan
            left join PlanLineage lineage on lineage.targetPlanId = plan.id
            where plan.ownerId = :ownerId
            order by plan.updatedAt desc, plan.id asc
            """)
    List<TravelPlanSummaryRow> findSummariesByOwnerId(
            @Param("ownerId") UUID ownerId,
            Pageable pageable
    );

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
