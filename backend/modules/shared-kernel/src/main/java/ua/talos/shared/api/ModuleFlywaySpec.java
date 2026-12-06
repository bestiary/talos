package ua.talos.shared.api;

/**
 * Declares an isolated PostgreSQL schema and Flyway migration classpath location owned by a single module.
 */
public record ModuleFlywaySpec(
        String moduleName,
        String schema,
        String location,
        int order
) implements Comparable<ModuleFlywaySpec> {

    @Override
    public int compareTo(ModuleFlywaySpec other) {
        int cmp = Integer.compare(this.order, other.order);
        return cmp != 0 ? cmp : this.moduleName.compareTo(other.moduleName);
    }
}
