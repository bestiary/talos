package ua.talos.sim.model;

import java.util.List;

public record SimOrder(
        String type,           // NONE, MOVE, ATTACK_MOVE, ATTACK_TARGET, PATROL, OVERWATCH, FIRE_MISSION, UAV_ORBIT, FPV_STRIKE, SEARCH_AREA, INSPECT_TARGET, DETAIN_TARGET, HOLD
        Double targetX,
        Double targetY,
        String targetEntityId,
        String formation,      // COLUMN, LINE, WEDGE, ECHELON
        List<double[]> waypoints,
        boolean patrolLoop,
        String weaponId
) {
    public static SimOrder none() {
        return new SimOrder("NONE", null, null, null, "COLUMN", List.of(), false, null);
    }
}
