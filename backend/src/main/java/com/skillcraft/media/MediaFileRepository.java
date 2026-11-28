package com.skillcraft.media;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MediaFileRepository extends JpaRepository<MediaFile, Long> {

    @EntityGraph(attributePaths = {"uploadedBy"})
    Optional<MediaFile> findWithUploaderByPublicId(UUID publicId);
}
