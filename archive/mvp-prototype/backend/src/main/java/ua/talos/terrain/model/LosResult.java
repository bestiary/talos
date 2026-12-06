package ua.talos.terrain.model;

public record LosResult(
        boolean visible,
        double distanceM,
        double foliageAccumulatedM,
        double blockedX,
        double blockedY,
        String blockedReason
) {}
