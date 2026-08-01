package io.github.jgoneit.fork.planning.internal.application;

import io.github.jgoneit.fork.places.PlaceCatalog;
import io.github.jgoneit.fork.places.PlaceDetails;
import io.github.jgoneit.fork.planning.AddPlanItemCommand;
import io.github.jgoneit.fork.planning.ChangeStartDateCommand;
import io.github.jgoneit.fork.planning.CreateTravelPlanCommand;
import io.github.jgoneit.fork.planning.OwnerId;
import io.github.jgoneit.fork.planning.PlanItemId;
import io.github.jgoneit.fork.planning.ReorderPlanItemsCommand;
import io.github.jgoneit.fork.planning.TravelPlanFacade;
import io.github.jgoneit.fork.planning.TravelPlanId;
import io.github.jgoneit.fork.planning.TravelPlanResult;
import io.github.jgoneit.fork.planning.internal.PlanningException;
import io.github.jgoneit.fork.planning.internal.domain.PlaceDisplaySnapshot;
import io.github.jgoneit.fork.planning.internal.domain.TravelPlan;
import io.github.jgoneit.fork.planning.internal.persistence.TravelPlanRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Service
@Transactional
public class TravelPlanApplicationService implements TravelPlanFacade {

    private final TravelPlanRepository repository;
    private final PlaceCatalog placeCatalog;
    private final Clock clock;
    private final LineageAttributionService attributionService;

    @Autowired
    public TravelPlanApplicationService(
            TravelPlanRepository repository,
            PlaceCatalog placeCatalog,
            Clock clock,
            LineageAttributionService attributionService
    ) {
        this.repository = repository;
        this.placeCatalog = placeCatalog;
        this.clock = clock;
        this.attributionService = attributionService;
    }

    TravelPlanApplicationService(
            TravelPlanRepository repository,
            PlaceCatalog placeCatalog,
            Clock clock
    ) {
        this(repository, placeCatalog, clock, null);
    }

    @Override
    public TravelPlanResult create(CreateTravelPlanCommand command) {
        requireCommand(command);
        require(command.ownerId(), "ownerId");
        TravelPlan plan = TravelPlan.create(
                UUID.randomUUID(),
                command.ownerId().value(),
                command.title(),
                command.destination(),
                command.zoneId(),
                command.startDate(),
                command.dayCount(),
                clock.instant()
        );
        return toResult(repository.saveAndFlush(plan));
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public TravelPlanResult get(OwnerId ownerId, TravelPlanId planId) {
        return toResult(loadOwned(ownerId, planId));
    }

    @Override
    public TravelPlanResult addPlanItem(AddPlanItemCommand command) {
        requireCommand(command);
        require(command.ownerId(), "ownerId");
        require(command.planId(), "planId");
        require(command.placeId(), "placeId");
        TravelPlan plan = loadOwned(command.ownerId(), command.planId());
        assertExpectedVersion(plan, command.expectedVersion());

        PlaceDetails place = placeCatalog.get(command.placeId());
        plan.addItem(
                command.dayNumber(),
                UUID.randomUUID(),
                command.placeId(),
                PlaceDisplaySnapshot.from(place),
                command.localTime(),
                command.note(),
                clock.instant()
        );
        return toResult(repository.saveAndFlush(plan));
    }

    @Override
    public TravelPlanResult reorderPlanItems(ReorderPlanItemsCommand command) {
        requireCommand(command);
        require(command.ownerId(), "ownerId");
        require(command.planId(), "planId");
        List<PlanItemId> orderedItemIds = require(command.orderedItemIds(), "itemIds");
        if (orderedItemIds.stream().anyMatch(Objects::isNull)) {
            throw invalidRequest("invalid_item_id", "itemIds must not contain null");
        }
        TravelPlan plan = loadOwned(command.ownerId(), command.planId());
        assertExpectedVersion(plan, command.expectedVersion());
        plan.reorderItems(
                command.dayNumber(),
                orderedItemIds.stream().map(PlanItemId::value).toList(),
                clock.instant()
        );
        return toResult(repository.saveAndFlush(plan));
    }

    @Override
    public TravelPlanResult changeStartDate(ChangeStartDateCommand command) {
        requireCommand(command);
        require(command.ownerId(), "ownerId");
        require(command.planId(), "planId");
        require(command.startDate(), "startDate");
        TravelPlan plan = loadOwned(command.ownerId(), command.planId());
        assertExpectedVersion(plan, command.expectedVersion());
        plan.changeStartDate(command.startDate(), clock.instant());
        return toResult(repository.saveAndFlush(plan));
    }

    private TravelPlanResult toResult(TravelPlan plan) {
        return TravelPlanMapper.toResult(
                plan,
                attributionService == null ? null : attributionService.forPlan(plan.getId())
        );
    }

    private TravelPlan loadOwned(OwnerId ownerId, TravelPlanId planId) {
        require(ownerId, "ownerId");
        require(planId, "planId");
        return repository.findByIdAndOwnerId(planId.value(), ownerId.value())
                .orElseThrow(() -> new PlanningException(
                        PlanningException.Kind.NOT_FOUND,
                        "plan_not_found",
                        "Travel plan was not found"
                ));
    }

    private static void assertExpectedVersion(TravelPlan plan, long expectedVersion) {
        if (expectedVersion < 0 || plan.getLockVersion() != expectedVersion) {
            throw new PlanningException(
                    PlanningException.Kind.PRECONDITION_FAILED,
                    "stale_plan_version",
                    "If-Match does not match the current travel plan version"
            );
        }
    }

    private static void requireCommand(Object command) {
        require(command, "command");
    }

    private static <T> T require(T value, String field) {
        if (value == null) {
            throw invalidRequest("missing_" + field, field + " must not be null");
        }
        return value;
    }

    private static PlanningException invalidRequest(String code, String message) {
        return new PlanningException(PlanningException.Kind.INVALID_REQUEST, code, message);
    }
}
