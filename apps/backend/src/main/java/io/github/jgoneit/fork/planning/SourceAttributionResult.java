package io.github.jgoneit.fork.planning;

public record SourceAttributionResult(
        PublicationSourceResult immediate,
        PublicationSourceResult root
) {
}
