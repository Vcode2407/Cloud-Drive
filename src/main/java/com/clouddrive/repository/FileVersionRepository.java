package com.clouddrive.repository;

import com.clouddrive.domain.entity.FileVersion;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FileVersionRepository extends JpaRepository<FileVersion, UUID> {

    List<FileVersion> findByFileIdOrderByVersionNumberDesc(UUID fileId);

    Optional<FileVersion> findByFileIdAndVersionNumber(UUID fileId, int versionNumber);

    void deleteByFileId(UUID fileId);
}
