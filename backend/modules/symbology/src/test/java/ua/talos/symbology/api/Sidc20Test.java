package ua.talos.symbology.api;

import org.junit.jupiter.api.Test;
import ua.talos.shared.api.ValidationException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class Sidc20Test {

    @Test
    void parsesValidApp6dMechanizedInfantryBattalion() {
        Sidc20 parsed = Sidc20.parse("10031000161211020000");
        assertThat(parsed.version()).isEqualTo("10");
        assertThat(parsed.context()).isEqualTo("0");
        assertThat(parsed.standardIdentity()).isEqualTo("3");
        assertThat(parsed.symbolSet()).isEqualTo("10");
        assertThat(parsed.status()).isEqualTo("0");
        assertThat(parsed.hqtfd()).isEqualTo("0");
        assertThat(parsed.amplifier()).isEqualTo("16");
        assertThat(parsed.mainIconCode()).isEqualTo("121102");
        assertThat(parsed.modifierOne()).isEqualTo("00");
        assertThat(parsed.modifierTwo()).isEqualTo("00");
    }

    @Test
    void rejectsMalformedOrOutOfSpecSidc() {
        assertThatThrownBy(() -> Sidc20.parse("10031000"))
                .isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> Sidc20.parse("10091000161211020000"))
                .isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> Sidc20.parse("10039900161211020000"))
                .isInstanceOf(ValidationException.class);
    }
}
