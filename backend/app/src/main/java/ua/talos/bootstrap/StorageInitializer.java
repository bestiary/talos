package ua.talos.bootstrap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import ua.talos.shared.api.StorageProperties;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

@Component
public class StorageInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(StorageInitializer.class);

    private final StorageProperties storageProperties;

    public StorageInitializer(StorageProperties storageProperties) {
        this.storageProperties = storageProperties;
    }

    @Override
    public void run(ApplicationArguments args) throws IOException {
        List<Path> dirs = List.of(
                storageProperties.rootDir(),
                storageProperties.assetsDir(),
                storageProperties.gisCacheDir(),
                storageProperties.mapsDir(),
                storageProperties.aarDir(),
                storageProperties.backupsDir()
        );
        for (Path dir : dirs) {
            Files.createDirectories(dir);
        }
        log.info("TALOS local storage initialized at {}", storageProperties.rootDir().toAbsolutePath().normalize());
    }
}
