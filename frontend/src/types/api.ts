export type UserRole = 'STUDENT' | 'INSTRUCTOR' | 'ADMIN';
export type AccountStatus = 'ACTIVE' | 'DEACTIVATED';
export type InstructorApprovalStatus =
  | 'PENDING_VERIFICATION'
  | 'PENDING_APPROVAL'
  | 'APPROVED'
  | 'REJECTED';

export type CoursePublicationStatus = 'DRAFT_ONLY' | 'PUBLISHED' | 'UNPUBLISHED';
export type CourseVersionApprovalStatus =
  | 'DRAFT'
  | 'PENDING'
  | 'APPROVED_PUBLISHED'
  | 'ARCHIVED_PUBLISHED'
  | 'REJECTED';
export type VideoSourceType = 'UPLOADED_FILE' | 'EXTERNAL_URL';
export type ExternalVideoProvider = 'YOUTUBE' | 'VIMEO';
export type AssessmentType = 'LESSON_CHECK' | 'LESSON_EXERCISE' | 'FINAL_BOSS_MODEL';
export type QuestionType = 'MULTIPLE_CHOICE' | 'TRUE_FALSE';

export type EnrollmentStatus =
  | 'PENDING'
  | 'REJECTED'
  | 'CANCELLED'
  | 'NOT_STARTED'
  | 'IN_PROGRESS'
  | 'COMPLETED'
  | 'UNENROLLED';

export type NotificationType =
  | 'ENROLLMENT_REQUESTED'
  | 'ENROLLMENT_APPROVED'
  | 'ENROLLMENT_REJECTED'
  | 'INSTRUCTOR_APPROVED'
  | 'INSTRUCTOR_REJECTED'
  | 'COURSE_APPROVED'
  | 'COURSE_REJECTED'
  | 'COURSE_CONTENT_UPDATED'
  | 'FINAL_BOSS_UNLOCKED';

export interface PageResponse<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
  first: boolean;
  last: boolean;
}

export interface MessageResponse {
  message: string;
}

export interface ProblemDetailError {
  status: number;
  errorCode?: string;
  title?: string;
  detail?: string;
  errors?: Record<string, string>;
  fieldErrors?: Record<string, string>;
}

export interface AuthResponse {
  accessToken: string;
  tokenType: string;
  expiresInSeconds: number;
  userId: number;
  displayName: string;
  email: string;
  role: UserRole;
  instructorApprovalStatus: InstructorApprovalStatus | null;
}

export interface MeResponse {
  userId: number;
  displayName: string;
  email: string;
  role: UserRole;
  emailVerified: boolean;
  accountStatus: AccountStatus;
  avatarPublicId: string | null;
  avatarUrl?: string | null;
  pendingEmailChange: string | null;
  completedCoursesCount: number | null;
  profileLevel: number | null;
  cumulativeXp: number | null;
  bio: string | null;
  instructorApprovalStatus: InstructorApprovalStatus | null;
  latestRejectionReason: string | null;
  createdAt: string;
}

export interface CategoryResponse {
  id: number;
  slug: string;
  name: string;
  description: string;
  displayOrder: number;
}

export interface CourseCatalogItem {
  courseId: number;
  versionNumber: number;
  name: string;
  description: string;
  category: CategoryResponse;
  targetAudience: string;
  difficultyLevel: number;
  courseImageUrl: string | null;
  instructorId: number;
  instructorName: string;
  lessonCount: number;
  totalRequiredLessonXp: number;
  averageRating: number | null;
  ratingCount: number;
  publishedAt: string | null;
  favorited: boolean;
}

export interface PublicLessonSummary {
  lessonKey: string;
  title: string;
  description: string | null;
  displayOrder: number;
  videoSourceType: VideoSourceType;
}

export interface PublicCourseDetail {
  courseId: number;
  versionNumber: number;
  name: string;
  description: string;
  category: CategoryResponse;
  targetAudience: string;
  difficultyLevel: number;
  courseImageUrl: string | null;
  instructorId: number;
  instructorName: string;
  instructorBio: string | null;
  lessonCount: number;
  materialCount: number;
  totalRequiredLessonXp: number;
  averageRating: number | null;
  ratingCount: number;
  publishedAt: string | null;
  favorited: boolean;
  syllabus: PublicLessonSummary[];
}

export interface StudentEnrollment {
  enrollmentId: number;
  courseId: number;
  courseName: string;
  categoryName: string;
  difficultyLevel: number;
  courseImageUrl: string | null;
  coursePublicationStatus: CoursePublicationStatus;
  instructorId: number;
  instructorName: string;
  status: EnrollmentStatus;
  hasStarted: boolean;
  activeCycleNumber: number | null;
  currentCourseXp: number;
  totalRequiredLessonXp: number;
  progressPercentage: number;
  finalBossUnlocked: boolean;
  gradesLocked: boolean;
  startedAt: string | null;
  completedAt: string | null;
  completedCourseXp: number | null;
  updatedAt: string;
}

export interface ClassroomLesson {
  lessonId: number;
  lessonKey: string;
  title: string;
  description: string | null;
  displayOrder: number;
  unlocked: boolean;
  videoSourceType: VideoSourceType;
  videoStreamUrl: string | null;
  externalVideoProvider: ExternalVideoProvider | null;
  externalVideoEmbedUrl: string | null;
  videoCompleted: boolean;
  checkPassed: boolean;
  checkQuestionCount: number;
  checkPassingCorrectCount: number;
  exerciseUnlocked: boolean;
  exercisePassed: boolean;
  exerciseQuestionCount: number;
  exercisePassingCorrectCount: number;
  lessonXpEarned: number;
}

export interface ClassroomMaterial {
  materialId: number;
  title: string;
  description: string | null;
  displayOrder: number;
  originalFilename: string;
  mimeType: string;
  sizeBytes: number;
  downloadUrl: string;
}

export interface ClassroomCourse {
  enrollmentId: number;
  courseId: number;
  courseVersionId: number;
  versionNumber: number;
  courseName: string;
  courseDescription: string;
  categoryName: string;
  difficultyLevel: number;
  courseImageUrl: string | null;
  instructorName: string;
  enrollmentStatus: EnrollmentStatus;
  activeCycleNumber: number | null;
  finalBossAttemptsUsed: number;
  currentCourseXp: number;
  totalRequiredLessonXp: number;
  progressPercentage: number;
  finalBossUnlocked: boolean;
  gradesLocked: boolean;
  lessons: ClassroomLesson[];
  materials: ClassroomMaterial[];
}

export interface StudentOptionView {
  optionId: number;
  optionText: string;
  displayOrder: number;
}

export interface StudentQuestionView {
  questionId: number;
  questionType: QuestionType;
  questionText: string;
  displayOrder: number;
  options: StudentOptionView[];
}

export interface AttemptSummaryView {
  attemptId: number;
  attemptNumber: number;
  reviewPractice: boolean;
  totalQuestions: number;
  effectiveCorrectCount: number;
  effectiveScorePercentage: number;
  passed: boolean;
  gradeOverridden: boolean;
  submittedAt: string;
}

export interface StudentAssessmentView {
  assessmentId: number;
  assessmentType: AssessmentType;
  lessonKey: string;
  lessonTitle: string;
  totalQuestions: number;
  passingCorrectCount: number;
  reviewPracticeMode: boolean;
  questions: StudentQuestionView[];
  recentAttempts: AttemptSummaryView[];
}

export interface AssessmentSubmissionResult {
  attemptId: number;
  assessmentType: AssessmentType;
  lessonKey: string;
  attemptNumber: number;
  reviewPractice: boolean;
  totalQuestions: number;
  correctCount: number;
  passingCorrectCount: number;
  scorePercentage: number;
  passed: boolean;
  profileXpDelta: number;
  exerciseUnlocked: boolean;
  currentCourseXp: number;
  totalRequiredLessonXp: number;
  progressPercentage: number;
  finalBossUnlocked: boolean;
  submittedAt: string;
  feedback: { questionId: number; selectedOptionId: number | null; correct: boolean }[];
}

export interface VideoCompletionResult {
  lessonKey: string;
  alreadyCompleted: boolean;
  profileXpDelta: number;
  currentCourseXp: number;
  totalRequiredLessonXp: number;
  progressPercentage: number;
  finalBossUnlocked: boolean;
  completedAt: string;
}

export interface FinalBossStatus {
  courseId: number;
  completed: boolean;
  unlocked: boolean;
  activeCycleNumber: number | null;
  attemptsUsedInActiveCycle: number;
  attemptsRemainingInActiveCycle: number;
  questionsPerModel: number;
  passingPercentage: number;
  hasInProgressAttempt: boolean;
  inProgressAttemptId: number | null;
  completedPassingAttemptId: number | null;
  completedCourseXp: number | null;
  completedAt: string | null;
}

export interface FinalBossAttemptView {
  attemptId: number;
  courseId: number;
  cycleNumber: number;
  attemptNumber: number;
  attemptsRemainingAfterThis: number;
  totalQuestions: number;
  passingPercentage: number;
  startedAt: string;
  questions: StudentQuestionView[];
}

export interface IncorrectAnswerReviewItem {
  questionId: number;
  questionText: string;
  selectedOptionId: number | null;
  selectedOptionText: string | null;
}

export interface FinalBossSubmissionResult {
  attemptId: number;
  cycleNumber: number;
  attemptNumber: number;
  totalQuestions: number;
  correctCount: number;
  scorePercentage: number;
  passingPercentage: number;
  passed: boolean;
  courseCompleted: boolean;
  cycleResetTriggered: boolean;
  nextCycleNumber: number | null;
  attemptsRemainingInCycle: number;
  finalBossBonusXpAwarded: number;
  currentCourseXp: number;
  progressPercentage: number;
  updatedProfileLevel: number | null;
  updatedCumulativeXp: number;
  submittedAt: string;
  incorrectAnswers: IncorrectAnswerReviewItem[];
}

export interface NotificationItem {
  id: number;
  type: NotificationType;
  title: string;
  message: string;
  referenceEntityType: string | null;
  referenceEntityId: number | null;
  read: boolean;
  readAt: string | null;
  createdAt: string;
}

export interface CourseRatingResponse {
  ratingId: number;
  courseId: number;
  rating: number;
  courseAverageRating: number;
  courseRatingCount: number;
  createdAt: string;
}

export interface InstructorCourseSummary {
  courseId: number;
  publicationStatus: CoursePublicationStatus;
  hasEverBeenPublished: boolean;
  currentPublishedVersionId: number | null;
  latestVersionId: number | null;
  latestVersionNumber: number;
  latestApprovalStatus: CourseVersionApprovalStatus | null;
  name: string;
  categoryName: string;
  difficultyLevel: number;
  courseImageUrl: string | null;
  averageRating: number | null;
  ratingCount: number;
  lessonCount: number;
  publishedAt: string | null;
  unpublishedAt: string | null;
  updatedAt: string;
}

export interface QuestionOptionDetail {
  id: number;
  optionText: string;
  correct: boolean;
  displayOrder: number;
}

export interface QuestionDetail {
  id: number;
  questionType: QuestionType;
  questionText: string;
  displayOrder: number;
  options: QuestionOptionDetail[];
}

export interface AssessmentDetail {
  id: number;
  assessmentType: AssessmentType;
  lessonId: number | null;
  lessonKey: string | null;
  modelSlot: number | null;
  passingCorrectCount: number | null;
  questions: QuestionDetail[];
}

export interface LessonDetail {
  id: number;
  lessonKey: string;
  title: string;
  description: string | null;
  displayOrder: number;
  videoSourceType: VideoSourceType;
  videoMediaPublicId: string | null;
  videoUrl: string | null;
  externalVideoProvider: ExternalVideoProvider | null;
  externalVideoId: string | null;
  externalVideoEmbedUrl: string | null;
  lessonCheck: AssessmentDetail | null;
  lessonExercise: AssessmentDetail | null;
}

export interface LearningMaterialDetail {
  id: number;
  title: string;
  description: string | null;
  displayOrder: number;
  mediaPublicId: string;
  originalFilename: string;
  mimeType: string;
  sizeBytes: number;
  url: string;
}

export interface CourseVersionDetail {
  courseId: number;
  versionId: number;
  versionNumber: number;
  publicationStatus: CoursePublicationStatus;
  approvalStatus: CourseVersionApprovalStatus;
  hasEverBeenPublished: boolean;
  name: string;
  description: string;
  category: CategoryResponse;
  targetAudience: string;
  difficultyLevel: number;
  courseImagePublicId: string | null;
  courseImageUrl: string | null;
  totalRequiredLessonXp: number;
  instructorId: number;
  instructorName: string;
  submittedAt: string | null;
  reviewedAt: string | null;
  rejectionReason: string | null;
  createdAt: string;
  updatedAt: string;
  lessons: LessonDetail[];
  materials: LearningMaterialDetail[];
  finalBossConfig: { questionsPerModel: number; passingPercentage: number; updatedAt: string } | null;
  finalBossModels: AssessmentDetail[];
}

export interface InstructorEnrollmentRequest {
  enrollmentId: number;
  courseId: number;
  courseName: string;
  studentId: number;
  studentName: string;
  studentEmail: string;
  status: EnrollmentStatus;
  returningStudent: boolean;
  preservedCourseXp: number;
  preservedProgressPercentage: number;
  requestedAt: string;
}

export interface InstructorCourseStudent {
  enrollmentId: number;
  studentId: number;
  studentName: string;
  studentEmail: string;
  status: EnrollmentStatus;
  hasStarted: boolean;
  activeCycleNumber: number | null;
  currentCourseXp: number;
  progressPercentage: number;
  finalBossUnlocked: boolean;
  gradesLocked: boolean;
  startedAt: string | null;
  completedAt: string | null;
  completedCourseXp: number | null;
}

export interface StudentGradebook {
  enrollmentId: number;
  courseId: number;
  studentId: number;
  studentName: string;
  studentEmail: string;
  enrollmentStatus: EnrollmentStatus;
  activeCycleNumber: number | null;
  currentCourseXp: number;
  progressPercentage: number;
  finalBossUnlocked: boolean;
  gradesLocked: boolean;
  startedAt: string | null;
  completedAt: string | null;
  activeCycleAttempts: {
    attemptId: number;
    assessmentType: AssessmentType;
    lessonKey: string | null;
    modelSlot: number | null;
    attemptNumber: number;
    reviewPractice: boolean;
    totalQuestions: number;
    autoCorrectCount: number;
    effectiveCorrectCount: number;
    effectiveScorePercentage: number;
    passed: boolean;
    gradeOverridden: boolean;
    editable: boolean;
    submittedAt: string;
  }[];
  auditLogs: {
    id: number;
    attemptId: number;
    actorUserId: number;
    actorName: string;
    oldCorrectCount: number;
    newCorrectCount: number;
    oldScorePercentage: number;
    newScorePercentage: number;
    oldPassed: boolean;
    newPassed: boolean;
    reason: string | null;
    createdAt: string;
  }[];
}

export interface AdminStats {
  totalStudents: number;
  totalInstructors: number;
  currentlyPublishedCourses: number;
}

export interface InstructorApplicationSummary {
  applicationId: number;
  instructorUserId: number;
  displayName: string;
  email: string;
  emailVerified: boolean;
  submittedAt: string;
}

export interface AdminCourseSubmissionSummary {
  courseId: number;
  versionId: number;
  versionNumber: number;
  updateVersion: boolean;
  name: string;
  categoryName: string;
  difficultyLevel: number;
  instructorId: number;
  instructorName: string;
  instructorEmail: string;
  lessonCount: number;
  totalRequiredLessonXp: number;
  submittedAt: string;
}

export interface AdminUserSummary {
  userId: number;
  displayName: string;
  email: string;
  role: UserRole;
  emailVerified: boolean;
  accountStatus: AccountStatus;
  instructorApprovalStatus: InstructorApprovalStatus | null;
  createdAt: string;
}
