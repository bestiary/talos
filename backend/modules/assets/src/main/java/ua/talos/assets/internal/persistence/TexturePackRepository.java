package ua.talos.assets.internal.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface TexturePackRepository extends JpaRepository<TexturePackEntity, UUID> {

    List<TexturePackEntity> findAllByOrderByUpdatedAtDesc();
}
