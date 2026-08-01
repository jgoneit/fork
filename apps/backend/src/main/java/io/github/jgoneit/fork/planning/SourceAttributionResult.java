package io.github.jgoneit.fork.planning;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(
        name = "SourceAttribution",
        description = "복제 계보에서 바로 이전 출처와 최초 출처를 함께 표시합니다."
)
public record SourceAttributionResult(
        @Schema(description = "직접 복제한 공유 계획의 출처입니다.")
        PublicationSourceResult immediate,
        @Schema(description = "복제 계보의 최초 공유 계획 출처입니다.")
        PublicationSourceResult root
) {
}
