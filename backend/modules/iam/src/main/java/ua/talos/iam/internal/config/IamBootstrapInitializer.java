package ua.talos.iam.internal.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import ua.talos.iam.api.RoleCode;
import ua.talos.iam.internal.persistence.ClassroomSeatEntity;
import ua.talos.iam.internal.persistence.ClassroomSeatRepository;
import ua.talos.iam.internal.persistence.UserEntity;
import ua.talos.iam.internal.persistence.UserRepository;

import java.time.Instant;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Idempotently seeds initial local classroom accounts on first launch and binds default seat owners.
 */
@Component
public class IamBootstrapInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(IamBootstrapInitializer.class);

    private final UserRepository userRepository;
    private final ClassroomSeatRepository seatRepository;
    private final PasswordEncoder passwordEncoder;

    public IamBootstrapInitializer(
            UserRepository userRepository,
            ClassroomSeatRepository seatRepository,
            PasswordEncoder passwordEncoder
    ) {
        this.userRepository = userRepository;
        this.seatRepository = seatRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        Instant now = Instant.now();
        Map<RoleCode, UserEntity> defaultUsersByRole = new EnumMap<>(RoleCode.class);

        List<SeedUserSpec> specs = List.of(
                new SeedUserSpec(UUID.fromString("00000000-0000-4000-8000-000000000001"), "admin", "Адміністратор TALOS", "talos-admin", RoleCode.ADMIN),
                new SeedUserSpec(UUID.fromString("00000000-0000-4000-8000-000000000002"), "excon", "Керівник навчань (EXCON)", "talos-excon", RoleCode.EXCON),
                new SeedUserSpec(UUID.fromString("00000000-0000-4000-8000-000000000003"), "blue", "Командир Синіх", "talos-blue", RoleCode.BLUE_COMMANDER),
                new SeedUserSpec(UUID.fromString("00000000-0000-4000-8000-000000000004"), "red", "Командир Червоних", "talos-red", RoleCode.RED_COMMANDER),
                new SeedUserSpec(UUID.fromString("00000000-0000-4000-8000-000000000005"), "operator", "Оператор підрозділу", "talos-operator", RoleCode.SUB_UNIT_OPERATOR),
                new SeedUserSpec(UUID.fromString("00000000-0000-4000-8000-000000000006"), "observer", "Спостерігач класу", "talos-observer", RoleCode.OBSERVER)
        );

        int createdCount = 0;
        for (SeedUserSpec spec : specs) {
            UserEntity user = userRepository.findByUsernameIgnoreCase(spec.username())
                    .orElseGet(() -> userRepository.save(new UserEntity(
                            spec.id(),
                            spec.username(),
                            spec.displayName(),
                            passwordEncoder.encode(spec.rawPassword()),
                            spec.role(),
                            true,
                            now
                    )));
            if (user.getCreatedAt().equals(now)) {
                createdCount++;
            }
            defaultUsersByRole.put(spec.role(), user);
        }

        List<ClassroomSeatEntity> seats = seatRepository.findAllByOrderBySeatNumberAsc();
        int linkedSeats = 0;
        for (ClassroomSeatEntity seat : seats) {
            if (seat.getAssignedUser() == null) {
                UserEntity defaultOwner = defaultUsersByRole.get(seat.getDefaultRoleCode());
                if (defaultOwner != null) {
                    seat.setAssignedUser(defaultOwner);
                    seat.setUpdatedAt(now);
                    linkedSeats++;
                }
            }
        }
        if (linkedSeats > 0) {
            seatRepository.saveAll(seats);
        }

        if (createdCount > 0 || linkedSeats > 0) {
            log.info("IAM bootstrap initialized {} default users and linked {} classroom seats", createdCount, linkedSeats);
        }
    }

    private record SeedUserSpec(UUID id, String username, String displayName, String rawPassword, RoleCode role) {
    }
}
