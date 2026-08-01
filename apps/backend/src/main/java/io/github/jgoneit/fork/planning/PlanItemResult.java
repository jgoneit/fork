package io.github.jgoneit.fork.planning;

import io.github.jgoneit.fork.places.PlaceId;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalTime;

@Schema(name = "PlanItem", description = "여행 계획의 하루에 포함된 일정 항목입니다.")
public record PlanItemResult(
        @Schema(description = "일정 항목 ID입니다.")
        PlanItemId itemId,
        @Schema(description = "같은 날 안에서의 0부터 시작하는 정렬 순서입니다.", example = "0", minimum = "0")
        int sortOrder,
        @Schema(description = "원본 장소 ID입니다.")
        PlaceId placeId,
        @Schema(description = "일정에 저장된 장소 표시 정보입니다.")
        PlaceDisplaySnapshotResult placeSnapshot,
        @Schema(
                description = "현지 방문 시각입니다. 지정하지 않으면 null입니다.",
                type = "string",
                format = "time",
                example = "09:30:00",
                nullable = true
        )
        LocalTime localTime,
        @Schema(
                description = "일정 메모입니다. 지정하지 않으면 null입니다.",
                example = "오전 관람",
                maxLength = 2_000,
                nullable = true
        )
        String note
) {
}
