package ua.talos.assets.internal.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import ua.talos.shared.api.ModuleFlywaySpec;

@Configuration
public class AssetsModuleConfig {

    @Bean
    ModuleFlywaySpec assetsFlywaySpec() {
        return new ModuleFlywaySpec("assets", "assets", "classpath:db/migration/assets", 30);
    }
}
