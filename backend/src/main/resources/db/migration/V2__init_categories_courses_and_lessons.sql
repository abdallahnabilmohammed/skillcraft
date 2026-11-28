-- =============================================================================
-- V2: Predefined Categories (D7 Seed), Courses, Course Versions, Lessons & Materials
-- Scope: 5 tables (Domain C) + exact 10 approved D7 categories
-- Baseline: SkillCraft Phase 3 Database Design (Revision 3 — Locked)
-- =============================================================================

-- 10. categories (Fixed predefined system list seeded via Flyway per D7)
CREATE TABLE dbo.categories (
    id                      INT IDENTITY(1,1)       NOT NULL,
    slug                    NVARCHAR(80)            NOT NULL,
    name                    NVARCHAR(100)           NOT NULL,
    description             NVARCHAR(400)           NOT NULL,
    display_order           SMALLINT                NOT NULL,
    is_active               BIT                     NOT NULL CONSTRAINT DF_categories_is_active DEFAULT (1),

    CONSTRAINT PK_categories PRIMARY KEY CLUSTERED (id),
    CONSTRAINT UQ_categories_slug UNIQUE (slug),
    CONSTRAINT UQ_categories_name UNIQUE (name),
    CONSTRAINT UQ_categories_order UNIQUE (display_order),
    CONSTRAINT CK_categories_nonblank CHECK (
        LEN(LTRIM(RTRIM(slug))) > 0
        AND LEN(LTRIM(RTRIM(name))) > 0
        AND LEN(LTRIM(RTRIM(description))) > 0
        AND display_order >= 1
    )
);
GO

INSERT INTO dbo.categories (slug, name, description, display_order, is_active)
VALUES
    (N'programming-fundamentals',   N'Programming Fundamentals',     N'Core programming languages, syntax, object-oriented programming, debugging, and foundational problem-solving skills.', 1, 1),
    (N'web-development',            N'Web Development',              N'Frontend, backend, and full-stack web application development, RESTful APIs, and modern web frameworks.', 2, 1),
    (N'mobile-development',         N'Mobile Development',           N'Native and cross-platform mobile application development for Android and iOS devices.', 3, 1),
    (N'data-science-ai',            N'Data Science & AI',            N'Data analysis, statistics, machine learning, deep learning, and applied artificial intelligence.', 4, 1),
    (N'databases-data-engineering', N'Databases & Data Engineering', N'Relational and NoSQL database design, SQL querying, indexing, performance tuning, and data pipelines.', 5, 1),
    (N'cybersecurity-networking',   N'Cybersecurity & Networking',   N'Computer networking, secure coding, application security, cryptography basics, and defensive security practices.', 6, 1),
    (N'cloud-devops',               N'Cloud & DevOps',               N'Cloud computing platforms, Linux fundamentals, containerization, CI/CD pipelines, and deployment automation.', 7, 1),
    (N'ui-ux-product-design',       N'UI/UX & Product Design',       N'User interface design, user experience research, wireframing, prototyping, accessibility, and design systems.', 8, 1),
    (N'computer-science-theory',    N'Computer Science Theory',      N'Data structures, algorithms, operating systems, computer architecture, compilers, and discrete mathematics.', 9, 1),
    (N'business-career-skills',     N'Business & Career Skills',     N'Software project management, Agile methodologies, technical communication, entrepreneurship, and workplace productivity.', 10, 1);
GO

-- 11. courses (Stable course identity across versions & publication states)
CREATE TABLE dbo.courses (
    id                              BIGINT IDENTITY(1,1)    NOT NULL,
    instructor_id                   BIGINT                  NOT NULL,
    publication_status              NVARCHAR(20)            NOT NULL CONSTRAINT DF_courses_pub_status DEFAULT (N'DRAFT_ONLY'),
    current_published_version_id    BIGINT                  NULL,
    has_ever_been_published         BIT                     NOT NULL CONSTRAINT DF_courses_ever_pub DEFAULT (0),
    average_rating                  DECIMAL(4,2)            NULL,
    rating_count                    INT                     NOT NULL CONSTRAINT DF_courses_rating_count DEFAULT (0),
    published_at                    DATETIME2(3)            NULL,
    unpublished_at                  DATETIME2(3)            NULL,
    version                         BIGINT                  NOT NULL CONSTRAINT DF_courses_version DEFAULT (0),
    created_at                      DATETIME2(3)            NOT NULL CONSTRAINT DF_courses_created DEFAULT (SYSUTCDATETIME()),
    updated_at                      DATETIME2(3)            NOT NULL CONSTRAINT DF_courses_updated DEFAULT (SYSUTCDATETIME()),

    CONSTRAINT PK_courses PRIMARY KEY CLUSTERED (id),
    CONSTRAINT FK_courses_instructor FOREIGN KEY (instructor_id)
        REFERENCES dbo.users (id) ON DELETE NO ACTION ON UPDATE NO ACTION,
    CONSTRAINT CK_courses_pub_consistency CHECK (
        (publication_status = N'DRAFT_ONLY'
            AND current_published_version_id IS NULL
            AND has_ever_been_published = 0
            AND published_at IS NULL
            AND unpublished_at IS NULL)
        OR (publication_status = N'PUBLISHED'
            AND current_published_version_id IS NOT NULL
            AND has_ever_been_published = 1
            AND published_at IS NOT NULL)
        OR (publication_status = N'UNPUBLISHED'
            AND current_published_version_id IS NOT NULL
            AND has_ever_been_published = 1
            AND published_at IS NOT NULL
            AND unpublished_at IS NOT NULL)
    ),
    CONSTRAINT CK_courses_rating_consistency CHECK (
        (rating_count = 0 AND average_rating IS NULL)
        OR (rating_count > 0 AND average_rating IS NOT NULL AND average_rating BETWEEN 1.00 AND 10.00)
    )
);

CREATE NONCLUSTERED INDEX IX_courses_instructor_status
    ON dbo.courses (instructor_id, publication_status);

CREATE NONCLUSTERED INDEX IX_courses_published
    ON dbo.courses (publication_status, current_published_version_id)
    WHERE publication_status = N'PUBLISHED';
GO

-- 12. course_versions (Immutable approved/archived snapshots & editable proposals)
CREATE TABLE dbo.course_versions (
    id                          BIGINT IDENTITY(1,1)    NOT NULL,
    course_id                   BIGINT                  NOT NULL,
    version_number              INT                     NOT NULL,
    approval_status             NVARCHAR(25)            NOT NULL CONSTRAINT DF_course_versions_status DEFAULT (N'DRAFT'),
    name                        NVARCHAR(200)           NOT NULL,
    description                 NVARCHAR(MAX)           NOT NULL,
    category_id                 INT                     NOT NULL,
    target_audience             NVARCHAR(500)           NOT NULL,
    difficulty_level            TINYINT                 NOT NULL,
    course_image_media_id       BIGINT                  NULL,
    total_required_lesson_xp    INT                     NOT NULL CONSTRAINT DF_course_versions_xp DEFAULT (0),
    submitted_at                DATETIME2(3)            NULL,
    reviewed_by_admin_id        BIGINT                  NULL,
    reviewed_at                 DATETIME2(3)            NULL,
    rejection_reason            NVARCHAR(1000)          NULL,
    version                     BIGINT                  NOT NULL CONSTRAINT DF_course_versions_version DEFAULT (0),
    created_at                  DATETIME2(3)            NOT NULL CONSTRAINT DF_course_versions_created DEFAULT (SYSUTCDATETIME()),
    updated_at                  DATETIME2(3)            NOT NULL CONSTRAINT DF_course_versions_updated DEFAULT (SYSUTCDATETIME()),

    CONSTRAINT PK_course_versions PRIMARY KEY CLUSTERED (id),
    CONSTRAINT UQ_course_versions_num UNIQUE (course_id, version_number),
    CONSTRAINT UQ_course_versions_id_course UNIQUE (id, course_id),
    CONSTRAINT FK_course_versions_course FOREIGN KEY (course_id)
        REFERENCES dbo.courses (id) ON DELETE NO ACTION ON UPDATE NO ACTION,
    CONSTRAINT FK_course_versions_category FOREIGN KEY (category_id)
        REFERENCES dbo.categories (id) ON DELETE NO ACTION ON UPDATE NO ACTION,
    CONSTRAINT FK_course_versions_image FOREIGN KEY (course_image_media_id)
        REFERENCES dbo.media_files (id) ON DELETE NO ACTION ON UPDATE NO ACTION,
    CONSTRAINT FK_course_versions_admin FOREIGN KEY (reviewed_by_admin_id)
        REFERENCES dbo.users (id) ON DELETE NO ACTION ON UPDATE NO ACTION,
    CONSTRAINT CK_course_versions_basic CHECK (
        version_number >= 1
        AND difficulty_level BETWEEN 1 AND 5
        AND total_required_lesson_xp >= 0
        AND LEN(LTRIM(RTRIM(name))) > 0
        AND LEN(LTRIM(RTRIM(description))) > 0
        AND LEN(LTRIM(RTRIM(target_audience))) > 0
    ),
    CONSTRAINT CK_course_versions_workflow CHECK (
        (approval_status = N'DRAFT'
            AND submitted_at IS NULL
            AND reviewed_by_admin_id IS NULL
            AND reviewed_at IS NULL
            AND rejection_reason IS NULL)
        OR (approval_status = N'PENDING'
            AND submitted_at IS NOT NULL
            AND course_image_media_id IS NOT NULL
            AND reviewed_by_admin_id IS NULL
            AND reviewed_at IS NULL
            AND rejection_reason IS NULL)
        OR (approval_status IN (N'APPROVED_PUBLISHED', N'ARCHIVED_PUBLISHED')
            AND submitted_at IS NOT NULL
            AND course_image_media_id IS NOT NULL
            AND total_required_lesson_xp >= 40
            AND reviewed_by_admin_id IS NOT NULL
            AND reviewed_at IS NOT NULL
            AND reviewed_at >= submitted_at
            AND rejection_reason IS NULL)
        OR (approval_status = N'REJECTED'
            AND submitted_at IS NOT NULL
            AND reviewed_by_admin_id IS NOT NULL
            AND reviewed_at IS NOT NULL
            AND reviewed_at >= submitted_at
            AND rejection_reason IS NOT NULL
            AND LEN(LTRIM(RTRIM(rejection_reason))) > 0)
    )
);

CREATE UNIQUE NONCLUSTERED INDEX UX_course_versions_one_live
    ON dbo.course_versions (course_id)
    WHERE approval_status = N'APPROVED_PUBLISHED';

CREATE UNIQUE NONCLUSTERED INDEX UX_course_versions_one_open_proposal
    ON dbo.course_versions (course_id)
    WHERE approval_status IN (N'DRAFT', N'PENDING', N'REJECTED');

CREATE NONCLUSTERED INDEX IX_course_versions_discovery
    ON dbo.course_versions (approval_status, category_id, name);

CREATE NONCLUSTERED INDEX IX_course_versions_pending
    ON dbo.course_versions (approval_status, submitted_at ASC)
    WHERE approval_status = N'PENDING';
GO

-- Deferred composite FK: courses.current_published_version_id must belong to courses.id
ALTER TABLE dbo.courses
    ADD CONSTRAINT FK_courses_current_published_version
    FOREIGN KEY (current_published_version_id, id)
    REFERENCES dbo.course_versions (id, course_id)
    ON DELETE NO ACTION ON UPDATE NO ACTION;
GO

-- 13. lessons (Ordered video lessons with cross-version lesson_key & YouTube/Vimeo policy per P3-C5)
CREATE TABLE dbo.lessons (
    id                          BIGINT IDENTITY(1,1)    NOT NULL,
    course_version_id           BIGINT                  NOT NULL,
    lesson_key                  UNIQUEIDENTIFIER        NOT NULL CONSTRAINT DF_lessons_key DEFAULT (NEWID()),
    title                       NVARCHAR(200)           NOT NULL,
    description                 NVARCHAR(2000)          NULL,
    display_order               INT                     NOT NULL,
    video_source_type           NVARCHAR(20)            NOT NULL,
    video_media_id              BIGINT                  NULL,
    external_video_provider     NVARCHAR(20)            NULL,
    external_video_id           NVARCHAR(64)            NULL,
    external_video_embed_url    NVARCHAR(500)           NULL,
    created_at                  DATETIME2(3)            NOT NULL CONSTRAINT DF_lessons_created DEFAULT (SYSUTCDATETIME()),
    updated_at                  DATETIME2(3)            NOT NULL CONSTRAINT DF_lessons_updated DEFAULT (SYSUTCDATETIME()),

    CONSTRAINT PK_lessons PRIMARY KEY CLUSTERED (id),
    CONSTRAINT UQ_lessons_version_key UNIQUE (course_version_id, lesson_key),
    CONSTRAINT UQ_lessons_version_order UNIQUE (course_version_id, display_order),
    CONSTRAINT UQ_lessons_id_version_key UNIQUE (id, course_version_id, lesson_key),
    CONSTRAINT FK_lessons_version FOREIGN KEY (course_version_id)
        REFERENCES dbo.course_versions (id) ON DELETE NO ACTION ON UPDATE NO ACTION,
    CONSTRAINT FK_lessons_video_media FOREIGN KEY (video_media_id)
        REFERENCES dbo.media_files (id) ON DELETE NO ACTION ON UPDATE NO ACTION,
    CONSTRAINT CK_lessons_basic CHECK (
        display_order >= 1
        AND LEN(LTRIM(RTRIM(title))) > 0
    ),
    CONSTRAINT CK_lessons_video_source CHECK (
        (video_source_type = N'UPLOADED_FILE'
            AND video_media_id IS NOT NULL
            AND external_video_provider IS NULL
            AND external_video_id IS NULL
            AND external_video_embed_url IS NULL)
        OR (video_source_type = N'EXTERNAL_URL'
            AND video_media_id IS NULL
            AND external_video_provider IS NOT NULL
            AND external_video_provider IN (N'YOUTUBE', N'VIMEO')
            AND external_video_id IS NOT NULL
            AND LEN(LTRIM(RTRIM(external_video_id))) > 0
            AND external_video_embed_url IS NOT NULL
            AND (external_video_embed_url LIKE N'https://www.youtube-nocookie.com/embed/%'
                OR external_video_embed_url LIKE N'https://www.youtube.com/embed/%'
                OR external_video_embed_url LIKE N'https://player.vimeo.com/video/%'))
    )
);
GO

-- 14. learning_materials (Optional resources; 0 XP / 0% progress)
CREATE TABLE dbo.learning_materials (
    id                  BIGINT IDENTITY(1,1)    NOT NULL,
    course_version_id   BIGINT                  NOT NULL,
    title               NVARCHAR(200)           NOT NULL,
    description         NVARCHAR(1000)          NULL,
    media_file_id       BIGINT                  NOT NULL,
    display_order       INT                     NOT NULL,
    created_at          DATETIME2(3)            NOT NULL CONSTRAINT DF_learning_materials_created DEFAULT (SYSUTCDATETIME()),

    CONSTRAINT PK_learning_materials PRIMARY KEY CLUSTERED (id),
    CONSTRAINT UQ_learning_materials_order UNIQUE (course_version_id, display_order),
    CONSTRAINT FK_learning_materials_version FOREIGN KEY (course_version_id)
        REFERENCES dbo.course_versions (id) ON DELETE NO ACTION ON UPDATE NO ACTION,
    CONSTRAINT FK_learning_materials_media FOREIGN KEY (media_file_id)
        REFERENCES dbo.media_files (id) ON DELETE NO ACTION ON UPDATE NO ACTION,
    CONSTRAINT CK_learning_materials_basic CHECK (
        display_order >= 1
        AND LEN(LTRIM(RTRIM(title))) > 0
    )
);
GO
