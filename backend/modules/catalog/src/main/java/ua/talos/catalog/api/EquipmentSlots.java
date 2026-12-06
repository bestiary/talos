package ua.talos.catalog.api;

import java.util.List;
import java.util.UUID;

public record EquipmentSlots(
        List<WeaponSlotEntry> weapons,
        List<SensorSlotEntry> sensors,
        List<UUID> commsIds,
        List<UUID> ewIds
) {
    public EquipmentSlots {
        weapons = weapons == null ? List.of() : List.copyOf(weapons);
        sensors = sensors == null ? List.of() : List.copyOf(sensors);
        commsIds = commsIds == null ? List.of() : List.copyOf(commsIds);
        ewIds = ewIds == null ? List.of() : List.copyOf(ewIds);
    }

    public static EquipmentSlots empty() {
        return new EquipmentSlots(List.of(), List.of(), List.of(), List.of());
    }
}
