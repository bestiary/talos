package ua.talos.bootstrap;

import org.flywaydb.core.Flyway;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.boot.autoconfigure.orm.jpa.EntityManagerFactoryDependsOnPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import ua.talos.shared.api.ModuleFlywaySpec;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.Statement;
import java.util.List;

/**
 * Executes schema-isolated Flyway migrations for each registered backend module before JPA initializes.
 * Each module maintains its own flyway_schema_history table inside its private PostgreSQL schema.
 */
@Configuration
public class ModularFlywayConfiguration {

    private static final Logger log = LoggerFactory.getLogger(ModularFlywayConfiguration.class);

    @Bean("modularFlywayMigrator")
    InitializingBean modularFlywayMigrator(DataSource dataSource, List<ModuleFlywaySpec> moduleSpecs) {
        return () -> {
            ensurePostgisExtension(dataSource);

            List<ModuleFlywaySpec> ordered = moduleSpecs.stream().sorted().toList();
            for (ModuleFlywaySpec spec : ordered) {
                log.info("Running Flyway migrations for module '{}' in schema '{}' from {}",
                        spec.moduleName(), spec.schema(), spec.location());
                Flyway.configure()
                        .dataSource(dataSource)
                        .schemas(spec.schema())
                        .defaultSchema(spec.schema())
                        .createSchemas(true)
                        .locations(spec.location())
                        .baselineOnMigrate(false)
                        .validateOnMigrate(true)
                        .load()
                        .migrate();
            }
        };
    }

    @Bean
    static EntityManagerFactoryDependsOnPostProcessor entityManagerFactoryDependsOnModularFlyway() {
        return new EntityManagerFactoryDependsOnPostProcessor("modularFlywayMigrator");
    }

    private static void ensurePostgisExtension(DataSource dataSource) {
        try (Connection conn = dataSource.getConnection(); Statement stmt = conn.createStatement()) {
            stmt.execute("CREATE EXTENSION IF NOT EXISTS postgis");
        } catch (Exception ex) {
            log.warn("Could not auto-create PostGIS extension (may already exist or require superuser): {}", ex.getMessage());
        }
    }
}
