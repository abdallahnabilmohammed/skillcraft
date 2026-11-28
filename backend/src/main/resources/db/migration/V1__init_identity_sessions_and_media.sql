-- =============================================================================
-- V1: Identity, Profiles, Instructor Applications, Auth Sessions & Media Storage
-- Scope: 9 tables (Domain A: media_files; Domain B: users .. email_change_requests)
-- Baseline: SkillCraft Phase 3 Database Design (Revision 3 — Locked)
-- =============================================================================

-- 1. users (Core Identity)
CREATE TABLE dbo.users (
    id                      BIGINT IDENTITY(1,1)    NOT NULL,
    email                   NVARCHAR(255)           NOT NULL,
    email_normalized        NVARCHAR(255)           NOT NULL,
    password_hash           NVARCHAR(255)           NOT NULL,
    display_name            NVARCHAR(120)           NOT NULL,
    role                    NVARCHAR(20)            NOT NULL,
    email_verified          BIT                     NOT NULL CONSTRAINT DF_users_email_verified DEFAULT (0),
    email_verified_at       DATETIME2(3)            NULL,
    account_status          NVARCHAR(20)            NOT NULL CONSTRAINT DF_users_account_status DEFAULT (N'ACTIVE'),
    deactivated_at          DATETIME2(3)            NULL,
    deactivated_by_user_id  BIGINT                  NULL,
    failed_login_attempts   TINYINT                 NOT NULL CONSTRAINT DF_users_failed_login_attempts DEFAULT (0),
    locked_until            DATETIME2(3)            NULL,
    token_version           INT                     NOT NULL CONSTRAINT DF_users_token_version DEFAULT (0),
    version                 BIGINT                  NOT NULL CONSTRAINT DF_users_version DEFAULT (0),
    created_at              DATETIME2(3)            NOT NULL CONSTRAINT DF_users_created_at DEFAULT (SYSUTCDATETIME()),
    updated_at              DATETIME2(3)            NOT NULL CONSTRAINT DF_users_updated_at DEFAULT (SYSUTCDATETIME()),

    CONSTRAINT PK_users PRIMARY KEY CLUSTERED (id),
    CONSTRAINT UQ_users_email_normalized UNIQUE (email_normalized),
    CONSTRAINT FK_users_deactivated_by FOREIGN KEY (deactivated_by_user_id)
        REFERENCES dbo.users (id) ON DELETE NO ACTION ON UPDATE NO ACTION,
    CONSTRAINT CK_users_nonblank CHECK (
        LEN(LTRIM(RTRIM(email))) > 0
        AND LEN(LTRIM(RTRIM(email_normalized))) > 0
        AND LEN(LTRIM(RTRIM(password_hash))) > 0
        AND LEN(LTRIM(RTRIM(display_name))) > 0
    ),
    CONSTRAINT CK_users_role CHECK (role IN (N'STUDENT', N'INSTRUCTOR', N'ADMIN')),
    CONSTRAINT CK_users_account_status CHECK (
        (account_status = N'ACTIVE')
        OR (account_status = N'DEACTIVATED' AND deactivated_at IS NOT NULL)
    ),
    CONSTRAINT CK_users_email_verified_at CHECK (
        (email_verified = 0 AND email_verified_at IS NULL)
        OR (email_verified = 1 AND email_verified_at IS NOT NULL)
    ),
    CONSTRAINT CK_users_security_bounds CHECK (
        failed_login_attempts BETWEEN 0 AND 5
        AND token_version >= 0
    )
);

CREATE NONCLUSTERED INDEX IX_users_role_status ON dbo.users (role, account_status);
CREATE NONCLUSTERED INDEX IX_users_display_name ON dbo.users (display_name);
GO

-- 2. media_files (Central Platform Storage Registry Outside Web Root)
CREATE TABLE dbo.media_files (
    id                      BIGINT IDENTITY(1,1)    NOT NULL,
    public_id               UNIQUEIDENTIFIER        NOT NULL CONSTRAINT DF_media_files_public_id DEFAULT (NEWID()),
    storage_provider        NVARCHAR(30)            NOT NULL CONSTRAINT DF_media_files_storage_provider DEFAULT (N'LOCAL'),
    storage_key             NVARCHAR(500)           NOT NULL,
    media_category          NVARCHAR(30)            NOT NULL,
    original_filename       NVARCHAR(255)           NOT NULL,
    mime_type               NVARCHAR(100)           NOT NULL,
    file_extension          NVARCHAR(15)            NOT NULL,
    size_bytes              BIGINT                  NOT NULL,
    sha256_checksum         CHAR(64)                NOT NULL,
    uploaded_by_user_id     BIGINT                  NOT NULL,
    created_at              DATETIME2(3)            NOT NULL CONSTRAINT DF_media_files_created_at DEFAULT (SYSUTCDATETIME()),

    CONSTRAINT PK_media_files PRIMARY KEY CLUSTERED (id),
    CONSTRAINT UQ_media_files_public_id UNIQUE (public_id),
    CONSTRAINT UQ_media_files_storage_key UNIQUE (storage_key),
    CONSTRAINT FK_media_files_uploader FOREIGN KEY (uploaded_by_user_id)
        REFERENCES dbo.users (id) ON DELETE NO ACTION ON UPDATE NO ACTION,
    CONSTRAINT CK_media_files_storage_provider CHECK (
        storage_provider IN (N'LOCAL', N'S3', N'AZURE_BLOB')
    ),
    CONSTRAINT CK_media_files_nonblank CHECK (
        LEN(LTRIM(RTRIM(storage_key))) > 0
        AND LEN(LTRIM(RTRIM(original_filename))) > 0
        AND LEN(LTRIM(RTRIM(mime_type))) > 0
        AND LEN(sha256_checksum) = 64
    ),
    CONSTRAINT CK_media_files_category_limits CHECK (
        size_bytes > 0 AND (
            (media_category IN (N'PROFILE_IMAGE', N'COURSE_IMAGE')
                AND size_bytes <= 5242880
                AND file_extension IN (N'jpg', N'jpeg', N'png', N'webp'))
            OR (media_category = N'COURSE_VIDEO'
                AND size_bytes <= 524288000
                AND file_extension IN (N'mp4', N'webm'))
            OR (media_category = N'LEARNING_MATERIAL'
                AND size_bytes <= 26214400
                AND file_extension IN (N'pdf', N'docx', N'pptx', N'zip'))
        )
    )
);

CREATE NONCLUSTERED INDEX IX_media_files_uploader ON dbo.media_files (uploaded_by_user_id);
GO

-- 3. student_profiles (1:1 STUDENT extension — Numeric Levels 1..21, NULL pre-Level-1 per D8)
CREATE TABLE dbo.student_profiles (
    user_id                 BIGINT                  NOT NULL,
    avatar_media_id         BIGINT                  NULL,
    completed_courses_count INT                     NOT NULL CONSTRAINT DF_student_profiles_completed DEFAULT (0),
    profile_level           TINYINT                 NULL,
    cumulative_xp           BIGINT                  NOT NULL CONSTRAINT DF_student_profiles_xp DEFAULT (0),
    version                 BIGINT                  NOT NULL CONSTRAINT DF_student_profiles_version DEFAULT (0),
    updated_at              DATETIME2(3)            NOT NULL CONSTRAINT DF_student_profiles_updated_at DEFAULT (SYSUTCDATETIME()),

    CONSTRAINT PK_student_profiles PRIMARY KEY CLUSTERED (user_id),
    CONSTRAINT FK_student_profiles_user FOREIGN KEY (user_id)
        REFERENCES dbo.users (id) ON DELETE NO ACTION ON UPDATE NO ACTION,
    CONSTRAINT FK_student_profiles_avatar FOREIGN KEY (avatar_media_id)
        REFERENCES dbo.media_files (id) ON DELETE NO ACTION ON UPDATE NO ACTION,
    CONSTRAINT CK_student_profiles_nonneg CHECK (
        completed_courses_count >= 0 AND cumulative_xp >= 0
    ),
    CONSTRAINT CK_student_profiles_level_range CHECK (
        profile_level IS NULL OR profile_level BETWEEN 1 AND 21
    ),
    CONSTRAINT CK_student_profiles_level_consistency CHECK (
        (completed_courses_count = 0 AND profile_level IS NULL)
        OR (completed_courses_count > 0
            AND profile_level IS NOT NULL
            AND profile_level = CASE WHEN completed_courses_count > 21 THEN 21 ELSE completed_courses_count END)
    )
);
GO

-- 4. instructor_profiles (1:1 INSTRUCTOR extension per D5 & D6)
CREATE TABLE dbo.instructor_profiles (
    user_id                 BIGINT                  NOT NULL,
    avatar_media_id         BIGINT                  NULL,
    bio                     NVARCHAR(500)           NULL,
    approval_status         NVARCHAR(25)            NOT NULL CONSTRAINT DF_instructor_profiles_status DEFAULT (N'PENDING_VERIFICATION'),
    approved_at             DATETIME2(3)            NULL,
    version                 BIGINT                  NOT NULL CONSTRAINT DF_instructor_profiles_version DEFAULT (0),
    updated_at              DATETIME2(3)            NOT NULL CONSTRAINT DF_instructor_profiles_updated_at DEFAULT (SYSUTCDATETIME()),

    CONSTRAINT PK_instructor_profiles PRIMARY KEY CLUSTERED (user_id),
    CONSTRAINT FK_instructor_profiles_user FOREIGN KEY (user_id)
        REFERENCES dbo.users (id) ON DELETE NO ACTION ON UPDATE NO ACTION,
    CONSTRAINT FK_instructor_profiles_avatar FOREIGN KEY (avatar_media_id)
        REFERENCES dbo.media_files (id) ON DELETE NO ACTION ON UPDATE NO ACTION,
    CONSTRAINT CK_instructor_profiles_approval CHECK (
        (approval_status IN (N'PENDING_VERIFICATION', N'PENDING_APPROVAL', N'REJECTED') AND approved_at IS NULL)
        OR (approval_status = N'APPROVED' AND approved_at IS NOT NULL)
    )
);
GO

-- 5. instructor_applications (Historical applications & rejection reasons per D5)
CREATE TABLE dbo.instructor_applications (
    id                      BIGINT IDENTITY(1,1)    NOT NULL,
    instructor_user_id      BIGINT                  NOT NULL,
    status                  NVARCHAR(20)            NOT NULL CONSTRAINT DF_instructor_app_status DEFAULT (N'PENDING'),
    submitted_at            DATETIME2(3)            NOT NULL CONSTRAINT DF_instructor_app_submitted DEFAULT (SYSUTCDATETIME()),
    reviewed_by_admin_id    BIGINT                  NULL,
    reviewed_at             DATETIME2(3)            NULL,
    rejection_reason        NVARCHAR(1000)          NULL,

    CONSTRAINT PK_instructor_applications PRIMARY KEY CLUSTERED (id),
    CONSTRAINT FK_instructor_app_user FOREIGN KEY (instructor_user_id)
        REFERENCES dbo.users (id) ON DELETE NO ACTION ON UPDATE NO ACTION,
    CONSTRAINT FK_instructor_app_admin FOREIGN KEY (reviewed_by_admin_id)
        REFERENCES dbo.users (id) ON DELETE NO ACTION ON UPDATE NO ACTION,
    CONSTRAINT CK_instructor_app_state CHECK (
        (status = N'PENDING'
            AND reviewed_by_admin_id IS NULL
            AND reviewed_at IS NULL
            AND rejection_reason IS NULL)
        OR (status = N'APPROVED'
            AND reviewed_by_admin_id IS NOT NULL
            AND reviewed_at IS NOT NULL
            AND reviewed_at >= submitted_at
            AND rejection_reason IS NULL)
        OR (status = N'REJECTED'
            AND reviewed_by_admin_id IS NOT NULL
            AND reviewed_at IS NOT NULL
            AND reviewed_at >= submitted_at
            AND rejection_reason IS NOT NULL
            AND LEN(LTRIM(RTRIM(rejection_reason))) > 0)
    )
);

CREATE UNIQUE NONCLUSTERED INDEX UX_instructor_app_one_pending
    ON dbo.instructor_applications (instructor_user_id)
    WHERE status = N'PENDING';

CREATE UNIQUE NONCLUSTERED INDEX UX_instructor_app_one_approved
    ON dbo.instructor_applications (instructor_user_id)
    WHERE status = N'APPROVED';

CREATE NONCLUSTERED INDEX IX_instructor_app_queue
    ON dbo.instructor_applications (status, submitted_at ASC);
GO

-- 6. user_sessions (Server-side session state for D9)
CREATE TABLE dbo.user_sessions (
    id                      UNIQUEIDENTIFIER        NOT NULL CONSTRAINT DF_user_sessions_id DEFAULT (NEWID()),
    user_id                 BIGINT                  NOT NULL,
    token_family_id         UNIQUEIDENTIFIER        NOT NULL CONSTRAINT DF_user_sessions_family DEFAULT (NEWID()),
    created_at              DATETIME2(3)            NOT NULL CONSTRAINT DF_user_sessions_created DEFAULT (SYSUTCDATETIME()),
    last_activity_at        DATETIME2(3)            NOT NULL CONSTRAINT DF_user_sessions_activity DEFAULT (SYSUTCDATETIME()),
    idle_expires_at         DATETIME2(3)            NOT NULL,
    absolute_expires_at     DATETIME2(3)            NOT NULL,
    revoked_at              DATETIME2(3)            NULL,
    revocation_reason       NVARCHAR(40)            NULL,
    user_agent              NVARCHAR(300)           NULL,
    ip_address              NVARCHAR(45)            NULL,

    CONSTRAINT PK_user_sessions PRIMARY KEY CLUSTERED (id),
    CONSTRAINT UQ_user_sessions_family UNIQUE (token_family_id),
    CONSTRAINT FK_user_sessions_user FOREIGN KEY (user_id)
        REFERENCES dbo.users (id) ON DELETE NO ACTION ON UPDATE NO ACTION,
    CONSTRAINT CK_user_sessions_bounds CHECK (
        absolute_expires_at > created_at
        AND last_activity_at >= created_at
        AND idle_expires_at >= created_at
        AND idle_expires_at <= absolute_expires_at
    ),
    CONSTRAINT CK_user_sessions_revocation CHECK (
        (revoked_at IS NULL AND revocation_reason IS NULL)
        OR (revoked_at IS NOT NULL
            AND revocation_reason IS NOT NULL
            AND revocation_reason IN (
                N'LOGOUT',
                N'PASSWORD_CHANGED',
                N'PASSWORD_RESET',
                N'ACCOUNT_DEACTIVATED',
                N'TOKEN_REPLAY_DETECTED',
                N'ADMIN_REVOKED'
            ))
    )
);

CREATE NONCLUSTERED INDEX IX_user_sessions_user_active
    ON dbo.user_sessions (user_id, revoked_at)
    WHERE revoked_at IS NULL;
GO

-- 7. refresh_tokens (Rotated opaque refresh tokens per D9)
CREATE TABLE dbo.refresh_tokens (
    id                      BIGINT IDENTITY(1,1)    NOT NULL,
    session_id              UNIQUEIDENTIFIER        NOT NULL,
    token_hash              CHAR(64)                NOT NULL,
    issued_at               DATETIME2(3)            NOT NULL CONSTRAINT DF_refresh_tokens_issued DEFAULT (SYSUTCDATETIME()),
    expires_at              DATETIME2(3)            NOT NULL,
    used_at                 DATETIME2(3)            NULL,
    revoked_at              DATETIME2(3)            NULL,

    CONSTRAINT PK_refresh_tokens PRIMARY KEY CLUSTERED (id),
    CONSTRAINT UQ_refresh_tokens_hash UNIQUE (token_hash),
    CONSTRAINT FK_refresh_tokens_session FOREIGN KEY (session_id)
        REFERENCES dbo.user_sessions (id) ON DELETE NO ACTION ON UPDATE NO ACTION,
    CONSTRAINT CK_refresh_tokens_valid CHECK (
        LEN(token_hash) = 64
        AND expires_at > issued_at
        AND (used_at IS NULL OR used_at >= issued_at)
        AND (revoked_at IS NULL OR revoked_at >= issued_at)
    )
);

CREATE NONCLUSTERED INDEX IX_refresh_tokens_session ON dbo.refresh_tokens (session_id);
GO

-- 8. verification_tokens (Email Verification & Password Reset tokens)
CREATE TABLE dbo.verification_tokens (
    id                      BIGINT IDENTITY(1,1)    NOT NULL,
    user_id                 BIGINT                  NOT NULL,
    token_type              NVARCHAR(30)            NOT NULL,
    token_hash              CHAR(64)                NOT NULL,
    expires_at              DATETIME2(3)            NOT NULL,
    used_at                 DATETIME2(3)            NULL,
    invalidated_at          DATETIME2(3)            NULL,
    requested_ip            NVARCHAR(45)            NULL,
    created_at              DATETIME2(3)            NOT NULL CONSTRAINT DF_verification_tokens_created DEFAULT (SYSUTCDATETIME()),

    CONSTRAINT PK_verification_tokens PRIMARY KEY CLUSTERED (id),
    CONSTRAINT UQ_verification_tokens_hash UNIQUE (token_hash),
    CONSTRAINT FK_verification_tokens_user FOREIGN KEY (user_id)
        REFERENCES dbo.users (id) ON DELETE NO ACTION ON UPDATE NO ACTION,
    CONSTRAINT CK_verification_tokens_valid CHECK (
        token_type IN (N'EMAIL_VERIFICATION', N'PASSWORD_RESET')
        AND LEN(token_hash) = 64
        AND expires_at > created_at
        AND NOT (used_at IS NOT NULL AND invalidated_at IS NOT NULL)
    )
);

CREATE UNIQUE NONCLUSTERED INDEX UX_verification_tokens_one_active
    ON dbo.verification_tokens (user_id, token_type)
    WHERE used_at IS NULL AND invalidated_at IS NULL;

CREATE NONCLUSTERED INDEX IX_verification_tokens_rate
    ON dbo.verification_tokens (user_id, token_type, created_at DESC);

CREATE NONCLUSTERED INDEX IX_verification_tokens_ip_rate
    ON dbo.verification_tokens (requested_ip, token_type, created_at DESC)
    WHERE token_type = N'PASSWORD_RESET';
GO

-- 9. email_change_requests (Pending email changes with dual reservation uniqueness per D4 & §3.E)
CREATE TABLE dbo.email_change_requests (
    id                      BIGINT IDENTITY(1,1)    NOT NULL,
    user_id                 BIGINT                  NOT NULL,
    new_email               NVARCHAR(255)           NOT NULL,
    new_email_normalized    NVARCHAR(255)           NOT NULL,
    token_hash              CHAR(64)                NOT NULL,
    status                  NVARCHAR(20)            NOT NULL CONSTRAINT DF_email_change_status DEFAULT (N'PENDING'),
    expires_at              DATETIME2(3)            NOT NULL,
    completed_at            DATETIME2(3)            NULL,
    created_at              DATETIME2(3)            NOT NULL CONSTRAINT DF_email_change_created DEFAULT (SYSUTCDATETIME()),

    CONSTRAINT PK_email_change_requests PRIMARY KEY CLUSTERED (id),
    CONSTRAINT UQ_email_change_token_hash UNIQUE (token_hash),
    CONSTRAINT FK_email_change_user FOREIGN KEY (user_id)
        REFERENCES dbo.users (id) ON DELETE NO ACTION ON UPDATE NO ACTION,
    CONSTRAINT CK_email_change_valid CHECK (
        LEN(LTRIM(RTRIM(new_email))) > 0
        AND LEN(LTRIM(RTRIM(new_email_normalized))) > 0
        AND LEN(token_hash) = 64
        AND expires_at > created_at
        AND (
            (status = N'PENDING' AND completed_at IS NULL)
            OR (status IN (N'VERIFIED', N'CANCELLED', N'EXPIRED') AND completed_at IS NOT NULL)
        )
    )
);

CREATE UNIQUE NONCLUSTERED INDEX UX_email_change_one_pending_user
    ON dbo.email_change_requests (user_id)
    WHERE status = N'PENDING';

CREATE UNIQUE NONCLUSTERED INDEX UX_email_change_one_pending_email
    ON dbo.email_change_requests (new_email_normalized)
    WHERE status = N'PENDING';
GO
