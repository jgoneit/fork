package io.github.jgoneit.fork.planning;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.time.LocalDate;

@Schema(name = "TravelPlanSummary", description = "소유자의 여행 계획 목록에 사용하는 요약 정보입니다.")
public record TravelPlanSummaryResult(
        @Schema(description = "여행 계획 ID입니다.")
        TravelPlanId planId,
        @Schema(description = "여행 계획 제목입니다.", example = "서울 주말 여행")
        String title,
        @Schema(description = "여행 목적지입니다.", example = "서울")
        String destination,
        @Schema(
                description = "여행의 ISO-8601 첫째 날입니다.",
                type = "string",
                pattern = "^(?:[0-9]{4}|\\+[0-9]{5,7})-[0-9]{2}-[0-9]{2}$",
                example = "+10000-01-01"
        )
        LocalDate startDate,
        @Schema(description = "여행 일수입니다.", example = "2", minimum = "1", maximum = "365")
        int dayCount,
        @Schema(
                description = "계획을 마지막으로 변경한 시각입니다.",
                type = "string",
                format = "date-time",
                example = "2028-04-01T02:03:04Z"
        )
        Instant updatedAt,
        @Schema(description = "공유 계획에서 복제된 계획인지 여부입니다.", example = "false")
        boolean forked
) {
}
