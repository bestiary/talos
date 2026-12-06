package ua.talos.symbology.internal.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import ua.talos.shared.api.ModuleFlywaySpec;

@Configuration
public class SymbologyModuleConfig {

    @Bean
    ModuleFlywaySpec symbologyFlywaySpec() {
        return new ModuleFlywaySpec("symbology", "symbology", "classpath:db/migration/symbology", 20);
    }
}
