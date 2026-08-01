package io.github.jgoneit.fork.planning;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(name = "PublishTravelPlan", description = "여행 계획 공개 서비스의 처리 결과입니다.")
public record PublishTravelPlanResult(
        @Schema(description = "생성되었거나 기존 리비전에서 조회된 공개 스냅샷입니다.")
        PublishedPlanResult publication,
        @Schema(
                description = "새 공유 스냅샷을 생성했으면 true입니다.",
                example = "true"
        )
        boolean created
) {
}
