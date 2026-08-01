package io.github.jgoneit.fork.planning;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDate;
import java.util.List;

@Schema(name = "TravelPlan", description = "소유자가 편집할 수 있는 여행 계획입니다.")
public record TravelPlanResult(
        @Schema(description = "여행 계획 ID입니다.")
        TravelPlanId planId,
        @Schema(description = "여행 계획 제목입니다.", example = "서울 주말 여행", maxLength = 160)
        String title,
        @Schema(description = "여행 목적지입니다.", example = "서울", maxLength = 160)
        String destination,
        @Schema(description = "날짜 계산에 사용하는 IANA 시간대 ID입니다.", example = "Asia/Seoul", maxLength = 64)
        String zoneId,
        @Schema(
                description = "여행의 ISO-8601 첫째 날입니다. 연도 0001부터 +5874897까지 지원합니다.",
                type = "string",
                pattern = "^(?:[0-9]{4}|\\+[0-9]{5,7})-[0-9]{2}-[0-9]{2}$",
                example = "+10000-01-01"
        )
        LocalDate startDate,
        @Schema(description = "If-Match와 ETag에 사용하는 낙관적 잠금 버전입니다.", example = "3", minimum = "0")
        long version,
        @Schema(description = "공개할 내용이 변경될 때 증가하는 리비전입니다.", example = "4", minimum = "1")
        long contentRevision,
        @Schema(description = "여행 일차 목록입니다.")
        List<TravelDayResult> days,
        @Schema(
                description = "다른 공유 계획에서 복제한 경우의 출처입니다. 원본 계획이면 null입니다.",
                nullable = true
        )
        SourceAttributionResult sourceAttribution
) {

    public TravelPlanResult {
        days = List.copyOf(days);
    }

    public TravelPlanResult(
            TravelPlanId planId,
            String title,
            String destination,
            String zoneId,
            LocalDate startDate,
            long version,
            long contentRevision,
            List<TravelDayResult> days
    ) {
        this(
                planId,
                title,
                destination,
                zoneId,
                startDate,
                version,
                contentRevision,
                days,
                null
        );
    }
}
