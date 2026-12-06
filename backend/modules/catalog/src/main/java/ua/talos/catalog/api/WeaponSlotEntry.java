package ua.talos.catalog.api;

import java.util.List;
import java.util.UUID;

public record WeaponSlotEntry(
        UUID weaponId,
        String mountLabel,
        List<AmmoLoadoutEntry> ammoLoadout
) {
    public WeaponSlotEntry {
        ammoLoadout = ammoLoadout == null ? List.of() : List.copyOf(ammoLoadout);
    }
}
