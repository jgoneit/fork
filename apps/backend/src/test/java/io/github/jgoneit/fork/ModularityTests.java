package io.github.jgoneit.fork;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

import static org.assertj.core.api.Assertions.assertThat;

class ModularityTests {

    private final ApplicationModules modules = ApplicationModules.of(ForkApplication.class);

    @Test
    void verifiesModuleBoundaries() {
        modules.verify();
    }

    @Test
    void discoversOnlyPlanningAndPlaces() {
        assertThat(modules.stream()
                .map(module -> module.getIdentifier().toString()))
                .containsExactlyInAnyOrder("planning", "places");
    }
}
