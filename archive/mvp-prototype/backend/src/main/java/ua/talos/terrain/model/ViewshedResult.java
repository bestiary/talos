package ua.talos.terrain.model;

public record ViewshedResult(
        double originX,
        double originY,
        double observerHeightM,
        double maxRangeM,
        int sampleGridW,
        int sampleGridH,
        double minX,
        double minY,
        double stepM,
        int[] visibility // 0 = blocked, 1 = partial foliage, 2 = clear
) {}
