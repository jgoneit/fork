package io.github.jgoneit.fork.planning;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(name = "ForkedTravelPlan", description = "공유 계획 복제 서비스의 처리 결과입니다.")
public record ForkedTravelPlanResult(
        @Schema(description = "복제로 만들었거나 기존 멱등 요청이 가리키는 현재 여행 계획입니다.")
        TravelPlanResult plan,
        @Schema(
                description = "같은 멱등 요청으로 기존 대상 계획의 현재 표현을 반환했으면 true입니다.",
                example = "false"
        )
        boolean replayed
) {
}
