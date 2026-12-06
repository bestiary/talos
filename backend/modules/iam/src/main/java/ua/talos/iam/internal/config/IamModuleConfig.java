package ua.talos.iam.internal.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import ua.talos.shared.api.ModuleFlywaySpec;

@Configuration
public class IamModuleConfig {

    @Bean
    ModuleFlywaySpec iamFlywaySpec() {
        return new ModuleFlywaySpec("iam", "iam", "classpath:db/migration/iam", 10);
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(10);
    }
}
