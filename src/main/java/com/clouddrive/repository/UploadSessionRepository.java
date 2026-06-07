package com.clouddrive.repository;

import com.clouddrive.domain.entity.UploadSession;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UploadSessionRepository extends JpaRepository<UploadSession, UUID> {

    Optional<UploadSession> findByIdAndOwnerId(UUID id, UUID ownerId);
}
