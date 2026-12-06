package ua.talos.bootstrap;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ua.talos.iam.api.IamQueryService;

import java.time.Instant;
import java.util.List;

@RestController
@RequestMapping("/api/v1/system")
public class SystemHealthController {

    private final JdbcTemplate jdbcTemplate;
    private final IamQueryService iamQueryService;

    public SystemHealthController(JdbcTemplate jdbcTemplate, IamQueryService iamQueryService) {
        this.jdbcTemplate = jdbcTemplate;
        this.iamQueryService = iamQueryService;
    }

    @GetMapping("/health")
    public SystemHealthResponse health() {
        String postgresVersion = querySingle("SELECT current_setting('server_version')", "unknown");
        String postgisVersion = querySingle("SELECT PostGIS_Lib_Version()", "unavailable");

        return new SystemHealthResponse(
                "TALOS",
                "0.4.0-phase4",
                "OK",
                "LAN_LOCAL",
                Instant.now(),
                postgresVersion,
                postgisVersion,
                iamQueryService.countActiveSeats(),
                iamQueryService.countTotalSeats(),
                List.of("shared-kernel", "iam", "symbology", "assets", "catalog", "gis-terrain")
        );
    }

    private String querySingle(String sql, String fallback) {
        try {
            String value = jdbcTemplate.queryForObject(sql, String.class);
            return value != null ? value : fallback;
        } catch (Exception ex) {
            return fallback;
        }
    }

    public record SystemHealthResponse(
            String product,
            String version,
            String status,
            String networkMode,
            Instant serverTime,
            String postgresVersion,
            String postgisVersion,
            long activeSeats,
            long totalSeats,
            List<String> loadedModules
    ) {
    }
}
