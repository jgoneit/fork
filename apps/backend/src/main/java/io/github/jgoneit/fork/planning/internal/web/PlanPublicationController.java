package io.github.jgoneit.fork.planning.internal.web;

import io.github.jgoneit.fork.planning.OwnerId;
import io.github.jgoneit.fork.planning.PublishTravelPlanCommand;
import io.github.jgoneit.fork.planning.PublishTravelPlanResult;
import io.github.jgoneit.fork.planning.PublishedPlanResult;
import io.github.jgoneit.fork.planning.SharedPlanFacade;
import io.github.jgoneit.fork.planning.TravelPlanId;
import io.github.jgoneit.fork.planning.internal.PlanningException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/plans/{planId}/publications")
public class PlanPublicationController {

    private static final String OWNER_HEADER = "X-Demo-Owner-Id";

    private final SharedPlanFacade facade;

    public PlanPublicationController(SharedPlanFacade facade) {
        this.facade = facade;
    }

    @PostMapping
    public ResponseEntity<PublishedPlanResult> publish(
            @RequestHeader(OWNER_HEADER) String ownerHeader,
            @RequestHeader(value = HttpHeaders.IF_MATCH, required = false) String ifMatch,
            @PathVariable UUID planId
    ) {
        long expectedVersion = expectedVersion(ifMatch);
        PublishTravelPlanResult operation = facade.publish(new PublishTravelPlanCommand(
                ownerId(ownerHeader),
                new TravelPlanId(planId),
                expectedVersion
        ));
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/v1/shared-plans/{shareToken}")
                .buildAndExpand(operation.publication().shareToken())
                .toUri();
        ResponseEntity.BodyBuilder response = operation.created()
                ? ResponseEntity.created(location)
                : ResponseEntity.ok().location(location);
        return response
                .header(HttpHeaders.ETAG, etag(expectedVersion))
                .body(operation.publication());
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
}
