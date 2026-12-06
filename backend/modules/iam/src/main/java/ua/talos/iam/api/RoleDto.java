package ua.talos.iam.api;

import java.util.List;

public record RoleDto(
        RoleCode code,
        String nameUk,
        String nameEn,
        String descriptionUk,
        String descriptionEn,
        List<String> permissions
) {
}
