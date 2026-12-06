package ua.talos;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import ua.talos.shared.api.StorageProperties;

@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
@EnableConfigurationProperties(StorageProperties.class)
public class TalosApplication {

    public static void main(String[] args) {
        SpringApplication.run(TalosApplication.class, args);
    }
}
