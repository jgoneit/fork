package io.github.jgoneit.fork.places.internal.application;

import io.github.jgoneit.fork.places.PlaceCatalog;
import io.github.jgoneit.fork.places.PlaceDetails;
import io.github.jgoneit.fork.places.PlaceId;
import io.github.jgoneit.fork.places.PlaceNotFoundException;
import io.github.jgoneit.fork.places.RegisterPlaceCommand;
import io.github.jgoneit.fork.places.internal.domain.Place;
import io.github.jgoneit.fork.places.internal.persistence.PlaceJpaRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Objects;

@Service
@Transactional(readOnly = true)
public class PlaceApplicationService implements PlaceCatalog {

    private final PlaceJpaRepository places;
    private final Clock clock;

    public PlaceApplicationService(PlaceJpaRepository places, Clock clock) {
        this.places = places;
        this.clock = clock;
    }

    @Override
    @Transactional
    public PlaceDetails register(RegisterPlaceCommand command) {
        Objects.requireNonNull(command, "command must not be null");
        Instant registeredAt = clock.instant().truncatedTo(ChronoUnit.MICROS);
        Place place = Place.register(
                PlaceId.random(),
                command.name(),
                command.address(),
                command.latitude(),
                command.longitude(),
                registeredAt
        );
        return places.save(place).toDetails();
    }

    @Override
    public PlaceDetails get(PlaceId placeId) {
        Objects.requireNonNull(placeId, "placeId must not be null");
        return places.findById(placeId.value())
                .orElseThrow(() -> new PlaceNotFoundException(placeId))
                .toDetails();
    }
}
