package ua.talos.shared.api;

import java.time.Instant;
import java.util.Map;

/**
 * Standardized JSON error payload returned by all REST endpoints.
 */
public record ApiError(
        Instant timestamp,
        int status,
        String code,
        String message,
        String path,
        Map<String, String> fieldErrors
) {
    public static ApiError of(int status, String code, String message, String path) {
        return new ApiError(Instant.now(), status, code, message, path, Map.of());
    }
}
