package io.github.jgoneit.fork.places.internal.application;

import io.github.jgoneit.fork.places.PlaceDetails;
import io.github.jgoneit.fork.places.PlaceId;
import io.github.jgoneit.fork.places.PlaceNotFoundException;
import io.github.jgoneit.fork.places.RegisterPlaceCommand;
import io.github.jgoneit.fork.places.internal.domain.Place;
import io.github.jgoneit.fork.places.internal.persistence.PlaceJpaRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PlaceApplicationServiceTest {

    private static final Instant NOW = Instant.parse("2026-07-29T01:02:03Z");

    @Mock
    private PlaceJpaRepository repository;

    @Test
    void registersAPlaceUsingTheInjectedClock() {
        when(repository.save(any(Place.class))).thenAnswer(invocation -> invocation.getArgument(0));
        PlaceApplicationService service = service();

        PlaceDetails registered = service.register(new RegisterPlaceCommand(
                "Gyeongbokgung Palace",
                "161 Sajik-ro",
                new BigDecimal("37.579617"),
                new BigDecimal("126.977041")
        ));

        assertThat(registered.name()).isEqualTo("Gyeongbokgung Palace");
        assertThat(registered.createdAt()).isEqualTo(NOW);
        assertThat(registered.updatedAt()).isEqualTo(NOW);
    }

    @Test
    void reportsAMissingPlaceWithoutLeakingPersistenceTypes() {
        PlaceId placeId = new PlaceId(UUID.fromString("2765d459-c418-4e6a-a67a-65b0bb749cb9"));
        when(repository.findById(placeId.value())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service().get(placeId))
                .isInstanceOf(PlaceNotFoundException.class)
                .hasMessageContaining(placeId.toString());
    }

    private PlaceApplicationService service() {
        return new PlaceApplicationService(repository, Clock.fixed(NOW, ZoneOffset.UTC));
    }
}
