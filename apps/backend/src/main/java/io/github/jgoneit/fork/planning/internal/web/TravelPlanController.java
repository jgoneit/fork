package io.github.jgoneit.fork.planning.internal.web;

import io.github.jgoneit.fork.ApiProblemResponse;
import io.github.jgoneit.fork.places.PlaceId;
import io.github.jgoneit.fork.planning.AddPlanItemCommand;
import io.github.jgoneit.fork.planning.ChangeStartDateCommand;
import io.github.jgoneit.fork.planning.CreateTravelPlanCommand;
import io.github.jgoneit.fork.planning.CreateTravelPlanResult;
import io.github.jgoneit.fork.planning.OwnerId;
import io.github.jgoneit.fork.planning.PlanItemId;
import io.github.jgoneit.fork.planning.PlanItemResult;
import io.github.jgoneit.fork.planning.ReorderPlanItemsCommand;
import io.github.jgoneit.fork.planning.TravelDayResult;
import io.github.jgoneit.fork.planning.TravelPlanFacade;
import io.github.jgoneit.fork.planning.TravelPlanId;
import io.github.jgoneit.fork.planning.TravelPlanResult;
import io.github.jgoneit.fork.planning.TravelPlanSummaryResult;
import io.github.jgoneit.fork.planning.internal.PlanningException;
import io.github.jgoneit.fork.planning.internal.domain.TravelPlan;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/plans")
@Tag(name = "여행 계획", description = "소유자별 편집 가능한 여행 계획과 일차별 항목을 관리합니다.")
public class TravelPlanController {

    private static final String DEFAULT_LIST_LIMIT = "50";
    private static final int MAX_LIST_LIMIT = 100;
    static final String OWNER_HEADER = "X-Demo-Owner-Id";
    static final String IDEMPOTENCY_HEADER = "Idempotency-Key";
    private static final String OWNER_ID_EXAMPLE = "d76d885f-da63-468f-a4f1-3aab4934b97d";
    private static final String PLAN_ID_EXAMPLE = "a7fe0c16-f62a-40a8-82e8-26809172f636";
    private static final String PLACE_ID_EXAMPLE = "6d48fb2a-eb0a-48c6-8fd0-9cb0d06a164a";
    private static final String ITEM_ID_EXAMPLE = "08c13756-b919-410c-b075-f540bb1b7bc6";
    private static final String PLAN_RESPONSE_EXAMPLE = """
            {
              "planId": "a7fe0c16-f62a-40a8-82e8-26809172f636",
              "title": "서울 주말 여행",
              "destination": "서울",
              "zoneId": "Asia/Seoul",
              "startDate": "2028-02-28",
              "version": 0,
              "contentRevision": 1,
              "days": [
                {"dayNumber": 1, "date": "2028-02-28", "items": []},
                {"dayNumber": 2, "date": "2028-02-29", "items": []}
              ],
              "forked": false
            }
            """;
    private static final String CHANGED_START_DATE_RESPONSE_EXAMPLE = """
            {
              "planId": "a7fe0c16-f62a-40a8-82e8-26809172f636",
              "title": "서울 주말 여행",
              "destination": "서울",
              "zoneId": "Asia/Seoul",
              "startDate": "2032-01-01",
              "version": 1,
              "contentRevision": 2,
              "days": [
                {"dayNumber": 1, "date": "2032-01-01", "items": []},
                {"dayNumber": 2, "date": "2032-01-02", "items": []}
              ],
              "forked": false
            }
            """;
    private static final String ITEM_RESPONSE_EXAMPLE = """
            {
              "itemId": "08c13756-b919-410c-b075-f540bb1b7bc6",
              "sortOrder": 0,
              "placeId": "6d48fb2a-eb0a-48c6-8fd0-9cb0d06a164a",
              "placeSnapshot": {
                "name": "경복궁",
                "address": "서울특별시 종로구 사직로 161",
                "latitude": 37.579617,
                "longitude": 126.977041
              },
              "localTime": "09:30:00",
              "note": "궁궐 관람"
            }
            """;
    private static final String DAY_RESPONSE_EXAMPLE = """
            {
              "dayNumber": 1,
              "date": "2028-02-28",
              "items": [
                {
                  "itemId": "08c13756-b919-410c-b075-f540bb1b7bc6",
                  "sortOrder": 0,
                  "placeId": "6d48fb2a-eb0a-48c6-8fd0-9cb0d06a164a",
                  "placeSnapshot": {
                    "name": "경복궁",
                    "address": "서울특별시 종로구 사직로 161",
                    "latitude": 37.579617,
                    "longitude": 126.977041
                  },
                  "localTime": "09:30:00",
                  "note": "궁궐 관람"
                }
              ]
            }
            """;
    private static final String INVALID_REQUEST_EXAMPLE = """
            {
              "type": "urn:fork:problem:invalid_request",
              "title": "Bad Request",
              "status": 400,
              "detail": "The request could not be parsed or validated",
              "code": "invalid_request"
            }
            """;
    private static final String INVALID_OWNER_EXAMPLE = """
            {
              "type": "urn:fork:problem:invalid_owner_id",
              "title": "Bad Request",
              "status": 400,
              "detail": "X-Demo-Owner-Id must be a UUID",
              "code": "invalid_owner_id"
            }
            """;
    private static final String INVALID_IF_MATCH_EXAMPLE = """
            {
              "type": "urn:fork:problem:invalid_if_match",
              "title": "Bad Request",
              "status": 400,
              "detail": "If-Match must contain one quoted non-negative version",
              "code": "invalid_if_match"
            }
            """;
    private static final String PLAN_NOT_FOUND_EXAMPLE = """
            {
              "type": "urn:fork:problem:plan_not_found",
              "title": "Not Found",
              "status": 404,
              "detail": "Travel plan was not found",
              "code": "plan_not_found"
            }
            """;
    private static final String PLACE_NOT_FOUND_EXAMPLE = """
            {
              "type": "urn:fork:problem:place_not_found",
              "title": "Not Found",
              "status": 404,
              "detail": "Place not found: 6d48fb2a-eb0a-48c6-8fd0-9cb0d06a164a",
              "code": "place_not_found"
            }
            """;
    private static final String STALE_PLAN_VERSION_EXAMPLE = """
            {
              "type": "urn:fork:problem:stale_plan_version",
              "title": "Precondition Failed",
              "status": 412,
              "detail": "If-Match does not match the current travel plan version",
              "code": "stale_plan_version"
            }
            """;
    private static final String INVALID_DAY_EXAMPLE = """
            {
              "type": "urn:fork:problem:invalid_day",
              "title": "Unprocessable Content",
              "status": 422,
              "detail": "dayNumber must identify an existing day",
              "code": "invalid_day"
            }
            """;
    private static final String INVALID_ITEM_ORDER_EXAMPLE = """
            {
              "type": "urn:fork:problem:invalid_item_order",
              "title": "Unprocessable Content",
              "status": 422,
              "detail": "itemIds must contain every item in the day exactly once",
              "code": "invalid_item_order"
            }
            """;
    private static final String INVALID_START_DATE_EXAMPLE = """
            {
              "type": "urn:fork:problem:invalid_start_date",
              "title": "Unprocessable Content",
              "status": 422,
              "detail": "startDate must round-trip exactly as a finite persisted date",
              "code": "invalid_start_date"
            }
            """;
    private static final String IF_MATCH_REQUIRED_EXAMPLE = """
            {
              "type": "urn:fork:problem:if_match_required",
              "title": "Precondition Required",
              "status": 428,
              "detail": "If-Match is required for this operation",
              "code": "if_match_required"
            }
            """;
    private static final String IDEMPOTENCY_CONFLICT_EXAMPLE = """
            {
              "type": "urn:fork:problem:idempotency_key_conflict",
              "title": "Conflict",
              "status": 409,
              "detail": "Idempotency-Key was already used with a different request",
              "code": "idempotency_key_conflict"
            }
            """;

    private final TravelPlanFacade facade;

    public TravelPlanController(TravelPlanFacade facade) {
        this.facade = facade;
    }

    @GetMapping
    @Operation(
            operationId = "listTravelPlans",
            summary = "내 여행 계획 목록 조회",
            description = "데모 소유자의 계획을 최근 변경 순으로 조회합니다. "
                    + "변경 시각이 같으면 계획 UUID 오름차순으로 순서를 고정합니다."
    )
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "여행 계획 목록 조회 완료",
                    content = @Content(
                            mediaType = "application/json",
                            array = @ArraySchema(schema = @Schema(implementation = PlanSummaryResponse.class))
                    )
            ),
            @ApiResponse(
                    responseCode = "400",
                    description = "소유자 UUID 또는 limit가 올바르지 않음",
                    content = @Content(
                            mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiProblemResponse.class),
                            examples = @ExampleObject(
                                    name = "잘못된 요청",
                                    value = INVALID_REQUEST_EXAMPLE
                            )
                    )
            )
    })
    public List<PlanSummaryResponse> list(
            @Parameter(
                    description = "데모용 소유자 UUID. 인증 수단이 아닙니다.",
                    required = true,
                    example = OWNER_ID_EXAMPLE,
                    schema = @Schema(type = "string", format = "uuid")
            )
            @RequestHeader(OWNER_HEADER) String ownerHeader,
            @Parameter(
                    description = "반환할 최대 여행 계획 수. 1부터 100까지 허용합니다.",
                    schema = @Schema(
                            type = "integer",
                            minimum = "1",
                            maximum = "100",
                            defaultValue = DEFAULT_LIST_LIMIT
                    )
            )
            @RequestParam(defaultValue = DEFAULT_LIST_LIMIT)
            @Min(1) @Max(MAX_LIST_LIMIT) int limit
    ) {
        return facade.list(ownerId(ownerHeader), limit).stream()
                .map(PlanSummaryResponse::from)
                .toList();
    }

    @PostMapping
    @Operation(
            operationId = "createTravelPlan",
            summary = "여행 계획 생성",
            description = """
                    데모 소유자에게 속한 편집 가능한 여행 계획을 생성합니다. zoneId는 IANA 지역 타임존이어야 하며,
                    dayCount는 1일부터 365일까지 지정할 수 있습니다. 각 일차의 날짜는 startDate를 기준으로 계산합니다.
                    """
    )
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "동일한 멱등 요청을 재생해 기존 여행 계획을 반환함",
                    headers = {
                            @Header(
                                    name = "Location",
                                    description = "기존 여행 계획의 조회 URI",
                                    schema = @Schema(type = "string", format = "uri")
                            ),
                            @Header(
                                    name = "ETag",
                                    description = "현재 계획의 낙관적 잠금 버전",
                                    schema = @Schema(type = "string", example = "\"0\"")
                            )
                    },
                    content = @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = PlanResponse.class),
                            examples = @ExampleObject(
                                    name = "기존 여행 계획",
                                    value = PLAN_RESPONSE_EXAMPLE
                            )
                    )
            ),
            @ApiResponse(
                    responseCode = "201",
                    description = "여행 계획 생성 완료",
                    headers = {
                            @Header(
                                    name = "Location",
                                    description = "생성된 여행 계획의 조회 URI",
                                    schema = @Schema(type = "string", format = "uri")
                            ),
                            @Header(
                                    name = "ETag",
                                    description = "생성된 계획의 낙관적 잠금 버전",
                                    schema = @Schema(type = "string", example = "\"0\"")
                            )
                    },
                    content = @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = PlanResponse.class),
                            examples = @ExampleObject(
                                    name = "생성된 여행 계획",
                                    value = PLAN_RESPONSE_EXAMPLE
                            )
                    )
            ),
            @ApiResponse(
                    responseCode = "400",
                    description = "멱등 키가 누락되거나 소유자 헤더, 요청 본문 또는 타임존이 올바르지 않음",
                    content = @Content(
                            mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiProblemResponse.class),
                            examples = {
                                    @ExampleObject(
                                            name = "잘못된 소유자",
                                            value = INVALID_OWNER_EXAMPLE
                                    ),
                                    @ExampleObject(
                                            name = "잘못된 요청",
                                            value = INVALID_REQUEST_EXAMPLE
                                    )
                            }
                    )
            ),
            @ApiResponse(
                    responseCode = "409",
                    description = "같은 소유자의 같은 멱등 키가 다른 계획 생성 요청에 이미 사용됨",
                    content = @Content(
                            mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiProblemResponse.class),
                            examples = @ExampleObject(
                                    name = "멱등 키 충돌",
                                    value = IDEMPOTENCY_CONFLICT_EXAMPLE
                            )
                    )
            ),
            @ApiResponse(
                    responseCode = "422",
                    description = "시작일 등 여행 계획 도메인 규칙을 충족하지 못함",
                    content = @Content(
                            mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiProblemResponse.class),
                            examples = @ExampleObject(
                                    name = "저장할 수 없는 시작일",
                                    value = INVALID_START_DATE_EXAMPLE
                            )
                    )
            )
    })
    public ResponseEntity<PlanResponse> create(
            @Parameter(
                    description = "데모용 소유자 UUID. 인증 수단이 아닙니다.",
                    required = true,
                    example = OWNER_ID_EXAMPLE,
                    schema = @Schema(type = "string", format = "uuid")
            )
            @RequestHeader(OWNER_HEADER) String ownerHeader,
            @Parameter(
                    name = IDEMPOTENCY_HEADER,
                    description = "소유자별 계획 생성 요청을 식별하는 필수 멱등 키입니다. 최대 128자입니다.",
                    required = true,
                    example = "create-seoul-plan-001",
                    schema = @Schema(type = "string", maxLength = 128)
            )
            @RequestHeader(value = IDEMPOTENCY_HEADER, required = false) String idempotencyKey,
            @Valid @RequestBody CreatePlanRequest request
    ) {
        CreateTravelPlanResult operation = facade.create(new CreateTravelPlanCommand(
                ownerId(ownerHeader),
                request.title(),
                request.destination(),
                request.zoneId(),
                request.startDate(),
                request.dayCount()
        ), idempotencyKey);
        TravelPlanResult result = operation.plan();
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{planId}")
                .buildAndExpand(result.planId().value())
                .toUri();
        ResponseEntity.BodyBuilder response = operation.created()
                ? ResponseEntity.created(location)
                : ResponseEntity.ok().location(location);
        return response
                .header(HttpHeaders.ETAG, etag(result.version()))
                .body(PlanResponse.from(result));
    }

    @GetMapping("/{planId}")
    @Operation(
            operationId = "getTravelPlan",
            summary = "내 여행 계획 조회",
            description = """
                    요청한 소유자에게 속한 편집 가능한 여행 계획을 조회합니다.
                    다른 소유자의 계획은 존재 여부를 노출하지 않고 찾을 수 없는 계획으로 처리합니다.
                    """
    )
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "여행 계획 조회 완료",
                    headers = @Header(
                            name = "ETag",
                            description = "현재 계획의 낙관적 잠금 버전",
                            schema = @Schema(type = "string", example = "\"0\"")
                    ),
                    content = @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = PlanResponse.class),
                            examples = @ExampleObject(
                                    name = "조회된 여행 계획",
                                    value = PLAN_RESPONSE_EXAMPLE
                            )
                    )
            ),
            @ApiResponse(
                    responseCode = "400",
                    description = "소유자 헤더 또는 planId 형식이 올바르지 않음",
                    content = @Content(
                            mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiProblemResponse.class),
                            examples = @ExampleObject(
                                    name = "잘못된 소유자",
                                    value = INVALID_OWNER_EXAMPLE
                            )
                    )
            ),
            @ApiResponse(
                    responseCode = "404",
                    description = "소유자에게 속한 여행 계획을 찾을 수 없음",
                    content = @Content(
                            mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiProblemResponse.class),
                            examples = @ExampleObject(
                                    name = "여행 계획 없음",
                                    value = PLAN_NOT_FOUND_EXAMPLE
                            )
                    )
            )
    })
    public ResponseEntity<PlanResponse> get(
            @Parameter(
                    description = "데모용 소유자 UUID. 인증 수단이 아닙니다.",
                    required = true,
                    example = OWNER_ID_EXAMPLE,
                    schema = @Schema(type = "string", format = "uuid")
            )
            @RequestHeader(OWNER_HEADER) String ownerHeader,
            @Parameter(
                    description = "조회할 여행 계획 UUID",
                    required = true,
                    example = PLAN_ID_EXAMPLE,
                    schema = @Schema(type = "string", format = "uuid")
            )
            @PathVariable UUID planId
    ) {
        TravelPlanResult result = facade.get(
                ownerId(ownerHeader),
                new TravelPlanId(planId)
        );
        return ResponseEntity.ok()
                .header(HttpHeaders.ETAG, etag(result.version()))
                .body(PlanResponse.from(result));
    }

    @PostMapping("/{planId}/days/{dayNumber}/items")
    @Operation(
            operationId = "addPlanItem",
            summary = "일정 항목 추가",
            description = """
                    여행 계획의 지정한 일차에 장소를 추가합니다. 장소의 이름, 주소와 좌표는 추가 시점의 스냅샷으로
                    계획에 복사됩니다. If-Match에는 가장 최근 응답의 ETag를 그대로 전달해야 합니다.
                    """
    )
    @ApiResponses({
            @ApiResponse(
                    responseCode = "201",
                    description = "일정 항목 추가 완료",
                    headers = {
                            @Header(
                                    name = "Location",
                                    description = "추가된 일정 항목의 URI",
                                    schema = @Schema(type = "string", format = "uri")
                            ),
                            @Header(
                                    name = "ETag",
                                    description = "변경된 계획의 새 낙관적 잠금 버전",
                                    schema = @Schema(type = "string", example = "\"1\"")
                            )
                    },
                    content = @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = ItemResponse.class),
                            examples = @ExampleObject(
                                    name = "추가된 일정 항목",
                                    value = ITEM_RESPONSE_EXAMPLE
                            )
                    )
            ),
            @ApiResponse(
                    responseCode = "400",
                    description = "소유자, 요청 본문, 경로 변수 또는 If-Match 형식이 올바르지 않음",
                    content = @Content(
                            mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiProblemResponse.class),
                            examples = {
                                    @ExampleObject(
                                            name = "잘못된 If-Match",
                                            value = INVALID_IF_MATCH_EXAMPLE
                                    ),
                                    @ExampleObject(
                                            name = "잘못된 요청",
                                            value = INVALID_REQUEST_EXAMPLE
                                    )
                            }
                    )
            ),
            @ApiResponse(
                    responseCode = "404",
                    description = "여행 계획 또는 장소를 찾을 수 없음",
                    content = @Content(
                            mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiProblemResponse.class),
                            examples = {
                                    @ExampleObject(
                                            name = "여행 계획 없음",
                                            value = PLAN_NOT_FOUND_EXAMPLE
                                    ),
                                    @ExampleObject(
                                            name = "장소 없음",
                                            value = PLACE_NOT_FOUND_EXAMPLE
                                    )
                            }
                    )
            ),
            @ApiResponse(
                    responseCode = "412",
                    description = "If-Match가 현재 계획 버전과 일치하지 않음",
                    content = @Content(
                            mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiProblemResponse.class),
                            examples = @ExampleObject(
                                    name = "오래된 계획 버전",
                                    value = STALE_PLAN_VERSION_EXAMPLE
                            )
                    )
            ),
            @ApiResponse(
                    responseCode = "422",
                    description = "dayNumber가 계획에 존재하지 않거나 항목 도메인 규칙을 충족하지 못함",
                    content = @Content(
                            mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiProblemResponse.class),
                            examples = @ExampleObject(
                                    name = "존재하지 않는 일차",
                                    value = INVALID_DAY_EXAMPLE
                            )
                    )
            ),
            @ApiResponse(
                    responseCode = "428",
                    description = "If-Match 헤더가 누락됨",
                    content = @Content(
                            mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiProblemResponse.class),
                            examples = @ExampleObject(
                                    name = "If-Match 누락",
                                    value = IF_MATCH_REQUIRED_EXAMPLE
                            )
                    )
            )
    })
    public ResponseEntity<ItemResponse> addItem(
            @Parameter(
                    description = "데모용 소유자 UUID. 인증 수단이 아닙니다.",
                    required = true,
                    example = OWNER_ID_EXAMPLE,
                    schema = @Schema(type = "string", format = "uuid")
            )
            @RequestHeader(OWNER_HEADER) String ownerHeader,
            @Parameter(
                    description = "가장 최근 계획 응답의 따옴표로 감싼 ETag",
                    required = true,
                    example = "\"0\""
            )
            @RequestHeader(value = HttpHeaders.IF_MATCH, required = false) String ifMatch,
            @Parameter(
                    description = "변경할 여행 계획 UUID",
                    required = true,
                    example = PLAN_ID_EXAMPLE,
                    schema = @Schema(type = "string", format = "uuid")
            )
            @PathVariable UUID planId,
            @Parameter(
                    description = "항목을 추가할 일차 번호. 1부터 시작하며 계획에 존재해야 합니다.",
                    required = true,
                    example = "1",
                    schema = @Schema(minimum = "1")
            )
            @PathVariable int dayNumber,
            @Valid @RequestBody AddItemRequest request
    ) {
        TravelPlanResult result = facade.addPlanItem(new AddPlanItemCommand(
                ownerId(ownerHeader),
                new TravelPlanId(planId),
                expectedVersion(ifMatch),
                dayNumber,
                new PlaceId(request.placeId()),
                request.localTime(),
                request.note()
        ));
        PlanItemResult added = result.days().stream()
                .filter(day -> day.dayNumber() == dayNumber)
                .flatMap(day -> day.items().stream())
                .max(Comparator.comparingInt(PlanItemResult::sortOrder))
                .orElseThrow(() -> new IllegalStateException("added item is missing from result"));
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{itemId}")
                .buildAndExpand(added.itemId().value())
                .toUri();
        return ResponseEntity.created(location)
                .header(HttpHeaders.ETAG, etag(result.version()))
                .body(ItemResponse.from(added));
    }

    @PutMapping("/{planId}/days/{dayNumber}/items/order")
    @Operation(
            operationId = "reorderPlanItems",
            summary = "일정 항목 순서 변경",
            description = """
                    지정한 일차의 일정 항목 순서를 변경합니다. itemIds에는 해당 일차의 모든 항목 UUID를
                    중복 없이 정확히 한 번씩 원하는 순서로 전달해야 합니다.
                    """
    )
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "일정 항목 순서 변경 완료",
                    headers = @Header(
                            name = "ETag",
                            description = "현재 계획의 낙관적 잠금 버전",
                            schema = @Schema(type = "string", example = "\"2\"")
                    ),
                    content = @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = DayResponse.class),
                            examples = @ExampleObject(
                                    name = "순서가 변경된 일차",
                                    value = DAY_RESPONSE_EXAMPLE
                            )
                    )
            ),
            @ApiResponse(
                    responseCode = "400",
                    description = "소유자, 요청 본문, 경로 변수 또는 If-Match 형식이 올바르지 않음",
                    content = @Content(
                            mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiProblemResponse.class),
                            examples = @ExampleObject(
                                    name = "잘못된 If-Match",
                                    value = INVALID_IF_MATCH_EXAMPLE
                            )
                    )
            ),
            @ApiResponse(
                    responseCode = "404",
                    description = "여행 계획을 찾을 수 없음",
                    content = @Content(
                            mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiProblemResponse.class),
                            examples = @ExampleObject(
                                    name = "여행 계획 없음",
                                    value = PLAN_NOT_FOUND_EXAMPLE
                            )
                    )
            ),
            @ApiResponse(
                    responseCode = "412",
                    description = "If-Match가 현재 계획 버전과 일치하지 않음",
                    content = @Content(
                            mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiProblemResponse.class),
                            examples = @ExampleObject(
                                    name = "오래된 계획 버전",
                                    value = STALE_PLAN_VERSION_EXAMPLE
                            )
                    )
            ),
            @ApiResponse(
                    responseCode = "422",
                    description = "일차가 없거나 itemIds가 현재 항목의 정확한 순열이 아님",
                    content = @Content(
                            mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiProblemResponse.class),
                            examples = {
                                    @ExampleObject(
                                            name = "잘못된 항목 순서",
                                            value = INVALID_ITEM_ORDER_EXAMPLE
                                    ),
                                    @ExampleObject(
                                            name = "존재하지 않는 일차",
                                            value = INVALID_DAY_EXAMPLE
                                    )
                            }
                    )
            ),
            @ApiResponse(
                    responseCode = "428",
                    description = "If-Match 헤더가 누락됨",
                    content = @Content(
                            mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiProblemResponse.class),
                            examples = @ExampleObject(
                                    name = "If-Match 누락",
                                    value = IF_MATCH_REQUIRED_EXAMPLE
                            )
                    )
            )
    })
    public ResponseEntity<DayResponse> reorderItems(
            @Parameter(
                    description = "데모용 소유자 UUID. 인증 수단이 아닙니다.",
                    required = true,
                    example = OWNER_ID_EXAMPLE,
                    schema = @Schema(type = "string", format = "uuid")
            )
            @RequestHeader(OWNER_HEADER) String ownerHeader,
            @Parameter(
                    description = "가장 최근 계획 응답의 따옴표로 감싼 ETag",
                    required = true,
                    example = "\"1\""
            )
            @RequestHeader(value = HttpHeaders.IF_MATCH, required = false) String ifMatch,
            @Parameter(
                    description = "변경할 여행 계획 UUID",
                    required = true,
                    example = PLAN_ID_EXAMPLE,
                    schema = @Schema(type = "string", format = "uuid")
            )
            @PathVariable UUID planId,
            @Parameter(
                    description = "순서를 변경할 일차 번호. 1부터 시작하며 계획에 존재해야 합니다.",
                    required = true,
                    example = "1",
                    schema = @Schema(minimum = "1")
            )
            @PathVariable int dayNumber,
            @Valid @RequestBody ReorderItemsRequest request
    ) {
        TravelPlanResult result = facade.reorderPlanItems(new ReorderPlanItemsCommand(
                ownerId(ownerHeader),
                new TravelPlanId(planId),
                expectedVersion(ifMatch),
                dayNumber,
                request.itemIds().stream().map(PlanItemId::new).toList()
        ));
        TravelDayResult reorderedDay = result.days().stream()
                .filter(day -> day.dayNumber() == dayNumber)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("reordered day is missing from result"));
        return ResponseEntity.ok()
                .header(HttpHeaders.ETAG, etag(result.version()))
                .body(DayResponse.from(reorderedDay));
    }

    @PutMapping("/{planId}/start-date")
    @Operation(
            operationId = "changeTravelPlanStartDate",
            summary = "여행 시작일 변경",
            description = """
                    여행 계획의 시작일을 변경합니다. 기존 일차 번호와 일정 항목은 유지하며,
                    각 일차의 날짜를 새 시작일을 기준으로 다시 계산합니다.
                    """
    )
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "여행 시작일 변경 완료",
                    headers = @Header(
                            name = "ETag",
                            description = "응답 시점 여행 계획의 현재 낙관적 잠금 버전",
                            schema = @Schema(type = "string", example = "\"1\"")
                    ),
                    content = @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = PlanResponse.class),
                            examples = @ExampleObject(
                                    name = "시작일이 변경된 여행 계획",
                                    value = CHANGED_START_DATE_RESPONSE_EXAMPLE
                            )
                    )
            ),
            @ApiResponse(
                    responseCode = "400",
                    description = "소유자, 요청 본문, planId 또는 If-Match 형식이 올바르지 않음",
                    content = @Content(
                            mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiProblemResponse.class),
                            examples = @ExampleObject(
                                    name = "잘못된 If-Match",
                                    value = INVALID_IF_MATCH_EXAMPLE
                            )
                    )
            ),
            @ApiResponse(
                    responseCode = "404",
                    description = "여행 계획을 찾을 수 없음",
                    content = @Content(
                            mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiProblemResponse.class),
                            examples = @ExampleObject(
                                    name = "여행 계획 없음",
                                    value = PLAN_NOT_FOUND_EXAMPLE
                            )
                    )
            ),
            @ApiResponse(
                    responseCode = "412",
                    description = "If-Match가 현재 계획 버전과 일치하지 않음",
                    content = @Content(
                            mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiProblemResponse.class),
                            examples = @ExampleObject(
                                    name = "오래된 계획 버전",
                                    value = STALE_PLAN_VERSION_EXAMPLE
                            )
                    )
            ),
            @ApiResponse(
                    responseCode = "422",
                    description = "시작일을 저장할 수 없거나 모든 상대 일차를 계산할 수 없음",
                    content = @Content(
                            mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiProblemResponse.class),
                            examples = @ExampleObject(
                                    name = "저장할 수 없는 시작일",
                                    value = INVALID_START_DATE_EXAMPLE
                            )
                    )
            ),
            @ApiResponse(
                    responseCode = "428",
                    description = "If-Match 헤더가 누락됨",
                    content = @Content(
                            mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiProblemResponse.class),
                            examples = @ExampleObject(
                                    name = "If-Match 누락",
                                    value = IF_MATCH_REQUIRED_EXAMPLE
                            )
                    )
            )
    })
    public ResponseEntity<PlanResponse> changeStartDate(
            @Parameter(
                    description = "데모용 소유자 UUID. 인증 수단이 아닙니다.",
                    required = true,
                    example = OWNER_ID_EXAMPLE,
                    schema = @Schema(type = "string", format = "uuid")
            )
            @RequestHeader(OWNER_HEADER) String ownerHeader,
            @Parameter(
                    description = "가장 최근 계획 응답의 따옴표로 감싼 ETag",
                    required = true,
                    example = "\"0\""
            )
            @RequestHeader(value = HttpHeaders.IF_MATCH, required = false) String ifMatch,
            @Parameter(
                    description = "변경할 여행 계획 UUID",
                    required = true,
                    example = PLAN_ID_EXAMPLE,
                    schema = @Schema(type = "string", format = "uuid")
            )
            @PathVariable UUID planId,
            @Valid @RequestBody ChangeStartDateRequest request
    ) {
        TravelPlanResult result = facade.changeStartDate(new ChangeStartDateCommand(
                ownerId(ownerHeader),
                new TravelPlanId(planId),
                expectedVersion(ifMatch),
                request.startDate()
        ));
        return ResponseEntity.ok()
                .header(HttpHeaders.ETAG, etag(result.version()))
                .body(PlanResponse.from(result));
    }

    private static OwnerId ownerId(String header) {
        try {
            return new OwnerId(UUID.fromString(header));
        } catch (RuntimeException exception) {
            throw new PlanningException(
                    PlanningException.Kind.INVALID_REQUEST,
                    "invalid_owner_id",
                    OWNER_HEADER + " must be a UUID"
            );
        }
    }

    private static long expectedVersion(String ifMatch) {
        if (ifMatch == null || ifMatch.isBlank()) {
            throw new PlanningException(
                    PlanningException.Kind.PRECONDITION_REQUIRED,
                    "if_match_required",
                    "If-Match is required for this operation"
            );
        }
        String value = ifMatch.trim();
        if (value.length() < 3
                || value.charAt(0) != '"'
                || value.charAt(value.length() - 1) != '"') {
            throw invalidEtag();
        }
        try {
            long version = Long.parseLong(value.substring(1, value.length() - 1));
            if (version < 0) {
                throw invalidEtag();
            }
            return version;
        } catch (NumberFormatException exception) {
            throw invalidEtag();
        }
    }

    private static PlanningException invalidEtag() {
        return new PlanningException(
                PlanningException.Kind.INVALID_REQUEST,
                "invalid_if_match",
                "If-Match must contain one quoted non-negative version"
        );
    }

    private static String etag(long version) {
        return '"' + Long.toString(version) + '"';
    }

    @Schema(name = "CreatePlanRequest", description = "새 여행 계획의 기본 정보")
    public record CreatePlanRequest(
            @Schema(
                    description = "여행 계획 제목",
                    example = "서울 주말 여행",
                    maxLength = 160,
                    requiredMode = Schema.RequiredMode.REQUIRED
            )
            @NotBlank @Size(max = 160) String title,
            @Schema(
                    description = "여행 목적지",
                    example = "서울",
                    maxLength = 160,
                    requiredMode = Schema.RequiredMode.REQUIRED
            )
            @NotBlank @Size(max = 160) String destination,
            @Schema(
                    description = "IANA 지역 타임존. 고정 오프셋은 허용하지 않습니다.",
                    example = "Asia/Seoul",
                    maxLength = 64,
                    requiredMode = Schema.RequiredMode.REQUIRED
            )
            @NotBlank @Size(max = 64) String zoneId,
            @Schema(
                    description = "여행의 ISO-8601 시작일입니다. "
                            + "연도 0001부터 +5874897까지 지원합니다.",
                    type = "string",
                    pattern = "^(?:[0-9]{4}|\\+[0-9]{5,7})-[0-9]{2}-[0-9]{2}$",
                    example = "+10000-01-01",
                    requiredMode = Schema.RequiredMode.REQUIRED
            )
            @NotNull LocalDate startDate,
            @Schema(
                    description = "여행 일수",
                    example = "2",
                    minimum = "1",
                    maximum = "365",
                    requiredMode = Schema.RequiredMode.REQUIRED
            )
            @Min(1) @Max(TravelPlan.MAX_DAY_COUNT) int dayCount
    ) {
    }

    @Schema(name = "AddItemRequest", description = "여행 계획에 추가할 일정 항목")
    public record AddItemRequest(
            @Schema(
                    description = "미리 등록된 장소 UUID",
                    format = "uuid",
                    example = PLACE_ID_EXAMPLE,
                    requiredMode = Schema.RequiredMode.REQUIRED
            )
            @NotNull UUID placeId,
            @Schema(
                    description = "해당 장소를 방문할 현지 시각. 응답에서는 마이크로초 정밀도로 정규화됩니다.",
                    type = "string",
                    format = "time",
                    example = "09:30:00",
                    nullable = true
            )
            LocalTime localTime,
            @Schema(
                    description = "일정 메모. 빈 문자열은 null로 정규화됩니다.",
                    example = "궁궐 관람",
                    maxLength = 2_000,
                    nullable = true
            )
            @Size(max = 2_000) String note
    ) {
    }

    @Schema(
            name = "ReorderItemsRequest",
            description = "한 일차에 속한 모든 일정 항목 UUID를 원하는 순서로 나열한 요청"
    )
    public record ReorderItemsRequest(
            @Schema(
                    description = "해당 일차의 모든 itemId를 중복 없이 정확히 한 번씩 포함한 배열",
                    example = "[\"08c13756-b919-410c-b075-f540bb1b7bc6\"]",
                    requiredMode = Schema.RequiredMode.REQUIRED
            )
            @NotNull List<@NotNull UUID> itemIds
    ) {
    }

    @Schema(name = "ChangeStartDateRequest", description = "여행 계획의 새 시작일")
    public record ChangeStartDateRequest(
            @Schema(
                    description = "변경할 ISO-8601 여행 시작일입니다. 연도 0001부터 +5874897까지 지원하며, "
                            + "일차와 항목은 유지되고 날짜만 다시 계산됩니다.",
                    type = "string",
                    pattern = "^(?:[0-9]{4}|\\+[0-9]{5,7})-[0-9]{2}-[0-9]{2}$",
                    example = "+10001-12-31",
                    requiredMode = Schema.RequiredMode.REQUIRED
            )
            @NotNull LocalDate startDate
    ) {
    }

    @Schema(name = "PlanResponse", description = "편집 가능한 여행 계획의 현재 표현")
    public record PlanResponse(
            @Schema(
                    description = "여행 계획 UUID",
                    format = "uuid",
                    example = PLAN_ID_EXAMPLE,
                    requiredMode = Schema.RequiredMode.REQUIRED
            )
            UUID planId,
            @Schema(
                    description = "여행 계획 제목",
                    example = "서울 주말 여행",
                    requiredMode = Schema.RequiredMode.REQUIRED
            )
            String title,
            @Schema(
                    description = "여행 목적지",
                    example = "서울",
                    requiredMode = Schema.RequiredMode.REQUIRED
            )
            String destination,
            @Schema(
                    description = "일차별 날짜 계산에 사용하는 IANA 지역 타임존",
                    example = "Asia/Seoul",
                    requiredMode = Schema.RequiredMode.REQUIRED
            )
            String zoneId,
            @Schema(
                    description = "ISO-8601 여행 시작일. 연도 0001부터 +5874897까지 지원합니다.",
                    type = "string",
                    pattern = "^(?:[0-9]{4}|\\+[0-9]{5,7})-[0-9]{2}-[0-9]{2}$",
                    example = "+10000-01-01",
                    requiredMode = Schema.RequiredMode.REQUIRED
            )
            LocalDate startDate,
            @Schema(
                    description = "낙관적 잠금과 ETag에 사용하는 현재 리소스 버전",
                    example = "0",
                    minimum = "0",
                    requiredMode = Schema.RequiredMode.REQUIRED
            )
            long version,
            @Schema(
                    description = "공개 스냅샷 동일성을 판단하는 콘텐츠 변경 번호",
                    example = "1",
                    minimum = "1",
                    requiredMode = Schema.RequiredMode.REQUIRED
            )
            long contentRevision,
            @Schema(
                    description = "여행 시작일부터 순서대로 계산된 일차 목록",
                    requiredMode = Schema.RequiredMode.REQUIRED
            )
            List<DayResponse> days,
            @Schema(
                    description = "공유 계획에서 복제된 계획인지 여부",
                    example = "false",
                    requiredMode = Schema.RequiredMode.REQUIRED
            )
            boolean forked
    ) {

        static PlanResponse from(TravelPlanResult result) {
            return new PlanResponse(
                    result.planId().value(),
                    result.title(),
                    result.destination(),
                    result.zoneId(),
                    result.startDate(),
                    result.version(),
                    result.contentRevision(),
                    result.days().stream().map(DayResponse::from).toList(),
                    result.sourceAttribution() != null
            );
        }
    }

    @Schema(name = "PlanSummaryResponse", description = "내 여행 계획 목록의 한 항목")
    public record PlanSummaryResponse(
            @Schema(
                    description = "여행 계획 UUID",
                    format = "uuid",
                    example = PLAN_ID_EXAMPLE,
                    requiredMode = Schema.RequiredMode.REQUIRED
            )
            UUID planId,
            @Schema(description = "여행 계획 제목", example = "서울 주말 여행")
            String title,
            @Schema(description = "여행 목적지", example = "서울")
            String destination,
            @Schema(
                    description = "ISO-8601 여행 시작일",
                    type = "string",
                    pattern = "^(?:[0-9]{4}|\\+[0-9]{5,7})-[0-9]{2}-[0-9]{2}$",
                    example = "+10000-01-01"
            )
            LocalDate startDate,
            @Schema(description = "여행 일수", example = "2", minimum = "1", maximum = "365")
            int dayCount,
            @Schema(
                    description = "계획을 마지막으로 변경한 시각",
                    type = "string",
                    format = "date-time",
                    example = "2028-04-01T02:03:04Z"
            )
            java.time.Instant updatedAt,
            @Schema(description = "공유 계획에서 복제된 계획인지 여부", example = "false")
            boolean forked
    ) {

        static PlanSummaryResponse from(TravelPlanSummaryResult result) {
            return new PlanSummaryResponse(
                    result.planId().value(),
                    result.title(),
                    result.destination(),
                    result.startDate(),
                    result.dayCount(),
                    result.updatedAt(),
                    result.forked()
            );
        }
    }

    @Schema(name = "DayResponse", description = "여행 계획의 하루와 정렬된 일정 항목")
    public record DayResponse(
            @Schema(
                    description = "1부터 시작하는 일차 번호",
                    example = "1",
                    minimum = "1",
                    requiredMode = Schema.RequiredMode.REQUIRED
            )
            int dayNumber,
            @Schema(
                    description = "startDate와 dayNumber로 계산된 확장 ISO-8601 날짜",
                    type = "string",
                    pattern = "^(?:[0-9]{4}|\\+[0-9]{5,7})-[0-9]{2}-[0-9]{2}$",
                    example = "+10000-01-02",
                    requiredMode = Schema.RequiredMode.REQUIRED
            )
            LocalDate date,
            @Schema(
                    description = "sortOrder 오름차순으로 정렬된 일정 항목",
                    requiredMode = Schema.RequiredMode.REQUIRED
            )
            List<ItemResponse> items
    ) {

        static DayResponse from(TravelDayResult result) {
            return new DayResponse(
                    result.dayNumber(),
                    result.date(),
                    result.items().stream().map(ItemResponse::from).toList()
            );
        }
    }

    @Schema(name = "ItemResponse", description = "한 장소를 참조하는 일정 항목")
    public record ItemResponse(
            @Schema(
                    description = "일정 항목 UUID",
                    format = "uuid",
                    example = ITEM_ID_EXAMPLE,
                    requiredMode = Schema.RequiredMode.REQUIRED
            )
            UUID itemId,
            @Schema(
                    description = "0부터 시작하는 일차 내 표시 순서",
                    example = "0",
                    minimum = "0",
                    requiredMode = Schema.RequiredMode.REQUIRED
            )
            int sortOrder,
            @Schema(
                    description = "참조하는 장소 UUID",
                    format = "uuid",
                    example = PLACE_ID_EXAMPLE,
                    requiredMode = Schema.RequiredMode.REQUIRED
            )
            UUID placeId,
            @Schema(
                    description = "항목 추가 시점에 복사되어 고정된 장소 표시 정보",
                    requiredMode = Schema.RequiredMode.REQUIRED
            )
            PlaceSnapshotResponse placeSnapshot,
            @Schema(
                    description = "현지 방문 시각",
                    type = "string",
                    format = "time",
                    example = "09:30:00",
                    nullable = true
            )
            LocalTime localTime,
            @Schema(
                    description = "일정 메모",
                    example = "궁궐 관람",
                    maxLength = 2_000,
                    nullable = true
            )
            String note
    ) {

        static ItemResponse from(PlanItemResult result) {
            return new ItemResponse(
                    result.itemId().value(),
                    result.sortOrder(),
                    result.placeId().value(),
                    new PlaceSnapshotResponse(
                            result.placeSnapshot().name(),
                            result.placeSnapshot().address(),
                            result.placeSnapshot().latitude(),
                            result.placeSnapshot().longitude()
                    ),
                    result.localTime(),
                    result.note()
            );
        }
    }

    @Schema(name = "PlaceSnapshotResponse", description = "일정 항목에 저장된 장소 표시 스냅샷")
    public record PlaceSnapshotResponse(
            @Schema(
                    description = "스냅샷에 저장된 장소 이름",
                    example = "경복궁",
                    requiredMode = Schema.RequiredMode.REQUIRED
            )
            String name,
            @Schema(
                    description = "스냅샷에 저장된 장소 주소",
                    example = "서울특별시 종로구 사직로 161",
                    nullable = true
            )
            String address,
            @Schema(description = "스냅샷에 저장된 위도", example = "37.579617", nullable = true)
            BigDecimal latitude,
            @Schema(description = "스냅샷에 저장된 경도", example = "126.977041", nullable = true)
            BigDecimal longitude
    ) {
    }
}
