package ua.talos.iam.api;

import java.util.Optional;
import java.util.UUID;

/**
 * Public read-only query interface exposed by IAM to other TALOS modules.
 */
public interface IamQueryService {

    Optional<ActorContext> currentActor();

    Optional<UserSummaryDto> findUserById(UUID userId);

    Optional<ClassroomSeatDto> findSeatByCode(String seatCode);

    long countActiveSeats();

    long countTotalSeats();
}
