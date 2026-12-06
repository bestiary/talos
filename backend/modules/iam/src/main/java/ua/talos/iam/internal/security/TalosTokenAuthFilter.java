package ua.talos.iam.internal.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import ua.talos.iam.api.ActorContext;
import ua.talos.iam.api.SeatStatus;
import ua.talos.iam.internal.persistence.ClassroomSeatEntity;
import ua.talos.iam.internal.persistence.UserEntity;
import ua.talos.iam.internal.persistence.UserSessionEntity;
import ua.talos.iam.internal.persistence.UserSessionRepository;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

@Component
public class TalosTokenAuthFilter extends OncePerRequestFilter {

    private static final String BEARER_PREFIX = "Bearer ";
    private static final Duration LAST_SEEN_TOUCH_INTERVAL = Duration.ofSeconds(30);

    private final UserSessionRepository sessionRepository;
    private final TokenHasher tokenHasher;

    public TalosTokenAuthFilter(UserSessionRepository sessionRepository, TokenHasher tokenHasher) {
        this.sessionRepository = sessionRepository;
        this.tokenHasher = tokenHasher;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header != null && header.startsWith(BEARER_PREFIX)) {
            String rawToken = header.substring(BEARER_PREFIX.length()).trim();
            if (!rawToken.isEmpty()) {
                authenticateToken(rawToken);
            }
        }
        filterChain.doFilter(request, response);
    }

    private void authenticateToken(String rawToken) {
        Instant now = Instant.now();
        String tokenHash = tokenHasher.sha256Hex(rawToken);
        Optional<UserSessionEntity> sessionOpt = sessionRepository
                .findByTokenHashAndRevokedFalseAndExpiresAtAfter(tokenHash, now);

        if (sessionOpt.isEmpty()) {
            return;
        }

        UserSessionEntity session = sessionOpt.get();
        UserEntity user = session.getUser();
        if (!user.isActive()) {
            return;
        }

        ClassroomSeatEntity seat = session.getSeat();
        if (seat != null && seat.getStatus() == SeatStatus.LOCKED) {
            return;
        }

        if (Duration.between(session.getLastSeenAt(), now).compareTo(LAST_SEEN_TOUCH_INTERVAL) > 0) {
            session.setLastSeenAt(now);
            sessionRepository.save(session);
        }

        ActorContext actor = new ActorContext(
                user.getId(),
                user.getUsername(),
                user.getDisplayName(),
                user.getRoleCode(),
                session.getActiveRoleCode(),
                seat != null ? seat.getId() : null,
                seat != null ? seat.getSeatCode() : null,
                seat != null ? seat.getLabel() : null,
                session.getId(),
                session.getActiveRoleCode().defaultPermissions()
        );

        TalosPrincipal principal = new TalosPrincipal(actor);
        UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                principal,
                null,
                principal.authorities()
        );
        SecurityContextHolder.getContext().setAuthentication(auth);
    }
}
