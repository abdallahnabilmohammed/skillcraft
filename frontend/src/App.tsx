import { Suspense, lazy, useEffect } from 'react';
import axios from 'axios';
import { BrowserRouter, Route, Routes, useLocation } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { AuthProvider } from './auth/AuthContext';
import { ThemeProvider } from './theme/ThemeContext';
import { ToastProvider } from './components/ui/ToastContext';
import { PortalLayout, PublicLayout } from './components/layout/AppShells';
import { LinkButton, Spinner } from './components/ui/Primitives';

import { LandingPage } from './pages/public/LandingPage';
import { ExplorePage } from './pages/public/ExplorePage';
import { CourseDetailPage } from './pages/public/CourseDetailPage';
import {
  ForgotPasswordPage,
  LoginPage,
  RegisterPage,
  ResetPasswordPage,
  VerifyEmailChangePage,
  VerifyEmailPage,
} from './pages/auth/AuthPages';

// Route-level code splitting for Student, Instructor, and Admin portals
const StudentDashboardPage = lazy(() =>
  import('./pages/student/StudentDashboardPage').then((m) => ({ default: m.StudentDashboardPage }))
);
const MyAdventuresPage = lazy(() =>
  import('./pages/student/StudentAdventuresPages').then((m) => ({ default: m.MyAdventuresPage }))
);
const CompletedAdventuresPage = lazy(() =>
  import('./pages/student/StudentAdventuresPages').then((m) => ({ default: m.CompletedAdventuresPage }))
);
const FavoritesPage = lazy(() =>
  import('./pages/student/StudentAdventuresPages').then((m) => ({ default: m.FavoritesPage }))
);
const ClassroomPage = lazy(() =>
  import('./pages/student/ClassroomPage').then((m) => ({ default: m.ClassroomPage }))
);
const FinalBossArenaPage = lazy(() =>
  import('./pages/student/FinalBossArenaPage').then((m) => ({ default: m.FinalBossArenaPage }))
);
const NotificationsPage = lazy(() =>
  import('./pages/shared/NotificationsAndProfilePages').then((m) => ({ default: m.NotificationsPage }))
);
const ProfileSettingsPage = lazy(() =>
  import('./pages/shared/NotificationsAndProfilePages').then((m) => ({ default: m.ProfileSettingsPage }))
);

const InstructorDashboardPage = lazy(() =>
  import('./pages/instructor/InstructorPortalPages').then((m) => ({ default: m.InstructorDashboardPage }))
);
const InstructorStatusPage = lazy(() =>
  import('./pages/instructor/InstructorPortalPages').then((m) => ({ default: m.InstructorStatusPage }))
);
const InstructorCoursesPage = lazy(() =>
  import('./pages/instructor/InstructorPortalPages').then((m) => ({ default: m.InstructorCoursesPage }))
);
const InstructorEnrollmentRequestsPage = lazy(() =>
  import('./pages/instructor/InstructorPortalPages').then((m) => ({ default: m.InstructorEnrollmentRequestsPage }))
);
const InstructorCourseRosterPage = lazy(() =>
  import('./pages/instructor/InstructorPortalPages').then((m) => ({ default: m.InstructorCourseRosterPage }))
);
const StudentGradebookPage = lazy(() =>
  import('./pages/instructor/InstructorPortalPages').then((m) => ({ default: m.StudentGradebookPage }))
);
const CourseBuilderPage = lazy(() =>
  import('./pages/instructor/CourseBuilderPage').then((m) => ({ default: m.CourseBuilderPage }))
);

const AdminDashboardPage = lazy(() =>
  import('./pages/admin/AdminPortalPages').then((m) => ({ default: m.AdminDashboardPage }))
);
const AdminInstructorApprovalsPage = lazy(() =>
  import('./pages/admin/AdminPortalPages').then((m) => ({ default: m.AdminInstructorApprovalsPage }))
);
const AdminCourseApprovalsPage = lazy(() =>
  import('./pages/admin/AdminPortalPages').then((m) => ({ default: m.AdminCourseApprovalsPage }))
);
const AdminUsersPage = lazy(() =>
  import('./pages/admin/AdminPortalPages').then((m) => ({ default: m.AdminUsersPage }))
);

const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      retry: (failureCount, error) => {
        if (failureCount >= 1) return false;
        if (axios.isAxiosError(error)) {
          const status = error.response?.status;
          if (status === 401 || status === 403 || status === 404) return false;
        }
        return true;
      },
      staleTime: 15_000,
    },
  },
});

function ScrollToTop() {
  const { pathname } = useLocation();
  useEffect(() => {
    window.scrollTo(0, 0);
  }, [pathname]);
  return null;
}

function NotFoundPage() {
  return (
    <div className="mx-auto flex min-h-[60vh] max-w-lg flex-col items-center justify-center px-4 py-16 text-center">
      <p className="font-numeric text-6xl font-extrabold text-violet-600">404</p>
      <h1 className="mt-3 font-display text-2xl text-indigo-900">Realm Not Found</h1>
      <p className="mt-2 text-sm text-ink-muted">
        The page you are looking for does not exist or may have moved.
      </p>
      <div className="mt-6 flex flex-wrap justify-center gap-3">
        <LinkButton to="/" variant="gold">
          Return Home
        </LinkButton>
        <LinkButton to="/explore" variant="secondary">
          Explore Adventures
        </LinkButton>
      </div>
    </div>
  );
}

export function App() {
  return (
    <ThemeProvider>
      <QueryClientProvider client={queryClient}>
        <ToastProvider>
          <AuthProvider>
            <BrowserRouter>
              <ScrollToTop />
              <Suspense fallback={<Spinner label="Loading portal..." />}>
                <Routes>
                  {/* Public & Auth Routes */}
                  <Route element={<PublicLayout />}>
                    <Route path="/" element={<LandingPage />} />
                    <Route path="/explore" element={<ExplorePage />} />
                    <Route path="/courses/:courseId" element={<CourseDetailPage />} />
                    <Route path="/login" element={<LoginPage />} />
                    <Route path="/register" element={<RegisterPage key="student" role="STUDENT" />} />
                    <Route path="/register/instructor" element={<RegisterPage key="instructor" role="INSTRUCTOR" />} />
                    <Route path="/verify-email" element={<VerifyEmailPage />} />
                    <Route path="/verify-email-change" element={<VerifyEmailChangePage />} />
                    <Route path="/forgot-password" element={<ForgotPasswordPage />} />
                    <Route path="/reset-password" element={<ResetPasswordPage />} />
                    <Route path="*" element={<NotFoundPage />} />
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
                </Routes>
              </Suspense>
            </BrowserRouter>
          </AuthProvider>
        </ToastProvider>
      </QueryClientProvider>
    </ThemeProvider>
  );
}

export default App;
