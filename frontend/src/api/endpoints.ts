import { api } from './client';
import type {
  AdminCourseSubmissionSummary,
  AdminStats,
  AdminUserSummary,
  AssessmentSubmissionResult,
  AuthResponse,
  CategoryResponse,
  ClassroomCourse,
  CourseCatalogItem,
  CourseRatingResponse,
  CourseVersionDetail,
  EnrollmentStatus,
  FinalBossAttemptView,
  FinalBossStatus,
  FinalBossSubmissionResult,
  InstructorApplicationSummary,
  InstructorCourseStudent,
  InstructorCourseSummary,
  InstructorEnrollmentRequest,
  MeResponse,
  MessageResponse,
  NotificationItem,
  PageResponse,
  PublicCourseDetail,
  QuestionType,
  StudentAssessmentView,
  StudentEnrollment,
  StudentGradebook,
  VideoCompletionResult,
  VideoSourceType,
} from '../types/api';

// === Auth & Profile ===
export const authApi = {
  login: (email: string, password: string) =>
    api.post<AuthResponse>('/auth/login', { email, password }).then((r) => r.data),
  refresh: () => api.post<AuthResponse>('/auth/refresh', {}).then((r) => r.data),
  logout: () => api.post<MessageResponse>('/auth/logout').then((r) => r.data),
  heartbeat: () => api.post<void>('/auth/heartbeat'),
  registerStudent: (payload: { displayName: string; email: string; password: string; passwordConfirmation: string }) =>
    api.post<MessageResponse>('/auth/register/student', payload).then((r) => r.data),
  registerInstructor: (payload: { displayName: string; email: string; password: string; passwordConfirmation: string }) =>
    api.post<MessageResponse>('/auth/register/instructor', payload).then((r) => r.data),
  verifyEmail: (token: string) => api.post<MessageResponse>('/auth/verify-email', { token }).then((r) => r.data),
  resendVerification: (email: string) =>
    api.post<MessageResponse>('/auth/verify-email/resend', { email }).then((r) => r.data),
  forgotPassword: (email: string) =>
    api.post<MessageResponse>('/auth/password/forgot', { email }).then((r) => r.data),
  resetPassword: (payload: { token: string; newPassword: string; newPasswordConfirmation: string }) =>
    api.post<MessageResponse>('/auth/password/reset', payload).then((r) => r.data),
  getMe: () => api.get<MeResponse>('/me').then((r) => r.data),
  updateProfile: (payload: { displayName: string; bio?: string | null }) =>
    api.patch<MeResponse>('/me/profile', payload).then((r) => r.data),
  uploadAvatar: (file: File) => {
    const fd = new FormData();
    fd.append('file', file);
    return api.post<MeResponse>('/me/profile/avatar', fd, { headers: { 'Content-Type': 'multipart/form-data' } }).then((r) => r.data);
  },
  changePassword: (payload: { currentPassword: string; newPassword: string; newPasswordConfirmation: string }) =>
    api.put<MessageResponse>('/me/password', payload).then((r) => r.data),
  requestEmailChange: (newEmail: string) =>
    api.post<MessageResponse>('/me/email-change', { newEmail }).then((r) => r.data),
  cancelEmailChange: () =>
    api.delete<MessageResponse>('/me/email-change').then((r) => r.data),
  verifyEmailChange: (token: string) =>
    api.post<MessageResponse>('/me/email-change/verify', { token }).then((r) => r.data),
  reapplyInstructor: () => api.post<MeResponse>('/me/instructor-application/reapply').then((r) => r.data),
};

// === Discovery & Favorites ===
export const discoveryApi = {
  listCategories: () => api.get<CategoryResponse[]>('/categories').then((r) => r.data),
  searchCourses: (params: {
    q?: string;
    categorySlug?: string;
    difficultyLevel?: number;
    sort?: string;
    page?: number;
    size?: number;
  }) => api.get<PageResponse<CourseCatalogItem>>('/courses', { params }).then((r) => r.data),
  getCourseDetail: (courseId: number) => api.get<PublicCourseDetail>(`/courses/${courseId}`).then((r) => r.data),
  listFavorites: (page = 0, size = 20) =>
    api.get<PageResponse<CourseCatalogItem>>('/me/favorites', { params: { page, size } }).then((r) => r.data),
  addFavorite: (courseId: number) => api.post<MessageResponse>(`/me/favorites/${courseId}`).then((r) => r.data),
  removeFavorite: (courseId: number) => api.delete<MessageResponse>(`/me/favorites/${courseId}`).then((r) => r.data),
};

// === Student Enrollments, Classroom, Final Boss, Ratings & Notifications ===
export const studentApi = {
  requestEnrollment: (courseId: number) =>
    api.post<StudentEnrollment>(`/me/enrollments/${courseId}`).then((r) => r.data),
  getEnrollment: (courseId: number) =>
    api.get<StudentEnrollment>(`/me/enrollments/${courseId}`).then((r) => r.data),
  cancelRequest: (courseId: number) =>
    api.delete<StudentEnrollment>(`/me/enrollments/${courseId}/request`).then((r) => r.data),
  startAdventure: (courseId: number) =>
    api.post<StudentEnrollment>(`/me/enrollments/${courseId}/start`).then((r) => r.data),
  unenroll: (courseId: number) =>
    api.post<StudentEnrollment>(`/me/enrollments/${courseId}/unenroll`).then((r) => r.data),
  listMyAdventures: (page = 0, size = 50) =>
    api.get<PageResponse<StudentEnrollment>>('/me/adventures', { params: { page, size } }).then((r) => r.data),
  listMyRequests: (page = 0, size = 50) =>
    api.get<PageResponse<StudentEnrollment>>('/me/enrollment-requests', { params: { page, size } }).then((r) => r.data),
  listCompletedAdventures: (page = 0, size = 50) =>
    api.get<PageResponse<StudentEnrollment>>('/me/completed-adventures', { params: { page, size } }).then((r) => r.data),

  getClassroom: (courseId: number) => api.get<ClassroomCourse>(`/learning/courses/${courseId}`).then((r) => r.data),
  markVideoCompleted: (courseId: number, lessonKey: string) =>
    api.post<VideoCompletionResult>(`/learning/courses/${courseId}/lessons/${lessonKey}/video-complete`).then((r) => r.data),
  getLessonCheck: (courseId: number, lessonKey: string) =>
    api.get<StudentAssessmentView>(`/learning/courses/${courseId}/lessons/${lessonKey}/check`).then((r) => r.data),
  submitLessonCheck: (courseId: number, lessonKey: string, answers: { questionId: number; selectedOptionId: number | null }[]) =>
    api.post<AssessmentSubmissionResult>(`/learning/courses/${courseId}/lessons/${lessonKey}/check/submit`, { answers }).then((r) => r.data),
  getLessonExercise: (courseId: number, lessonKey: string) =>
    api.get<StudentAssessmentView>(`/learning/courses/${courseId}/lessons/${lessonKey}/exercise`).then((r) => r.data),
  submitLessonExercise: (courseId: number, lessonKey: string, answers: { questionId: number; selectedOptionId: number | null }[]) =>
    api.post<AssessmentSubmissionResult>(`/learning/courses/${courseId}/lessons/${lessonKey}/exercise/submit`, { answers }).then((r) => r.data),

  getFinalBossStatus: (courseId: number) =>
    api.get<FinalBossStatus>(`/learning/courses/${courseId}/final-boss`).then((r) => r.data),
  startFinalBoss: (courseId: number) =>
    api.post<FinalBossAttemptView>(`/learning/courses/${courseId}/final-boss/start`).then((r) => r.data),
  submitFinalBoss: (courseId: number, attemptId: number, answers: { questionId: number; selectedOptionId: number | null }[]) =>
    api.post<FinalBossSubmissionResult>(`/learning/courses/${courseId}/final-boss/attempts/${attemptId}/submit`, { answers }).then((r) => r.data),

  submitRating: (courseId: number, rating: number) =>
    api.post<CourseRatingResponse>(`/me/courses/${courseId}/rating`, { rating }).then((r) => r.data),
  getMyRating: (courseId: number) =>
    api.get<CourseRatingResponse>(`/me/courses/${courseId}/rating`).then((r) => r.data),
};

export const notificationApi = {
  list: (unreadOnly = false, page = 0, size = 20) =>
    api.get<PageResponse<NotificationItem>>('/me/notifications', { params: { unreadOnly, page, size } }).then((r) => r.data),
  unreadCount: () => api.get<{ unreadCount: number }>('/me/notifications/unread-count').then((r) => r.data.unreadCount),
  markRead: (id: number) => api.post<NotificationItem>(`/me/notifications/${id}/read`).then((r) => r.data),
  markAllRead: () => api.post<{ updatedCount: number }>('/me/notifications/read-all').then((r) => r.data),
};

export interface QuestionDraftInput {
  questionType: QuestionType;
  questionText: string;
  options: { optionText: string; correct: boolean }[];
}

// === Instructor APIs ===
export const instructorApi = {
  listMyCourses: (page = 0, size = 50) =>
    api.get<PageResponse<InstructorCourseSummary>>('/instructor/courses', { params: { page, size } }).then((r) => r.data),
  createCourse: (payload: { name: string; description: string; categoryId: number; targetAudience: string; difficultyLevel: number }) =>
    api.post<CourseVersionDetail>('/instructor/courses', payload).then((r) => r.data),
  deleteDraftCourse: (courseId: number) =>
    api.delete<MessageResponse>(`/instructor/courses/${courseId}`).then((r) => r.data),
  unpublishCourse: (courseId: number) =>
    api.post<MessageResponse>(`/instructor/courses/${courseId}/unpublish`).then((r) => r.data),
  republishCourse: (courseId: number) =>
    api.post<MessageResponse>(`/instructor/courses/${courseId}/republish`).then((r) => r.data),
  listVersions: (courseId: number) =>
    api.get<CourseVersionDetail[]>(`/instructor/courses/${courseId}/versions`).then((r) => r.data),
  createUpdateVersion: (courseId: number) =>
    api.post<CourseVersionDetail>(`/instructor/courses/${courseId}/versions`).then((r) => r.data),
  getVersion: (courseId: number, versionId: number) =>
    api.get<CourseVersionDetail>(`/instructor/courses/${courseId}/versions/${versionId}`).then((r) => r.data),
  updateMetadata: (
    courseId: number,
    versionId: number,
    payload: { name: string; description: string; categoryId: number; targetAudience: string; difficultyLevel: number }
  ) => api.put<CourseVersionDetail>(`/instructor/courses/${courseId}/versions/${versionId}`, payload).then((r) => r.data),
  deleteDraftVersion: (courseId: number, versionId: number) =>
    api.delete<MessageResponse>(`/instructor/courses/${courseId}/versions/${versionId}`).then((r) => r.data),
  uploadCourseImage: (courseId: number, versionId: number, file: File) => {
    const fd = new FormData();
    fd.append('file', file);
    return api
      .post<CourseVersionDetail>(`/instructor/courses/${courseId}/versions/${versionId}/image`, fd, {
        headers: { 'Content-Type': 'multipart/form-data' },
      })
      .then((r) => r.data);
  },
  uploadMedia: (category: 'COURSE_VIDEO' | 'LEARNING_MATERIAL', file: File) => {
    const fd = new FormData();
    fd.append('file', file);
    return api
      .post<{ publicId: string; url: string; originalFilename: string }>(`/instructor/media/upload?category=${category}`, fd, {
        headers: { 'Content-Type': 'multipart/form-data' },
      })
      .then((r) => r.data);
  },
  addLesson: (
    courseId: number,
    versionId: number,
    payload: { title: string; description?: string; videoSourceType: VideoSourceType; videoMediaPublicId?: string; externalVideoUrl?: string }
  ) => api.post<CourseVersionDetail>(`/instructor/courses/${courseId}/versions/${versionId}/lessons`, payload).then((r) => r.data),
  updateLesson: (
    courseId: number,
    versionId: number,
    lessonId: number,
    payload: { title: string; description?: string; videoSourceType: VideoSourceType; videoMediaPublicId?: string; externalVideoUrl?: string }
  ) => api.put<CourseVersionDetail>(`/instructor/courses/${courseId}/versions/${versionId}/lessons/${lessonId}`, payload).then((r) => r.data),
  reorderLessons: (courseId: number, versionId: number, orderedIds: number[]) =>
    api.put<CourseVersionDetail>(`/instructor/courses/${courseId}/versions/${versionId}/lessons/reorder`, { orderedIds }).then((r) => r.data),
  deleteLesson: (courseId: number, versionId: number, lessonId: number) =>
    api.delete<CourseVersionDetail>(`/instructor/courses/${courseId}/versions/${versionId}/lessons/${lessonId}`).then((r) => r.data),
  upsertCheck: (courseId: number, versionId: number, lessonId: number, questions: QuestionDraftInput[]) =>
    api.put<CourseVersionDetail>(`/instructor/courses/${courseId}/versions/${versionId}/lessons/${lessonId}/check`, { questions }).then((r) => r.data),
  upsertExercise: (courseId: number, versionId: number, lessonId: number, passingCorrectCount: number, questions: QuestionDraftInput[]) =>
    api.put<CourseVersionDetail>(`/instructor/courses/${courseId}/versions/${versionId}/lessons/${lessonId}/exercise`, { passingCorrectCount, questions }).then((r) => r.data),
  addMaterial: (courseId: number, versionId: number, payload: { title: string; description?: string; mediaPublicId: string }) =>
    api.post<CourseVersionDetail>(`/instructor/courses/${courseId}/versions/${versionId}/materials`, payload).then((r) => r.data),
  deleteMaterial: (courseId: number, versionId: number, materialId: number) =>
    api.delete<CourseVersionDetail>(`/instructor/courses/${courseId}/versions/${versionId}/materials/${materialId}`).then((r) => r.data),
  upsertBossConfig: (courseId: number, versionId: number, questionsPerModel: number, passingPercentage: number) =>
    api.put<CourseVersionDetail>(`/instructor/courses/${courseId}/versions/${versionId}/final-boss/config`, { questionsPerModel, passingPercentage }).then((r) => r.data),
  upsertBossModel: (courseId: number, versionId: number, slot: number, questions: QuestionDraftInput[]) =>
    api.put<CourseVersionDetail>(`/instructor/courses/${courseId}/versions/${versionId}/final-boss/models/${slot}`, { questions }).then((r) => r.data),
  submitVersion: (courseId: number, versionId: number) =>
    api.post<CourseVersionDetail>(`/instructor/courses/${courseId}/versions/${versionId}/submit`).then((r) => r.data),

  listPendingEnrollments: (courseId?: number, page = 0, size = 50) =>
    api.get<PageResponse<InstructorEnrollmentRequest>>('/instructor/enrollment-requests', { params: { courseId, page, size } }).then((r) => r.data),
  approveEnrollment: (enrollmentId: number) =>
    api.post<MessageResponse>(`/instructor/enrollment-requests/${enrollmentId}/approve`).then((r) => r.data),
  rejectEnrollment: (enrollmentId: number, notes?: string) =>
    api.post<MessageResponse>(`/instructor/enrollment-requests/${enrollmentId}/reject`, { notes }).then((r) => r.data),
  listCourseStudents: (courseId: number, status?: EnrollmentStatus, page = 0, size = 50) =>
    api.get<PageResponse<InstructorCourseStudent>>(`/instructor/courses/${courseId}/students`, { params: { status, page, size } }).then((r) => r.data),
  getGradebook: (courseId: number, enrollmentId: number) =>
    api.get<StudentGradebook>(`/instructor/courses/${courseId}/enrollments/${enrollmentId}/grades`).then((r) => r.data),
  editGrade: (attemptId: number, newCorrectCount: number, reason?: string) =>
    api.put<StudentGradebook>(`/instructor/attempts/${attemptId}/grade`, { newCorrectCount, reason }).then((r) => r.data),
};

// === Admin APIs ===
export const adminApi = {
  getStats: () => api.get<AdminStats>('/admin/stats').then((r) => r.data),
  listInstructorApps: (page = 0, size = 50) =>
    api.get<PageResponse<InstructorApplicationSummary>>('/admin/instructor-applications', { params: { page, size } }).then((r) => r.data),
  approveInstructor: (id: number) =>
    api.post<MessageResponse>(`/admin/instructor-applications/${id}/approve`).then((r) => r.data),
  rejectInstructor: (id: number, reason: string) =>
    api.post<MessageResponse>(`/admin/instructor-applications/${id}/reject`, { reason }).then((r) => r.data),
  listCourseSubmissions: (page = 0, size = 50) =>
    api.get<PageResponse<AdminCourseSubmissionSummary>>('/admin/course-submissions', { params: { page, size } }).then((r) => r.data),
  getCourseSubmission: (versionId: number) =>
    api.get<CourseVersionDetail>(`/admin/course-submissions/${versionId}`).then((r) => r.data),
  approveCourseSubmission: (versionId: number) =>
    api.post<CourseVersionDetail>(`/admin/course-submissions/${versionId}/approve`).then((r) => r.data),
  rejectCourseSubmission: (versionId: number, reason: string) =>
    api.post<CourseVersionDetail>(`/admin/course-submissions/${versionId}/reject`, { reason }).then((r) => r.data),
  listUsers: (params: { q?: string; role?: string; status?: string; page?: number; size?: number }) =>
    api.get<PageResponse<AdminUserSummary>>('/admin/users', { params }).then((r) => r.data),
  deactivateUser: (userId: number) =>
    api.post<MessageResponse>(`/admin/users/${userId}/deactivate`).then((r) => r.data),
  reactivateUser: (userId: number) =>
    api.post<MessageResponse>(`/admin/users/${userId}/reactivate`).then((r) => r.data),
};
