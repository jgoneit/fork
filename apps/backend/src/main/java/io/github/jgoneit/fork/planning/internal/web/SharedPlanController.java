package io.github.jgoneit.fork.planning.internal.web;

import io.github.jgoneit.fork.planning.ForkTravelPlanCommand;
import io.github.jgoneit.fork.planning.ForkedTravelPlanResult;
import io.github.jgoneit.fork.planning.OwnerId;
import io.github.jgoneit.fork.planning.PublishedPlanResult;
import io.github.jgoneit.fork.planning.SharedPlanFacade;
import io.github.jgoneit.fork.planning.internal.PlanningException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.time.LocalDate;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/shared-plans")
public class SharedPlanController {

    private static final String OWNER_HEADER = "X-Demo-Owner-Id";
    private static final String IDEMPOTENCY_HEADER = "Idempotency-Key";

    private final SharedPlanFacade facade;

    public SharedPlanController(SharedPlanFacade facade) {
        this.facade = facade;
    }

    @GetMapping("/{shareToken}")
    public PublishedPlanResult getShared(@PathVariable String shareToken) {
        return facade.getShared(shareToken);
    }

    @PostMapping("/{shareToken}/forks")
    public ResponseEntity<TravelPlanController.PlanResponse> fork(
            @RequestHeader(OWNER_HEADER) String ownerHeader,
            @RequestHeader(value = IDEMPOTENCY_HEADER, required = false) String idempotencyKey,
            @PathVariable String shareToken,
            @Valid @RequestBody ForkRequest request
    ) {
        ForkedTravelPlanResult operation = facade.fork(new ForkTravelPlanCommand(
                ownerId(ownerHeader),
                shareToken,
                request.startDate(),
                idempotencyKey
        ));
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/v1/plans/{planId}")
                .buildAndExpand(operation.plan().planId().value())
                .toUri();
        ResponseEntity.BodyBuilder response = operation.replayed()
                ? ResponseEntity.ok().location(location)
                : ResponseEntity.created(location);
        return response
                .header(HttpHeaders.ETAG, etag(operation.plan().version()))
                .body(TravelPlanController.PlanResponse.from(operation.plan()));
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

    private static String etag(long version) {
        return '"' + Long.toString(version) + '"';
    }

    public record ForkRequest(@NotNull LocalDate startDate) {
    }
}
