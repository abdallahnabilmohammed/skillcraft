package com.skillcraft.media;

import java.io.InputStream;
import org.springframework.core.io.Resource;

public interface FileStorageProvider {

    StorageProviderType getProviderType();

    void store(String storageKey, InputStream content);

    Resource loadAsResource(String storageKey);

    void deleteQuietly(String storageKey);
}
