-- =============================================================================
-- V5: In-App Notifications
-- Scope: 1 table (Domain G)
-- Baseline: SkillCraft Phase 3 Database Design (Revision 3 — Locked)
-- =============================================================================

-- 30. notifications (FR-NOTIF-01..05)
CREATE TABLE dbo.notifications (
    id                      BIGINT IDENTITY(1,1)    NOT NULL,
    recipient_user_id       BIGINT                  NOT NULL,
    notification_type       NVARCHAR(40)            NOT NULL,
    title                   NVARCHAR(200)           NOT NULL,
    message                 NVARCHAR(1000)          NOT NULL,
    reference_entity_type   NVARCHAR(40)            NULL,
    reference_entity_id     BIGINT                  NULL,
    is_read                 BIT                     NOT NULL CONSTRAINT DF_notifications_is_read DEFAULT (0),
    read_at                 DATETIME2(3)            NULL,
    created_at              DATETIME2(3)            NOT NULL CONSTRAINT DF_notifications_created DEFAULT (SYSUTCDATETIME()),

    CONSTRAINT PK_notifications PRIMARY KEY CLUSTERED (id),
    CONSTRAINT FK_notifications_recipient FOREIGN KEY (recipient_user_id)
        REFERENCES dbo.users (id) ON DELETE NO ACTION ON UPDATE NO ACTION,
    CONSTRAINT CK_notifications_valid CHECK (
        notification_type IN (
            N'ENROLLMENT_REQUESTED',
            N'ENROLLMENT_APPROVED',
            N'ENROLLMENT_REJECTED',
            N'INSTRUCTOR_APPROVED',
            N'INSTRUCTOR_REJECTED',
            N'COURSE_APPROVED',
            N'COURSE_REJECTED',
            N'COURSE_CONTENT_UPDATED',
            N'FINAL_BOSS_UNLOCKED'
        )
        AND LEN(LTRIM(RTRIM(title))) > 0
        AND LEN(LTRIM(RTRIM(message))) > 0
        AND (
            (is_read = 0 AND read_at IS NULL)
            OR (is_read = 1 AND read_at IS NOT NULL)
        )
    )
);

CREATE NONCLUSTERED INDEX IX_notifications_recipient_feed
    ON dbo.notifications (recipient_user_id, is_read, created_at DESC);
GO
