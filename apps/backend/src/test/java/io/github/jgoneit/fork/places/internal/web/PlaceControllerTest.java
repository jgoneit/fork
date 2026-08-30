package io.github.jgoneit.fork.places.internal.web;

import io.github.jgoneit.fork.places.PlaceCatalog;
import io.github.jgoneit.fork.places.PlaceDetails;
import io.github.jgoneit.fork.places.PlaceId;
import io.github.jgoneit.fork.places.RegisterPlaceCommand;
import io.github.jgoneit.fork.places.RegisterPlaceResult;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.mock.web.MockHttpServletRequest;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PlaceControllerTest {

    @Test
    void registerReturnsAFlatCreatedResponseAndLocation() {
        PlaceCatalog catalog = mock(PlaceCatalog.class);
        PlaceId placeId = new PlaceId(UUID.fromString("8b88aefa-7597-4fe1-ae19-e689826f4b9e"));
        Instant timestamp = Instant.parse("2026-07-29T01:02:03Z");
        when(catalog.register(
                new RegisterPlaceCommand("Palace", null, null, null),
                "place-key"
        )).thenReturn(new RegisterPlaceResult(new PlaceDetails(
                        placeId,
                        "Palace",
                        null,
                        null,
                        null,
                        0,
                        timestamp,
                        timestamp
                ), true));
        MockHttpServletRequest servletRequest = new MockHttpServletRequest(
                "POST",
                "/api/v1/places"
        );
        servletRequest.setScheme("http");
        servletRequest.setServerName("localhost");
        servletRequest.setServerPort(8080);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(servletRequest));

        try {
            PlaceController controller = new PlaceController(catalog);
            ResponseEntity<PlaceController.PlaceResponse> response = controller.register(
                    "place-key",
                    new PlaceController.RegisterPlaceRequest("Palace", null, null, null)
            );

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
            assertThat(response.getHeaders().getLocation())
                    .hasToString("http://localhost:8080/api/v1/places/" + placeId);
            assertThat(response.getBody()).isNotNull();
            assertThat(response.getBody().placeId()).isEqualTo(placeId.value());
        } finally {
            RequestContextHolder.resetRequestAttributes();
        }
    }

    @Test
    void registrationReplayReturnsOkWithTheOriginalLocation() {
        PlaceCatalog catalog = mock(PlaceCatalog.class);
        PlaceId placeId = new PlaceId(UUID.fromString("8b88aefa-7597-4fe1-ae19-e689826f4b9e"));
        Instant timestamp = Instant.parse("2026-07-29T01:02:03Z");
        PlaceDetails place = new PlaceDetails(
                placeId,
                "Palace",
                null,
                null,
                null,
                0,
                timestamp,
                timestamp
        );
        when(catalog.register(
                new RegisterPlaceCommand("Palace", null, null, null),
                "place-key"
        )).thenReturn(new RegisterPlaceResult(place, false));
        MockHttpServletRequest servletRequest = new MockHttpServletRequest(
                "POST",
                "/api/v1/places"
        );
        servletRequest.setScheme("http");
        servletRequest.setServerName("localhost");
        servletRequest.setServerPort(8080);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(servletRequest));

        try {
            ResponseEntity<PlaceController.PlaceResponse> response = new PlaceController(catalog)
                    .register(
                            "place-key",
                            new PlaceController.RegisterPlaceRequest("Palace", null, null, null)
                    );

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
            assertThat(response.getHeaders().getLocation())
                    .hasToString("http://localhost:8080/api/v1/places/" + placeId);
            assertThat(response.getBody()).isEqualTo(PlaceController.PlaceResponse.from(place));
        } finally {
            RequestContextHolder.resetRequestAttributes();
        }
    }

    @Test
    void getDelegatesThroughThePublicCatalogContract() {
        PlaceCatalog catalog = mock(PlaceCatalog.class);
        PlaceId placeId = PlaceId.random();
        Instant timestamp = Instant.parse("2026-07-29T01:02:03Z");
        PlaceDetails details = new PlaceDetails(
                placeId,
                "Palace",
                null,
                null,
                null,
                0,
                timestamp,
                timestamp
        );
        when(catalog.get(placeId)).thenReturn(details);

        PlaceController.PlaceResponse response = new PlaceController(catalog).get(placeId.value());

        assertThat(response.placeId()).isEqualTo(placeId.value());
        verify(catalog).get(placeId);
    }

    @Test
    void listDelegatesTheBoundAndMapsFlatResponses() {
        PlaceCatalog catalog = mock(PlaceCatalog.class);
        PlaceId placeId = PlaceId.random();
        Instant timestamp = Instant.parse("2026-07-29T01:02:03Z");
        when(catalog.list(25)).thenReturn(List.of(new PlaceDetails(
                placeId,
                "Palace",
                null,
                null,
                null,
                0,
                timestamp,
                timestamp
        )));

        List<PlaceController.PlaceResponse> response = new PlaceController(catalog).list(25);

        assertThat(response).extracting(PlaceController.PlaceResponse::placeId)
                .containsExactly(placeId.value());
        verify(catalog).list(25);
    }
}
