package io.github.jgoneit.fork.places.internal.web;

import io.github.jgoneit.fork.ApiProblemResponse;
import io.github.jgoneit.fork.places.PlaceCatalog;
import io.github.jgoneit.fork.places.PlaceDetails;
import io.github.jgoneit.fork.places.PlaceId;
import io.github.jgoneit.fork.places.RegisterPlaceCommand;
import io.github.jgoneit.fork.places.RegisterPlaceResult;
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
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.math.BigDecimal;
import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/places")
@Tag(name = "장소", description = "여행 일정에서 참조할 장소를 등록하고 조회합니다.")
public class PlaceController {

    private static final String DEFAULT_LIST_LIMIT = "50";
    private static final int MAX_LIST_LIMIT = 100;
    static final String IDEMPOTENCY_HEADER = "Idempotency-Key";
    private static final String PLACE_ID_EXAMPLE = "8b88aefa-7597-4fe1-ae19-e689826f4b9e";
    private static final String PLACE_RESPONSE_EXAMPLE = """
            {
              "placeId": "8b88aefa-7597-4fe1-ae19-e689826f4b9e",
              "name": "경복궁",
              "address": "서울특별시 종로구 사직로 161",
              "latitude": 37.579617,
              "longitude": 126.977041,
              "version": 0,
              "createdAt": "2026-07-29T01:02:03Z",
              "updatedAt": "2026-07-29T01:02:03Z"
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
    private static final String INVALID_PLACE_EXAMPLE = """
            {
              "type": "urn:fork:problem:invalid_place",
              "title": "Unprocessable Content",
              "status": 422,
              "detail": "latitude and longitude must both be provided or both be omitted",
              "code": "invalid_place"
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
    private static final String PLACE_NOT_FOUND_EXAMPLE = """
            {
              "type": "urn:fork:problem:place_not_found",
              "title": "Not Found",
              "status": 404,
              "detail": "Place not found: 8b88aefa-7597-4fe1-ae19-e689826f4b9e",
              "code": "place_not_found"
            }
            """;

    private final PlaceCatalog places;

    public PlaceController(PlaceCatalog places) {
        this.places = places;
    }

    @GetMapping
    @Operation(
            operationId = "listPlaces",
            summary = "장소 목록 조회",
            description = "최근 변경된 장소부터 UUID 오름차순으로 순서를 고정해 제한된 개수만 조회합니다."
    )
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "장소 목록 조회 완료",
                    content = @Content(
                            mediaType = "application/json",
                            array = @ArraySchema(schema = @Schema(implementation = PlaceResponse.class))
                    )
            ),
            @ApiResponse(
                    responseCode = "400",
                    description = "limit가 허용 범위를 벗어나거나 정수가 아님",
                    content = @Content(
                            mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiProblemResponse.class),
                            examples = @ExampleObject(
                                    name = "잘못된 조회 제한",
                                    value = INVALID_REQUEST_EXAMPLE
                            )
                    )
            )
    })
    public List<PlaceResponse> list(
            @Parameter(
                    description = "반환할 최대 장소 수. 1부터 100까지 허용합니다.",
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
        return places.list(limit).stream().map(PlaceResponse::from).toList();
    }

    @PostMapping
    @Operation(
            operationId = "registerPlace",
            summary = "장소 등록",
            description = """
                    여행 일정에서 참조할 장소를 등록합니다. 위도와 경도는 함께 제공하거나 모두 생략해야 하며,
                    좌표를 제공하면 각각 소수점 이하 여섯 자리까지 저장합니다.
                    """
    )
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "동일한 멱등 요청을 재생해 기존 장소를 반환함",
                    headers = @Header(
                            name = "Location",
                            description = "기존 장소의 조회 URI",
                            schema = @Schema(type = "string", format = "uri")
                    ),
                    content = @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = PlaceResponse.class),
                            examples = @ExampleObject(
                                    name = "기존 장소",
                                    value = PLACE_RESPONSE_EXAMPLE
                            )
                    )
            ),
            @ApiResponse(
                    responseCode = "201",
                    description = "장소 등록 완료",
                    headers = @Header(
                            name = "Location",
                            description = "등록된 장소의 조회 URI",
                            schema = @Schema(type = "string", format = "uri")
                    ),
                    content = @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = PlaceResponse.class),
                            examples = @ExampleObject(
                                    name = "등록된 장소",
                                    value = PLACE_RESPONSE_EXAMPLE
                            )
                    )
            ),
            @ApiResponse(
                    responseCode = "400",
                    description = "멱등 키가 누락되거나 요청 본문 파싱 또는 필드 검증에 실패함",
                    content = @Content(
                            mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiProblemResponse.class),
                            examples = @ExampleObject(
                                    name = "잘못된 요청",
                                    value = INVALID_REQUEST_EXAMPLE
                            )
                    )
            ),
            @ApiResponse(
                    responseCode = "409",
                    description = "같은 멱등 키가 다른 장소 등록 요청에 이미 사용됨",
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
                    description = "좌표 조합 등 장소 도메인 규칙을 충족하지 못함",
                    content = @Content(
                            mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiProblemResponse.class),
                            examples = @ExampleObject(
                                    name = "불완전한 좌표",
                                    value = INVALID_PLACE_EXAMPLE
                            )
                    )
            )
    })
    public ResponseEntity<PlaceResponse> register(
            @Parameter(
                    name = IDEMPOTENCY_HEADER,
                    description = "장소 등록 요청을 식별하는 필수 멱등 키입니다. 최대 128자입니다.",
                    required = true,
                    example = "register-palace-001",
                    schema = @Schema(type = "string", maxLength = 128)
            )
            @RequestHeader(value = IDEMPOTENCY_HEADER, required = false) String idempotencyKey,
            @Valid @RequestBody RegisterPlaceRequest request
    ) {
        RegisterPlaceResult operation = places.register(request.toCommand(), idempotencyKey);
        PlaceDetails registered = operation.place();
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{placeId}")
                .buildAndExpand(registered.id().value())
                .toUri();
        ResponseEntity.BodyBuilder response = operation.created()
                ? ResponseEntity.created(location)
                : ResponseEntity.ok().location(location);
        return response.body(PlaceResponse.from(registered));
    }

    @GetMapping("/{placeId}")
    @Operation(
            operationId = "getPlace",
            summary = "장소 조회",
            description = "장소 UUID로 등록된 장소 정보를 조회합니다."
    )
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "장소 조회 완료",
                    content = @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = PlaceResponse.class),
                            examples = @ExampleObject(
                                    name = "조회된 장소",
                                    value = PLACE_RESPONSE_EXAMPLE
                            )
                    )
            ),
            @ApiResponse(
                    responseCode = "400",
                    description = "placeId가 UUID 형식이 아님",
                    content = @Content(
                            mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiProblemResponse.class),
                            examples = @ExampleObject(
                                    name = "잘못된 경로 변수",
                                    value = INVALID_REQUEST_EXAMPLE
                            )
                    )
            ),
            @ApiResponse(
                    responseCode = "404",
                    description = "장소를 찾을 수 없음",
                    content = @Content(
                            mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiProblemResponse.class),
                            examples = @ExampleObject(
                                    name = "장소 없음",
                                    value = PLACE_NOT_FOUND_EXAMPLE
                            )
                    )
            )
    })
    public PlaceResponse get(
            @Parameter(
                    description = "조회할 장소 UUID",
                    required = true,
                    example = PLACE_ID_EXAMPLE,
                    schema = @Schema(type = "string", format = "uuid")
            )
            @PathVariable UUID placeId
    ) {
        return PlaceResponse.from(places.get(new PlaceId(placeId)));
    }

    @Schema(
            name = "RegisterPlaceRequest",
            description = "등록할 장소 정보. 위도와 경도는 함께 제공하거나 모두 생략합니다."
    )
    public record RegisterPlaceRequest(
            @Schema(
                    description = "장소 이름",
                    example = "경복궁",
                    maxLength = 200,
                    requiredMode = Schema.RequiredMode.REQUIRED
            )
            @NotBlank @Size(max = 200) String name,
            @Schema(
                    description = "장소 주소",
                    example = "서울특별시 종로구 사직로 161",
                    maxLength = 500,
                    nullable = true
            )
            @Size(max = 500) String address,
            @Schema(
                    description = "위도. 경도와 함께 제공하며 소수점 이하 여섯 자리까지 허용합니다.",
                    example = "37.579617",
                    minimum = "-90.0",
                    maximum = "90.0",
                    nullable = true
            )
            @Digits(integer = 2, fraction = 6)
            @DecimalMin(value = "-90.0")
            @DecimalMax(value = "90.0")
            BigDecimal latitude,
            @Schema(
                    description = "경도. 위도와 함께 제공하며 소수점 이하 여섯 자리까지 허용합니다.",
                    example = "126.977041",
                    minimum = "-180.0",
                    maximum = "180.0",
                    nullable = true
            )
            @Digits(integer = 3, fraction = 6)
            @DecimalMin(value = "-180.0")
            @DecimalMax(value = "180.0")
            BigDecimal longitude
    ) {

        RegisterPlaceCommand toCommand() {
            return new RegisterPlaceCommand(name, address, latitude, longitude);
        }
    }

    @Schema(name = "PlaceResponse", description = "등록된 장소 정보")
    public record PlaceResponse(
            @Schema(
                    description = "장소 UUID",
                    format = "uuid",
                    example = PLACE_ID_EXAMPLE,
                    requiredMode = Schema.RequiredMode.REQUIRED
            )
            UUID placeId,
            @Schema(
                    description = "장소 이름",
                    example = "경복궁",
                    requiredMode = Schema.RequiredMode.REQUIRED
            )
            String name,
            @Schema(
                    description = "장소 주소",
                    example = "서울특별시 종로구 사직로 161",
                    nullable = true
            )
            String address,
            @Schema(description = "위도", example = "37.579617", nullable = true)
            BigDecimal latitude,
            @Schema(description = "경도", example = "126.977041", nullable = true)
            BigDecimal longitude,
            @Schema(
                    description = "장소 리소스 버전",
                    example = "0",
                    minimum = "0",
                    requiredMode = Schema.RequiredMode.REQUIRED
            )
            long version,
            @Schema(
                    description = "등록 시각",
                    format = "date-time",
                    example = "2026-07-29T01:02:03Z",
                    requiredMode = Schema.RequiredMode.REQUIRED
            )
            Instant createdAt,
            @Schema(
                    description = "마지막 변경 시각",
                    format = "date-time",
                    example = "2026-07-29T01:02:03Z",
                    requiredMode = Schema.RequiredMode.REQUIRED
            )
            Instant updatedAt
    ) {

        static PlaceResponse from(PlaceDetails details) {
            return new PlaceResponse(
                    details.id().value(),
                    details.name(),
                    details.address(),
                    details.latitude(),
                    details.longitude(),
                    details.version(),
                    details.createdAt(),
                    details.updatedAt()
            );
        }
    }
}
