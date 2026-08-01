package io.github.jgoneit.fork.planning.internal.web;

import io.github.jgoneit.fork.places.PlaceId;
import io.github.jgoneit.fork.planning.AddPlanItemCommand;
import io.github.jgoneit.fork.planning.ChangeStartDateCommand;
import io.github.jgoneit.fork.planning.CreateTravelPlanCommand;
import io.github.jgoneit.fork.planning.OwnerId;
import io.github.jgoneit.fork.planning.PlanItemId;
import io.github.jgoneit.fork.planning.PlanItemResult;
import io.github.jgoneit.fork.planning.ReorderPlanItemsCommand;
import io.github.jgoneit.fork.planning.SourceAttributionResult;
import io.github.jgoneit.fork.planning.TravelDayResult;
import io.github.jgoneit.fork.planning.TravelPlanFacade;
import io.github.jgoneit.fork.planning.TravelPlanId;
import io.github.jgoneit.fork.planning.TravelPlanResult;
import io.github.jgoneit.fork.planning.internal.PlanningException;
import io.github.jgoneit.fork.planning.internal.domain.TravelPlan;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/plans")
public class TravelPlanController {

    static final String OWNER_HEADER = "X-Demo-Owner-Id";

    private final TravelPlanFacade facade;

    public TravelPlanController(TravelPlanFacade facade) {
        this.facade = facade;
    }

    @PostMapping
    public ResponseEntity<PlanResponse> create(
            @RequestHeader(OWNER_HEADER) String ownerHeader,
            @Valid @RequestBody CreatePlanRequest request
    ) {
        TravelPlanResult result = facade.create(new CreateTravelPlanCommand(
                ownerId(ownerHeader),
                request.title(),
                request.destination(),
                request.zoneId(),
                request.startDate(),
                request.dayCount()
        ));
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{planId}")
                .buildAndExpand(result.planId().value())
                .toUri();
        return ResponseEntity.created(location)
                .header(HttpHeaders.ETAG, etag(result.version()))
                .body(PlanResponse.from(result));
    }

    @GetMapping("/{planId}")
    public ResponseEntity<PlanResponse> get(
            @RequestHeader(OWNER_HEADER) String ownerHeader,
            @PathVariable UUID planId
    ) {
        TravelPlanResult result = facade.get(
                ownerId(ownerHeader),
                new TravelPlanId(planId)
        );
        return ResponseEntity.ok()
                .header(HttpHeaders.ETAG, etag(result.version()))
                .body(PlanResponse.from(result));
    }

    @PostMapping("/{planId}/days/{dayNumber}/items")
    public ResponseEntity<ItemResponse> addItem(
            @RequestHeader(OWNER_HEADER) String ownerHeader,
            @RequestHeader(value = HttpHeaders.IF_MATCH, required = false) String ifMatch,
            @PathVariable UUID planId,
            @PathVariable int dayNumber,
            @Valid @RequestBody AddItemRequest request
    ) {
        TravelPlanResult result = facade.addPlanItem(new AddPlanItemCommand(
                ownerId(ownerHeader),
                new TravelPlanId(planId),
                expectedVersion(ifMatch),
                dayNumber,
                new PlaceId(request.placeId()),
                request.localTime(),
                request.note()
        ));
        PlanItemResult added = result.days().stream()
                .filter(day -> day.dayNumber() == dayNumber)
                .flatMap(day -> day.items().stream())
                .max(Comparator.comparingInt(PlanItemResult::sortOrder))
                .orElseThrow(() -> new IllegalStateException("added item is missing from result"));
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{itemId}")
                .buildAndExpand(added.itemId().value())
                .toUri();
        return ResponseEntity.created(location)
                .header(HttpHeaders.ETAG, etag(result.version()))
                .body(ItemResponse.from(added));
    }

    @PutMapping("/{planId}/days/{dayNumber}/items/order")
    public ResponseEntity<DayResponse> reorderItems(
            @RequestHeader(OWNER_HEADER) String ownerHeader,
            @RequestHeader(value = HttpHeaders.IF_MATCH, required = false) String ifMatch,
            @PathVariable UUID planId,
            @PathVariable int dayNumber,
            @Valid @RequestBody ReorderItemsRequest request
    ) {
        TravelPlanResult result = facade.reorderPlanItems(new ReorderPlanItemsCommand(
                ownerId(ownerHeader),
                new TravelPlanId(planId),
                expectedVersion(ifMatch),
                dayNumber,
                request.itemIds().stream().map(PlanItemId::new).toList()
        ));
        TravelDayResult reorderedDay = result.days().stream()
                .filter(day -> day.dayNumber() == dayNumber)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("reordered day is missing from result"));
        return ResponseEntity.ok()
                .header(HttpHeaders.ETAG, etag(result.version()))
                .body(DayResponse.from(reorderedDay));
    }

    @PutMapping("/{planId}/start-date")
    public ResponseEntity<PlanResponse> changeStartDate(
            @RequestHeader(OWNER_HEADER) String ownerHeader,
            @RequestHeader(value = HttpHeaders.IF_MATCH, required = false) String ifMatch,
            @PathVariable UUID planId,
            @Valid @RequestBody ChangeStartDateRequest request
    ) {
        TravelPlanResult result = facade.changeStartDate(new ChangeStartDateCommand(
                ownerId(ownerHeader),
                new TravelPlanId(planId),
                expectedVersion(ifMatch),
                request.startDate()
        ));
        return ResponseEntity.ok()
                .header(HttpHeaders.ETAG, etag(result.version()))
                .body(PlanResponse.from(result));
    }

    private static OwnerId ownerId(String header) {
        try {
            return new OwnerId(UUID.fromString(header));
        } catch (RuntimeException exception) {
            throw new PlanningException(
                    PlanningException.Kind.INVALID_REQUEST,
                    "invalid_owner_id",
                    OWNER_HEADER + " must be a UUID"
            );
        }
    }

    private static long expectedVersion(String ifMatch) {
        if (ifMatch == null || ifMatch.isBlank()) {
            throw new PlanningException(
                    PlanningException.Kind.PRECONDITION_REQUIRED,
                    "if_match_required",
                    "If-Match is required for this operation"
            );
        }
        String value = ifMatch.trim();
        if (value.length() < 3
                || value.charAt(0) != '"'
                || value.charAt(value.length() - 1) != '"') {
            throw invalidEtag();
        }
        try {
            long version = Long.parseLong(value.substring(1, value.length() - 1));
            if (version < 0) {
                throw invalidEtag();
            }
            return version;
        } catch (NumberFormatException exception) {
            throw invalidEtag();
        }
    }

    private static PlanningException invalidEtag() {
        return new PlanningException(
                PlanningException.Kind.INVALID_REQUEST,
                "invalid_if_match",
                "If-Match must contain one quoted non-negative version"
        );
    }

    private static String etag(long version) {
        return '"' + Long.toString(version) + '"';
    }

    public record CreatePlanRequest(
            @NotBlank @Size(max = 160) String title,
            @NotBlank @Size(max = 160) String destination,
            @NotBlank @Size(max = 64) String zoneId,
            @NotNull LocalDate startDate,
            @Min(1) @Max(TravelPlan.MAX_DAY_COUNT) int dayCount
    ) {
    }

    public record AddItemRequest(
            @NotNull UUID placeId,
            LocalTime localTime,
            @Size(max = 2_000) String note
    ) {
    }

    public record ReorderItemsRequest(
            @NotNull List<@NotNull UUID> itemIds
    ) {
    }

    public record ChangeStartDateRequest(@NotNull LocalDate startDate) {
    }

    public record PlanResponse(
            UUID planId,
            String title,
            String destination,
            String zoneId,
            LocalDate startDate,
            long version,
            long contentRevision,
            List<DayResponse> days,
            SourceAttributionResult sourceAttribution
    ) {

        static PlanResponse from(TravelPlanResult result) {
            return new PlanResponse(
                    result.planId().value(),
                    result.title(),
                    result.destination(),
                    result.zoneId(),
                    result.startDate(),
                    result.version(),
                    result.contentRevision(),
                    result.days().stream().map(DayResponse::from).toList(),
                    result.sourceAttribution()
            );
        }
    }

    public record DayResponse(
            int dayNumber,
            LocalDate date,
            List<ItemResponse> items
    ) {

        static DayResponse from(TravelDayResult result) {
            return new DayResponse(
                    result.dayNumber(),
                    result.date(),
                    result.items().stream().map(ItemResponse::from).toList()
            );
        }
    }

    public record ItemResponse(
            UUID itemId,
            int sortOrder,
            UUID placeId,
            PlaceSnapshotResponse placeSnapshot,
            LocalTime localTime,
            String note
    ) {

        static ItemResponse from(PlanItemResult result) {
            return new ItemResponse(
                    result.itemId().value(),
                    result.sortOrder(),
                    result.placeId().value(),
                    new PlaceSnapshotResponse(
                            result.placeSnapshot().name(),
                            result.placeSnapshot().address(),
                            result.placeSnapshot().latitude(),
                            result.placeSnapshot().longitude()
                    ),
                    result.localTime(),
                    result.note()
            );
        }
    }

    public record PlaceSnapshotResponse(
            String name,
            String address,
            BigDecimal latitude,
            BigDecimal longitude
    ) {
    }
}
