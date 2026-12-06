package ua.talos.catalog.api;

import java.util.UUID;

public record AmmoLoadoutEntry(
        UUID ammoId,
        int count
) {
}
