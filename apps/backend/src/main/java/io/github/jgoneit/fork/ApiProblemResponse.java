package io.github.jgoneit.fork;

import io.swagger.v3.oas.annotations.media.Schema;

import java.net.URI;

@Schema(
        name = "ApiProblem",
        description = "RFC Problem Details 형식의 오류 응답입니다. title과 detail은 실제 응답에서 영문으로 제공됩니다."
)
public record ApiProblemResponse(
        @Schema(
                description = "오류 종류를 식별하는 URN입니다.",
                example = "urn:fork:problem:invalid_request"
        )
        URI type,
        @Schema(description = "HTTP 상태에 대응하는 영문 제목입니다.", example = "Bad Request")
        String title,
        @Schema(description = "HTTP 상태 코드입니다.", example = "400")
        int status,
        @Schema(
                description = "오류 원인을 설명하는 영문 메시지입니다.",
                example = "The request could not be parsed or validated"
        )
        String detail,
        @Schema(
                description = "오류가 발생한 요청 경로입니다. 응답에 없을 수 있습니다.",
                example = "/api/v1/plans",
                nullable = true
        )
        URI instance,
        @Schema(description = "클라이언트가 분기 처리할 수 있는 안정적인 오류 코드입니다.", example = "invalid_request")
        String code
) {
}
