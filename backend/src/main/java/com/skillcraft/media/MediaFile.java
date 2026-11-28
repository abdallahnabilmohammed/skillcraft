package com.skillcraft.media;

import com.skillcraft.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "media_files", schema = "dbo")
public class MediaFile {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "public_id", nullable = false, unique = true)
    private UUID publicId;

    @Enumerated(EnumType.STRING)
    @Column(name = "storage_provider", nullable = false, length = 30)
    private StorageProviderType storageProvider;

    @Column(name = "storage_key", nullable = false, length = 500, unique = true)
    private String storageKey;

    @Enumerated(EnumType.STRING)
    @Column(name = "media_category", nullable = false, length = 30)
    private MediaCategory mediaCategory;

    @Column(name = "original_filename", nullable = false, length = 255)
    private String originalFilename;

    @Column(name = "mime_type", nullable = false, length = 100)
    private String mimeType;

    @Column(name = "file_extension", nullable = false, length = 15)
    private String fileExtension;

    @Column(name = "size_bytes", nullable = false)
    private long sizeBytes;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "sha256_checksum", nullable = false, length = 64, columnDefinition = "CHAR(64)")
    private String sha256Checksum;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "uploaded_by_user_id", nullable = false)
    private User uploadedBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected MediaFile() {
    }

    public MediaFile(
            UUID publicId,
            StorageProviderType storageProvider,
            String storageKey,
            MediaCategory mediaCategory,
            String originalFilename,
            String mimeType,
            String fileExtension,
            long sizeBytes,
            String sha256Checksum,
            User uploadedBy,
            Instant createdAt
    ) {
        this.publicId = publicId;
        this.storageProvider = storageProvider;
        this.storageKey = storageKey;
        this.mediaCategory = mediaCategory;
        this.originalFilename = originalFilename;
        this.mimeType = mimeType;
        this.fileExtension = fileExtension;
        this.sizeBytes = sizeBytes;
        this.sha256Checksum = sha256Checksum;
        this.uploadedBy = uploadedBy;
        this.createdAt = createdAt;
    }

    public Long getId() { return id; }
    public UUID getPublicId() { return publicId; }
    public StorageProviderType getStorageProvider() { return storageProvider; }
    public String getStorageKey() { return storageKey; }
    public MediaCategory getMediaCategory() { return mediaCategory; }
    public String getOriginalFilename() { return originalFilename; }
    public String getMimeType() { return mimeType; }
    public String getFileExtension() { return fileExtension; }
    public long getSizeBytes() { return sizeBytes; }
    public String getSha256Checksum() { return sha256Checksum; }
    public User getUploadedBy() { return uploadedBy; }
    public Instant getCreatedAt() { return createdAt; }
}
