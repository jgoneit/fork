package io.github.jgoneit.fork.planning;

import io.github.jgoneit.fork.places.PlaceCatalog;
import io.github.jgoneit.fork.places.PlaceDetails;
import io.github.jgoneit.fork.places.PlaceId;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.modulith.test.ApplicationModuleTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ApplicationModuleTest
@Testcontainers
class PlanningModuleStandaloneTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRESQL =
            new PostgreSQLContainer("postgres:18.4-alpine");

    @MockitoBean
    private PlaceCatalog placeCatalog;

    @Autowired
    private TravelPlanFacade plans;

    @Test
    void bootsWithOnlyThePublicPlaceCatalogContract() {
        OwnerId ownerId = new OwnerId(UUID.randomUUID());
        PlaceId placeId = PlaceId.random();
        Instant timestamp = Instant.parse("2030-01-01T00:00:00Z");
        when(placeCatalog.get(placeId)).thenReturn(new PlaceDetails(
                placeId,
                "Contract-only place",
                null,
                null,
                null,
                0,
                timestamp,
                timestamp
        ));
        TravelPlanResult created = plans.create(new CreateTravelPlanCommand(
                ownerId,
                "Standalone planning",
                "Seoul",
                "Asia/Seoul",
                LocalDate.of(2030, 1, 1),
                1
        ));

        TravelPlanResult updated = plans.addPlanItem(new AddPlanItemCommand(
                ownerId,
                created.planId(),
                created.version(),
                1,
                placeId,
                null,
                null
        ));

        assertThat(updated.days().getFirst().items().getFirst().placeSnapshot().name())
                .isEqualTo("Contract-only place");
    }
}
