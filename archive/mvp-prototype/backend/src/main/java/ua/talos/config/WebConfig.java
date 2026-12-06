package ua.talos.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import jakarta.annotation.PostConstruct;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    @Value("${talos.data-dir:../data}")
    private String dataDir;

    @PostConstruct
    public void ensureDataDirectories() throws IOException {
        Path root = Path.of(dataDir).toAbsolutePath().normalize();
        Files.createDirectories(root.resolve("catalog"));
        Files.createDirectories(root.resolve("maps"));
        Files.createDirectories(root.resolve("scenarios"));
        Files.createDirectories(root.resolve("aar"));
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/api/**")
                .allowedOriginPatterns("*")
                .allowedMethods("GET", "POST", "PUT", "DELETE", "PATCH", "OPTIONS")
                .allowedHeaders("*");
    }
}
