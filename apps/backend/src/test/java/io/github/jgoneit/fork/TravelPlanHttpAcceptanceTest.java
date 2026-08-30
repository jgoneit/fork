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
    private static final String IDEMPOTENCY_HEADER = "Idempotency-Key";
    private static final String EXTENDED_DATE_PATTERN =
            "^(?:[0-9]{4}|\\+[0-9]{5,7})-[0-9]{2}-[0-9]{2}$";
    private static final Set<String> HTTP_METHODS = Set.of(
            "get", "put", "post", "delete", "options", "head", "patch", "trace"
    );
    private static final Map<String, OperationContract> OPEN_API_OPERATIONS = Map.ofEntries(
            Map.entry("GET /api/v1/places", new OperationContract("listPlaces", "장소 목록 조회")),
            Map.entry("POST /api/v1/places", new OperationContract("registerPlace", "장소 등록")),
            Map.entry("GET /api/v1/places/{placeId}", new OperationContract("getPlace", "장소 조회")),
            Map.entry("GET /api/v1/plans", new OperationContract("listTravelPlans", "내 여행 계획 목록 조회")),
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
            Map.entry("GET /api/v1/places", Set.of()),
            Map.entry("POST /api/v1/places", Set.of(IDEMPOTENCY_HEADER)),
            Map.entry("GET /api/v1/places/{placeId}", Set.of()),
            Map.entry("GET /api/v1/plans", Set.of(OWNER_HEADER)),
            Map.entry("POST /api/v1/plans", Set.of(OWNER_HEADER, IDEMPOTENCY_HEADER)),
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
        assertThat(operations).hasSize(12);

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
        assertResponseCodes(operations.get("POST /api/v1/places"), "200", "201", "409");
        assertResponseCodes(operations.get("POST /api/v1/plans"), "200", "201", "409");
        assertResponseSchema(
                operations.get("POST /api/v1/plans/{planId}/publications"),
                "200",
                "SharedPlanResponse"
        );
        assertResponseSchema(
                operations.get("POST /api/v1/plans/{planId}/publications"),
                "201",
                "SharedPlanResponse"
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
        assertThat(objectMap(schemas.get("SharedPlanResponse")).get("properties"))
                .satisfies(properties -> assertThat(objectMap(properties).keySet())
                        .containsExactlyInAnyOrder("shareToken", "publishedAt", "plan"));
        assertThat(objectMap(schemas.get("PlanResponse")).get("properties"))
                .satisfies(properties -> assertThat(objectMap(properties).keySet())
                        .containsExactlyInAnyOrder(
                                "planId",
                                "title",
                                "destination",
                                "zoneId",
                                "startDate",
                                "version",
                                "contentRevision",
                                "days",
                                "forked"
                        ));
        assertThat(schemas).doesNotContainKeys(
                "PublishedPlan",
                "PublicationSource",
                "SourceAttribution"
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
        String placeKey = "place-" + UUID.randomUUID();
        String planKey = "plan-" + UUID.randomUUID();

        HttpResponse<String> missingPlaceKey = request(
                "POST",
                "/api/v1/places",
                """
                {"name": "Missing key"}
                """,
                Map.of()
        );
        assertProblem(missingPlaceKey, 400, "idempotency_key_required");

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
                Map.of(IDEMPOTENCY_HEADER, placeKey)
        );
        assertThat(placeResponse.statusCode()).isEqualTo(201);
        String placeId = jsonString(placeResponse, "$.placeId");

        HttpResponse<String> placeReplay = request(
                "POST",
                "/api/v1/places",
                """
                {
                  "name": " Gyeongbokgung Palace ",
                  "address": "161 Sajik-ro",
                  "latitude": 37.579617,
                  "longitude": 126.977041
                }
                """,
                Map.of(IDEMPOTENCY_HEADER, placeKey)
        );
        assertThat(placeReplay.statusCode()).isEqualTo(200);
        assertThat(placeReplay.body()).isEqualTo(placeResponse.body());
        assertThat(placeReplay.headers().firstValue("Location"))
                .isEqualTo(placeResponse.headers().firstValue("Location"));

        HttpResponse<String> placeConflict = request(
                "POST",
                "/api/v1/places",
                """
                {"name": "A different place"}
                """,
                Map.of(IDEMPOTENCY_HEADER, placeKey)
        );
        assertProblem(placeConflict, 409, "idempotency_key_conflict");

        HttpResponse<String> places = request(
                "GET",
                "/api/v1/places?limit=1",
                null,
                Map.of()
        );
        assertThat(places.statusCode()).isEqualTo(200);
        assertThat((List<?>) JsonPath.read(places.body(), "$"))
                .hasSize(1);
        assertThat(jsonString(places, "$[0].placeId")).isEqualTo(placeId);

        HttpResponse<String> invalidPlaceLimit = request(
                "GET",
                "/api/v1/places?limit=101",
                null,
                Map.of()
        );
        assertProblem(invalidPlaceLimit, 400, "invalid_request");

        HttpResponse<String> invalidCoordinates = request(
                "POST",
                "/api/v1/places",
                """
                {
                  "name": "Incomplete coordinates",
                  "latitude": 37.5
                }
                """,
                Map.of(IDEMPOTENCY_HEADER, "invalid-place-" + UUID.randomUUID())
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
                Map.of(
                        OWNER_HEADER, "not-a-uuid",
                        IDEMPOTENCY_HEADER, "invalid-owner-" + UUID.randomUUID()
                )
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
                Map.of(
                        OWNER_HEADER, author,
                        IDEMPOTENCY_HEADER, "invalid-zone-" + UUID.randomUUID()
                )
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
                Map.of(
                        OWNER_HEADER, author,
                        IDEMPOTENCY_HEADER, "invalid-days-" + UUID.randomUUID()
                )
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
                Map.of(
                        OWNER_HEADER, author,
                        IDEMPOTENCY_HEADER, "invalid-date-" + UUID.randomUUID()
                )
        );
        assertProblem(unsupportedCreateDate, 422, "invalid_start_date");

        HttpResponse<String> missingPlanKey = request(
                "POST",
                "/api/v1/plans",
                """
                {
                  "title": "Missing key",
                  "destination": "Seoul",
                  "zoneId": "Asia/Seoul",
                  "startDate": "2028-02-28",
                  "dayCount": 1
                }
                """,
                Map.of(OWNER_HEADER, author)
        );
        assertProblem(missingPlanKey, 400, "idempotency_key_required");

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
                Map.of(OWNER_HEADER, author, IDEMPOTENCY_HEADER, planKey)
        );
        assertThat(createResponse.statusCode()).isEqualTo(201);
        assertSafePlanResponse(createResponse, false);
        String sourcePlanId = jsonString(createResponse, "$.planId");
        assertThat(jsonString(createResponse, "$.days[1].date")).isEqualTo("2028-02-29");
        String sourceEtag = etag(createResponse);

        HttpResponse<String> createReplay = request(
                "POST",
                "/api/v1/plans",
                """
                {
                  "title": " Seoul weekend ",
                  "destination": "Seoul",
                  "zoneId": "Asia/Seoul",
                  "startDate": "2028-02-28",
                  "dayCount": 2
                }
                """,
                Map.of(OWNER_HEADER, author, IDEMPOTENCY_HEADER, planKey)
        );
        assertThat(createReplay.statusCode()).isEqualTo(200);
        assertThat(createReplay.body()).isEqualTo(createResponse.body());
        assertThat(createReplay.headers().firstValue("Location"))
                .isEqualTo(createResponse.headers().firstValue("Location"));
        assertThat(etag(createReplay)).isEqualTo(sourceEtag);

        HttpResponse<String> createConflict = request(
                "POST",
                "/api/v1/plans",
                """
                {
                  "title": "Different plan",
                  "destination": "Seoul",
                  "zoneId": "Asia/Seoul",
                  "startDate": "2028-02-28",
                  "dayCount": 2
                }
                """,
                Map.of(OWNER_HEADER, author, IDEMPOTENCY_HEADER, planKey)
        );
        assertProblem(createConflict, 409, "idempotency_key_conflict");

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
                Map.of(
                        OWNER_HEADER, author,
                        IDEMPOTENCY_HEADER, "empty-plan-" + UUID.randomUUID()
                )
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

        HttpResponse<String> plans = request(
                "GET",
                "/api/v1/plans?limit=1",
                null,
                Map.of(OWNER_HEADER, author)
        );
        assertThat(plans.statusCode()).isEqualTo(200);
        assertThat((List<?>) JsonPath.read(plans.body(), "$"))
                .hasSize(1);
        assertThat(jsonString(plans, "$[0].planId")).isEqualTo(sourcePlanId);
        assertThat((Integer) JsonPath.read(plans.body(), "$[0].dayCount")).isEqualTo(2);
        assertThat((Boolean) JsonPath.read(plans.body(), "$[0].forked")).isFalse();
        assertThat(objectMap(JsonPath.read(plans.body(), "$[0]")).keySet())
                .containsExactlyInAnyOrder(
                        "planId",
                        "title",
                        "destination",
                        "startDate",
                        "dayCount",
                        "updatedAt",
                        "forked"
                );

        HttpResponse<String> otherOwnersPlans = request(
                "GET",
                "/api/v1/plans?limit=100",
                null,
                Map.of(OWNER_HEADER, UUID.randomUUID().toString())
        );
        assertThat(otherOwnersPlans.statusCode()).isEqualTo(200);
        assertThat((List<?>) JsonPath.read(otherOwnersPlans.body(), "$"))
                .isEmpty();

        HttpResponse<String> invalidPlanLimit = request(
                "GET",
                "/api/v1/plans?limit=0",
                null,
                Map.of(OWNER_HEADER, author)
        );
        assertProblem(invalidPlanLimit, 400, "invalid_request");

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
        assertPublicSnapshotResponse(published);
        String firstShareToken = jsonString(published, "$.shareToken");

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
        assertPublicSnapshotResponse(publishReplay);
        assertThat(jsonString(publishReplay, "$.shareToken")).isEqualTo(firstShareToken);

        HttpResponse<String> firstSharedSnapshot = request(
                "GET",
                "/api/v1/shared-plans/" + firstShareToken,
                null,
                Map.of()
        );
        assertThat(firstSharedSnapshot.statusCode()).isEqualTo(200);
        assertPublicSnapshotResponse(firstSharedSnapshot);
        assertThat(jsonString(firstSharedSnapshot, "$.shareToken")).isEqualTo(firstShareToken);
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
        assertSafePlanResponse(forked, true);
        String forkPlanId = jsonString(forked, "$.planId");
        String forkFirstItemId = jsonString(forked, "$.days[0].items[0].itemId");
        String forkSecondItemId = jsonString(forked, "$.days[0].items[1].itemId");
        assertThat(jsonString(forked, "$.startDate")).isEqualTo("2029-04-05");

        HttpResponse<String> forkedPlanList = request(
                "GET",
                "/api/v1/plans?limit=1",
                null,
                Map.of(OWNER_HEADER, remixer)
        );
        assertThat(forkedPlanList.statusCode()).isEqualTo(200);
        assertThat(jsonString(forkedPlanList, "$[0].planId")).isEqualTo(forkPlanId);
        assertThat((Boolean) JsonPath.read(forkedPlanList.body(), "$[0].forked")).isTrue();

        HttpResponse<String> ownedFork = request(
                "GET",
                "/api/v1/plans/" + forkPlanId,
                null,
                Map.of(OWNER_HEADER, remixer)
        );
        assertThat(ownedFork.statusCode()).isEqualTo(200);
        assertSafePlanResponse(ownedFork, true);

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
        assertSafePlanResponse(forkReplay, true);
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
        assertSafePlanResponse(movedFork, true);
        assertThat(jsonString(movedFork, "$.days[1].date")).isEqualTo("2030-06-11");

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
        assertSafePlanResponse(replayAfterIndependentEdit, true);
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
        assertPublicSnapshotResponse(reShared);
        String secondShareToken = jsonString(reShared, "$.shareToken");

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
        assertSafePlanResponse(forkOfFork, true);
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
                Map.of(
                        OWNER_HEADER, owner,
                        IDEMPOTENCY_HEADER, "extended-plan-" + UUID.randomUUID()
                )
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

    private static void assertResponseSchema(
            Map<String, Object> operation,
            String responseCode,
            String schemaName
    ) {
        Map<String, Object> response = objectMap(
                objectMap(operation.get("responses")).get(responseCode)
        );
        Map<String, Object> content = objectMap(response.get("content"));
        Map<String, Object> applicationJson = objectMap(content.get("application/json"));
        assertThat(objectMap(applicationJson.get("schema")).get("$ref"))
                .isEqualTo("#/components/schemas/" + schemaName);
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
                "PlanSummaryResponse.planId",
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
                "PlanSummaryResponse.startDate",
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

    private static void assertSafePlanResponse(
            HttpResponse<String> response,
            boolean expectedForked
    ) {
        assertThat(objectMap(JsonPath.read(response.body(), "$"))).containsOnlyKeys(
                "planId",
                "title",
                "destination",
                "zoneId",
                "startDate",
                "version",
                "contentRevision",
                "days",
                "forked"
        );
        assertThat((Boolean) JsonPath.read(response.body(), "$.forked"))
                .isEqualTo(expectedForked);
        assertThat(response.body()).doesNotContain(
                "sourceAttribution",
                "publisherOwnerId",
                "sourcePlanId",
                "publicationId",
                "ownerId"
        );
    }

    private static void assertPublicSnapshotResponse(HttpResponse<String> response) {
        assertThat(objectMap(JsonPath.read(response.body(), "$"))).containsOnlyKeys(
                "shareToken",
                "publishedAt",
                "plan"
        );
        assertThat(response.body()).doesNotContain(
                "sourceAttribution",
                "publisherOwnerId",
                "sourcePlanId",
                "publicationId",
                "ownerId"
        );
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
