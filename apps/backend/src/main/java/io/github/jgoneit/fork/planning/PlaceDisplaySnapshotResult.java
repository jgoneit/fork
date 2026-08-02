package io.github.jgoneit.fork.planning;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;

@Schema(
        name = "PlaceDisplaySnapshot",
        description = "일정 항목 추가 시점에 저장된 장소 표시 정보입니다. 이후 원본 장소가 바뀌어도 유지됩니다."
)
public record PlaceDisplaySnapshotResult(
        @Schema(description = "장소 이름입니다.", example = "샘플 전망대")
        String name,
        @Schema(
                description = "장소 주소입니다. 주소가 없으면 null입니다.",
                example = "서울특별시 중구 예시로 10",
                nullable = true
        )
        String address,
        @Schema(
                description = "장소 위도입니다. 좌표가 없으면 null입니다.",
                example = "37.5665",
                nullable = true
        )
        BigDecimal latitude,
        @Schema(
                description = "장소 경도입니다. 좌표가 없으면 null입니다.",
                example = "126.9780",
                nullable = true
        )
        BigDecimal longitude
) {
}
