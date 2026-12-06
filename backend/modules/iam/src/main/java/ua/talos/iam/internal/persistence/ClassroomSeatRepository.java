package ua.talos.iam.internal.persistence;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ClassroomSeatRepository extends JpaRepository<ClassroomSeatEntity, UUID> {

    @EntityGraph(attributePaths = {"assignedUser"})
    List<ClassroomSeatEntity> findAllByOrderBySeatNumberAsc();

    @EntityGraph(attributePaths = {"assignedUser"})
    Optional<ClassroomSeatEntity> findBySeatCodeIgnoreCase(String seatCode);

    @EntityGraph(attributePaths = {"assignedUser"})
    Optional<ClassroomSeatEntity> findWithUserById(UUID id);
}
