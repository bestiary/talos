package ua.talos.assets.api;

/**
 * Axis-aligned 3D collision & ballistic hitbox dimensions (in meters, local Y-up coordinates).
 */
public record HitboxSpec(
        double width,
        double length,
        double height,
        double centerY
) {
    public static HitboxSpec defaultSpec() {
        return new HitboxSpec(2.0, 4.0, 2.0, 1.0);
    }
}
