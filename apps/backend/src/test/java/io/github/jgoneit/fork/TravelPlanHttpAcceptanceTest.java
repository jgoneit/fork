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
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
class TravelPlanHttpAcceptanceTest {

    private static final String OWNER_HEADER = "X-Demo-Owner-Id";
    private static final String EXTENDED_DATE_PATTERN =
            "^(?:[0-9]{4}|\\+[0-9]{5,7})-[0-9]{2}-[0-9]{2}$";
    private static final Set<String> HTTP_METHODS = Set.of(
            "get", "put", "post", "delete", "options", "head", "patch", "trace"
    );
    private static final Map<String, OperationContract> OPEN_API_OPERATIONS = Map.ofEntries(
            Map.entry("POST /api/v1/places", new OperationContract("registerPlace", "장소 등록")),
            Map.entry("GET /api/v1/places/{placeId}", new OperationContract("getPlace", "장소 조회")),
            Map.entry("POST /api/v1/plans", new OperationContract("createTravelPlan", "여행 계획 생성")),
            Map.entry("GET /api/v1/plans/{planId}", new OperationContract("getTravelPlan", "내 여행 계획 조회")),
            Map.entry(
                    "POST /api/v1/plans/{planId}/days/{dayNumber}/items",
                    new OperationContract("addPlanItem", "일정 항목 추가")
            ),
            Map.entry(
                    "PUT /api/v1/plans/{planId}/days/{dayNumber}/items/order",
                    new OperationContract("reorderPlanItems", "일정 항목 순서 변경")
            ),
            Map.entry(
                    "PUT /api/v1/plans/{planId}/start-date",
                    new OperationContract("changeTravelPlanStartDate", "여행 시작일 변경")
            ),
            Map.entry(
                    "POST /api/v1/plans/{planId}/publications",
                    new OperationContract("publishTravelPlan", "여행 계획 공개 스냅샷 발행")
            ),
            Map.entry(
                    "GET /api/v1/shared-plans/{shareToken}",
                    new OperationContract("getSharedTravelPlan", "공유 여행 계획 조회")
            ),
            Map.entry(
                    "POST /api/v1/shared-plans/{shareToken}/forks",
                    new OperationContract("forkSharedTravelPlan", "공유 계획을 내 계획으로 복제")
            )
    );
    private static final Map<String, Set<String>> REQUIRED_HEADERS = Map.ofEntries(
            Map.entry("POST /api/v1/places", Set.of()),
            Map.entry("GET /api/v1/places/{placeId}", Set.of()),
            Map.entry("POST /api/v1/plans", Set.of(OWNER_HEADER)),
            Map.entry("GET /api/v1/plans/{planId}", Set.of(OWNER_HEADER)),
            Map.entry(
                    "POST /api/v1/plans/{planId}/days/{dayNumber}/items",
                    Set.of(OWNER_HEADER, "If-Match")
            ),
            Map.entry(
                    "PUT /api/v1/plans/{planId}/days/{dayNumber}/items/order",
                    Set.of(OWNER_HEADER, "If-Match")
            ),
            Map.entry(
                    "PUT /api/v1/plans/{planId}/start-date",
                    Set.of(OWNER_HEADER, "If-Match")
            ),
            Map.entry(
                    "POST /api/v1/plans/{planId}/publications",
                    Set.of(OWNER_HEADER, "If-Match")
            ),
            Map.entry("GET /api/v1/shared-plans/{shareToken}", Set.of()),
            Map.entry(
                    "POST /api/v1/shared-plans/{shareToken}/forks",
                    Set.of(OWNER_HEADER, "Idempotency-Key")
            )
    );

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRESQL = new PostgreSQLContainer(
            DockerImageName.parse("postgres:18.4-alpine")
    );

    @LocalServerPort
    private int port;

    private final HttpClient client = HttpClient.newHttpClient();

    @Test
    void publishesTheExactOpenApiContractWithoutInfrastructureSecrets() throws Exception {
        HttpResponse<String> response = request("GET", "/v3/api-docs", null, Map.of());

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().firstValue("Content-Type").orElse(""))
                .startsWith("application/json");
        assertThat(jsonString(response, "$.openapi")).startsWith("3.");
        assertThat(jsonString(response, "$.info.title")).isEqualTo("Fork 여행 계획 API");
        assertThat(jsonString(response, "$.info.version")).isEqualTo("v1");
        assertThat(jsonString(response, "$.info.description"))
                .contains("여행 계획", "인증 수단이 아닙니다");

        Map<String, Object> paths = objectMap(JsonPath.read(response.body(), "$.paths"));
        assertThat(paths.keySet())
                .isNotEmpty()
                .allMatch(path -> path.startsWith("/api/v1/"));

        Map<String, Map<String, Object>> operations = operationsByRoute(paths);
        assertThat(operations.keySet())
                .containsExactlyInAnyOrderElementsOf(OPEN_API_OPERATIONS.keySet());
        assertThat(operations).hasSize(10);

        OPEN_API_OPERATIONS.forEach((route, expected) -> {
            Map<String, Object> operation = operations.get(route);
            assertThat(operation)
                    .as("documented operation for %s", route)
                    .isNotNull();
            assertThat(operation.get("operationId"))
                    .as("operationId for %s", route)
                    .isEqualTo(expected.operationId());
            assertThat(operation.get("summary"))
                    .as("summary for %s", route)
                    .isEqualTo(expected.summary());
        });

        REQUIRED_HEADERS.forEach((route, expectedHeaders) -> assertThat(
                requiredHeaderNames(operations.get(route))
        ).as("required request headers for %s", route)
                .containsExactlyInAnyOrderElementsOf(expectedHeaders));

        assertResponseCodes(
                operations.get("POST /api/v1/plans/{planId}/publications"),
                "200", "201"
        );
        assertResponseCodes(
                operations.get("POST /api/v1/shared-plans/{shareToken}/forks"),
                "200", "201"
        );
        assertProblemResponsesUseProblemJson(operations);
        assertDocumentedErrorCodes(operations, "400", "404", "409", "412", "422", "428");
        assertUuidParametersAreStrings(operations);
        Map<String, Object> schemas = objectMap(
                JsonPath.read(response.body(), "$.components.schemas")
        );
        assertUuidSchemaPropertiesAreStrings(schemas);
        assertExtendedDateSchemasAreStrings(schemas);

        assertThat(response.body().toLowerCase(Locale.ROOT))
                .doesNotContain(
                        "vault",
                        "spring.datasource",
                        "datasource.password",
                        "database_password",
                        "postgres_password",
                        "vault_token",
                        "role-id",
                        "secret-id"
                );
    }

    @Test
    void servesSwaggerUiAsAReadOnlyApiExplorer() throws Exception {
        HttpResponse<String> redirect = request("GET", "/swagger-ui.html", null, Map.of());

        assertThat(redirect.statusCode()).isBetween(300, 399);
        assertThat(redirect.headers().firstValue("Location").orElse(""))
                .endsWith("/swagger-ui/index.html");

        HttpResponse<String> index = request(
                "GET", "/swagger-ui/index.html", null, Map.of(), "text/html"
        );
        assertThat(index.statusCode()).isEqualTo(200);
        assertThat(index.headers().firstValue("Content-Type").orElse(""))
                .startsWith("text/html");
        assertThat(index.body()).contains("swagger-ui");

        HttpResponse<String> swaggerConfig = request(
                "GET", "/v3/api-docs/swagger-config", null, Map.of()
        );
        assertThat(swaggerConfig.statusCode()).isEqualTo(200);
        assertThat(swaggerConfig.headers().firstValue("Content-Type").orElse(""))
                .startsWith("application/json");
        assertThat(jsonString(swaggerConfig, "$.url")).isEqualTo("/v3/api-docs");
        Object supportedSubmitMethods = JsonPath.read(
                swaggerConfig.body(), "$.supportedSubmitMethods"
        );
        assertThat(supportedSubmitMethods).isInstanceOf(List.class);
        assertThat((List<?>) supportedSubmitMethods).isEmpty();
    }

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

        HttpResponse<String> apiDocsAfterPublication = request(
                "GET", "/v3/api-docs", null, Map.of()
        );
        assertThat(apiDocsAfterPublication.statusCode()).isEqualTo(200);
        assertThat(apiDocsAfterPublication.body()).doesNotContain(firstShareToken);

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
        return request(method, path, body, headers, "application/json");
    }

    private HttpResponse<String> request(
            String method,
            String path,
            String body,
            Map<String, String> headers,
            String accept
    ) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + port + path))
                .header("Accept", accept);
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

    private static Map<String, Map<String, Object>> operationsByRoute(Map<String, Object> paths) {
        Map<String, Map<String, Object>> operations = new LinkedHashMap<>();
        paths.forEach((path, pathValue) -> objectMap(pathValue).forEach((method, operation) -> {
            if (HTTP_METHODS.contains(method)) {
                operations.put(method.toUpperCase(Locale.ROOT) + " " + path, objectMap(operation));
            }
        }));
        return operations;
    }

    private static Set<String> requiredHeaderNames(Map<String, Object> operation) {
        Set<String> requiredHeaders = new HashSet<>();
        for (Map<String, Object> parameter : objectMapList(operation.get("parameters"))) {
            if ("header".equals(parameter.get("in")) && Boolean.TRUE.equals(parameter.get("required"))) {
                requiredHeaders.add((String) parameter.get("name"));
            }
        }
        return requiredHeaders;
    }

    private static void assertResponseCodes(Map<String, Object> operation, String... expectedCodes) {
        assertThat(objectMap(operation.get("responses")).keySet())
                .contains(expectedCodes);
    }

    private static void assertProblemResponsesUseProblemJson(
            Map<String, Map<String, Object>> operations
    ) {
        int documentedErrorCount = 0;
        for (Map.Entry<String, Map<String, Object>> operationEntry : operations.entrySet()) {
            Map<String, Object> responses = objectMap(operationEntry.getValue().get("responses"));
            for (Map.Entry<String, Object> responseEntry : responses.entrySet()) {
                if (responseEntry.getKey().matches("[45][0-9]{2}")) {
                    documentedErrorCount++;
                    Map<String, Object> response = objectMap(responseEntry.getValue());
                    assertThat(objectMap(response.get("content")))
                            .as("content for %s response %s", operationEntry.getKey(), responseEntry.getKey())
                            .containsKey("application/problem+json");
                }
            }
        }
        assertThat(documentedErrorCount).isPositive();
    }

    private static void assertDocumentedErrorCodes(
            Map<String, Map<String, Object>> operations,
            String... expectedCodes
    ) {
        Set<String> documentedErrorCodes = new HashSet<>();
        operations.values().forEach(operation -> objectMap(operation.get("responses"))
                .keySet()
                .stream()
                .filter(code -> code.matches("[45][0-9]{2}"))
                .forEach(documentedErrorCodes::add));
        assertThat(documentedErrorCodes).contains(expectedCodes);
    }

    private static void assertUuidParametersAreStrings(
            Map<String, Map<String, Object>> operations
    ) {
        Set<String> expectedUuidParameterNames = Set.of("placeId", "planId", OWNER_HEADER);
        Set<String> documentedUuidParameterNames = new HashSet<>();
        operations.forEach((route, operation) -> {
            for (Map<String, Object> parameter : objectMapList(operation.get("parameters"))) {
                String name = (String) parameter.get("name");
                if (expectedUuidParameterNames.contains(name)) {
                    Map<String, Object> schema = objectMap(parameter.get("schema"));
                    assertThat(schema.get("type"))
                            .as("OpenAPI type for %s parameter on %s", name, route)
                            .isEqualTo("string");
                    assertThat(schema.get("format"))
                            .as("OpenAPI format for %s parameter on %s", name, route)
                            .isEqualTo("uuid");
                    documentedUuidParameterNames.add(name);
                }
            }
        });
        assertThat(documentedUuidParameterNames)
                .containsExactlyInAnyOrderElementsOf(expectedUuidParameterNames);
    }

    private static void assertUuidSchemaPropertiesAreStrings(Map<String, Object> schemas) {
        Set<String> expectedUuidProperties = Set.of(
                "AddItemRequest.placeId",
                "ItemResponse.itemId",
                "ItemResponse.placeId",
                "PlaceResponse.placeId",
                "PlanItem.itemId",
                "PlanItem.placeId",
                "PlanResponse.planId",
                "PublicationSource.ownerId",
                "PublicationSource.planId",
                "PublicationSource.publicationId",
                "PublishedPlan.publicationId",
                "PublishedPlan.publisherOwnerId",
                "PublishedPlan.sourcePlanId",
                "ReorderItemsRequest.itemIds"
        );
        Set<String> documentedUuidProperties = new HashSet<>();

        schemas.forEach((schemaName, schemaValue) -> {
            Map<String, Object> properties = objectMap(
                    objectMap(schemaValue).getOrDefault("properties", Map.of())
            );
            properties.forEach((propertyName, propertyValue) -> {
                String qualifiedName = schemaName + "." + propertyName;
                if (!expectedUuidProperties.contains(qualifiedName)) {
                    return;
                }

                Map<String, Object> propertySchema = objectMap(propertyValue);
                if ("itemIds".equals(propertyName)) {
                    assertThat(propertySchema.get("type"))
                            .as("OpenAPI type for %s", qualifiedName)
                            .isEqualTo("array");
                    propertySchema = objectMap(propertySchema.get("items"));
                }
                assertThat(propertySchema.get("type"))
                        .as("OpenAPI type for %s", qualifiedName)
                        .isEqualTo("string");
                assertThat(propertySchema.get("format"))
                        .as("OpenAPI format for %s", qualifiedName)
                        .isEqualTo("uuid");
                documentedUuidProperties.add(qualifiedName);
            });
        });

        assertThat(documentedUuidProperties)
                .containsExactlyInAnyOrderElementsOf(expectedUuidProperties);
    }

    private static void assertExtendedDateSchemasAreStrings(Map<String, Object> schemas) {
        Set<String> expectedDateProperties = Set.of(
                "ChangeStartDateRequest.startDate",
                "CreatePlanRequest.startDate",
                "DayResponse.date",
                "ForkSharedPlanRequest.startDate",
                "PlanResponse.startDate",
                "PublishedPlanSnapshot.startDate",
                "TravelDay.date"
        );
        Set<String> documentedDateProperties = new HashSet<>();

        schemas.forEach((schemaName, schemaValue) -> {
            Map<String, Object> properties = objectMap(
                    objectMap(schemaValue).getOrDefault("properties", Map.of())
            );
            properties.forEach((propertyName, propertyValue) -> {
                String qualifiedName = schemaName + "." + propertyName;
                if (!expectedDateProperties.contains(qualifiedName)) {
                    return;
                }

                Map<String, Object> propertySchema = objectMap(propertyValue);
                assertThat(propertySchema.get("type"))
                        .as("OpenAPI type for %s", qualifiedName)
                        .isEqualTo("string");
                assertThat(propertySchema)
                        .as("OpenAPI format for extended date %s", qualifiedName)
                        .doesNotContainKey("format");
                assertThat(propertySchema.get("pattern"))
                        .as("OpenAPI pattern for %s", qualifiedName)
                        .isEqualTo(EXTENDED_DATE_PATTERN);
                documentedDateProperties.add(qualifiedName);
            });
        });

        assertThat(documentedDateProperties)
                .containsExactlyInAnyOrderElementsOf(expectedDateProperties);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> objectMap(Object value) {
        assertThat(value).isInstanceOf(Map.class);
        return (Map<String, Object>) value;
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> objectMapList(Object value) {
        if (value == null) {
            return List.of();
        }
        assertThat(value).isInstanceOf(List.class);
        return (List<Map<String, Object>>) value;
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

    private record OperationContract(String operationId, String summary) {
    }
}
