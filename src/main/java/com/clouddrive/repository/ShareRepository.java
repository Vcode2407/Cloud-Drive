package com.clouddrive.repository;

import com.clouddrive.domain.entity.Share;
import com.clouddrive.domain.enums.PermissionType;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ShareRepository extends JpaRepository<Share, UUID> {

    Optional<Share> findByToken(String token);

    boolean existsByFileIdAndSharedWithUserIdAndPermissionAndExpiryDateAfter(
            UUID fileId,
            UUID sharedWithUserId,
            PermissionType permission,
            Instant now
    );

    void deleteByFileId(UUID fileId);
}
