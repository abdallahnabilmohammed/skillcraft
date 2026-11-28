import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { AuthProvider } from './auth/AuthContext';
import { ToastProvider } from './components/ui/ToastContext';
import { PortalLayout, PublicLayout } from './components/layout/AppShells';

import { LandingPage } from './pages/public/LandingPage';
import { ExplorePage } from './pages/public/ExplorePage';
import { CourseDetailPage } from './pages/public/CourseDetailPage';
import {
  ForgotPasswordPage,
  LoginPage,
  RegisterPage,
  ResetPasswordPage,
  VerifyEmailPage,
} from './pages/auth/AuthPages';

import { StudentDashboardPage } from './pages/student/StudentDashboardPage';
import {
  CompletedAdventuresPage,
  FavoritesPage,
  MyAdventuresPage,
} from './pages/student/StudentAdventuresPages';
import { ClassroomPage } from './pages/student/ClassroomPage';
import { FinalBossArenaPage } from './pages/student/FinalBossArenaPage';
import { NotificationsPage, ProfileSettingsPage } from './pages/shared/NotificationsAndProfilePages';

import {
  InstructorCourseRosterPage,
  InstructorCoursesPage,
  InstructorDashboardPage,
  InstructorEnrollmentRequestsPage,
  InstructorStatusPage,
  StudentGradebookPage,
} from './pages/instructor/InstructorPortalPages';
import { CourseBuilderPage } from './pages/instructor/CourseBuilderPage';

import {
  AdminCourseApprovalsPage,
  AdminDashboardPage,
  AdminInstructorApprovalsPage,
  AdminUsersPage,
} from './pages/admin/AdminPortalPages';

const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      retry: 1,
      staleTime: 15_000,
    },
  },
});

export function App() {
  return (
    <QueryClientProvider client={queryClient}>
      <ToastProvider>
        <AuthProvider>
          <BrowserRouter>
            <Routes>
              {/* Public & Auth Routes */}
              <Route element={<PublicLayout />}>
                <Route path="/" element={<LandingPage />} />
                <Route path="/explore" element={<ExplorePage />} />
                <Route path="/courses/:courseId" element={<CourseDetailPage />} />
                <Route path="/login" element={<LoginPage />} />
                <Route path="/register" element={<RegisterPage role="STUDENT" />} />
                <Route path="/register/instructor" element={<RegisterPage role="INSTRUCTOR" />} />
                <Route path="/verify-email" element={<VerifyEmailPage />} />
                <Route path="/forgot-password" element={<ForgotPasswordPage />} />
                <Route path="/reset-password" element={<ResetPasswordPage />} />
              </Route>

              {/* Student Portal */}
              <Route element={<PortalLayout role="STUDENT" />}>
                <Route path="/student" element={<StudentDashboardPage />} />
                <Route path="/student/adventures" element={<MyAdventuresPage />} />
                <Route path="/student/completed" element={<CompletedAdventuresPage />} />
                <Route path="/student/favorites" element={<FavoritesPage />} />
                <Route path="/student/notifications" element={<NotificationsPage />} />
                <Route path="/student/profile" element={<ProfileSettingsPage />} />
                <Route path="/learn/:courseId" element={<ClassroomPage />} />
                <Route path="/learn/:courseId/final-boss" element={<FinalBossArenaPage />} />
              </Route>

              {/* Instructor Portal */}
              <Route element={<PortalLayout role="INSTRUCTOR" />}>
                <Route path="/instructor" element={<InstructorDashboardPage />} />
                <Route path="/instructor/status" element={<InstructorStatusPage />} />
                <Route path="/instructor/courses" element={<InstructorCoursesPage />} />
                <Route path="/instructor/courses/:courseId/versions/:versionId" element={<CourseBuilderPage />} />
                <Route path="/instructor/courses/:courseId/students" element={<InstructorCourseRosterPage />} />
                <Route path="/instructor/courses/:courseId/enrollments/:enrollmentId/grades" element={<StudentGradebookPage />} />
                <Route path="/instructor/enrollment-requests" element={<InstructorEnrollmentRequestsPage />} />
                <Route path="/instructor/notifications" element={<NotificationsPage />} />
                <Route path="/instructor/profile" element={<ProfileSettingsPage />} />
              </Route>

              {/* Admin Portal */}
              <Route element={<PortalLayout role="ADMIN" />}>
                <Route path="/admin" element={<AdminDashboardPage />} />
                <Route path="/admin/instructor-approvals" element={<AdminInstructorApprovalsPage />} />
                <Route path="/admin/course-approvals" element={<AdminCourseApprovalsPage />} />
                <Route path="/admin/users" element={<AdminUsersPage />} />
              </Route>

              <Route path="*" element={<Navigate to="/" replace />} />
            </Routes>
          </BrowserRouter>
        </AuthProvider>
      </ToastProvider>
    </QueryClientProvider>
  );
}

export default App;
