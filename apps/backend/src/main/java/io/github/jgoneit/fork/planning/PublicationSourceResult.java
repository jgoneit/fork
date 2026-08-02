package io.github.jgoneit.fork.planning;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(name = "PublicationSource", description = "복제 출처가 된 공유 스냅샷의 식별 정보입니다.")
public record PublicationSourceResult(
        @Schema(description = "출처 스냅샷의 원본 여행 계획 ID입니다.")
        TravelPlanId planId,
        @Schema(description = "출처 공개 발행 ID입니다.")
        PublicationId publicationId,
        @Schema(description = "출처 스냅샷의 콘텐츠 리비전입니다.", example = "4", minimum = "1")
        long contentRevision,
        @Schema(description = "출처 스냅샷을 공개한 데모 소유자 ID입니다.")
        OwnerId ownerId
) {
}
