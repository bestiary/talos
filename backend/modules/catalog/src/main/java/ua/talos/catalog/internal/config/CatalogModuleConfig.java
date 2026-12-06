package ua.talos.catalog.internal.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import ua.talos.shared.api.ModuleFlywaySpec;

@Configuration
public class CatalogModuleConfig {

    @Bean
    ModuleFlywaySpec catalogFlywaySpec() {
        return new ModuleFlywaySpec("catalog", "catalog", "classpath:db/migration/catalog", 40);
    }
}
