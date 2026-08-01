package io.github.jgoneit.fork;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
class TravelPlanHttpAcceptanceTest {

    private static final String OWNER_HEADER = "X-Demo-Owner-Id";

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRESQL = new PostgreSQLContainer(
            DockerImageName.parse("postgres:18.4-alpine")
    );

    @LocalServerPort
    private int port;

    private final HttpClient client = HttpClient.newHttpClient();

    @Test
    void importsPublishesForksEditsAndResharesWithoutChangingPriorLinks() throws Exception {
        String author = UUID.randomUUID().toString();
        String remixer = UUID.randomUUID().toString();
        String secondRemixer = UUID.randomUUID().toString();

        HttpResponse<String> placeResponse = request(
                "POST",
                "/api/v1/places",
                """
                {
                  "name": "Gyeongbokgung Palace",
                  "address": "161 Sajik-ro",
                  "latitude": 37.579617,
                  "longitude": 126.977041
                }
                """,
                Map.of()
        );
        assertThat(placeResponse.statusCode()).isEqualTo(201);
        String placeId = jsonString(placeResponse, "$.placeId");

        HttpResponse<String> invalidCoordinates = request(
                "POST",
                "/api/v1/places",
                """
                {
                  "name": "Incomplete coordinates",
                  "latitude": 37.5
                }
                """,
                Map.of()
        );
        assertProblem(invalidCoordinates, 422, "invalid_place");

        HttpResponse<String> invalidOwner = request(
                "POST",
                "/api/v1/plans",
                """
                {
                  "title": "Seoul weekend",
                  "destination": "Seoul",
                  "zoneId": "Asia/Seoul",
                  "startDate": "2028-02-28",
                  "dayCount": 2
                }
                """,
                Map.of(OWNER_HEADER, "not-a-uuid")
        );
        assertProblem(invalidOwner, 400, "invalid_owner_id");

        HttpResponse<String> invalidZone = request(
                "POST",
                "/api/v1/plans",
                """
                {
                  "title": "Invalid timezone",
                  "destination": "Seoul",
                  "zoneId": "+09:00",
                  "startDate": "2028-02-28",
                  "dayCount": 2
                }
                """,
                Map.of(OWNER_HEADER, author)
        );
        assertProblem(invalidZone, 400, "invalid_zone_id");

        HttpResponse<String> excessiveDayCount = request(
                "POST",
                "/api/v1/plans",
                """
                {
                  "title": "Unbounded trip",
                  "destination": "Seoul",
                  "zoneId": "Asia/Seoul",
                  "startDate": "2028-02-28",
                  "dayCount": 366
                }
                """,
                Map.of(OWNER_HEADER, author)
        );
        assertProblem(excessiveDayCount, 400, "invalid_request");

        HttpResponse<String> unsupportedCreateDate = request(
                "POST",
                "/api/v1/plans",
                """
                {
                  "title": "Distant trip",
                  "destination": "Seoul",
                  "zoneId": "Asia/Seoul",
                  "startDate": "+6000000-01-01",
                  "dayCount": 1
                }
                """,
                Map.of(OWNER_HEADER, author)
        );
        assertProblem(unsupportedCreateDate, 422, "invalid_start_date");

        HttpResponse<String> createResponse = request(
                "POST",
                "/api/v1/plans",
                """
                {
                  "title": "Seoul weekend",
                  "destination": "Seoul",
                  "zoneId": "Asia/Seoul",
                  "startDate": "2028-02-28",
                  "dayCount": 2
                }
                """,
                Map.of(OWNER_HEADER, author)
        );
        assertThat(createResponse.statusCode()).isEqualTo(201);
        String sourcePlanId = jsonString(createResponse, "$.planId");
        assertThat(jsonString(createResponse, "$.days[1].date")).isEqualTo("2028-02-29");
        String sourceEtag = etag(createResponse);

        HttpResponse<String> emptyPlan = request(
                "POST",
                "/api/v1/plans",
                """
                {
                  "title": "Empty draft",
                  "destination": "Busan",
                  "zoneId": "Asia/Seoul",
                  "startDate": "2028-05-01",
                  "dayCount": 1
                }
                """,
                Map.of(OWNER_HEADER, author)
        );
        assertThat(emptyPlan.statusCode()).isEqualTo(201);
        HttpResponse<String> emptyPublication = request(
                "POST",
                "/api/v1/plans/%s/publications".formatted(
                        jsonString(emptyPlan, "$.planId")
                ),
                null,
                Map.of(OWNER_HEADER, author, "If-Match", etag(emptyPlan))
        );
        assertProblem(emptyPublication, 422, "empty_plan_publication");

        HttpResponse<String> firstAdd = request(
                "POST",
                "/api/v1/plans/%s/days/1/items".formatted(sourcePlanId),
                """
                {
                  "placeId": "%s",
                  "localTime": "09:30:00",
                  "note": "Palace"
                }
                """.formatted(placeId),
                Map.of(OWNER_HEADER, author, "If-Match", sourceEtag)
        );
        assertThat(firstAdd.statusCode()).isEqualTo(201);
        String firstItemId = jsonString(firstAdd, "$.itemId");

        HttpResponse<String> secondAdd = request(
                "POST",
                "/api/v1/plans/%s/days/1/items".formatted(sourcePlanId),
                """
                {
                  "placeId": "%s",
                  "localTime": "11:00:00",
                  "note": "Lunch"
                }
                """.formatted(placeId),
                Map.of(OWNER_HEADER, author, "If-Match", etag(firstAdd))
        );
        assertThat(secondAdd.statusCode()).isEqualTo(201);
        String secondItemId = jsonString(secondAdd, "$.itemId");

        HttpResponse<String> invalidReorder = request(
                "PUT",
                "/api/v1/plans/%s/days/1/items/order".formatted(sourcePlanId),
                """
                {"itemIds": ["%s", "%s"]}
                """.formatted(firstItemId, firstItemId),
                Map.of(OWNER_HEADER, author, "If-Match", etag(secondAdd))
        );
        assertProblem(invalidReorder, 422, "invalid_item_order");

        HttpResponse<String> reorderedSource = request(
                "PUT",
                "/api/v1/plans/%s/days/1/items/order".formatted(sourcePlanId),
                """
                {"itemIds": ["%s", "%s"]}
                """.formatted(secondItemId, firstItemId),
                Map.of(OWNER_HEADER, author, "If-Match", etag(secondAdd))
        );
        assertThat(reorderedSource.statusCode()).isEqualTo(200);
        assertThat(jsonString(reorderedSource, "$.items[0].note")).isEqualTo("Lunch");
        sourceEtag = etag(reorderedSource);

        HttpResponse<String> published = request(
                "POST",
                "/api/v1/plans/%s/publications".formatted(sourcePlanId),
                null,
                Map.of(OWNER_HEADER, author, "If-Match", sourceEtag)
        );
        assertThat(published.statusCode()).isEqualTo(201);
        String firstPublicationId = jsonString(published, "$.publicationId");
        String firstShareToken = jsonString(published, "$.shareToken");
        assertThat((Object) JsonPath.read(published.body(), "$.sourceAttribution")).isNull();

        HttpResponse<String> publishReplay = request(
                "POST",
                "/api/v1/plans/%s/publications".formatted(sourcePlanId),
                null,
                Map.of(OWNER_HEADER, author, "If-Match", sourceEtag)
        );
        assertThat(publishReplay.statusCode()).isEqualTo(200);
        assertThat(jsonString(publishReplay, "$.shareToken")).isEqualTo(firstShareToken);

        HttpResponse<String> firstSharedSnapshot = request(
                "GET",
                "/api/v1/shared-plans/" + firstShareToken,
                null,
                Map.of()
        );
        assertThat(firstSharedSnapshot.statusCode()).isEqualTo(200);
        assertThat(jsonString(firstSharedSnapshot, "$.plan.startDate")).isEqualTo("2028-02-28");

        HttpResponse<String> missingIdempotencyKey = request(
                "POST",
                "/api/v1/shared-plans/%s/forks".formatted(firstShareToken),
                """
                {"startDate": "2029-04-05"}
                """,
                Map.of(OWNER_HEADER, remixer)
        );
        assertProblem(missingIdempotencyKey, 400, "idempotency_key_required");

        HttpResponse<String> unsupportedForkDate = request(
                "POST",
                "/api/v1/shared-plans/%s/forks".formatted(firstShareToken),
                """
                {"startDate": "0000-12-31"}
                """,
                Map.of(
                        OWNER_HEADER, remixer,
                        "Idempotency-Key", "unsupported-fork-date"
                )
        );
        assertProblem(unsupportedForkDate, 422, "invalid_start_date");

        HttpResponse<String> forked = request(
                "POST",
                "/api/v1/shared-plans/%s/forks".formatted(firstShareToken),
                """
                {"startDate": "2029-04-05"}
                """,
                Map.of(
                        OWNER_HEADER, remixer,
                        "Idempotency-Key", "seoul-remix"
                )
        );
        assertThat(forked.statusCode()).isEqualTo(201);
        String forkPlanId = jsonString(forked, "$.planId");
        String forkFirstItemId = jsonString(forked, "$.days[0].items[0].itemId");
        String forkSecondItemId = jsonString(forked, "$.days[0].items[1].itemId");
        assertThat(jsonString(forked, "$.startDate")).isEqualTo("2029-04-05");
        assertThat(jsonString(
                forked,
                "$.sourceAttribution.immediate.publicationId"
        )).isEqualTo(firstPublicationId);
        assertThat(jsonString(
                forked,
                "$.sourceAttribution.root.publicationId"
        )).isEqualTo(firstPublicationId);

        HttpResponse<String> ownedFork = request(
                "GET",
                "/api/v1/plans/" + forkPlanId,
                null,
                Map.of(OWNER_HEADER, remixer)
        );
        assertThat(ownedFork.statusCode()).isEqualTo(200);
        assertThat(jsonString(
                ownedFork,
                "$.sourceAttribution.immediate.publicationId"
        )).isEqualTo(firstPublicationId);
        assertThat(jsonString(
                ownedFork,
                "$.sourceAttribution.root.publicationId"
        )).isEqualTo(firstPublicationId);

        HttpResponse<String> forkReplay = request(
                "POST",
                "/api/v1/shared-plans/%s/forks".formatted(firstShareToken),
                """
                {"startDate": "2029-04-05"}
                """,
                Map.of(
                        OWNER_HEADER, remixer,
                        "Idempotency-Key", "seoul-remix"
                )
        );
        assertThat(forkReplay.statusCode()).isEqualTo(200);
        assertThat(jsonString(forkReplay, "$.planId")).isEqualTo(forkPlanId);
        assertThat(forkReplay.body()).isEqualTo(forked.body());

        HttpResponse<String> sameKeyForDifferentOwner = request(
                "POST",
                "/api/v1/shared-plans/%s/forks".formatted(firstShareToken),
                """
                {"startDate": "2029-04-05"}
                """,
                Map.of(
                        OWNER_HEADER, secondRemixer,
                        "Idempotency-Key", "seoul-remix"
                )
        );
        assertThat(sameKeyForDifferentOwner.statusCode()).isEqualTo(201);
        assertThat(jsonString(sameKeyForDifferentOwner, "$.planId")).isNotEqualTo(forkPlanId);

        HttpResponse<String> idempotencyConflict = request(
                "POST",
                "/api/v1/shared-plans/%s/forks".formatted(firstShareToken),
                """
                {"startDate": "2030-01-01"}
                """,
                Map.of(
                        OWNER_HEADER, remixer,
                        "Idempotency-Key", "seoul-remix"
                )
        );
        assertProblem(idempotencyConflict, 409, "idempotency_key_conflict");

        HttpResponse<String> unsupportedStartDateChange = request(
                "PUT",
                "/api/v1/plans/%s/start-date".formatted(sourcePlanId),
                """
                {"startDate": "+6000000-01-01"}
                """,
                Map.of(OWNER_HEADER, author, "If-Match", sourceEtag)
        );
        assertProblem(unsupportedStartDateChange, 422, "invalid_start_date");

        HttpResponse<String> movedSource = request(
                "PUT",
                "/api/v1/plans/%s/start-date".formatted(sourcePlanId),
                """
                {"startDate": "2032-01-01"}
                """,
                Map.of(OWNER_HEADER, author, "If-Match", sourceEtag)
        );
        assertThat(movedSource.statusCode()).isEqualTo(200);

        HttpResponse<String> republishedSource = request(
                "POST",
                "/api/v1/plans/%s/publications".formatted(sourcePlanId),
                null,
                Map.of(OWNER_HEADER, author, "If-Match", etag(movedSource))
        );
        assertThat(republishedSource.statusCode()).isEqualTo(201);
        assertThat(jsonString(republishedSource, "$.shareToken")).isNotEqualTo(firstShareToken);
        assertThat(jsonString(republishedSource, "$.plan.startDate")).isEqualTo("2032-01-01");

        HttpResponse<String> staleSourceChange = request(
                "PUT",
                "/api/v1/plans/%s/start-date".formatted(sourcePlanId),
                """
                {"startDate": "2033-01-01"}
                """,
                Map.of(OWNER_HEADER, author, "If-Match", sourceEtag)
        );
        assertProblem(staleSourceChange, 412, "stale_plan_version");

        HttpResponse<String> missingPrecondition = request(
                "PUT",
                "/api/v1/plans/%s/start-date".formatted(sourcePlanId),
                """
                {"startDate": "2033-01-01"}
                """,
                Map.of(OWNER_HEADER, author)
        );
        assertProblem(missingPrecondition, 428, "if_match_required");

        HttpResponse<String> ownerIsolation = request(
                "GET",
                "/api/v1/plans/" + sourcePlanId,
                null,
                Map.of(OWNER_HEADER, remixer)
        );
        assertProblem(ownerIsolation, 404, "plan_not_found");

        HttpResponse<String> movedFork = request(
                "PUT",
                "/api/v1/plans/%s/start-date".formatted(forkPlanId),
                """
                {"startDate": "2030-06-10"}
                """,
                Map.of(OWNER_HEADER, remixer, "If-Match", etag(forked))
        );
        assertThat(movedFork.statusCode()).isEqualTo(200);
        assertThat(jsonString(movedFork, "$.days[1].date")).isEqualTo("2030-06-11");
        assertThat(jsonString(
                movedFork,
                "$.sourceAttribution.root.publicationId"
        )).isEqualTo(firstPublicationId);

        HttpResponse<String> forkAdd = request(
                "POST",
                "/api/v1/plans/%s/days/1/items".formatted(forkPlanId),
                """
                {
                  "placeId": "%s",
                  "localTime": "08:00:00.123456789",
                  "note": "Independent edit"
                }
                """.formatted(placeId),
                Map.of(OWNER_HEADER, remixer, "If-Match", etag(movedFork))
        );
        assertThat(forkAdd.statusCode()).isEqualTo(201);
        assertThat(jsonString(forkAdd, "$.localTime")).isEqualTo("08:00:00.123456");
        String forkItemId = jsonString(forkAdd, "$.itemId");

        HttpResponse<String> editedFork = request(
                "PUT",
                "/api/v1/plans/%s/days/1/items/order".formatted(forkPlanId),
                """
                {"itemIds": ["%s", "%s", "%s"]}
                """.formatted(forkItemId, forkFirstItemId, forkSecondItemId),
                Map.of(OWNER_HEADER, remixer, "If-Match", etag(forkAdd))
        );
        assertThat(editedFork.statusCode()).isEqualTo(200);
        assertThat(jsonString(editedFork, "$.items[0].note")).isEqualTo("Independent edit");

        HttpResponse<String> replayAfterIndependentEdit = request(
                "POST",
                "/api/v1/shared-plans/%s/forks".formatted(firstShareToken),
                """
                {"startDate": "2029-04-05"}
                """,
                Map.of(
                        OWNER_HEADER, remixer,
                        "Idempotency-Key", "seoul-remix"
                )
        );
        assertThat(replayAfterIndependentEdit.statusCode()).isEqualTo(200);
        assertThat(jsonString(replayAfterIndependentEdit, "$.planId")).isEqualTo(forkPlanId);
        assertThat(jsonString(replayAfterIndependentEdit, "$.startDate"))
                .isEqualTo("2030-06-10");
        assertThat(jsonString(replayAfterIndependentEdit, "$.days[0].items[0].note"))
                .isEqualTo("Independent edit");

        HttpResponse<String> reShared = request(
                "POST",
                "/api/v1/plans/%s/publications".formatted(forkPlanId),
                null,
                Map.of(OWNER_HEADER, remixer, "If-Match", etag(editedFork))
        );
        assertThat(reShared.statusCode()).isEqualTo(201);
        String secondPublicationId = jsonString(reShared, "$.publicationId");
        String secondShareToken = jsonString(reShared, "$.shareToken");
        assertThat(jsonString(
                reShared,
                "$.sourceAttribution.immediate.publicationId"
        )).isEqualTo(firstPublicationId);
        assertThat(jsonString(
                reShared,
                "$.sourceAttribution.root.publicationId"
        )).isEqualTo(firstPublicationId);

        HttpResponse<String> forkOfFork = request(
                "POST",
                "/api/v1/shared-plans/%s/forks".formatted(secondShareToken),
                """
                {"startDate": "2031-07-01"}
                """,
                Map.of(
                        OWNER_HEADER, secondRemixer,
                        "Idempotency-Key", "second-generation-remix"
                )
        );
        assertThat(forkOfFork.statusCode()).isEqualTo(201);
        assertThat(jsonString(
                forkOfFork,
                "$.sourceAttribution.immediate.publicationId"
        )).isEqualTo(secondPublicationId);
        assertThat(jsonString(
                forkOfFork,
                "$.sourceAttribution.root.publicationId"
        )).isEqualTo(firstPublicationId);
        assertThat(jsonString(
                forkOfFork,
                "$.days[0].items[0].note"
        )).isEqualTo("Independent edit");

        HttpResponse<String> unchangedFirstLink = request(
                "GET",
                "/api/v1/shared-plans/" + firstShareToken,
                null,
                Map.of()
        );
        assertThat(unchangedFirstLink.body()).isEqualTo(firstSharedSnapshot.body());

        HttpResponse<String> invalidToken = request(
                "GET",
                "/api/v1/shared-plans/not-a-real-token",
                null,
                Map.of()
        );
        assertProblem(invalidToken, 404, "shared_plan_not_found");
    }

    @Test
    void acceptsExtendedCalendarYearsAsSchedulingMetadata() throws Exception {
        String owner = UUID.randomUUID().toString();

        HttpResponse<String> created = request(
                "POST",
                "/api/v1/plans",
                """
                {
                  "title": "Relative itinerary",
                  "destination": "Seoul",
                  "zoneId": "Asia/Seoul",
                  "startDate": "+10000-01-01",
                  "dayCount": 2
                }
                """,
                Map.of(OWNER_HEADER, owner)
        );

        assertThat(created.statusCode()).isEqualTo(201);
        assertThat(jsonString(created, "$.startDate")).isEqualTo("+10000-01-01");
        assertThat(jsonString(created, "$.days[1].date")).isEqualTo("+10000-01-02");

        HttpResponse<String> moved = request(
                "PUT",
                "/api/v1/plans/%s/start-date".formatted(jsonString(created, "$.planId")),
                """
                {"startDate": "+10001-12-31"}
                """,
                Map.of(OWNER_HEADER, owner, "If-Match", etag(created))
        );

        assertThat(moved.statusCode()).isEqualTo(200);
        assertThat(jsonString(moved, "$.startDate")).isEqualTo("+10001-12-31");
        assertThat(jsonString(moved, "$.days[1].date")).isEqualTo("+10002-01-01");
    }

    private HttpResponse<String> request(
            String method,
            String path,
            String body,
            Map<String, String> headers
    ) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + port + path))
                .header("Accept", "application/json");
        headers.forEach(request::header);
        HttpRequest.BodyPublisher publisher = body == null
                ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8);
        if (body != null) {
            request.header("Content-Type", "application/json");
        }
        return client.send(
                request.method(method, publisher).build(),
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8)
        );
    }

    private static String jsonString(HttpResponse<String> response, String path) {
        return JsonPath.read(response.body(), path);
    }

    private static String etag(HttpResponse<String> response) {
        return response.headers().firstValue("ETag").orElseThrow();
    }

    private static void assertProblem(
            HttpResponse<String> response,
            int expectedStatus,
            String expectedCode
    ) {
        assertThat(response.statusCode()).isEqualTo(expectedStatus);
        assertThat(response.headers().firstValue("Content-Type").orElse(""))
                .startsWith("application/problem+json");
        assertThat(jsonString(response, "$.code")).isEqualTo(expectedCode);
    }
}
