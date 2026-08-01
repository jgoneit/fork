package io.github.jgoneit.fork.places;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

class RegisterPlaceCommandTest {

    @Test
    void normalizesTextAndAcceptsACompleteCoordinatePair() {
        RegisterPlaceCommand command = new RegisterPlaceCommand(
                "  Gyeongbokgung Palace  ",
                "  161 Sajik-ro  ",
                new BigDecimal("37.579617"),
                new BigDecimal("126.977041")
        );

        assertThat(command.name()).isEqualTo("Gyeongbokgung Palace");
        assertThat(command.address()).isEqualTo("161 Sajik-ro");
        assertThat(command.latitude()).hasScaleOf(6);
        assertThat(command.longitude()).hasScaleOf(6);
    }

    @Test
    void treatsBlankOptionalAddressAsAbsent() {
        RegisterPlaceCommand command = new RegisterPlaceCommand("Palace", "  ", null, null);

        assertThat(command.address()).isNull();
    }

    @Test
    void rejectsAnIncompleteCoordinatePair() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new RegisterPlaceCommand(
                        "Palace",
                        null,
                        new BigDecimal("37.5"),
                        null
                ))
                .withMessageContaining("both");
    }

    @Test
    void rejectsCoordinatesOutsideTheirRanges() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new RegisterPlaceCommand(
                        "Palace",
                        null,
                        new BigDecimal("90.000001"),
                        new BigDecimal("0")
                ))
                .withMessageContaining("latitude");

        assertThatIllegalArgumentException()
                .isThrownBy(() -> new RegisterPlaceCommand(
                        "Palace",
                        null,
                        new BigDecimal("0"),
                        new BigDecimal("-180.000001")
                ))
                .withMessageContaining("longitude");
    }

    @Test
    void rejectsCoordinatePrecisionThatTheDatabaseCannotPreserve() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new RegisterPlaceCommand(
                        "Palace",
                        null,
                        new BigDecimal("37.1234567"),
                        new BigDecimal("126.977041")
                ))
                .withMessageContaining("6 decimal places");
    }
}
