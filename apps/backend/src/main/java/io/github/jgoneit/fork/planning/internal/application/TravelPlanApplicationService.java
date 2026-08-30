package io.github.jgoneit.fork.planning.internal.application;

import io.github.jgoneit.fork.IdempotencySupport;
import io.github.jgoneit.fork.places.PlaceCatalog;
import io.github.jgoneit.fork.places.PlaceDetails;
import io.github.jgoneit.fork.planning.AddPlanItemCommand;
import io.github.jgoneit.fork.planning.ChangeStartDateCommand;
import io.github.jgoneit.fork.planning.CreateTravelPlanCommand;
import io.github.jgoneit.fork.planning.CreateTravelPlanResult;
import io.github.jgoneit.fork.planning.OwnerId;
import io.github.jgoneit.fork.planning.PlanItemId;
import io.github.jgoneit.fork.planning.ReorderPlanItemsCommand;
import io.github.jgoneit.fork.planning.TravelPlanFacade;
import io.github.jgoneit.fork.planning.TravelPlanId;
import io.github.jgoneit.fork.planning.TravelPlanResult;
import io.github.jgoneit.fork.planning.TravelPlanSummaryResult;
import io.github.jgoneit.fork.planning.internal.PlanningException;
import io.github.jgoneit.fork.planning.internal.domain.PlaceDisplaySnapshot;
import io.github.jgoneit.fork.planning.internal.domain.PlanCreationRequest;
import io.github.jgoneit.fork.planning.internal.domain.PlanCreationRequestId;
import io.github.jgoneit.fork.planning.internal.domain.TravelPlan;
import io.github.jgoneit.fork.planning.internal.persistence.PlanCreationRequestLock;
import io.github.jgoneit.fork.planning.internal.persistence.PlanCreationRequestRepository;
import io.github.jgoneit.fork.planning.internal.persistence.TravelPlanRepository;
import io.github.jgoneit.fork.planning.internal.persistence.TravelPlanSummaryRow;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Service
@Transactional
public class TravelPlanApplicationService implements TravelPlanFacade {

    private static final int MAX_LIST_LIMIT = 100;
    private static final String CREATION_SCOPE = "plan-creation-v1";
    private final TravelPlanRepository repository;
    private final PlaceCatalog placeCatalog;
    private final Clock clock;
    private final LineageAttributionService attributionService;
    private final PlanCreationRequestRepository creationRequests;
    private final PlanCreationRequestLock creationRequestLock;

    @Autowired
    public TravelPlanApplicationService(
            TravelPlanRepository repository,
            PlaceCatalog placeCatalog,
            Clock clock,
            LineageAttributionService attributionService,
            PlanCreationRequestRepository creationRequests,
            PlanCreationRequestLock creationRequestLock
    ) {
        this.repository = repository;
        this.placeCatalog = placeCatalog;
        this.clock = clock;
        this.attributionService = attributionService;
        this.creationRequests = creationRequests;
        this.creationRequestLock = creationRequestLock;
    }

    TravelPlanApplicationService(
            TravelPlanRepository repository,
            PlaceCatalog placeCatalog,
            Clock clock
    ) {
        this(repository, placeCatalog, clock, null, null, null);
    }

    @Override
    public TravelPlanResult create(CreateTravelPlanCommand command) {
        requireCommand(command);
        require(command.ownerId(), "ownerId");
        TravelPlan plan = newPlan(command, clock.instant());
        return toResult(repository.saveAndFlush(plan));
    }

    @Override
    public CreateTravelPlanResult create(
            CreateTravelPlanCommand command,
            String idempotencyKey
    ) {
        requireCommand(command);
        OwnerId ownerId = require(command.ownerId(), "ownerId");
        requireIdempotencyKey(idempotencyKey);

        Instant createdAt = clock.instant();
        TravelPlan candidate = newPlan(command, createdAt);
        String requestHash = fingerprint(candidate);
        PlanCreationRequestId requestId = new PlanCreationRequestId(
                ownerId.value(),
                idempotencyKey
        );
        creationRequestLock.acquire(IdempotencySupport.lockKey(
                CREATION_SCOPE,
                ownerId.value().toString(),
                idempotencyKey
        ));

        PlanCreationRequest existingRequest = creationRequests.findById(requestId).orElse(null);
        if (existingRequest != null) {
            if (!existingRequest.getRequestHash().equals(requestHash)) {
                throw new PlanningException(
                        PlanningException.Kind.CONFLICT,
                        "idempotency_key_conflict",
                        "Idempotency-Key was already used with a different request"
                );
            }
            TravelPlan existingPlan = repository.findByIdAndOwnerIdForCoherentRead(
                            existingRequest.getTargetPlanId(),
                            ownerId.value()
                    )
                    .orElseThrow(() -> new IllegalStateException(
                            "Persisted plan creation target was not found"
                    ));
            return new CreateTravelPlanResult(toResult(existingPlan), false);
        }

        TravelPlan createdPlan = repository.saveAndFlush(candidate);
        creationRequests.saveAndFlush(new PlanCreationRequest(
                requestId,
                requestHash,
                createdPlan.getId(),
                createdAt
        ));
        return new CreateTravelPlanResult(toResult(createdPlan), true);
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public TravelPlanResult get(OwnerId ownerId, TravelPlanId planId) {
        return toResult(loadOwned(ownerId, planId));
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public List<TravelPlanSummaryResult> list(OwnerId ownerId, int limit) {
        require(ownerId, "ownerId");
        requireListLimit(limit);
        return repository.findSummariesByOwnerId(
                        ownerId.value(),
                        PageRequest.of(0, limit)
                ).stream()
                .map(TravelPlanApplicationService::toSummaryResult)
                .toList();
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

    private static TravelPlan newPlan(CreateTravelPlanCommand command, Instant createdAt) {
        return TravelPlan.create(
                UUID.randomUUID(),
                command.ownerId().value(),
                command.title(),
                command.destination(),
                command.zoneId(),
                command.startDate(),
                command.dayCount(),
                createdAt
        );
    }

    private static String fingerprint(TravelPlan plan) {
        return IdempotencySupport.fingerprint(
                CREATION_SCOPE,
                plan.getOwnerId().toString(),
                plan.getTitle(),
                plan.getDestination(),
                plan.getZoneId(),
                plan.getStartDate().toString(),
                Integer.toString(plan.getDays().size())
        );
    }

    private static TravelPlanSummaryResult toSummaryResult(TravelPlanSummaryRow row) {
        return new TravelPlanSummaryResult(
                new TravelPlanId(row.planId()),
                row.title(),
                row.destination(),
                row.startDate(),
                row.dayCount(),
                row.updatedAt(),
                row.forked()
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

    private static void requireListLimit(int limit) {
        if (limit < 1 || limit > MAX_LIST_LIMIT) {
            throw invalidRequest(
                    "invalid_limit",
                    "limit must be between 1 and " + MAX_LIST_LIMIT
            );
        }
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

    private static void requireIdempotencyKey(String idempotencyKey) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw invalidRequest("idempotency_key_required", "Idempotency-Key is required");
        }
        if (idempotencyKey.length() > IdempotencySupport.MAX_KEY_LENGTH) {
            throw invalidRequest(
                    "invalid_idempotency_key",
                    "Idempotency-Key must not exceed "
                            + IdempotencySupport.MAX_KEY_LENGTH
                            + " characters"
            );
        }
    }
}
