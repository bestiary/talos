package ua.talos.gis.internal.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import ua.talos.shared.api.ModuleFlywaySpec;

@Configuration
public class GisModuleConfig {

    @Bean
    ModuleFlywaySpec gisFlywaySpec() {
        return new ModuleFlywaySpec("gis-terrain", "gis", "classpath:db/migration/gis", 50);
    }
}
