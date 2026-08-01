package io.github.jgoneit.fork.planning;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDate;
import java.util.List;

@Schema(name = "TravelDay", description = "여행 계획의 상대 일자와 일정 항목 목록입니다.")
public record TravelDayResult(
        @Schema(description = "여행 시작일을 1일로 하는 일차입니다.", example = "1", minimum = "1")
        int dayNumber,
        @Schema(
                description = "시작일과 일차에서 계산된 확장 ISO-8601 날짜입니다.",
                type = "string",
                pattern = "^(?:[0-9]{4}|\\+[0-9]{5,7})-[0-9]{2}-[0-9]{2}$",
                example = "+10000-01-02"
        )
        LocalDate date,
        @Schema(description = "정렬 순서대로 반환되는 일정 항목 목록입니다.")
        List<PlanItemResult> items
) {

    public TravelDayResult {
        items = List.copyOf(items);
    }
}
