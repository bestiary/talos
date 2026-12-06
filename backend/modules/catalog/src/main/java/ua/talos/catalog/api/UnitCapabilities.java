package ua.talos.catalog.api;

public record UnitCapabilities(
        int troopCapacity,
        double cargoAmmoKg,
        double cargoFuelL,
        int medevacSlots,
        boolean canLayMines,
        boolean canClearMines,
        boolean canInspectDrg,
        boolean canDetain,
        boolean canDeploySensors,
        boolean canTrackFootprints,
        boolean civilianDisguiseCapable
) {
    public static UnitCapabilities empty() {
        return new UnitCapabilities(0, 0.0, 0.0, 0, false, false, false, false, false, false, false);
    }
}
