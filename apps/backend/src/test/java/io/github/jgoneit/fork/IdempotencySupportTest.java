package io.github.jgoneit.fork;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class IdempotencySupportTest {

    @Test
    void fingerprintsAreScopeSeparatedAndLengthPrefixed() {
        String firstBoundary = IdempotencySupport.fingerprint("operation", "a", "bc");
        String secondBoundary = IdempotencySupport.fingerprint("operation", "ab", "c");

        assertThat(firstBoundary)
                .hasSize(64)
                .isNotEqualTo(secondBoundary)
                .isNotEqualTo(IdempotencySupport.fingerprint("other-operation", "a", "bc"));
        assertThat(IdempotencySupport.fingerprint("operation", (String) null))
                .isNotEqualTo(IdempotencySupport.fingerprint("operation", ""));
    }
}
