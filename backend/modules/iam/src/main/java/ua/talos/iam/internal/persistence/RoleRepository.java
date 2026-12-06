package ua.talos.iam.internal.persistence;

import org.springframework.data.jpa.repository.JpaRepository;
import ua.talos.iam.api.RoleCode;

public interface RoleRepository extends JpaRepository<RoleEntity, RoleCode> {
}
