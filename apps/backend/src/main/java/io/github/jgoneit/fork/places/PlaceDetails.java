package io.github.jgoneit.fork.places;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;

@Schema(name = "PlaceDetails", description = "등록된 장소의 표시 정보와 변경 메타데이터입니다.")
public record PlaceDetails(
        @Schema(description = "장소 ID입니다.")
        PlaceId id,
        @Schema(description = "장소 이름입니다.", example = "샘플 전망대")
        String name,
        @Schema(
                description = "장소 주소입니다. 주소가 제공되지 않은 경우 null입니다.",
                example = "서울특별시 중구 예시로 10",
                nullable = true
        )
        String address,
        @Schema(
                description = "장소 위도입니다. 좌표가 제공되지 않은 경우 null입니다.",
                example = "37.5665",
                nullable = true
        )
        BigDecimal latitude,
        @Schema(
                description = "장소 경도입니다. 좌표가 제공되지 않은 경우 null입니다.",
                example = "126.9780",
                nullable = true
        )
        BigDecimal longitude,
        @Schema(description = "장소의 낙관적 잠금 버전입니다.", example = "0", minimum = "0")
        long version,
        @Schema(
                description = "장소가 생성된 시각입니다.",
                type = "string",
                format = "date-time",
                example = "2028-04-01T02:03:04Z"
        )
        Instant createdAt,
        @Schema(
                description = "장소가 마지막으로 변경된 시각입니다.",
                type = "string",
                format = "date-time",
                example = "2028-04-01T02:03:04Z"
        )
        Instant updatedAt
) {

    public PlaceDetails {
        Objects.requireNonNull(id, "id must not be null");
        Objects.requireNonNull(name, "name must not be null");
        Objects.requireNonNull(createdAt, "createdAt must not be null");
        Objects.requireNonNull(updatedAt, "updatedAt must not be null");
    }
}
