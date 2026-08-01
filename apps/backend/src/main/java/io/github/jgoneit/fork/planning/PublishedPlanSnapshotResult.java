package io.github.jgoneit.fork.planning;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDate;
import java.util.List;

@Schema(
        name = "PublishedPlanSnapshot",
        description = "공개 이후 원본 계획 변경과 무관하게 유지되는 여행 계획 내용입니다."
)
public record PublishedPlanSnapshotResult(
        @Schema(description = "공개된 여행 계획 제목입니다.", example = "서울 주말 여행", maxLength = 160)
        String title,
        @Schema(description = "공개된 여행 목적지입니다.", example = "서울", maxLength = 160)
        String destination,
        @Schema(description = "날짜 계산에 사용한 IANA 시간대 ID입니다.", example = "Asia/Seoul", maxLength = 64)
        String zoneId,
        @Schema(
                description = "공개된 여행의 ISO-8601 첫째 날입니다. "
                        + "연도 0001부터 +5874897까지 지원합니다.",
                type = "string",
                pattern = "^(?:[0-9]{4}|\\+[0-9]{5,7})-[0-9]{2}-[0-9]{2}$",
                example = "+10000-01-01"
        )
        LocalDate startDate,
        @Schema(description = "공개 시점에 고정된 여행 일차 목록입니다.")
        List<TravelDayResult> days
) {

    public PublishedPlanSnapshotResult {
        days = List.copyOf(days);
    }
}
