package io.github.jgoneit.fork.planning.internal.web;

import io.github.jgoneit.fork.ApiProblemResponse;
import io.github.jgoneit.fork.planning.OwnerId;
import io.github.jgoneit.fork.planning.PublishTravelPlanCommand;
import io.github.jgoneit.fork.planning.PublishTravelPlanResult;
import io.github.jgoneit.fork.planning.SharedPlanFacade;
import io.github.jgoneit.fork.planning.TravelPlanId;
import io.github.jgoneit.fork.planning.internal.PlanningException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/plans/{planId}/publications")
@Tag(name = "공유 계획")
public class PlanPublicationController {

    private static final String OWNER_HEADER = "X-Demo-Owner-Id";

    private final SharedPlanFacade facade;

    public PlanPublicationController(SharedPlanFacade facade) {
        this.facade = facade;
    }

    @Operation(
            operationId = "publishTravelPlan",
            summary = "여행 계획 공개 스냅샷 발행",
            description = "소유자의 현재 여행 계획 내용을 변경 불가능한 공유 스냅샷으로 공개합니다. "
                    + "같은 콘텐츠 리비전을 다시 공개하면 기존 공개 결과를 반환합니다.",
            responses = {
                    @ApiResponse(
                            responseCode = "200",
                            description = "같은 콘텐츠 리비전의 기존 공개 결과를 반환했습니다.",
                            headers = {
                                    @Header(
                                            name = HttpHeaders.LOCATION,
                                            description = "공유 계획 조회 URL입니다.",
                                            schema = @Schema(
                                                    type = "string",
                                                    format = "uri",
                                                    example = "https://api.example.invalid/api/v1/shared-plans/"
                                                            + "c2FmZS1zeW50aGV0aWMtc2hhcmUtdG9rZW4tMDE"
                                            )
                                    ),
                                    @Header(
                                            name = HttpHeaders.ETAG,
                                            description = "공개 요청에 사용한 여행 계획 버전입니다.",
                                            schema = @Schema(type = "string", example = "\"3\"")
                                    )
                            },
                            content = @Content(
                                    mediaType = "application/json",
                                    schema = @Schema(
                                            implementation = SharedPlanController.SharedPlanResponse.class
                                    )
                            )
                    ),
                    @ApiResponse(
                            responseCode = "201",
                            description = "새 공유 스냅샷을 생성했습니다.",
                            headers = {
                                    @Header(
                                            name = HttpHeaders.LOCATION,
                                            description = "생성한 공유 계획의 조회 URL입니다.",
                                            schema = @Schema(
                                                    type = "string",
                                                    format = "uri",
                                                    example = "https://api.example.invalid/api/v1/shared-plans/"
                                                            + "c2FmZS1zeW50aGV0aWMtc2hhcmUtdG9rZW4tMDE"
                                            )
                                    ),
                                    @Header(
                                            name = HttpHeaders.ETAG,
                                            description = "공개 요청에 사용한 여행 계획 버전입니다.",
                                            schema = @Schema(type = "string", example = "\"3\"")
                                    )
                            },
                            content = @Content(
                                    mediaType = "application/json",
                                    schema = @Schema(
                                            implementation = SharedPlanController.SharedPlanResponse.class
                                    )
                            )
                    ),
                    @ApiResponse(
                            responseCode = "400",
                            description = "소유자 ID, 계획 ID 또는 If-Match 형식이 올바르지 않습니다.",
                            content = @Content(
                                    mediaType = "application/problem+json",
                                    schema = @Schema(implementation = ApiProblemResponse.class)
                            )
                    ),
                    @ApiResponse(
                            responseCode = "404",
                            description = "해당 소유자의 여행 계획을 찾을 수 없습니다.",
                            content = @Content(
                                    mediaType = "application/problem+json",
                                    schema = @Schema(implementation = ApiProblemResponse.class)
                            )
                    ),
                    @ApiResponse(
                            responseCode = "409",
                            description = "동시에 처리된 공개 요청과 저장 상태가 충돌했습니다.",
                            content = @Content(
                                    mediaType = "application/problem+json",
                                    schema = @Schema(implementation = ApiProblemResponse.class)
                            )
                    ),
                    @ApiResponse(
                            responseCode = "412",
                            description = "If-Match 버전이 현재 여행 계획 버전과 일치하지 않습니다.",
                            content = @Content(
                                    mediaType = "application/problem+json",
                                    schema = @Schema(implementation = ApiProblemResponse.class)
                            )
                    ),
                    @ApiResponse(
                            responseCode = "422",
                            description = "일정 항목이 없는 계획 등 현재 상태로는 공개할 수 없습니다.",
                            content = @Content(
                                    mediaType = "application/problem+json",
                                    schema = @Schema(implementation = ApiProblemResponse.class)
                            )
                    ),
                    @ApiResponse(
                            responseCode = "428",
                            description = "If-Match 헤더가 필요합니다.",
                            content = @Content(
                                    mediaType = "application/problem+json",
                                    schema = @Schema(implementation = ApiProblemResponse.class)
                            )
                    )
            }
    )
    @PostMapping
    public ResponseEntity<SharedPlanController.SharedPlanResponse> publish(
            @Parameter(
                    name = OWNER_HEADER,
                    description = "데모용 소유자 UUID입니다. 인증 또는 인가 수단이 아닙니다.",
                    required = true,
                    example = "22222222-2222-4222-8222-222222222222",
                    schema = @Schema(type = "string", format = "uuid")
            )
            @RequestHeader(OWNER_HEADER) String ownerHeader,
            @Parameter(
                    name = HttpHeaders.IF_MATCH,
                    description = "현재 여행 계획의 강한 ETag입니다. 따옴표를 포함한 버전을 전달합니다.",
                    required = true,
                    example = "\"3\"",
                    schema = @Schema(type = "string")
            )
            @RequestHeader(value = HttpHeaders.IF_MATCH, required = false) String ifMatch,
            @Parameter(
                    name = "planId",
                    description = "공개할 여행 계획 ID입니다.",
                    required = true,
                    example = "33333333-3333-4333-8333-333333333333",
                    schema = @Schema(type = "string", format = "uuid")
            )
            @PathVariable UUID planId
    ) {
        long expectedVersion = expectedVersion(ifMatch);
        PublishTravelPlanResult operation = facade.publish(new PublishTravelPlanCommand(
                ownerId(ownerHeader),
                new TravelPlanId(planId),
                expectedVersion
        ));
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/v1/shared-plans/{shareToken}")
                .buildAndExpand(operation.publication().shareToken())
                .toUri();
        ResponseEntity.BodyBuilder response = operation.created()
                ? ResponseEntity.created(location)
                : ResponseEntity.ok().location(location);
        return response
                .header(HttpHeaders.ETAG, etag(expectedVersion))
                .body(SharedPlanController.SharedPlanResponse.from(operation.publication()));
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
}
