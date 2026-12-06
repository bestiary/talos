package ua.talos.iam.internal.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import ua.talos.iam.api.ClassroomSeatDto;
import ua.talos.iam.api.ClassroomSettingsDto;
import ua.talos.iam.api.RoleCode;
import ua.talos.iam.api.RoleDto;
import ua.talos.iam.api.UserSummaryDto;
import ua.talos.iam.internal.security.TalosPrincipal;
import ua.talos.iam.internal.service.IamManagementService;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/iam")
public class IamAdminController {

    private final IamManagementService managementService;

    public IamAdminController(IamManagementService managementService) {
        this.managementService = managementService;
    }

    @GetMapping("/roles")
    public List<RoleDto> listRoles() {
        return managementService.listRoles();
    }

    @GetMapping("/users")
    @PreAuthorize("hasAnyRole('ADMIN', 'EXCON')")
    public List<UserSummaryDto> listUsers() {
        return managementService.listUsers();
    }

    @PostMapping("/users")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    public UserSummaryDto createUser(
            @Valid @RequestBody CreateUserRequest request,
            HttpServletRequest servletRequest
    ) {
        return managementService.createUser(
                request.username(),
                request.displayName(),
                request.password(),
                request.role(),
                servletRequest.getRemoteAddr()
        );
    }

    @PatchMapping("/users/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public UserSummaryDto updateUser(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateUserRequest request,
            @AuthenticationPrincipal TalosPrincipal principal,
            HttpServletRequest servletRequest
    ) {
        return managementService.updateUser(
                id,
                request.displayName(),
                request.role(),
                request.active(),
                request.newPassword(),
                principal.actor(),
                servletRequest.getRemoteAddr()
        );
    }

    @GetMapping("/seats")
    public List<ClassroomSeatDto> listSeats() {
        return managementService.listSeats();
    }

    @PatchMapping("/seats/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'EXCON')")
    public ClassroomSeatDto updateSeat(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateSeatRequest request,
            HttpServletRequest servletRequest
    ) {
        return managementService.updateSeat(
                id,
                request.label(),
                request.defaultRole(),
                request.assignedUserId(),
                Boolean.TRUE.equals(request.clearAssignedUser()),
                request.assignedOobNodeRef(),
                request.quickLoginEnabled(),
                request.locked(),
                servletRequest.getRemoteAddr()
        );
    }

    @PostMapping("/seats/{id}/kick")
    @PreAuthorize("hasAnyRole('ADMIN', 'EXCON')")
    public Map<String, Object> kickSeat(
            @PathVariable UUID id,
            HttpServletRequest servletRequest
    ) {
        int revoked = managementService.kickSeatSessions(id, servletRequest.getRemoteAddr());
        return Map.of("revokedSessions", revoked);
    }

    @GetMapping("/settings")
    @PreAuthorize("hasAnyRole('ADMIN', 'EXCON')")
    public ClassroomSettingsDto getSettings() {
        return managementService.getSettings();
    }

    @PutMapping("/settings")
    @PreAuthorize("hasRole('ADMIN')")
    public ClassroomSettingsDto updateSettings(
            @Valid @RequestBody UpdateSettingsRequest request,
            HttpServletRequest servletRequest
    ) {
        return managementService.updateSettings(
                request.classroomName(),
                request.quickSeatLoginEnabled(),
                request.maxSeats(),
                servletRequest.getRemoteAddr()
        );
    }

    @GetMapping("/audit")
    @PreAuthorize("hasAnyRole('ADMIN', 'EXCON')")
    public IamManagementService.AuditPageView auditLog(
            @RequestParam(required = false) String action,
            @RequestParam(required = false) String username,
            @RequestParam(required = false) RoleCode role,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size
    ) {
        return managementService.searchAudit(action, username, role, page, size);
    }

    public record CreateUserRequest(
            @NotBlank @Size(min = 3, max = 64) String username,
            @NotBlank @Size(max = 128) String displayName,
            @NotBlank @Size(min = 6, max = 128) String password,
            @NotNull RoleCode role
    ) {
    }

    public record UpdateUserRequest(
            @Size(max = 128) String displayName,
            RoleCode role,
            Boolean active,
            @Size(min = 6, max = 128) String newPassword
    ) {
    }

    public record UpdateSeatRequest(
            @Size(max = 128) String label,
            RoleCode defaultRole,
            UUID assignedUserId,
            Boolean clearAssignedUser,
            @Size(max = 128) String assignedOobNodeRef,
            Boolean quickLoginEnabled,
            Boolean locked
    ) {
    }

    public record UpdateSettingsRequest(
            @Size(max = 128) String classroomName,
            Boolean quickSeatLoginEnabled,
            @Min(1) @Max(100) Integer maxSeats
    ) {
    }
}
