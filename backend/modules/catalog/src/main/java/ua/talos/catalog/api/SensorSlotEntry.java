package ua.talos.catalog.api;

import java.util.UUID;

public record SensorSlotEntry(
        UUID sensorId,
        String mountLabel
) {
}
