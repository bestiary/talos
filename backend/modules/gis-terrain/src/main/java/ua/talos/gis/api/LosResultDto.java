package ua.talos.gis.api;

import java.util.List;
import java.util.UUID;

public record LosResultDto(
        boolean visible,
        double distanceM,
        double earthCurvatureDropMaxM,
        LosBlockingReason blockingReason,
        LosBlockingPoint blockingPoint,
        UUID blockingObjectId,
        String blockingObjectName,
        List<LosProfileSample> profile
) {
    public LosResultDto {
        blockingReason = blockingReason == null ? LosBlockingReason.NONE : blockingReason;
        profile = profile == null ? List.of() : List.copyOf(profile);
    }
}
