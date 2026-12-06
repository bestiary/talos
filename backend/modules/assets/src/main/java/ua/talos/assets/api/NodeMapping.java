package ua.talos.assets.api;

import java.util.List;

/**
 * Maps semantic 3D rig/anchor roles to actual node names inside a .glb/.gltf scene graph.
 */
public record NodeMapping(
        String turretNode,
        String barrelNode,
        List<String> rotorNodes,
        String muzzlePoint,
        String opticsPoint
) {
    public NodeMapping {
        rotorNodes = rotorNodes == null ? List.of() : List.copyOf(rotorNodes);
    }

    public static NodeMapping empty() {
        return new NodeMapping(null, null, List.of(), null, null);
    }
}
