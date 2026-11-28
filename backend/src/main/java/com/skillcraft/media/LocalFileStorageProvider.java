package com.skillcraft.media;

import com.skillcraft.exception.DomainExceptions;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

@Component
public class LocalFileStorageProvider implements FileStorageProvider {

    private static final Logger log = LoggerFactory.getLogger(LocalFileStorageProvider.class);

    private final Path rootPath;

    public LocalFileStorageProvider(@Value("${skillcraft.storage.local-root:./storage}") String localRoot) {
        this.rootPath = Path.of(localRoot).toAbsolutePath().normalize();
    }

    @Override
    public StorageProviderType getProviderType() {
        return StorageProviderType.LOCAL;
    }

    @Override
    public void store(String storageKey, InputStream content) {
        Path destination = resolveSafePath(storageKey);
        try {
            Files.createDirectories(destination.getParent());
            Files.copy(content, destination, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to persist uploaded file to local storage.", ex);
        }
    }

    @Override
    public Resource loadAsResource(String storageKey) {
        Path path = resolveSafePath(storageKey);
        if (!Files.exists(path) || !Files.isReadable(path)) {
            throw DomainExceptions.notFound("MEDIA_NOT_FOUND", "Requested media file was not found.");
        }
        return new FileSystemResource(path);
    }

    @Override
    public void deleteQuietly(String storageKey) {
        try {
            Files.deleteIfExists(resolveSafePath(storageKey));
        } catch (IOException ex) {
            log.warn("Could not delete orphaned file {}: {}", storageKey, ex.getMessage());
        }
    }

    private Path resolveSafePath(String storageKey) {
        Path resolved = rootPath.resolve(storageKey).normalize();
        if (!resolved.startsWith(rootPath)) {
            throw DomainExceptions.badRequest("INVALID_STORAGE_KEY", "Invalid media storage path.");
        }
        return resolved;
    }
}
