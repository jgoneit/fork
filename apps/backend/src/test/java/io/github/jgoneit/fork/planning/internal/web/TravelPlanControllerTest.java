package io.github.jgoneit.fork.planning.internal.web;

import io.github.jgoneit.fork.places.PlaceId;
import io.github.jgoneit.fork.planning.AddPlanItemCommand;
import io.github.jgoneit.fork.planning.CreateTravelPlanCommand;
import io.github.jgoneit.fork.planning.CreateTravelPlanResult;
import io.github.jgoneit.fork.planning.OwnerId;
import io.github.jgoneit.fork.planning.PlaceDisplaySnapshotResult;
import io.github.jgoneit.fork.planning.PlanItemId;
import io.github.jgoneit.fork.planning.PlanItemResult;
import io.github.jgoneit.fork.planning.PublicationId;
import io.github.jgoneit.fork.planning.PublicationSourceResult;
import io.github.jgoneit.fork.planning.SourceAttributionResult;
import io.github.jgoneit.fork.planning.TravelDayResult;
import io.github.jgoneit.fork.planning.TravelPlanFacade;
import io.github.jgoneit.fork.planning.TravelPlanId;
import io.github.jgoneit.fork.planning.TravelPlanResult;
import io.github.jgoneit.fork.planning.TravelPlanSummaryResult;
import io.github.jgoneit.fork.planning.internal.PlanningException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TravelPlanControllerTest {

    private static final UUID OWNER =
            UUID.fromString("d76d885f-da63-468f-a4f1-3aab4934b97d");
    private static final UUID PLAN =
            UUID.fromString("a7fe0c16-f62a-40a8-82e8-26809172f636");
    private static final UUID PLACE =
            UUID.fromString("6d48fb2a-eb0a-48c6-8fd0-9cb0d06a164a");
    private static final UUID ITEM =
            UUID.fromString("08c13756-b919-410c-b075-f540bb1b7bc6");

    @AfterEach
    void resetRequestContext() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void createReturnsFlatIdsLocationAndVersionEtag() {
        TravelPlanFacade facade = mock(TravelPlanFacade.class);
        CreateTravelPlanCommand command = new CreateTravelPlanCommand(
                new OwnerId(OWNER),
                "Seoul weekend",
                "Seoul",
                "Asia/Seoul",
                LocalDate.of(2028, 2, 28),
                2
        );
        when(facade.create(command, "plan-key"))
                .thenReturn(new CreateTravelPlanResult(result(0, 1), true));
        setRequest("POST", "/api/v1/plans");

        var response = new TravelPlanController(facade).create(
                OWNER.toString(),
                "plan-key",
                new TravelPlanController.CreatePlanRequest(
                        command.title(),
                        command.destination(),
                        command.zoneId(),
                        command.startDate(),
                        command.dayCount()
                )
        );

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(response.getHeaders().getFirst(HttpHeaders.ETAG)).isEqualTo("\"0\"");
        assertThat(response.getHeaders().getLocation())
                .hasToString("http://localhost:8080/api/v1/plans/" + PLAN);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().planId()).isEqualTo(PLAN);
        assertThat(response.getBody().forked()).isFalse();
        assertThat(response.getBody().days().getFirst().items().getFirst().placeId())
                .isEqualTo(PLACE);
        verify(facade).create(command, "plan-key");
    }

    @Test
    void creationReplayReturnsOkWithTheOriginalLocationAndCurrentEtag() {
        TravelPlanFacade facade = mock(TravelPlanFacade.class);
        CreateTravelPlanCommand command = new CreateTravelPlanCommand(
                new OwnerId(OWNER),
                "Seoul weekend",
                "Seoul",
                "Asia/Seoul",
                LocalDate.of(2028, 2, 28),
                2
        );
        when(facade.create(command, "plan-key"))
                .thenReturn(new CreateTravelPlanResult(result(3, 2), false));
        setRequest("POST", "/api/v1/plans");

        var response = new TravelPlanController(facade).create(
                OWNER.toString(),
                "plan-key",
                new TravelPlanController.CreatePlanRequest(
                        command.title(),
                        command.destination(),
                        command.zoneId(),
                        command.startDate(),
                        command.dayCount()
                )
        );

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getHeaders().getFirst(HttpHeaders.ETAG)).isEqualTo("\"3\"");
        assertThat(response.getHeaders().getLocation())
                .hasToString("http://localhost:8080/api/v1/plans/" + PLAN);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().planId()).isEqualTo(PLAN);
    }

    @Test
    void addItemUsesIfMatchAndReturnsTheCreatedItem() {
        TravelPlanFacade facade = mock(TravelPlanFacade.class);
        AddPlanItemCommand command = new AddPlanItemCommand(
                new OwnerId(OWNER),
                new TravelPlanId(PLAN),
                3,
                1,
                new PlaceId(PLACE),
                LocalTime.of(9, 30),
                "Palace"
        );
        when(facade.addPlanItem(command)).thenReturn(result(4, 2));
        setRequest("POST", "/api/v1/plans/" + PLAN + "/days/1/items");

        var response = new TravelPlanController(facade).addItem(
                OWNER.toString(),
                "\"3\"",
                PLAN,
                1,
                new TravelPlanController.AddItemRequest(
                        PLACE,
                        LocalTime.of(9, 30),
                        "Palace"
                )
        );

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(response.getHeaders().getFirst(HttpHeaders.ETAG)).isEqualTo("\"4\"");
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().itemId()).isEqualTo(ITEM);
        assertThat(response.getBody().placeId()).isEqualTo(PLACE);
        verify(facade).addPlanItem(command);
    }

    @Test
    void missingIfMatchMapsToProblemDetailsWith428() {
        TravelPlanController controller = new TravelPlanController(mock(TravelPlanFacade.class));

        assertThatThrownBy(() -> controller.changeStartDate(
                OWNER.toString(),
                null,
                PLAN,
                new TravelPlanController.ChangeStartDateRequest(LocalDate.of(2028, 3, 1))
        ))
                .isInstanceOf(PlanningException.class)
                .satisfies(exception -> {
                    PlanningException planningException = (PlanningException) exception;
                    var response = new PlanningProblemHandler()
                            .planningException(planningException);
                    assertThat(response.getStatusCode())
                            .isEqualTo(HttpStatus.PRECONDITION_REQUIRED);
                    assertThat(response.getHeaders().getContentType())
                            .hasToString("application/problem+json");
                    assertThat(response.getBody()).isNotNull();
                    assertThat(response.getBody().getProperties())
                            .containsEntry("code", "if_match_required");
                });
    }

    @Test
    void listDelegatesTheOwnerAndBoundAndMapsPlanResponses() {
        TravelPlanFacade facade = mock(TravelPlanFacade.class);
        OwnerId ownerId = new OwnerId(OWNER);
        when(facade.list(ownerId, 25)).thenReturn(List.of(new TravelPlanSummaryResult(
                new TravelPlanId(PLAN),
                "Seoul weekend",
                "Seoul",
                LocalDate.of(2028, 2, 28),
                2,
                Instant.parse("2028-02-01T00:00:00Z"),
                true
        )));

        List<TravelPlanController.PlanSummaryResponse> response = new TravelPlanController(facade)
                .list(OWNER.toString(), 25);

        assertThat(response).extracting(TravelPlanController.PlanSummaryResponse::planId)
                .containsExactly(PLAN);
        assertThat(response.getFirst().forked()).isTrue();
        verify(facade).list(ownerId, 25);
    }

    @Test
    void planResponseCollapsesInternalLineageToAForkedFlag() {
        PublicationSourceResult source = new PublicationSourceResult(
                new TravelPlanId(UUID.randomUUID()),
                new PublicationId(UUID.randomUUID()),
                1,
                new OwnerId(UUID.randomUUID())
        );
        TravelPlanResult internal = result(0, 1);
        internal = new TravelPlanResult(
                internal.planId(),
                internal.title(),
                internal.destination(),
                internal.zoneId(),
                internal.startDate(),
                internal.version(),
                internal.contentRevision(),
                internal.days(),
                new SourceAttributionResult(source, source)
        );

        TravelPlanController.PlanResponse response = TravelPlanController.PlanResponse.from(internal);

        assertThat(response.forked()).isTrue();
    }

    private static TravelPlanResult result(long version, long revision) {
        return new TravelPlanResult(
                new TravelPlanId(PLAN),
                "Seoul weekend",
                "Seoul",
                "Asia/Seoul",
                LocalDate.of(2028, 2, 28),
                version,
                revision,
                List.of(new TravelDayResult(
                        1,
                        LocalDate.of(2028, 2, 28),
                        List.of(new PlanItemResult(
                                new PlanItemId(ITEM),
                                0,
                                new PlaceId(PLACE),
                                new PlaceDisplaySnapshotResult(
                                        "Gyeongbokgung",
                                        null,
                                        null,
                                        null
                                ),
                                LocalTime.of(9, 30),
                                "Palace"
                        ))
                ))
        );
    }

    private static void setRequest(String method, String path) {
        MockHttpServletRequest request = new MockHttpServletRequest(method, path);
        request.setScheme("http");
        request.setServerName("localhost");
        request.setServerPort(8080);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }
}
