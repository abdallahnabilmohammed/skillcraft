-- =============================================================================
-- V3: Assessments (Final Boss Configs, Lesson Checks, Exercises, Questions, Options)
-- Scope: 4 tables (Domain D)
-- Baseline: SkillCraft Phase 3 Database Design (Revision 3 — Locked)
-- =============================================================================

-- 15. final_boss_configs (1:1 per course_version)
CREATE TABLE dbo.final_boss_configs (
    course_version_id   BIGINT          NOT NULL,
    questions_per_model INT             NOT NULL,
    passing_percentage  DECIMAL(5,2)    NOT NULL,
    updated_at          DATETIME2(3)    NOT NULL CONSTRAINT DF_final_boss_configs_updated DEFAULT (SYSUTCDATETIME()),

    CONSTRAINT PK_final_boss_configs PRIMARY KEY CLUSTERED (course_version_id),
    CONSTRAINT FK_final_boss_configs_version FOREIGN KEY (course_version_id)
        REFERENCES dbo.course_versions (id) ON DELETE NO ACTION ON UPDATE NO ACTION,
    CONSTRAINT CK_final_boss_configs_valid CHECK (
        questions_per_model >= 1
        AND passing_percentage > 0.00
        AND passing_percentage <= 100.00
    )
);
GO

-- 16. assessments (Unified definitions for Checks, Exercises, and 3 Final Boss Models)
CREATE TABLE dbo.assessments (
    id                      BIGINT IDENTITY(1,1)    NOT NULL,
    course_version_id       BIGINT                  NOT NULL,
    assessment_type         NVARCHAR(25)            NOT NULL,
    lesson_id               BIGINT                  NULL,
    lesson_key              UNIQUEIDENTIFIER        NULL,
    model_slot              TINYINT                 NULL,
    passing_correct_count   INT                     NULL,
    created_at              DATETIME2(3)            NOT NULL CONSTRAINT DF_assessments_created DEFAULT (SYSUTCDATETIME()),
    updated_at              DATETIME2(3)            NOT NULL CONSTRAINT DF_assessments_updated DEFAULT (SYSUTCDATETIME()),

    CONSTRAINT PK_assessments PRIMARY KEY CLUSTERED (id),
    CONSTRAINT UQ_assessments_id_version_type UNIQUE (id, course_version_id, assessment_type),
    CONSTRAINT UQ_assessments_id_lesson_key UNIQUE (id, lesson_key),
    CONSTRAINT UQ_assessments_id_model_slot UNIQUE (id, model_slot),
    CONSTRAINT FK_assessments_version FOREIGN KEY (course_version_id)
        REFERENCES dbo.course_versions (id) ON DELETE NO ACTION ON UPDATE NO ACTION,
    CONSTRAINT FK_assessments_lesson_consistent FOREIGN KEY (lesson_id, course_version_id, lesson_key)
        REFERENCES dbo.lessons (id, course_version_id, lesson_key) ON DELETE NO ACTION ON UPDATE NO ACTION,
    CONSTRAINT CK_assessments_shape CHECK (
        (assessment_type = N'LESSON_CHECK'
            AND lesson_id IS NOT NULL
            AND lesson_key IS NOT NULL
            AND model_slot IS NULL
            AND passing_correct_count IS NOT NULL
            AND passing_correct_count = 4)
        OR (assessment_type = N'LESSON_EXERCISE'
            AND lesson_id IS NOT NULL
            AND lesson_key IS NOT NULL
            AND model_slot IS NULL
            AND passing_correct_count IS NOT NULL
            AND passing_correct_count >= 1)
        OR (assessment_type = N'FINAL_BOSS_MODEL'
            AND lesson_id IS NULL
            AND lesson_key IS NULL
            AND model_slot IS NOT NULL
            AND model_slot IN (1, 2, 3)
            AND passing_correct_count IS NULL)
    )
);

CREATE UNIQUE NONCLUSTERED INDEX UX_assessments_one_check_per_lesson
    ON dbo.assessments (lesson_id)
    WHERE assessment_type = N'LESSON_CHECK';

CREATE UNIQUE NONCLUSTERED INDEX UX_assessments_one_exercise_per_lesson
    ON dbo.assessments (lesson_id)
    WHERE assessment_type = N'LESSON_EXERCISE';

CREATE UNIQUE NONCLUSTERED INDEX UX_assessments_three_boss_models
    ON dbo.assessments (course_version_id, model_slot)
    WHERE assessment_type = N'FINAL_BOSS_MODEL';
GO

-- 17. questions (Single-correct MCQ & True/False questions per P3-C1)
CREATE TABLE dbo.questions (
    id              BIGINT IDENTITY(1,1)    NOT NULL,
    assessment_id   BIGINT                  NOT NULL,
    question_type   NVARCHAR(20)            NOT NULL,
    question_text   NVARCHAR(2000)          NOT NULL,
    display_order   INT                     NOT NULL,
    created_at      DATETIME2(3)            NOT NULL CONSTRAINT DF_questions_created DEFAULT (SYSUTCDATETIME()),

    CONSTRAINT PK_questions PRIMARY KEY CLUSTERED (id),
    CONSTRAINT UQ_questions_assessment_order UNIQUE (assessment_id, display_order),
    CONSTRAINT UQ_questions_id_assessment UNIQUE (id, assessment_id),
    CONSTRAINT FK_questions_assessment FOREIGN KEY (assessment_id)
        REFERENCES dbo.assessments (id) ON DELETE NO ACTION ON UPDATE NO ACTION,
    CONSTRAINT CK_questions_valid CHECK (
        question_type IN (N'MULTIPLE_CHOICE', N'TRUE_FALSE')
        AND display_order >= 1
        AND LEN(LTRIM(RTRIM(question_text))) > 0
    )
);
GO

-- 18. question_options (Single-correct answer key per P3-C1)
CREATE TABLE dbo.question_options (
    id              BIGINT IDENTITY(1,1)    NOT NULL,
    question_id     BIGINT                  NOT NULL,
    option_text     NVARCHAR(1000)          NOT NULL,
    is_correct      BIT                     NOT NULL CONSTRAINT DF_question_options_correct DEFAULT (0),
    display_order   TINYINT                 NOT NULL,

    CONSTRAINT PK_question_options PRIMARY KEY CLUSTERED (id),
    CONSTRAINT UQ_question_options_order UNIQUE (question_id, display_order),
    CONSTRAINT UQ_question_options_id_question_correct UNIQUE (id, question_id, is_correct),
    CONSTRAINT FK_question_options_question FOREIGN KEY (question_id)
        REFERENCES dbo.questions (id) ON DELETE NO ACTION ON UPDATE NO ACTION,
    CONSTRAINT CK_question_options_valid CHECK (
        display_order >= 1
        AND LEN(LTRIM(RTRIM(option_text))) > 0
    )
);

CREATE UNIQUE NONCLUSTERED INDEX UX_question_options_one_correct
    ON dbo.question_options (question_id)
    WHERE is_correct = 1;
GO
