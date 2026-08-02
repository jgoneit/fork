package io.github.jgoneit.fork.planning;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

@Schema(
        name = "PublishedPlan",
        description = "공개 시점에 고정된 여행 계획과 공유 접근 정보입니다."
)
public record PublishedPlanResult(
        @Schema(description = "공개 발행 ID입니다.")
        PublicationId publicationId,
        @Schema(
                description = "공유 계획에 접근하는 URL-safe 토큰입니다. 비밀값처럼 취급합니다.",
                example = "c2FmZS1zeW50aGV0aWMtc2hhcmUtdG9rZW4tMDE",
                maxLength = 64
        )
        String shareToken,
        @Schema(description = "공개 스냅샷을 만든 원본 여행 계획 ID입니다.")
        TravelPlanId sourcePlanId,
        @Schema(description = "공개된 원본 계획의 콘텐츠 리비전입니다.", example = "4", minimum = "1")
        long sourceContentRevision,
        @Schema(description = "스냅샷을 공개한 데모 소유자 ID입니다.")
        OwnerId publisherOwnerId,
        @Schema(
                description = "스냅샷이 공개된 시각입니다.",
                type = "string",
                format = "date-time",
                example = "2028-04-01T02:03:04Z"
        )
        Instant publishedAt,
        @Schema(description = "공개 시점에 고정된 여행 계획 내용입니다.")
        PublishedPlanSnapshotResult plan,
        @Schema(
                description = "이 계획이 다른 공유 계획에서 파생된 경우의 출처입니다. 원본이면 null입니다.",
                nullable = true
        )
        SourceAttributionResult sourceAttribution
) {
}
