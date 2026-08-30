package io.github.jgoneit.fork.planning.internal.web;

import io.github.jgoneit.fork.ApiProblemResponse;
import io.github.jgoneit.fork.planning.ForkTravelPlanCommand;
import io.github.jgoneit.fork.planning.ForkedTravelPlanResult;
import io.github.jgoneit.fork.planning.OwnerId;
import io.github.jgoneit.fork.planning.PublishedPlanResult;
import io.github.jgoneit.fork.planning.PublishedPlanSnapshotResult;
import io.github.jgoneit.fork.planning.SharedPlanFacade;
import io.github.jgoneit.fork.planning.internal.PlanningException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/shared-plans")
@Tag(name = "공유 계획")
public class SharedPlanController {

    private static final String OWNER_HEADER = "X-Demo-Owner-Id";
    private static final String IDEMPOTENCY_HEADER = "Idempotency-Key";

    private final SharedPlanFacade facade;

    public SharedPlanController(SharedPlanFacade facade) {
        this.facade = facade;
    }

    @Operation(
            operationId = "getSharedTravelPlan",
            summary = "공유 여행 계획 조회",
            description = "공유 토큰으로 공개 시점의 변경 불가능한 여행 계획 스냅샷을 조회합니다. "
                    + "공유 토큰은 해당 스냅샷에 접근할 수 있는 민감한 값으로 취급해야 합니다.",
            responses = {
                    @ApiResponse(
                            responseCode = "200",
                            description = "공유 여행 계획을 조회했습니다.",
                            content = @Content(
                                    mediaType = "application/json",
                                    schema = @Schema(implementation = SharedPlanResponse.class)
                            )
                    ),
                    @ApiResponse(
                            responseCode = "404",
                            description = "공유 토큰에 해당하는 여행 계획을 찾을 수 없습니다.",
                            content = @Content(
                                    mediaType = "application/problem+json",
                                    schema = @Schema(implementation = ApiProblemResponse.class)
                            )
                    )
            }
    )
    @GetMapping("/{shareToken}")
    public SharedPlanResponse getShared(
            @Parameter(
                    name = "shareToken",
                    description = "공유 계획에 접근하는 URL-safe 토큰입니다. 비밀값처럼 취급합니다.",
                    required = true,
                    example = "c2FmZS1zeW50aGV0aWMtc2hhcmUtdG9rZW4tMDE",
                    schema = @Schema(type = "string", maxLength = 64)
            )
            @PathVariable String shareToken
    ) {
        return SharedPlanResponse.from(facade.getShared(shareToken));
    }

    @Operation(
            operationId = "forkSharedTravelPlan",
            summary = "공유 계획을 내 계획으로 복제",
            description = "공유 스냅샷을 데모 소유자의 편집 가능한 새 여행 계획으로 복제합니다. "
                    + "같은 소유자와 Idempotency-Key로 같은 요청을 반복하면 새 계획을 만들지 않고, "
                    + "기존에 생성된 여행 계획의 현재 표현을 반환합니다.",
            responses = {
                    @ApiResponse(
                            responseCode = "200",
                            description = "같은 멱등 요청이 가리키는 기존 여행 계획의 현재 표현을 반환했습니다.",
                            headers = {
                                    @Header(
                                            name = HttpHeaders.LOCATION,
                                            description = "복제된 여행 계획의 조회 URL입니다.",
                                            schema = @Schema(
                                                    type = "string",
                                                    format = "uri",
                                                    example = "https://api.example.invalid/api/v1/plans/"
                                                            + "a7fe0c16-f62a-40a8-82e8-26809172f636"
                                            )
                                    ),
                                    @Header(
                                            name = HttpHeaders.ETAG,
                                            description = "복제된 여행 계획의 현재 버전입니다.",
                                            schema = @Schema(type = "string", example = "\"0\"")
                                    )
                            },
                            content = @Content(
                                    mediaType = "application/json",
                                    schema = @Schema(
                                            implementation = TravelPlanController.PlanResponse.class
                                    )
                            )
                    ),
                    @ApiResponse(
                            responseCode = "201",
                            description = "편집 가능한 새 여행 계획을 생성했습니다.",
                            headers = {
                                    @Header(
                                            name = HttpHeaders.LOCATION,
                                            description = "생성한 여행 계획의 조회 URL입니다.",
                                            schema = @Schema(
                                                    type = "string",
                                                    format = "uri",
                                                    example = "https://api.example.invalid/api/v1/plans/"
                                                            + "a7fe0c16-f62a-40a8-82e8-26809172f636"
                                            )
                                    ),
                                    @Header(
                                            name = HttpHeaders.ETAG,
                                            description = "생성한 여행 계획의 현재 버전입니다.",
                                            schema = @Schema(type = "string", example = "\"0\"")
                                    )
                            },
                            content = @Content(
                                    mediaType = "application/json",
                                    schema = @Schema(
                                            implementation = TravelPlanController.PlanResponse.class
                                    )
                            )
                    ),
                    @ApiResponse(
                            responseCode = "400",
                            description = "소유자 ID, 멱등 키 또는 요청 본문이 올바르지 않습니다.",
                            content = @Content(
                                    mediaType = "application/problem+json",
                                    schema = @Schema(implementation = ApiProblemResponse.class)
                            )
                    ),
                    @ApiResponse(
                            responseCode = "404",
                            description = "공유 토큰에 해당하는 여행 계획을 찾을 수 없습니다.",
                            content = @Content(
                                    mediaType = "application/problem+json",
                                    schema = @Schema(implementation = ApiProblemResponse.class)
                            )
                    ),
                    @ApiResponse(
                            responseCode = "409",
                            description = "같은 Idempotency-Key가 다른 복제 요청에 이미 사용되었습니다.",
                            content = @Content(
                                    mediaType = "application/problem+json",
                                    schema = @Schema(implementation = ApiProblemResponse.class)
                            )
                    ),
                    @ApiResponse(
                            responseCode = "422",
                            description = "시작일로 공유 일정을 구성할 수 없습니다.",
                            content = @Content(
                                    mediaType = "application/problem+json",
                                    schema = @Schema(implementation = ApiProblemResponse.class)
                            )
                    )
            }
    )
    @PostMapping("/{shareToken}/forks")
    public ResponseEntity<TravelPlanController.PlanResponse> fork(
            @Parameter(
                    name = OWNER_HEADER,
                    description = "데모용 소유자 UUID입니다. 인증 또는 인가 수단이 아닙니다.",
                    required = true,
                    example = "22222222-2222-4222-8222-222222222222",
                    schema = @Schema(type = "string", format = "uuid")
            )
            @RequestHeader(OWNER_HEADER) String ownerHeader,
            @Parameter(
                    name = IDEMPOTENCY_HEADER,
                    description = "소유자별 복제 요청을 식별하는 필수 멱등 키입니다. 최대 128자입니다.",
                    required = true,
                    example = "fork-seoul-2028-001",
                    schema = @Schema(type = "string", maxLength = 128)
            )
            @RequestHeader(value = IDEMPOTENCY_HEADER, required = false) String idempotencyKey,
            @Parameter(
                    name = "shareToken",
                    description = "복제할 공유 계획의 URL-safe 토큰입니다. 비밀값처럼 취급합니다.",
                    required = true,
                    example = "c2FmZS1zeW50aGV0aWMtc2hhcmUtdG9rZW4tMDE",
                    schema = @Schema(type = "string", maxLength = 64)
            )
            @PathVariable String shareToken,
            @Valid @RequestBody ForkRequest request
    ) {
        ForkedTravelPlanResult operation = facade.fork(new ForkTravelPlanCommand(
                ownerId(ownerHeader),
                shareToken,
                request.startDate(),
                idempotencyKey
        ));
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/v1/plans/{planId}")
                .buildAndExpand(operation.plan().planId().value())
                .toUri();
        ResponseEntity.BodyBuilder response = operation.replayed()
                ? ResponseEntity.ok().location(location)
                : ResponseEntity.created(location);
        return response
                .header(HttpHeaders.ETAG, etag(operation.plan().version()))
                .body(TravelPlanController.PlanResponse.from(operation.plan()));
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

    private static String etag(long version) {
        return '"' + Long.toString(version) + '"';
    }

    @Schema(
            name = "SharedPlanResponse",
            description = "공개 조회와 발행 응답에 사용하는 최소 여행 계획 스냅샷입니다. "
                    + "원본 계획과 소유자 식별자는 포함하지 않습니다."
    )
    public record SharedPlanResponse(
            @Schema(
                    description = "공유 계획에 접근하는 URL-safe 토큰입니다. 비밀값처럼 취급합니다.",
                    example = "c2FmZS1zeW50aGV0aWMtc2hhcmUtdG9rZW4tMDE",
                    maxLength = 64,
                    requiredMode = Schema.RequiredMode.REQUIRED
            )
            String shareToken,
            @Schema(
                    description = "스냅샷이 공개된 시각입니다.",
                    type = "string",
                    format = "date-time",
                    example = "2028-04-01T02:03:04Z",
                    requiredMode = Schema.RequiredMode.REQUIRED
            )
            Instant publishedAt,
            @Schema(
                    description = "공개 시점에 고정된 여행 계획 내용입니다.",
                    requiredMode = Schema.RequiredMode.REQUIRED
            )
            PublishedPlanSnapshotResult plan
    ) {

        static SharedPlanResponse from(PublishedPlanResult result) {
            return new SharedPlanResponse(
                    result.shareToken(),
                    result.publishedAt(),
                    result.plan()
            );
        }
    }

    @Schema(
            name = "ForkSharedPlanRequest",
            description = "공유 계획을 복제해 만들 새 여행 계획의 기준값입니다."
    )
    public record ForkRequest(
            @Schema(
                    description = "복제한 계획의 ISO-8601 첫째 날입니다. "
                            + "연도 0001부터 +5874897까지 지원합니다.",
                    type = "string",
                    pattern = "^(?:[0-9]{4}|\\+[0-9]{5,7})-[0-9]{2}-[0-9]{2}$",
                    example = "+10000-01-01"
            )
            @NotNull LocalDate startDate
    ) {
    }
}
