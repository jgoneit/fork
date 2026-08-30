package io.github.jgoneit.fork.planning.internal.web;

import io.github.jgoneit.fork.planning.OwnerId;
import io.github.jgoneit.fork.planning.PublicationId;
import io.github.jgoneit.fork.planning.PublicationSourceResult;
import io.github.jgoneit.fork.planning.PublishedPlanResult;
import io.github.jgoneit.fork.planning.PublishedPlanSnapshotResult;
import io.github.jgoneit.fork.planning.SharedPlanFacade;
import io.github.jgoneit.fork.planning.SourceAttributionResult;
import io.github.jgoneit.fork.planning.TravelPlanId;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SharedPlanControllerTest {

    @Test
    void publicGetMapsOnlyTheShareTokenTimestampAndSnapshot() {
        SharedPlanFacade facade = mock(SharedPlanFacade.class);
        String shareToken = "safe-synthetic-share-token";
        Instant publishedAt = Instant.parse("2028-04-01T02:03:04Z");
        PublishedPlanSnapshotResult snapshot = new PublishedPlanSnapshotResult(
                "Seoul weekend",
                "Seoul",
                "Asia/Seoul",
                LocalDate.of(2028, 4, 1),
                List.of()
        );
        PublicationSourceResult source = new PublicationSourceResult(
                new TravelPlanId(UUID.fromString("30000000-0000-4000-8000-000000000001")),
                new PublicationId(UUID.fromString("30000000-0000-4000-8000-000000000002")),
                1,
                new OwnerId(UUID.fromString("30000000-0000-4000-8000-000000000003"))
        );
        PublishedPlanResult internal = new PublishedPlanResult(
                new PublicationId(UUID.fromString("30000000-0000-4000-8000-000000000004")),
                shareToken,
                new TravelPlanId(UUID.fromString("30000000-0000-4000-8000-000000000005")),
                2,
                new OwnerId(UUID.fromString("30000000-0000-4000-8000-000000000006")),
                publishedAt,
                snapshot,
                new SourceAttributionResult(source, source)
        );
        when(facade.getShared(shareToken)).thenReturn(internal);

        SharedPlanController.SharedPlanResponse response = new SharedPlanController(facade)
                .getShared(shareToken);

        assertThat(response.shareToken()).isEqualTo(shareToken);
        assertThat(response.publishedAt()).isEqualTo(publishedAt);
        assertThat(response.plan()).isSameAs(snapshot);
        verify(facade).getShared(shareToken);
    }
}
