package io.github.jgoneit.fork.planning.internal.application;

import io.github.jgoneit.fork.planning.ForkTravelPlanCommand;
import io.github.jgoneit.fork.planning.ForkedTravelPlanResult;
import io.github.jgoneit.fork.planning.PublishTravelPlanCommand;
import io.github.jgoneit.fork.planning.PublishTravelPlanResult;
import io.github.jgoneit.fork.planning.PublishedPlanResult;
import io.github.jgoneit.fork.planning.SharedPlanFacade;
import io.github.jgoneit.fork.planning.SourceAttributionResult;
import io.github.jgoneit.fork.planning.internal.PlanningException;
import io.github.jgoneit.fork.planning.internal.domain.ForkRequest;
import io.github.jgoneit.fork.planning.internal.domain.ForkRequestId;
import io.github.jgoneit.fork.planning.internal.domain.PlaceDisplaySnapshot;
import io.github.jgoneit.fork.planning.internal.domain.PlanLineage;
import io.github.jgoneit.fork.planning.internal.domain.PublishedDay;
import io.github.jgoneit.fork.planning.internal.domain.PublishedItem;
import io.github.jgoneit.fork.planning.internal.domain.PublishedPlan;
import io.github.jgoneit.fork.planning.internal.domain.TravelPlan;
import io.github.jgoneit.fork.planning.internal.persistence.ForkRequestLock;
import io.github.jgoneit.fork.planning.internal.persistence.ForkRequestRepository;
import io.github.jgoneit.fork.planning.internal.persistence.PlanLineageRepository;
import io.github.jgoneit.fork.planning.internal.persistence.PublishedPlanRepository;
import io.github.jgoneit.fork.planning.internal.persistence.TravelPlanRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.Objects;
import java.util.UUID;

@Service
@Transactional
public class SharedPlanApplicationService implements SharedPlanFacade {

    private static final int MAX_IDEMPOTENCY_KEY_LENGTH = 128;

    private final TravelPlanRepository travelPlanRepository;
    private final PublishedPlanRepository publicationRepository;
    private final PlanLineageRepository lineageRepository;
    private final ForkRequestRepository forkRequestRepository;
    private final ForkRequestLock forkRequestLock;
    private final LineageAttributionService attributionService;
    private final ShareTokenGenerator tokenGenerator;
    private final Clock clock;

    public SharedPlanApplicationService(
            TravelPlanRepository travelPlanRepository,
            PublishedPlanRepository publicationRepository,
            PlanLineageRepository lineageRepository,
            ForkRequestRepository forkRequestRepository,
            ForkRequestLock forkRequestLock,
            LineageAttributionService attributionService,
            ShareTokenGenerator tokenGenerator,
            Clock clock
    ) {
        this.travelPlanRepository = travelPlanRepository;
        this.publicationRepository = publicationRepository;
        this.lineageRepository = lineageRepository;
        this.forkRequestRepository = forkRequestRepository;
        this.forkRequestLock = forkRequestLock;
        this.attributionService = attributionService;
        this.tokenGenerator = tokenGenerator;
        this.clock = clock;
    }

    @Override
    public PublishTravelPlanResult publish(PublishTravelPlanCommand command) {
        require(command, "command");
        require(command.ownerId(), "ownerId");
        require(command.planId(), "planId");

        TravelPlan source = travelPlanRepository.findOwnedForPublication(
                        command.planId().value(),
                        command.ownerId().value()
                )
                .orElseThrow(SharedPlanApplicationService::planNotFound);
        assertExpectedVersion(source, command.expectedVersion());
        if (!source.hasAnyItem()) {
            throw new PlanningException(
                    PlanningException.Kind.UNPROCESSABLE,
                    "empty_plan_publication",
                    "A travel plan must contain at least one item before publication"
            );
        }

        PublishedPlan existing = publicationRepository
                .findBySourcePlanIdAndSourceContentRevision(
                        source.getId(),
                        source.getContentRevision()
                )
                .orElse(null);
        if (existing != null) {
            return new PublishTravelPlanResult(
                    toResult(existing),
                    false
            );
        }

        PlanLineage lineage = lineageRepository.findById(source.getId()).orElse(null);
        PublishedPlan publication = PublishedPlan.snapshot(
                UUID.randomUUID(),
                source,
                tokenGenerator.nextToken(),
                now(),
                lineage == null ? null : lineage.getSourcePublicationId(),
                lineage == null ? null : lineage.getRootPublicationId()
        );
        PublishedPlan persisted = publicationRepository.saveAndFlush(publication);
        return new PublishTravelPlanResult(toResult(persisted), true);
    }

    @Override
    @Transactional(readOnly = true)
    public PublishedPlanResult getShared(String shareToken) {
        return toResult(loadShared(shareToken));
    }

    @Override
    public ForkedTravelPlanResult fork(ForkTravelPlanCommand command) {
        require(command, "command");
        require(command.ownerId(), "ownerId");
        require(command.startDate(), "startDate");
        String idempotencyKey = requireIdempotencyKey(command.idempotencyKey());
        PublishedPlan source = loadShared(command.shareToken());

        ForkRequestId requestId = new ForkRequestId(
                command.ownerId().value(),
                idempotencyKey
        );
        forkRequestLock.acquire(lockKey(requestId));
        String requestHash = requestHash(source.getId(), command.startDate().toString());

        ForkRequest existing = forkRequestRepository.findById(requestId).orElse(null);
        if (existing != null) {
            if (!existing.getRequestHash().equals(requestHash)) {
                throw new PlanningException(
                        PlanningException.Kind.CONFLICT,
                        "idempotency_key_conflict",
                        "Idempotency-Key was already used for a different fork request"
                );
            }
            TravelPlan replayed = travelPlanRepository.findByIdAndOwnerIdForCoherentRead(
                            existing.getTargetPlanId(),
                            command.ownerId().value()
                    )
                    .orElseThrow(() -> new IllegalStateException(
                            "Persisted fork request refers to a missing travel plan"
                    ));
            return new ForkedTravelPlanResult(
                    TravelPlanMapper.toResult(
                            replayed,
                            attributionService.forPlan(replayed.getId())
                    ),
                    true
            );
        }

        Instant now = now();
        TravelPlan target = copyForOwner(source, command.ownerId().value(), command.startDate(), now);
        TravelPlan persisted = travelPlanRepository.saveAndFlush(target);

        UUID rootPublicationId = source.getRootSourcePublicationId() == null
                ? source.getId()
                : source.getRootSourcePublicationId();
        PlanLineage lineage = new PlanLineage(
                persisted.getId(),
                source.getId(),
                rootPublicationId,
                now
        );
        lineageRepository.saveAndFlush(lineage);
        forkRequestRepository.saveAndFlush(new ForkRequest(
                requestId,
                requestHash,
                source.getId(),
                persisted.getId(),
                now
        ));

        SourceAttributionResult sourceAttribution = attributionService.forForkFrom(source);
        return new ForkedTravelPlanResult(
                TravelPlanMapper.toResult(persisted, sourceAttribution),
                false
        );
    }

    private TravelPlan copyForOwner(
            PublishedPlan source,
            UUID ownerId,
            java.time.LocalDate startDate,
            Instant now
    ) {
        TravelPlan target = TravelPlan.create(
                UUID.randomUUID(),
                ownerId,
                source.getTitle(),
                source.getDestination(),
                source.getZoneId(),
                startDate,
                source.getDays().size(),
                now
        );
        source.getDays().stream()
                .sorted(Comparator.comparingInt(PublishedDay::getDayNumber))
                .forEach(day -> day.getItems().stream()
                        .sorted(Comparator.comparingInt(PublishedItem::getSortOrder))
                        .forEach(item -> {
                            PlaceDisplaySnapshot snapshot = item.getPlaceSnapshot();
                            target.addInitialItem(
                                    day.getDayNumber(),
                                    UUID.randomUUID(),
                                    item.getPlaceId(),
                                    PlaceDisplaySnapshot.of(
                                            snapshot.getName(),
                                            snapshot.getAddress(),
                                            snapshot.getLatitude(),
                                            snapshot.getLongitude()
                                    ),
                                    item.getLocalTime(),
                                    item.getNote()
                            );
                        }));
        return target;
    }

    private PublishedPlanResult toResult(PublishedPlan publication) {
        return PublishedPlanMapper.toResult(
                publication,
                attributionService.forPublication(publication)
        );
    }

    private PublishedPlan loadShared(String shareToken) {
        if (shareToken == null || shareToken.isBlank() || shareToken.length() > 64) {
            throw sharedPlanNotFound();
        }
        return publicationRepository.findByShareToken(shareToken)
                .orElseThrow(SharedPlanApplicationService::sharedPlanNotFound);
    }

    private static String requireIdempotencyKey(String value) {
        if (value == null || value.isBlank()) {
            throw invalidRequest(
                    "idempotency_key_required",
                    "Idempotency-Key is required for this operation"
            );
        }
        if (value.length() > MAX_IDEMPOTENCY_KEY_LENGTH) {
            throw invalidRequest(
                    "invalid_idempotency_key",
                    "Idempotency-Key must be at most 128 characters"
            );
        }
        return value;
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

    private static long lockKey(ForkRequestId requestId) {
        byte[] digest = digest(
                requestId.getOwnerId() + "\n" + requestId.getIdempotencyKey()
        );
        return ByteBuffer.wrap(digest).getLong();
    }

    private static String requestHash(UUID publicationId, String startDate) {
        return HexFormat.of().formatHex(digest(publicationId + "\n" + startDate));
    }

    private static byte[] digest(String value) {
        try {
            return MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available", exception);
        }
    }

    private static <T> T require(T value, String field) {
        if (value == null) {
            throw invalidRequest("missing_" + field, field + " must not be null");
        }
        return value;
    }

    private static PlanningException planNotFound() {
        return new PlanningException(
                PlanningException.Kind.NOT_FOUND,
                "plan_not_found",
                "Travel plan was not found"
        );
    }

    private static PlanningException sharedPlanNotFound() {
        return new PlanningException(
                PlanningException.Kind.NOT_FOUND,
                "shared_plan_not_found",
                "Shared travel plan was not found"
        );
    }

    private static PlanningException invalidRequest(String code, String message) {
        return new PlanningException(PlanningException.Kind.INVALID_REQUEST, code, message);
    }

    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }
}
