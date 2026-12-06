package ua.talos.iam.internal.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ua.talos.iam.api.ActorContext;
import ua.talos.iam.api.IamQueryService;
import ua.talos.iam.api.RoleCode;
import ua.talos.iam.internal.security.TalosPrincipal;
import ua.talos.iam.internal.service.IamAuthService;

import java.time.Instant;

@RestController
@RequestMapping("/api/v1/iam/auth")
public class AuthController {

    private final IamAuthService authService;
    private final IamQueryService queryService;

    public AuthController(IamAuthService authService, IamQueryService queryService) {
        this.authService = authService;
        this.queryService = queryService;
    }

    @GetMapping("/config")
    public IamAuthService.AuthConfigView authConfig() {
        return authService.getAuthConfig();
    }

    @PostMapping("/login")
    public IamAuthService.AuthSessionResult login(
            @Valid @RequestBody LoginRequest request,
            HttpServletRequest servletRequest
    ) {
        return authService.loginWithPassword(
                request.username(),
                request.password(),
                request.seatCode(),
                servletRequest.getRemoteAddr(),
                servletRequest.getHeader("User-Agent")
        );
    }

    @PostMapping("/quick-seat")
    public IamAuthService.AuthSessionResult quickSeatLogin(
            @Valid @RequestBody QuickSeatRequest request,
            HttpServletRequest servletRequest
    ) {
        return authService.loginQuickSeat(
                request.seatCode(),
                servletRequest.getRemoteAddr(),
                servletRequest.getHeader("User-Agent")
        );
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(
            @AuthenticationPrincipal TalosPrincipal principal,
            HttpServletRequest servletRequest
    ) {
        authService.logout(principal.actor(), servletRequest.getRemoteAddr());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/me")
    public SessionInfoResponse me(@AuthenticationPrincipal TalosPrincipal principal) {
        return new SessionInfoResponse(
                principal.actor(),
                Instant.now(),
                queryService.countActiveSeats(),
                queryService.countTotalSeats()
        );
    }

    @PostMapping("/heartbeat")
    public IamAuthService.HeartbeatResult heartbeat(
            @AuthenticationPrincipal TalosPrincipal principal,
            HttpServletRequest servletRequest
    ) {
        return authService.heartbeat(principal.actor(), servletRequest.getRemoteAddr());
    }

    @PostMapping("/switch-role")
    public ActorContext switchRole(
            @AuthenticationPrincipal TalosPrincipal principal,
            @Valid @RequestBody SwitchRoleRequest request,
            HttpServletRequest servletRequest
    ) {
        return authService.switchPreviewRole(principal.actor(), request.targetRole(), servletRequest.getRemoteAddr());
    }

    public record LoginRequest(
            @NotBlank @Size(max = 64) String username,
            @NotBlank @Size(max = 128) String password,
            @Size(max = 32) String seatCode
    ) {
    }

    public record QuickSeatRequest(
            @NotBlank @Size(max = 32) String seatCode
    ) {
    }

    public record SwitchRoleRequest(
            @NotNull RoleCode targetRole
    ) {
    }

    public record SessionInfoResponse(
            ActorContext actor,
            Instant serverTime,
            long activeSeats,
            long totalSeats
    ) {
    }
}
