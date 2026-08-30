package io.github.jgoneit.fork.places.internal.application;

import io.github.jgoneit.fork.IdempotencySupport;
import io.github.jgoneit.fork.places.PlaceCatalog;
import io.github.jgoneit.fork.places.PlaceDetails;
import io.github.jgoneit.fork.places.PlaceId;
import io.github.jgoneit.fork.places.PlaceNotFoundException;
import io.github.jgoneit.fork.places.RegisterPlaceCommand;
import io.github.jgoneit.fork.places.RegisterPlaceResult;
import io.github.jgoneit.fork.places.internal.domain.Place;
import io.github.jgoneit.fork.places.internal.domain.PlaceRegistrationRequest;
import io.github.jgoneit.fork.places.internal.persistence.PlaceJpaRepository;
import io.github.jgoneit.fork.places.internal.persistence.PlaceRegistrationRequestLock;
import io.github.jgoneit.fork.places.internal.persistence.PlaceRegistrationRequestRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;

@Service
@Transactional(readOnly = true)
public class PlaceApplicationService implements PlaceCatalog {

    private static final int MAX_LIST_LIMIT = 100;
    private static final String REGISTRATION_SCOPE = "place-registration-v1";
    private static final Sort STABLE_LIST_ORDER = Sort.by(
            Sort.Order.desc("updatedAt"),
            Sort.Order.asc("id")
    );

    private final PlaceJpaRepository places;
    private final PlaceRegistrationRequestRepository registrationRequests;
    private final PlaceRegistrationRequestLock registrationRequestLock;
    private final Clock clock;

    @Autowired
    public PlaceApplicationService(
            PlaceJpaRepository places,
            PlaceRegistrationRequestRepository registrationRequests,
            PlaceRegistrationRequestLock registrationRequestLock,
            Clock clock
    ) {
        this.places = places;
        this.registrationRequests = registrationRequests;
        this.registrationRequestLock = registrationRequestLock;
        this.clock = clock;
    }

    PlaceApplicationService(PlaceJpaRepository places, Clock clock) {
        this(places, null, null, clock);
    }

    @Override
    @Transactional
    public PlaceDetails register(RegisterPlaceCommand command) {
        Objects.requireNonNull(command, "command must not be null");
        Instant registeredAt = clock.instant().truncatedTo(ChronoUnit.MICROS);
        return places.save(newPlace(command, registeredAt)).toDetails();
    }

    @Override
    @Transactional
    public RegisterPlaceResult register(RegisterPlaceCommand command, String idempotencyKey) {
        Objects.requireNonNull(command, "command must not be null");
        requireIdempotencyKey(idempotencyKey);

        String requestHash = fingerprint(command);
        registrationRequestLock.acquire(IdempotencySupport.lockKey(
                REGISTRATION_SCOPE,
                idempotencyKey
        ));

        PlaceRegistrationRequest existingRequest = registrationRequests
                .findById(idempotencyKey)
                .orElse(null);
        if (existingRequest != null) {
            if (!existingRequest.getRequestHash().equals(requestHash)) {
                throw new PlaceRegistrationException(
                        PlaceRegistrationException.Kind.CONFLICT,
                        "idempotency_key_conflict",
                        "Idempotency-Key was already used with a different request"
                );
            }
            Place place = places.findById(existingRequest.getTargetPlaceId())
                    .orElseThrow(() -> new IllegalStateException(
                            "Persisted place registration target was not found"
                    ));
            return new RegisterPlaceResult(place.toDetails(), false);
        }

        Instant registeredAt = clock.instant().truncatedTo(ChronoUnit.MICROS);
        Place place = places.saveAndFlush(newPlace(command, registeredAt));
        PlaceDetails registered = place.toDetails();
        registrationRequests.saveAndFlush(new PlaceRegistrationRequest(
                idempotencyKey,
                requestHash,
                registered.id().value(),
                registeredAt
        ));
        return new RegisterPlaceResult(registered, true);
    }

    @Override
    public List<PlaceDetails> list(int limit) {
        requireListLimit(limit);
        return places.findAllBy(PageRequest.of(0, limit, STABLE_LIST_ORDER))
                .stream()
                .map(Place::toDetails)
                .toList();
    }

    @Override
    public PlaceDetails get(PlaceId placeId) {
        Objects.requireNonNull(placeId, "placeId must not be null");
        return places.findById(placeId.value())
                .orElseThrow(() -> new PlaceNotFoundException(placeId))
                .toDetails();
    }

    private static void requireListLimit(int limit) {
        if (limit < 1 || limit > MAX_LIST_LIMIT) {
            throw new IllegalArgumentException("limit must be between 1 and " + MAX_LIST_LIMIT);
        }
    }

    private static Place newPlace(RegisterPlaceCommand command, Instant registeredAt) {
        return Place.register(
                PlaceId.random(),
                command.name(),
                command.address(),
                command.latitude(),
                command.longitude(),
                registeredAt
        );
    }

    private static String fingerprint(RegisterPlaceCommand command) {
        return IdempotencySupport.fingerprint(
                REGISTRATION_SCOPE,
                command.name(),
                command.address(),
                command.latitude() == null ? null : command.latitude().toPlainString(),
                command.longitude() == null ? null : command.longitude().toPlainString()
        );
    }

    private static void requireIdempotencyKey(String idempotencyKey) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new PlaceRegistrationException(
                    PlaceRegistrationException.Kind.INVALID_REQUEST,
                    "idempotency_key_required",
                    "Idempotency-Key is required"
            );
        }
        if (idempotencyKey.length() > IdempotencySupport.MAX_KEY_LENGTH) {
            throw new PlaceRegistrationException(
                    PlaceRegistrationException.Kind.INVALID_REQUEST,
                    "invalid_idempotency_key",
                    "Idempotency-Key must not exceed "
                            + IdempotencySupport.MAX_KEY_LENGTH
                            + " characters"
            );
        }
    }
}
