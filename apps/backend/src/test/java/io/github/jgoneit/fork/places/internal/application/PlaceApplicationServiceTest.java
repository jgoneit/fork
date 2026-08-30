package io.github.jgoneit.fork.places.internal.application;

import io.github.jgoneit.fork.places.PlaceDetails;
import io.github.jgoneit.fork.places.PlaceId;
import io.github.jgoneit.fork.places.PlaceNotFoundException;
import io.github.jgoneit.fork.places.RegisterPlaceCommand;
import io.github.jgoneit.fork.places.internal.domain.PlaceRegistrationRequest;
import io.github.jgoneit.fork.places.internal.domain.Place;
import io.github.jgoneit.fork.places.internal.persistence.PlaceJpaRepository;
import io.github.jgoneit.fork.places.internal.persistence.PlaceRegistrationRequestLock;
import io.github.jgoneit.fork.places.internal.persistence.PlaceRegistrationRequestRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PlaceApplicationServiceTest {

    private static final Instant NOW = Instant.parse("2026-07-29T01:02:03Z");

    @Mock
    private PlaceJpaRepository repository;

    @Mock
    private PlaceRegistrationRequestRepository registrationRequests;

    @Mock
    private PlaceRegistrationRequestLock registrationRequestLock;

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
    void durablyReplaysTheSameRegistrationAndRejectsAChangedPayload() {
        AtomicReference<Place> savedPlace = new AtomicReference<>();
        AtomicReference<PlaceRegistrationRequest> savedRequest = new AtomicReference<>();
        when(registrationRequests.findById("place-key"))
                .thenAnswer(invocation -> Optional.ofNullable(savedRequest.get()));
        when(repository.saveAndFlush(any(Place.class))).thenAnswer(invocation -> {
            Place place = invocation.getArgument(0);
            savedPlace.set(place);
            return place;
        });
        when(registrationRequests.saveAndFlush(any(PlaceRegistrationRequest.class)))
                .thenAnswer(invocation -> {
                    PlaceRegistrationRequest request = invocation.getArgument(0);
                    savedRequest.set(request);
                    return request;
                });
        when(repository.findById(any(UUID.class)))
                .thenAnswer(invocation -> Optional.ofNullable(savedPlace.get()));
        PlaceApplicationService service = idempotentService();

        var first = service.register(new RegisterPlaceCommand(
                " Palace ",
                " ",
                new BigDecimal("37.5"),
                new BigDecimal("126.9")
        ), "place-key");
        var replay = service.register(new RegisterPlaceCommand(
                "Palace",
                null,
                new BigDecimal("37.500000"),
                new BigDecimal("126.900000")
        ), "place-key");

        assertThat(first.created()).isTrue();
        assertThat(replay.created()).isFalse();
        assertThat(replay.place()).isEqualTo(first.place());
        assertThatThrownBy(() -> service.register(new RegisterPlaceCommand(
                "Changed palace",
                null,
                new BigDecimal("37.500000"),
                new BigDecimal("126.900000")
        ), "place-key"))
                .isInstanceOf(PlaceRegistrationException.class)
                .satisfies(exception -> assertThat(
                        ((PlaceRegistrationException) exception).code()
                ).isEqualTo("idempotency_key_conflict"));
        verify(repository, times(1)).saveAndFlush(any(Place.class));
        verify(registrationRequests, times(1))
                .saveAndFlush(any(PlaceRegistrationRequest.class));
    }

    @Test
    void rejectsMissingOrOversizedRegistrationKeysBeforePersistence() {
        PlaceApplicationService service = idempotentService();
        RegisterPlaceCommand command = new RegisterPlaceCommand("Palace", null, null, null);

        assertThatThrownBy(() -> service.register(command, null))
                .isInstanceOf(PlaceRegistrationException.class)
                .satisfies(exception -> assertThat(
                        ((PlaceRegistrationException) exception).code()
                ).isEqualTo("idempotency_key_required"));
        assertThatThrownBy(() -> service.register(command, "x".repeat(129)))
                .isInstanceOf(PlaceRegistrationException.class)
                .satisfies(exception -> assertThat(
                        ((PlaceRegistrationException) exception).code()
                ).isEqualTo("invalid_idempotency_key"));
        verifyNoInteractions(registrationRequests, registrationRequestLock);
    }

    @Test
    void reportsAMissingPlaceWithoutLeakingPersistenceTypes() {
        PlaceId placeId = new PlaceId(UUID.fromString("2765d459-c418-4e6a-a67a-65b0bb749cb9"));
        when(repository.findById(placeId.value())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service().get(placeId))
                .isInstanceOf(PlaceNotFoundException.class)
                .hasMessageContaining(placeId.toString());
    }

    @Test
    void listsAStableBoundedPageInRepositoryOrder() {
        PageRequest page = PageRequest.of(
                0,
                2,
                Sort.by(Sort.Order.desc("updatedAt"), Sort.Order.asc("id"))
        );
        Place newest = place(
                "10000000-0000-4000-8000-000000000001",
                "Newest",
                NOW
        );
        Place older = place(
                "10000000-0000-4000-8000-000000000002",
                "Older",
                NOW.minusSeconds(1)
        );
        when(repository.findAllBy(page)).thenReturn(List.of(newest, older));

        List<PlaceDetails> result = service().list(2);

        assertThat(result).extracting(PlaceDetails::name).containsExactly("Newest", "Older");
        verify(repository).findAllBy(page);
    }

    @Test
    void rejectsAnUnboundedPlaceListBeforeQuerying() {
        assertThatThrownBy(() -> service().list(101))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("limit must be between 1 and 100");
        verifyNoInteractions(repository);
    }

    private PlaceApplicationService service() {
        return new PlaceApplicationService(repository, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private PlaceApplicationService idempotentService() {
        return new PlaceApplicationService(
                repository,
                registrationRequests,
                registrationRequestLock,
                Clock.fixed(NOW, ZoneOffset.UTC)
        );
    }

    private static Place place(String id, String name, Instant timestamp) {
        return Place.register(
                new PlaceId(UUID.fromString(id)),
                name,
                null,
                null,
                null,
                timestamp
        );
    }
}
