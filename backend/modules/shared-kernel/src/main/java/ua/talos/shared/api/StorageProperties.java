package ua.talos.shared.api;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.nio.file.Path;

@ConfigurationProperties(prefix = "talos.storage")
public record StorageProperties(Path rootDir) {

    public StorageProperties {
        if (rootDir == null) {
            rootDir = Path.of("./storage").toAbsolutePath().normalize();
        }
    }

    public Path assetsDir() {
        return rootDir.resolve("assets");
    }

    public Path gisCacheDir() {
        return rootDir.resolve("gis-cache");
    }

    public Path mapsDir() {
        return rootDir.resolve("maps");
    }

    public Path aarDir() {
        return rootDir.resolve("aar");
    }

    public Path backupsDir() {
        return rootDir.resolve("backups");
    }
}
