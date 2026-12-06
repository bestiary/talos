package ua.talos.shared.api;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

class GeoPointTest {

    @Test
    void calculatesDistanceBetweenKyivAndLviv() {
        GeoPoint kyiv = GeoPoint.of(50.4501, 30.5234);
        GeoPoint lviv = GeoPoint.of(49.8397, 24.0297);

        double distanceKm = kyiv.horizontalDistanceMetersTo(lviv) / 1000.0;
        assertThat(distanceKm).isCloseTo(468.5, within(3.0));
    }

    @Test
    void rejectsOutOfRangeCoordinates() {
        assertThatThrownBy(() -> GeoPoint.of(95.0, 30.0))
                .isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> GeoPoint.of(50.0, 185.0))
                .isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> new GeoPoint(50.0, 30.0, Double.NaN))
                .isInstanceOf(ValidationException.class);
    }
}
