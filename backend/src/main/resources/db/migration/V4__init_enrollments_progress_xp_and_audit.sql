-- =============================================================================
-- V4: Favorites, Enrollments, Cycles, Progress, Attempts, Ratings, XP & Audit
-- Scope: 11 tables (Domain E: 2; Domain F: 9) + 8 immutability/protection triggers
-- Baseline: SkillCraft Phase 3 Database Design (Revision 3 — Locked)
-- =============================================================================

-- 19. favorite_courses (Bookmarks — grants zero enrollment or content access)
CREATE TABLE dbo.favorite_courses (
    student_id  BIGINT          NOT NULL,
    course_id   BIGINT          NOT NULL,
    created_at  DATETIME2(3)    NOT NULL CONSTRAINT DF_favorite_courses_created DEFAULT (SYSUTCDATETIME()),

    CONSTRAINT PK_favorite_courses PRIMARY KEY CLUSTERED (student_id, course_id),
    CONSTRAINT FK_favorite_courses_student FOREIGN KEY (student_id)
        REFERENCES dbo.users (id) ON DELETE NO ACTION ON UPDATE NO ACTION,
    CONSTRAINT FK_favorite_courses_course FOREIGN KEY (course_id)
        REFERENCES dbo.courses (id) ON DELETE NO ACTION ON UPDATE NO ACTION
);
GO

-- 21. enrollments (Single persistent academic record per student-course; COMPLETED is terminal)
CREATE TABLE dbo.enrollments (
    id                              BIGINT IDENTITY(1,1)    NOT NULL,
    student_id                      BIGINT                  NOT NULL,
    course_id                       BIGINT                  NOT NULL,
    status                          NVARCHAR(20)            NOT NULL CONSTRAINT DF_enrollments_status DEFAULT (N'PENDING'),
    has_started                     BIT                     NOT NULL CONSTRAINT DF_enrollments_started DEFAULT (0),
    active_cycle_number             INT                     NULL,
    current_course_xp               INT                     NOT NULL CONSTRAINT DF_enrollments_xp DEFAULT (0),
    progress_percentage             DECIMAL(5,2)            NOT NULL CONSTRAINT DF_enrollments_progress DEFAULT (0.00),
    final_boss_unlocked             BIT                     NOT NULL CONSTRAINT DF_enrollments_boss_unlock DEFAULT (0),
    grades_locked                   BIT                     NOT NULL CONSTRAINT DF_enrollments_grades_locked DEFAULT (0),
    started_at                      DATETIME2(3)            NULL,
    completed_at                    DATETIME2(3)            NULL,
    completed_course_version_id     BIGINT                  NULL,
    completed_course_xp             INT                     NULL,
    completed_final_boss_attempt_id BIGINT                  NULL,
    version                         BIGINT                  NOT NULL CONSTRAINT DF_enrollments_version DEFAULT (0),
    created_at                      DATETIME2(3)            NOT NULL CONSTRAINT DF_enrollments_created DEFAULT (SYSUTCDATETIME()),
    updated_at                      DATETIME2(3)            NOT NULL CONSTRAINT DF_enrollments_updated DEFAULT (SYSUTCDATETIME()),

    CONSTRAINT PK_enrollments PRIMARY KEY CLUSTERED (id),
    CONSTRAINT UQ_enrollments_student_course UNIQUE (student_id, course_id),
    CONSTRAINT UQ_enrollments_id_course UNIQUE (id, course_id),
    CONSTRAINT UQ_enrollments_id_student_course UNIQUE (id, student_id, course_id),
    CONSTRAINT FK_enrollments_student FOREIGN KEY (student_id)
        REFERENCES dbo.users (id) ON DELETE NO ACTION ON UPDATE NO ACTION,
    CONSTRAINT FK_enrollments_course FOREIGN KEY (course_id)
        REFERENCES dbo.courses (id) ON DELETE NO ACTION ON UPDATE NO ACTION,
    CONSTRAINT FK_enrollments_completed_course_version FOREIGN KEY (completed_course_version_id, course_id)
        REFERENCES dbo.course_versions (id, course_id) ON DELETE NO ACTION ON UPDATE NO ACTION,
    CONSTRAINT CK_enrollments_status CHECK (
        status IN (N'PENDING', N'REJECTED', N'CANCELLED', N'NOT_STARTED', N'IN_PROGRESS', N'COMPLETED', N'UNENROLLED')
    ),
    CONSTRAINT CK_enrollments_numeric CHECK (
        current_course_xp >= 0
        AND progress_percentage BETWEEN 0.00 AND 100.00
        AND (completed_course_xp IS NULL OR completed_course_xp >= 0)
    ),
    CONSTRAINT CK_enrollments_start_cycle CHECK (
        (has_started = 0
            AND started_at IS NULL
            AND active_cycle_number IS NULL
            AND current_course_xp = 0
            AND progress_percentage = 0.00
            AND final_boss_unlocked = 0
            AND status IN (N'PENDING', N'REJECTED', N'CANCELLED', N'NOT_STARTED', N'UNENROLLED'))
        OR (has_started = 1
            AND started_at IS NOT NULL
            AND active_cycle_number IS NOT NULL
            AND active_cycle_number >= 1)
    ),
    CONSTRAINT CK_enrollments_completed_terminal CHECK (
        (status = N'COMPLETED'
            AND has_started = 1
            AND started_at IS NOT NULL
            AND active_cycle_number IS NOT NULL
            AND completed_at IS NOT NULL
            AND completed_at >= started_at
            AND completed_course_version_id IS NOT NULL
            AND completed_course_xp IS NOT NULL
            AND completed_final_boss_attempt_id IS NOT NULL
            AND grades_locked = 1
            AND final_boss_unlocked = 0)
        OR (status <> N'COMPLETED'
            AND completed_at IS NULL
            AND completed_course_version_id IS NULL
            AND completed_course_xp IS NULL
            AND completed_final_boss_attempt_id IS NULL
            AND grades_locked = 0)
    ),
    CONSTRAINT CK_enrollments_boss_unlock_gate CHECK (
        final_boss_unlocked = 0
        OR (final_boss_unlocked = 1 AND status = N'IN_PROGRESS' AND progress_percentage = 100.00)
    )
);

CREATE NONCLUSTERED INDEX IX_enrollments_student_status ON dbo.enrollments (student_id, status);
CREATE NONCLUSTERED INDEX IX_enrollments_course_status ON dbo.enrollments (course_id, status);
GO

-- 22. enrollment_request_history (Immutable enrollment request & cascade audit log)
CREATE TABLE dbo.enrollment_request_history (
    id              BIGINT IDENTITY(1,1)    NOT NULL,
    enrollment_id   BIGINT                  NOT NULL,
    event_type      NVARCHAR(40)            NOT NULL,
    actor_user_id   BIGINT                  NULL,
    notes           NVARCHAR(500)           NULL,
    created_at      DATETIME2(3)            NOT NULL CONSTRAINT DF_enroll_req_hist_created DEFAULT (SYSUTCDATETIME()),

    CONSTRAINT PK_enrollment_request_history PRIMARY KEY CLUSTERED (id),
    CONSTRAINT FK_enroll_req_hist_enrollment FOREIGN KEY (enrollment_id)
        REFERENCES dbo.enrollments (id) ON DELETE NO ACTION ON UPDATE NO ACTION,
    CONSTRAINT FK_enroll_req_hist_actor FOREIGN KEY (actor_user_id)
        REFERENCES dbo.users (id) ON DELETE NO ACTION ON UPDATE NO ACTION,
    CONSTRAINT CK_enroll_req_hist_event CHECK (
        event_type IN (
            N'REQUESTED',
            N'CANCELLED_BY_STUDENT',
            N'APPROVED',
            N'REJECTED_BY_INSTRUCTOR',
            N'AUTO_REJECTED_COURSE_UNPUBLISHED',
            N'AUTO_REJECTED_INSTRUCTOR_DEACTIVATED',
            N'UNENROLLED'
        )
    )
);

CREATE NONCLUSTERED INDEX IX_enrollment_req_hist_enroll
    ON dbo.enrollment_request_history (enrollment_id, created_at DESC);
GO

-- 23. enrollment_cycles (Final Boss 3-attempt learning cycles; Cycle 1 created on Start Adventure)
CREATE TABLE dbo.enrollment_cycles (
    id                          BIGINT IDENTITY(1,1)    NOT NULL,
    enrollment_id               BIGINT                  NOT NULL,
    cycle_number                INT                     NOT NULL,
    status                      NVARCHAR(20)            NOT NULL CONSTRAINT DF_enrollment_cycles_status DEFAULT (N'ACTIVE'),
    final_boss_attempts_used    TINYINT                 NOT NULL CONSTRAINT DF_enrollment_cycles_used DEFAULT (0),
    used_model_slot_1           BIT                     NOT NULL CONSTRAINT DF_enrollment_cycles_slot1 DEFAULT (0),
    used_model_slot_2           BIT                     NOT NULL CONSTRAINT DF_enrollment_cycles_slot2 DEFAULT (0),
    used_model_slot_3           BIT                     NOT NULL CONSTRAINT DF_enrollment_cycles_slot3 DEFAULT (0),
    started_at                  DATETIME2(3)            NOT NULL CONSTRAINT DF_enrollment_cycles_started DEFAULT (SYSUTCDATETIME()),
    ended_at                    DATETIME2(3)            NULL,
    version                     BIGINT                  NOT NULL CONSTRAINT DF_enrollment_cycles_version DEFAULT (0),

    CONSTRAINT PK_enrollment_cycles PRIMARY KEY CLUSTERED (id),
    CONSTRAINT UQ_enrollment_cycles_num UNIQUE (enrollment_id, cycle_number),
    CONSTRAINT UQ_enrollment_cycles_id_enroll UNIQUE (id, enrollment_id),
    CONSTRAINT FK_enrollment_cycles_enrollment FOREIGN KEY (enrollment_id)
        REFERENCES dbo.enrollments (id) ON DELETE NO ACTION ON UPDATE NO ACTION,
    CONSTRAINT CK_cycles_num CHECK (cycle_number >= 1),
    CONSTRAINT CK_cycles_status_ended CHECK (
        (status = N'ACTIVE' AND ended_at IS NULL)
        OR (status = N'PASSED' AND ended_at IS NOT NULL AND ended_at >= started_at AND final_boss_attempts_used BETWEEN 1 AND 3)
        OR (status = N'FAILED_RESET' AND ended_at IS NOT NULL AND ended_at >= started_at AND final_boss_attempts_used = 3)
    ),
    CONSTRAINT CK_cycles_attempt_count_matches_slots CHECK (
        final_boss_attempts_used = CAST(used_model_slot_1 AS TINYINT)
                                 + CAST(used_model_slot_2 AS TINYINT)
                                 + CAST(used_model_slot_3 AS TINYINT)
    )
);

CREATE UNIQUE NONCLUSTERED INDEX UX_enrollment_cycles_one_active
    ON dbo.enrollment_cycles (enrollment_id)
    WHERE status = N'ACTIVE';
GO

-- Deferred composite FK: enrollments.active_cycle_number must exist in enrollment_cycles
ALTER TABLE dbo.enrollments
    ADD CONSTRAINT FK_enrollments_active_cycle
    FOREIGN KEY (id, active_cycle_number)
    REFERENCES dbo.enrollment_cycles (enrollment_id, cycle_number)
    ON DELETE NO ACTION ON UPDATE NO ACTION;
GO

-- 24. lesson_video_completions (Explicit Mark as Completed records per cycle)
CREATE TABLE dbo.lesson_video_completions (
    id                  BIGINT IDENTITY(1,1)    NOT NULL,
    enrollment_id       BIGINT                  NOT NULL,
    enrollment_cycle_id BIGINT                  NOT NULL,
    course_id           BIGINT                  NOT NULL,
    course_version_id   BIGINT                  NOT NULL,
    lesson_id           BIGINT                  NOT NULL,
    lesson_key          UNIQUEIDENTIFIER        NOT NULL,
    completed_at        DATETIME2(3)            NOT NULL CONSTRAINT DF_video_comp_completed DEFAULT (SYSUTCDATETIME()),

    CONSTRAINT PK_lesson_video_completions PRIMARY KEY CLUSTERED (id),
    CONSTRAINT UQ_video_comp_cycle_lesson UNIQUE (enrollment_cycle_id, lesson_key),
    CONSTRAINT FK_video_comp_enrollment_course FOREIGN KEY (enrollment_id, course_id)
        REFERENCES dbo.enrollments (id, course_id) ON DELETE NO ACTION ON UPDATE NO ACTION,
    CONSTRAINT FK_video_comp_cycle_enrollment FOREIGN KEY (enrollment_cycle_id, enrollment_id)
        REFERENCES dbo.enrollment_cycles (id, enrollment_id) ON DELETE NO ACTION ON UPDATE NO ACTION,
    CONSTRAINT FK_video_comp_version_course FOREIGN KEY (course_version_id, course_id)
        REFERENCES dbo.course_versions (id, course_id) ON DELETE NO ACTION ON UPDATE NO ACTION,
    CONSTRAINT FK_video_comp_lesson_version_key FOREIGN KEY (lesson_id, course_version_id, lesson_key)
        REFERENCES dbo.lessons (id, course_version_id, lesson_key) ON DELETE NO ACTION ON UPDATE NO ACTION
);
GO

-- 25. assessment_attempts (Historical Checks, Exercises, Review Practice & Final Boss attempts)
CREATE TABLE dbo.assessment_attempts (
    id                              BIGINT IDENTITY(1,1)    NOT NULL,
    enrollment_id                   BIGINT                  NOT NULL,
    enrollment_cycle_id             BIGINT                  NOT NULL,
    course_id                       BIGINT                  NOT NULL,
    course_version_id               BIGINT                  NOT NULL,
    assessment_id                   BIGINT                  NOT NULL,
    assessment_type                 NVARCHAR(25)            NOT NULL,
    lesson_key                      UNIQUEIDENTIFIER        NULL,
    model_slot                      TINYINT                 NULL,
    attempt_number                  INT                     NOT NULL,
    is_review_practice              BIT                     NOT NULL CONSTRAINT DF_attempts_review_practice DEFAULT (0),
    status                          NVARCHAR(20)            NOT NULL,
    total_questions                 INT                     NOT NULL,
    passing_correct_count_snapshot  INT                     NULL,
    passing_percentage_snapshot     DECIMAL(5,2)            NULL,
    auto_correct_count              INT                     NULL,
    effective_correct_count         INT                     NULL,
    effective_score_percentage      DECIMAL(5,2)            NULL,
    passed                          BIT                     NULL,
    is_grade_overridden             BIT                     NOT NULL CONSTRAINT DF_attempts_overridden DEFAULT (0),
    started_at                      DATETIME2(3)            NOT NULL CONSTRAINT DF_attempts_started DEFAULT (SYSUTCDATETIME()),
    submitted_at                    DATETIME2(3)            NULL,
    version                         BIGINT                  NOT NULL CONSTRAINT DF_attempts_version DEFAULT (0),

    CONSTRAINT PK_assessment_attempts PRIMARY KEY CLUSTERED (id),
    CONSTRAINT UQ_attempts_id_assessment UNIQUE (id, assessment_id),
    CONSTRAINT UQ_attempts_id_enrollment UNIQUE (id, enrollment_id),
    CONSTRAINT UQ_attempts_cycle_assess_num UNIQUE (enrollment_cycle_id, assessment_id, attempt_number),
    CONSTRAINT FK_attempts_enrollment_course FOREIGN KEY (enrollment_id, course_id)
        REFERENCES dbo.enrollments (id, course_id) ON DELETE NO ACTION ON UPDATE NO ACTION,
    CONSTRAINT FK_attempts_cycle_enrollment FOREIGN KEY (enrollment_cycle_id, enrollment_id)
        REFERENCES dbo.enrollment_cycles (id, enrollment_id) ON DELETE NO ACTION ON UPDATE NO ACTION,
    CONSTRAINT FK_attempts_version_course FOREIGN KEY (course_version_id, course_id)
        REFERENCES dbo.course_versions (id, course_id) ON DELETE NO ACTION ON UPDATE NO ACTION,
    CONSTRAINT FK_attempts_assessment_version_type FOREIGN KEY (assessment_id, course_version_id, assessment_type)
        REFERENCES dbo.assessments (id, course_version_id, assessment_type) ON DELETE NO ACTION ON UPDATE NO ACTION,
    CONSTRAINT FK_attempts_assessment_lesson_key FOREIGN KEY (assessment_id, lesson_key)
        REFERENCES dbo.assessments (id, lesson_key) ON DELETE NO ACTION ON UPDATE NO ACTION,
    CONSTRAINT FK_attempts_assessment_model_slot FOREIGN KEY (assessment_id, model_slot)
        REFERENCES dbo.assessments (id, model_slot) ON DELETE NO ACTION ON UPDATE NO ACTION,
    CONSTRAINT CK_attempts_shape_and_thresholds CHECK (
        attempt_number >= 1 AND (
            (assessment_type = N'LESSON_CHECK'
                AND lesson_key IS NOT NULL
                AND model_slot IS NULL
                AND total_questions = 5
                AND passing_correct_count_snapshot IS NOT NULL
                AND passing_correct_count_snapshot = 4
                AND passing_percentage_snapshot IS NULL)
            OR (assessment_type = N'LESSON_EXERCISE'
                AND lesson_key IS NOT NULL
                AND model_slot IS NULL
                AND total_questions >= 1
                AND passing_correct_count_snapshot IS NOT NULL
                AND passing_correct_count_snapshot >= 1
                AND passing_correct_count_snapshot <= total_questions
                AND passing_percentage_snapshot IS NULL)
            OR (assessment_type = N'FINAL_BOSS_MODEL'
                AND lesson_key IS NULL
                AND model_slot IS NOT NULL
                AND model_slot IN (1, 2, 3)
                AND attempt_number BETWEEN 1 AND 3
                AND is_review_practice = 0
                AND total_questions >= 1
                AND passing_correct_count_snapshot IS NULL
                AND passing_percentage_snapshot IS NOT NULL
                AND passing_percentage_snapshot > 0.00
                AND passing_percentage_snapshot <= 100.00)
        )
    ),
    CONSTRAINT CK_attempts_status_and_scores CHECK (
        (status = N'IN_PROGRESS'
            AND submitted_at IS NULL
            AND auto_correct_count IS NULL
            AND effective_correct_count IS NULL
            AND effective_score_percentage IS NULL
            AND passed IS NULL
            AND is_grade_overridden = 0)
        OR (status = N'SUBMITTED'
            AND submitted_at IS NOT NULL
            AND submitted_at >= started_at
            AND auto_correct_count IS NOT NULL
            AND auto_correct_count >= 0
            AND auto_correct_count <= total_questions
            AND effective_correct_count IS NOT NULL
            AND effective_correct_count >= 0
            AND effective_correct_count <= total_questions
            AND effective_score_percentage IS NOT NULL
            AND effective_score_percentage BETWEEN 0.00 AND 100.00
            AND passed IS NOT NULL)
    ),
    CONSTRAINT CK_attempts_practice_never_overridden CHECK (
        NOT (is_review_practice = 1 AND is_grade_overridden = 1)
    )
);

CREATE UNIQUE NONCLUSTERED INDEX UX_attempts_one_graded_pass_per_lesson_cycle
    ON dbo.assessment_attempts (enrollment_cycle_id, assessment_type, lesson_key)
    WHERE assessment_type IN (N'LESSON_CHECK', N'LESSON_EXERCISE') AND is_review_practice = 0 AND passed = 1;

CREATE UNIQUE NONCLUSTERED INDEX UX_attempts_boss_unique_slot
    ON dbo.assessment_attempts (enrollment_cycle_id, model_slot)
    WHERE assessment_type = N'FINAL_BOSS_MODEL';

CREATE UNIQUE NONCLUSTERED INDEX UX_attempts_boss_unique_num
    ON dbo.assessment_attempts (enrollment_cycle_id, attempt_number)
    WHERE assessment_type = N'FINAL_BOSS_MODEL';

CREATE UNIQUE NONCLUSTERED INDEX UX_attempts_one_in_progress_boss
    ON dbo.assessment_attempts (enrollment_cycle_id)
    WHERE assessment_type = N'FINAL_BOSS_MODEL' AND status = N'IN_PROGRESS';

CREATE NONCLUSTERED INDEX IX_attempts_cycle_eval
    ON dbo.assessment_attempts (enrollment_cycle_id, assessment_type, lesson_key, is_review_practice, status);

CREATE NONCLUSTERED INDEX IX_attempts_enrollment_history
    ON dbo.assessment_attempts (enrollment_id, assessment_type, submitted_at DESC);
GO

-- Deferred composite FK: enrollments.completed_final_boss_attempt_id must belong to enrollments.id
ALTER TABLE dbo.enrollments
    ADD CONSTRAINT FK_enrollments_completed_boss_attempt
    FOREIGN KEY (completed_final_boss_attempt_id, id)
    REFERENCES dbo.assessment_attempts (id, enrollment_id)
    ON DELETE NO ACTION ON UPDATE NO ACTION;
GO

-- 26. assessment_attempt_answers (Immutable answers with triple composite FK integrity)
CREATE TABLE dbo.assessment_attempt_answers (
    id                  BIGINT IDENTITY(1,1)    NOT NULL,
    attempt_id          BIGINT                  NOT NULL,
    assessment_id       BIGINT                  NOT NULL,
    question_id         BIGINT                  NOT NULL,
    selected_option_id  BIGINT                  NULL,
    is_correct          BIT                     NOT NULL,

    CONSTRAINT PK_assessment_attempt_answers PRIMARY KEY CLUSTERED (id),
    CONSTRAINT UQ_attempt_answers_question UNIQUE (attempt_id, question_id),
    CONSTRAINT FK_attempt_answers_attempt_assessment FOREIGN KEY (attempt_id, assessment_id)
        REFERENCES dbo.assessment_attempts (id, assessment_id) ON DELETE NO ACTION ON UPDATE NO ACTION,
    CONSTRAINT FK_attempt_answers_question_assessment FOREIGN KEY (question_id, assessment_id)
        REFERENCES dbo.questions (id, assessment_id) ON DELETE NO ACTION ON UPDATE NO ACTION,
    CONSTRAINT FK_attempt_answers_option_question_correct FOREIGN KEY (selected_option_id, question_id, is_correct)
        REFERENCES dbo.question_options (id, question_id, is_correct) ON DELETE NO ACTION ON UPDATE NO ACTION,
    CONSTRAINT CK_attempt_answers_unanswered_incorrect CHECK (
        selected_option_id IS NOT NULL OR is_correct = 0
    )
);
GO

-- 20. course_ratings (One-time immutable 1..10 rating post-completion)
CREATE TABLE dbo.course_ratings (
    id              BIGINT IDENTITY(1,1)    NOT NULL,
    student_id      BIGINT                  NOT NULL,
    course_id       BIGINT                  NOT NULL,
    enrollment_id   BIGINT                  NOT NULL,
    rating          TINYINT                 NOT NULL,
    created_at      DATETIME2(3)            NOT NULL CONSTRAINT DF_course_ratings_created DEFAULT (SYSUTCDATETIME()),

    CONSTRAINT PK_course_ratings PRIMARY KEY CLUSTERED (id),
    CONSTRAINT UQ_course_ratings_student_course UNIQUE (student_id, course_id),
    CONSTRAINT FK_course_ratings_student FOREIGN KEY (student_id)
        REFERENCES dbo.users (id) ON DELETE NO ACTION ON UPDATE NO ACTION,
    CONSTRAINT FK_course_ratings_course FOREIGN KEY (course_id)
        REFERENCES dbo.courses (id) ON DELETE NO ACTION ON UPDATE NO ACTION,
    CONSTRAINT FK_course_ratings_enrollment_match FOREIGN KEY (enrollment_id, student_id, course_id)
        REFERENCES dbo.enrollments (id, student_id, course_id) ON DELETE NO ACTION ON UPDATE NO ACTION,
    CONSTRAINT CK_course_ratings_scale CHECK (rating BETWEEN 1 AND 10)
);

CREATE NONCLUSTERED INDEX IX_course_ratings_course ON dbo.course_ratings (course_id);
GO

-- 27. grade_audit_logs (Strictly immutable append-only grade-edit history)
CREATE TABLE dbo.grade_audit_logs (
    id                      BIGINT IDENTITY(1,1)    NOT NULL,
    attempt_id              BIGINT                  NOT NULL,
    enrollment_id           BIGINT                  NOT NULL,
    actor_user_id           BIGINT                  NOT NULL,
    old_correct_count       INT                     NOT NULL,
    new_correct_count       INT                     NOT NULL,
    old_score_percentage    DECIMAL(5,2)            NOT NULL,
    new_score_percentage    DECIMAL(5,2)            NOT NULL,
    old_passed              BIT                     NOT NULL,
    new_passed              BIT                     NOT NULL,
    reason                  NVARCHAR(1000)          NULL,
    created_at              DATETIME2(3)            NOT NULL CONSTRAINT DF_grade_audit_created DEFAULT (SYSUTCDATETIME()),

    CONSTRAINT PK_grade_audit_logs PRIMARY KEY CLUSTERED (id),
    CONSTRAINT UQ_grade_audit_id_enrollment UNIQUE (id, enrollment_id),
    CONSTRAINT FK_grade_audit_attempt_enrollment FOREIGN KEY (attempt_id, enrollment_id)
        REFERENCES dbo.assessment_attempts (id, enrollment_id) ON DELETE NO ACTION ON UPDATE NO ACTION,
    CONSTRAINT FK_grade_audit_actor FOREIGN KEY (actor_user_id)
        REFERENCES dbo.users (id) ON DELETE NO ACTION ON UPDATE NO ACTION,
    CONSTRAINT CK_grade_audit_bounds CHECK (
        old_correct_count >= 0
        AND new_correct_count >= 0
        AND old_score_percentage BETWEEN 0.00 AND 100.00
        AND new_score_percentage BETWEEN 0.00 AND 100.00
    )
);

CREATE NONCLUSTERED INDEX IX_grade_audit_attempt ON dbo.grade_audit_logs (attempt_id, created_at DESC);
CREATE NONCLUSTERED INDEX IX_grade_audit_enrollment ON dbo.grade_audit_logs (enrollment_id, created_at DESC);
GO

-- 28. student_activity_xp_states (Per-activity Cumulative Profile XP balance & @Version lock — Option A)
CREATE TABLE dbo.student_activity_xp_states (
    id                  BIGINT IDENTITY(1,1)    NOT NULL,
    student_id          BIGINT                  NOT NULL,
    enrollment_id       BIGINT                  NOT NULL,
    course_id           BIGINT                  NOT NULL,
    activity_type       NVARCHAR(25)            NOT NULL,
    lesson_key          UNIQUEIDENTIFIER        NULL,
    current_net_xp      INT                     NOT NULL CONSTRAINT DF_xp_states_net DEFAULT (0),
    last_activity_seq   INT                     NOT NULL CONSTRAINT DF_xp_states_seq DEFAULT (0),
    version             BIGINT                  NOT NULL CONSTRAINT DF_xp_states_version DEFAULT (0),
    updated_at          DATETIME2(3)            NOT NULL CONSTRAINT DF_xp_states_updated DEFAULT (SYSUTCDATETIME()),

    CONSTRAINT PK_student_activity_xp_states PRIMARY KEY CLUSTERED (id),
    CONSTRAINT UQ_xp_state_id_meta UNIQUE (id, student_id, enrollment_id, course_id, activity_type),
    CONSTRAINT UQ_xp_state_id_lesson_key UNIQUE (id, lesson_key),
    CONSTRAINT FK_xp_state_enrollment_match FOREIGN KEY (enrollment_id, student_id, course_id)
        REFERENCES dbo.enrollments (id, student_id, course_id) ON DELETE NO ACTION ON UPDATE NO ACTION,
    CONSTRAINT CK_xp_state_exact_bounds CHECK (
        last_activity_seq >= 0 AND (
            (activity_type IN (N'VIDEO_COMPLETION', N'LESSON_CHECK_PASS')
                AND lesson_key IS NOT NULL
                AND current_net_xp IN (0, 10))
            OR (activity_type = N'LESSON_EXERCISE_PASS'
                AND lesson_key IS NOT NULL
                AND current_net_xp IN (0, 20))
            OR (activity_type = N'FINAL_BOSS_BONUS'
                AND lesson_key IS NULL
                AND current_net_xp IN (0, 40))
        )
    )
);

CREATE UNIQUE NONCLUSTERED INDEX UX_xp_state_unique_lesson
    ON dbo.student_activity_xp_states (student_id, course_id, activity_type, lesson_key)
    WHERE lesson_key IS NOT NULL;

CREATE UNIQUE NONCLUSTERED INDEX UX_xp_state_unique_boss
    ON dbo.student_activity_xp_states (student_id, course_id, activity_type)
    WHERE lesson_key IS NULL;
GO

-- 29. xp_ledger_entries (Immutable append-only Historically Earned XP Ledger — Option A)
CREATE TABLE dbo.xp_ledger_entries (
    id                      BIGINT IDENTITY(1,1)    NOT NULL,
    activity_xp_state_id    BIGINT                  NOT NULL,
    activity_seq            INT                     NOT NULL,
    idempotency_key         NVARCHAR(160)           NOT NULL,
    student_id              BIGINT                  NOT NULL,
    enrollment_id           BIGINT                  NOT NULL,
    enrollment_cycle_id     BIGINT                  NOT NULL,
    course_id               BIGINT                  NOT NULL,
    activity_type           NVARCHAR(25)            NOT NULL,
    lesson_key              UNIQUEIDENTIFIER        NULL,
    event_reason            NVARCHAR(40)            NOT NULL,
    xp_delta                INT                     NOT NULL,
    resulting_net_xp        INT                     NOT NULL,
    reference_attempt_id    BIGINT                  NULL,
    reference_audit_log_id  BIGINT                  NULL,
    created_at              DATETIME2(3)            NOT NULL CONSTRAINT DF_xp_ledger_created DEFAULT (SYSUTCDATETIME()),

    CONSTRAINT PK_xp_ledger_entries PRIMARY KEY CLUSTERED (id),
    CONSTRAINT UQ_xp_ledger_idempotency_key UNIQUE (idempotency_key),
    CONSTRAINT UQ_xp_ledger_state_seq UNIQUE (activity_xp_state_id, activity_seq),
    CONSTRAINT FK_xp_ledger_state_meta FOREIGN KEY (activity_xp_state_id, student_id, enrollment_id, course_id, activity_type)
        REFERENCES dbo.student_activity_xp_states (id, student_id, enrollment_id, course_id, activity_type)
        ON DELETE NO ACTION ON UPDATE NO ACTION,
    CONSTRAINT FK_xp_ledger_state_lesson_key FOREIGN KEY (activity_xp_state_id, lesson_key)
        REFERENCES dbo.student_activity_xp_states (id, lesson_key)
        ON DELETE NO ACTION ON UPDATE NO ACTION,
    CONSTRAINT FK_xp_ledger_cycle_enrollment FOREIGN KEY (enrollment_cycle_id, enrollment_id)
        REFERENCES dbo.enrollment_cycles (id, enrollment_id)
        ON DELETE NO ACTION ON UPDATE NO ACTION,
    CONSTRAINT FK_xp_ledger_attempt_enrollment FOREIGN KEY (reference_attempt_id, enrollment_id)
        REFERENCES dbo.assessment_attempts (id, enrollment_id)
        ON DELETE NO ACTION ON UPDATE NO ACTION,
    CONSTRAINT FK_xp_ledger_audit_enrollment FOREIGN KEY (reference_audit_log_id, enrollment_id)
        REFERENCES dbo.grade_audit_logs (id, enrollment_id)
        ON DELETE NO ACTION ON UPDATE NO ACTION,
    CONSTRAINT CK_xp_ledger_valid CHECK (
        activity_seq >= 1
        AND LEN(LTRIM(RTRIM(idempotency_key))) > 0
        AND event_reason IN (
            N'INITIAL_COMPLETION',
            N'INSTRUCTOR_GRADE_RAISE',
            N'INSTRUCTOR_GRADE_LOWER_DEDUCT',
            N'PREREQUISITE_LOCK_SUSPEND',
            N'PREREQUISITE_UNLOCK_RESTORE'
        )
        AND (
            (activity_type IN (N'VIDEO_COMPLETION', N'LESSON_CHECK_PASS')
                AND lesson_key IS NOT NULL
                AND ((xp_delta = 10 AND resulting_net_xp = 10) OR (xp_delta = -10 AND resulting_net_xp = 0)))
            OR (activity_type = N'LESSON_EXERCISE_PASS'
                AND lesson_key IS NOT NULL
                AND ((xp_delta = 20 AND resulting_net_xp = 20) OR (xp_delta = -20 AND resulting_net_xp = 0)))
            OR (activity_type = N'FINAL_BOSS_BONUS'
                AND lesson_key IS NULL
                AND ((xp_delta = 40 AND resulting_net_xp = 40) OR (xp_delta = -40 AND resulting_net_xp = 0)))
        )
    )
);

CREATE NONCLUSTERED INDEX IX_xp_ledger_student_time ON dbo.xp_ledger_entries (student_id, created_at DESC);
CREATE NONCLUSTERED INDEX IX_xp_ledger_enrollment_cycle ON dbo.xp_ledger_entries (enrollment_cycle_id, created_at ASC);
GO

-- =============================================================================
-- Immutability & Terminal-State Protection Triggers (8 Triggers)
-- =============================================================================

-- Trigger 1: Protect COMPLETED enrollments from any modification or deletion (Decision 4 & P3-C3)
CREATE TRIGGER dbo.TR_enrollments_protect_completed
ON dbo.enrollments
AFTER UPDATE, DELETE
AS
BEGIN
    SET NOCOUNT ON;
    IF EXISTS (SELECT 1 FROM deleted WHERE status = N'COMPLETED')
    BEGIN
        THROW 50001, N'Completed enrollments are permanently terminal and cannot be modified, unlocked, or deleted.', 1;
    END
END;
GO

-- Trigger 2: Append-only immutability on enrollment_request_history
CREATE TRIGGER dbo.TR_enrollment_request_history_immutable
ON dbo.enrollment_request_history
INSTEAD OF UPDATE, DELETE
AS
BEGIN
    SET NOCOUNT ON;
    THROW 50002, N'enrollment_request_history is immutable and cannot be modified or deleted.', 1;
END;
GO

-- Trigger 3: Protect terminal cycles (PASSED / FAILED_RESET) from modification or deletion (Decision 5)
CREATE TRIGGER dbo.TR_enrollment_cycles_terminal_protection
ON dbo.enrollment_cycles
AFTER UPDATE, DELETE
AS
BEGIN
    SET NOCOUNT ON;
    IF NOT EXISTS (SELECT 1 FROM inserted)
    BEGIN
        THROW 50003, N'enrollment_cycles records cannot be deleted.', 1;
    END
    IF EXISTS (SELECT 1 FROM deleted WHERE status IN (N'PASSED', N'FAILED_RESET'))
    BEGIN
        THROW 50004, N'Terminal enrollment cycles (PASSED or FAILED_RESET) cannot be reopened or modified.', 1;
    END
END;
GO

-- Trigger 4: Protect assessment_attempts immutability & is_review_practice flag (Decision 3 & P3-C2)
CREATE TRIGGER dbo.TR_assessment_attempts_immutability
ON dbo.assessment_attempts
AFTER UPDATE, DELETE
AS
BEGIN
    SET NOCOUNT ON;
    IF NOT EXISTS (SELECT 1 FROM inserted)
    BEGIN
        THROW 50005, N'assessment_attempts records cannot be deleted.', 1;
    END

    IF EXISTS (
        SELECT 1
        FROM inserted i
        INNER JOIN deleted d ON i.id = d.id
        WHERE i.is_review_practice <> d.is_review_practice
    )
    BEGIN
        THROW 50006, N'assessment_attempts.is_review_practice is immutable after creation.', 1;
    END

    IF EXISTS (
        SELECT 1
        FROM inserted i
        INNER JOIN deleted d ON i.id = d.id
        WHERE d.status = N'SUBMITTED'
          AND (
              i.status <> N'SUBMITTED'
              OR i.enrollment_id <> d.enrollment_id
              OR i.enrollment_cycle_id <> d.enrollment_cycle_id
              OR i.course_id <> d.course_id
              OR i.course_version_id <> d.course_version_id
              OR i.assessment_id <> d.assessment_id
              OR i.assessment_type <> d.assessment_type
              OR ISNULL(CAST(i.lesson_key AS NVARCHAR(36)), N'') <> ISNULL(CAST(d.lesson_key AS NVARCHAR(36)), N'')
              OR ISNULL(i.model_slot, 0) <> ISNULL(d.model_slot, 0)
              OR i.attempt_number <> d.attempt_number
              OR i.total_questions <> d.total_questions
              OR ISNULL(i.passing_correct_count_snapshot, -1) <> ISNULL(d.passing_correct_count_snapshot, -1)
              OR ISNULL(i.passing_percentage_snapshot, -1.00) <> ISNULL(d.passing_percentage_snapshot, -1.00)
              OR ISNULL(i.auto_correct_count, -1) <> ISNULL(d.auto_correct_count, -1)
              OR i.started_at <> d.started_at
              OR i.submitted_at <> d.submitted_at
          )
    )
    BEGIN
        THROW 50007, N'Submitted assessment_attempts snapshot columns and status cannot be modified.', 1;
    END

    IF EXISTS (
        SELECT 1
        FROM inserted i
        INNER JOIN deleted d ON i.id = d.id
        INNER JOIN dbo.enrollments e ON e.id = i.enrollment_id
        WHERE d.status = N'SUBMITTED'
          AND (
              ISNULL(i.effective_correct_count, -1) <> ISNULL(d.effective_correct_count, -1)
              OR ISNULL(i.effective_score_percentage, -1.00) <> ISNULL(d.effective_score_percentage, -1.00)
              OR ISNULL(i.passed, 0) <> ISNULL(d.passed, 0)
              OR i.is_grade_overridden <> d.is_grade_overridden
          )
          AND (d.is_review_practice = 1 OR e.grades_locked = 1)
    )
    BEGIN
        THROW 50008, N'Grades cannot be modified for review practice attempts or locked/completed enrollments.', 1;
    END
END;
GO

-- Trigger 5: Append-only immutability on assessment_attempt_answers
CREATE TRIGGER dbo.TR_attempt_answers_immutable
ON dbo.assessment_attempt_answers
INSTEAD OF UPDATE, DELETE
AS
BEGIN
    SET NOCOUNT ON;
    THROW 50009, N'assessment_attempt_answers is immutable and cannot be modified or deleted.', 1;
END;
GO

-- Trigger 6: Append-only immutability on course_ratings (FR-RATE-04)
CREATE TRIGGER dbo.TR_course_ratings_immutable
ON dbo.course_ratings
INSTEAD OF UPDATE, DELETE
AS
BEGIN
    SET NOCOUNT ON;
    THROW 50010, N'course_ratings is immutable and cannot be modified or deleted.', 1;
END;
GO

-- Trigger 7: Append-only immutability on grade_audit_logs (NFR-SEC-05, NFR-DATA-02)
CREATE TRIGGER dbo.TR_grade_audit_logs_immutable
ON dbo.grade_audit_logs
INSTEAD OF UPDATE, DELETE
AS
BEGIN
    SET NOCOUNT ON;
    THROW 50011, N'grade_audit_logs is immutable and cannot be modified or deleted.', 1;
END;
GO

-- Trigger 8: Append-only row immutability on xp_ledger_entries (zero XP business logic per Decision 2)
CREATE TRIGGER dbo.TR_xp_ledger_entries_immutable
ON dbo.xp_ledger_entries
INSTEAD OF UPDATE, DELETE
AS
BEGIN
    SET NOCOUNT ON;
    THROW 50012, N'xp_ledger_entries is immutable and cannot be modified or deleted.', 1;
END;
GO
