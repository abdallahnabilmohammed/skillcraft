import React, { useState } from 'react';
import { Link, NavLink, Navigate, Outlet, useLocation, useNavigate } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import {
  Bell,
  BookOpen,
  Compass,
  GraduationCap,
  Heart,
  LayoutDashboard,
  LogOut,
  Menu,
  ShieldCheck,
  Sparkles,
  Trophy,
  User as UserIcon,
  UserCheck,
  Users,
  X,
} from 'lucide-react';
import { useAuth } from '../../auth/AuthContext';
import { notificationApi } from '../../api/endpoints';
import { SkillCraftLogo } from '../brand/SkillCraftLogo';
import { Button, LinkButton, Spinner } from '../ui/Primitives';
import { ThemeToggle } from '../ui/ThemeToggle';
import type { UserRole } from '../../types/api';

function homeRouteForRole(role: UserRole, approvalStatus: string | null) {
  if (role === 'ADMIN') return '/admin';
  if (role === 'INSTRUCTOR') {
    return approvalStatus === 'APPROVED' ? '/instructor' : '/instructor/status';
  }
  return '/student';
}

export function PublicLayout() {
  const { user, logout } = useAuth();
  const navigate = useNavigate();
  const [mobileOpen, setMobileOpen] = useState(false);

  const handleLogout = async () => {
    await logout();
    navigate('/');
  };

  return (
    <div className="flex min-h-[100dvh] flex-col overflow-x-clip">
      <header className="sc-public-header sticky top-0 z-40 border-b border-white/10 bg-indigo-950/92 text-white backdrop-blur-md">
        <div className="mx-auto flex min-h-16 max-w-7xl items-center justify-between gap-2 px-3 sm:px-6 lg:px-8">
          <div className="flex min-w-0 items-center gap-6 lg:gap-8">
            <SkillCraftLogo variant="horizontal" size="md" to="/" />
            <nav className="hidden items-center gap-1 md:flex">
              <NavLink
                to="/explore"
                className={({ isActive }) =>
                  `rounded-xl px-3.5 py-2 text-sm font-semibold transition ${
                    isActive ? 'bg-white/15 text-gold-300' : 'text-white/80 hover:bg-white/10 hover:text-white'
                  }`
                }
              >
                Explore Adventures
              </NavLink>
              {user && (
                <Link
                  to={homeRouteForRole(user.role, user.instructorApprovalStatus)}
                  className="rounded-xl px-3.5 py-2 text-sm font-semibold text-white/80 hover:bg-white/10 hover:text-white"
                >
                  My Portal
                </Link>
              )}
            </nav>
          </div>

          <div className="hidden shrink-0 items-center gap-3 md:flex">
            <ThemeToggle surface="dark" />
            {user ? (
              <>
                <Link
                  to={homeRouteForRole(user.role, user.instructorApprovalStatus)}
                  className="inline-flex items-center gap-2 rounded-xl border border-white/15 bg-white/10 px-3.5 py-1.5 text-sm font-semibold text-white hover:bg-white/15"
                >
                  <UserIcon className="h-4 w-4 text-gold-300" />
                  {user.displayName}
                </Link>
                <Button variant="dark-glass" size="sm" onClick={handleLogout}>
                  <LogOut className="h-4 w-4" /> Logout
                </Button>
              </>
            ) : (
              <>
                <LinkButton to="/login" variant="dark-glass" size="sm">
                  Sign In
                </LinkButton>
                <LinkButton to="/register" variant="gold" size="sm">
                  Start Adventure
                </LinkButton>
              </>
            )}
          </div>

          <div className="flex shrink-0 items-center gap-1.5 md:hidden">
            <ThemeToggle surface="dark" />
            <button
              type="button"
              onClick={() => setMobileOpen((o) => !o)}
              className="inline-flex min-h-[44px] min-w-[44px] items-center justify-center rounded-xl p-2 text-white hover:bg-white/10 md:hidden"
              aria-label="Toggle navigation"
              aria-expanded={mobileOpen}
            >
              {mobileOpen ? <X className="h-6 w-6" /> : <Menu className="h-6 w-6" />}
            </button>
          </div>
        </div>

        {mobileOpen && (
          <div className="border-t border-white/10 bg-indigo-950 px-4 py-4 md:hidden">
            <div className="flex flex-col gap-2">
              <Link to="/explore" onClick={() => setMobileOpen(false)} className="flex min-h-[44px] items-center rounded-xl px-3 py-2 text-sm font-semibold text-white/90 hover:bg-white/10">
                Explore Adventures
              </Link>
              {user ? (
                <>
                  <Link
                    to={homeRouteForRole(user.role, user.instructorApprovalStatus)}
                    onClick={() => setMobileOpen(false)}
                    className="flex min-h-[44px] items-center rounded-xl px-3 py-2 text-sm font-semibold text-gold-300 hover:bg-white/10"
                  >
                    My Portal ({user.displayName})
                  </Link>
                  <button
                    type="button"
                    onClick={() => {
                      setMobileOpen(false);
                      handleLogout();
                    }}
                    className="flex min-h-[44px] items-center rounded-xl px-3 py-2 text-left text-sm font-semibold text-white/80 hover:bg-white/10"
                  >
                    Logout
                  </button>
                </>
              ) : (
                <div className="mt-2 flex flex-col gap-2 sm:flex-row">
                  <LinkButton to="/login" variant="dark-glass" size="sm" className="min-h-[44px] w-full flex-1" onClick={() => setMobileOpen(false)}>
                    Sign In
                  </LinkButton>
                  <LinkButton to="/register" variant="gold" size="sm" className="min-h-[44px] w-full flex-1" onClick={() => setMobileOpen(false)}>
                    Start Adventure
                  </LinkButton>
                </div>
              )}
            </div>
          </div>
        )}
      </header>

      <main className="min-w-0 flex-1">
        <Outlet />
      </main>

      <footer className="sc-public-footer sc-section-pad border-t border-surface-border bg-indigo-950 text-white/75">
        <div className="mx-auto flex max-w-7xl flex-col items-center justify-between gap-4 sm:flex-row">
          <div className="flex flex-col items-center gap-1.5 sm:items-start">
            <SkillCraftLogo variant="horizontal" size="sm" to="/" />
            <p className="text-sm text-white/60">Your learning adventure awaits! • Gamified LMS</p>
          </div>
          <div className="flex flex-wrap items-center justify-center gap-4 text-sm sm:gap-6">
            <Link to="/explore" className="inline-flex min-h-[44px] items-center hover:text-gold-300 md:min-h-0">Explore Courses</Link>
            <Link to="/register" className="inline-flex min-h-[44px] items-center hover:text-gold-300 md:min-h-0">Join as Student</Link>
            <Link to="/register/instructor" className="inline-flex min-h-[44px] items-center hover:text-gold-300 md:min-h-0">Teach on SkillCraft</Link>
          </div>
        </div>
      </footer>
    </div>
  );
}

interface NavItem {
  to: string;
  label: string;
  icon: React.ReactNode;
  end?: boolean;
}

export function PortalLayout({ role }: { role: UserRole }) {
  const { user, loading, logout } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const [sidebarOpen, setSidebarOpen] = useState(false);

  const { data: unreadCount = 0 } = useQuery({
    queryKey: ['notifications', 'unreadCount'],
    queryFn: notificationApi.unreadCount,
    enabled: !!user && role !== 'ADMIN',
    refetchInterval: 30_000,
  });

  if (loading) return <Spinner label="Restoring your adventure session..." />;
  if (!user) return <Navigate to="/login" replace />;
  if (user.role !== role) {
    return <Navigate to={homeRouteForRole(user.role, user.instructorApprovalStatus)} replace />;
  }
  // H9: Enforce instructor approval gate on workspace routes while allowing status, notifications, and profile
  if (role === 'INSTRUCTOR') {
    const isApproved = user.instructorApprovalStatus === 'APPROVED';
    const isStatusPage = location.pathname === '/instructor/status';
    const isAllowedUnapproved =
      isStatusPage ||
      location.pathname === '/instructor/notifications' ||
      location.pathname === '/instructor/profile';
    if (!isApproved && !isAllowedUnapproved) {
      return <Navigate to="/instructor/status" replace />;
    }
    if (isApproved && isStatusPage) {
      return <Navigate to="/instructor" replace />;
    }
  }

  const navItems: NavItem[] =
    role === 'STUDENT'
      ? [
          { to: '/student', label: 'Dashboard', icon: <LayoutDashboard className="h-4 w-4" />, end: true },
          { to: '/explore', label: 'Explore Adventures', icon: <Compass className="h-4 w-4" /> },
          { to: '/student/adventures', label: 'My Adventures', icon: <Sparkles className="h-4 w-4" /> },
          { to: '/student/completed', label: 'Completed', icon: <Trophy className="h-4 w-4" /> },
          { to: '/student/favorites', label: 'Favorites', icon: <Heart className="h-4 w-4" /> },
          { to: '/student/notifications', label: 'Notifications', icon: <Bell className="h-4 w-4" /> },
          { to: '/student/profile', label: 'Profile Settings', icon: <UserIcon className="h-4 w-4" /> },
        ]
      : role === 'INSTRUCTOR'
      ? user.instructorApprovalStatus === 'APPROVED'
        ? [
            { to: '/instructor', label: 'Dashboard', icon: <LayoutDashboard className="h-4 w-4" />, end: true },
            { to: '/instructor/courses', label: 'My Courses', icon: <BookOpen className="h-4 w-4" /> },
            { to: '/instructor/enrollment-requests', label: 'Enrollment Requests', icon: <UserCheck className="h-4 w-4" /> },
            { to: '/instructor/notifications', label: 'Notifications', icon: <Bell className="h-4 w-4" /> },
            { to: '/instructor/profile', label: 'Profile', icon: <UserIcon className="h-4 w-4" /> },
          ]
        : [
            { to: '/instructor/status', label: 'Application Status', icon: <GraduationCap className="h-4 w-4" />, end: true },
            { to: '/instructor/notifications', label: 'Notifications', icon: <Bell className="h-4 w-4" /> },
            { to: '/instructor/profile', label: 'Profile', icon: <UserIcon className="h-4 w-4" /> },
          ]
      : [
          { to: '/admin', label: 'Admin Dashboard', icon: <LayoutDashboard className="h-4 w-4" />, end: true },
          { to: '/admin/instructor-approvals', label: 'Instructor Approvals', icon: <GraduationCap className="h-4 w-4" /> },
          { to: '/admin/course-approvals', label: 'Course Approvals', icon: <ShieldCheck className="h-4 w-4" /> },
          { to: '/admin/users', label: 'User Management', icon: <Users className="h-4 w-4" /> },
        ];

  const handleLogout = async () => {
    await logout();
    navigate('/');
  };

  const notifPath =
    role === 'STUDENT' ? '/student/notifications' : role === 'INSTRUCTOR' ? '/instructor/notifications' : '/admin';

  return (
    <div className="sc-portal-shell flex h-[100dvh] w-full overflow-hidden bg-surface-canvas">
      {/* Fixed Desktop Sidebar (>=768px) & Off-Canvas Mobile Drawer (<768px) */}
      <aside
        aria-label="Portal navigation"
        className={`sc-portal-sidebar fixed inset-y-0 left-0 z-40 flex h-full w-64 shrink-0 flex-col bg-indigo-950 text-white transition-transform duration-200 md:static md:translate-x-0 ${
          sidebarOpen ? 'translate-x-0' : '-translate-x-full'
        }`}
      >
        <div className="flex h-16 shrink-0 items-center justify-between border-b border-white/10 px-5">
          <SkillCraftLogo variant="horizontal" size="sm" to="/" />
          <button
            type="button"
            onClick={() => setSidebarOpen(false)}
            className="inline-flex min-h-[44px] min-w-[44px] items-center justify-center rounded-lg p-1.5 text-white/70 hover:bg-white/10 md:hidden"
            aria-label="Close sidebar"
          >
            <X className="h-5 w-5" />
          </button>
        </div>

        <div className="shrink-0 px-4 py-3">
          <span className="inline-flex items-center rounded-full bg-white/10 px-2.5 py-0.5 text-sm font-bold uppercase tracking-wider text-gold-300">
            {role === 'STUDENT' ? 'Student Guild' : role === 'INSTRUCTOR' ? 'Instructor Studio' : 'Admin Console'}
          </span>
        </div>

        <nav className="min-h-0 flex-1 space-y-1 overflow-y-auto px-3 py-2">
          {navItems.map((item) => (
            <NavLink
              key={item.to}
              to={item.to}
              end={item.end}
              onClick={() => setSidebarOpen(false)}
              className={({ isActive }) =>
                `flex min-h-[44px] items-center justify-between rounded-xl px-3.5 py-2.5 text-sm font-semibold transition md:min-h-0 ${
                  isActive
                    ? 'bg-magic-gradient text-white shadow-sm'
                    : 'text-white/75 hover:bg-white/10 hover:text-white'
                }`
              }
            >
              <span className="flex items-center gap-3">
                {item.icon}
                {item.label}
              </span>
              {item.label === 'Notifications' && unreadCount > 0 && (
                <span className="rounded-full bg-gold-400 px-2 py-0.5 font-numeric text-sm font-bold text-indigo-950">
                  {unreadCount}
                </span>
              )}
            </NavLink>
          ))}
        </nav>

        <div className="mt-auto shrink-0 border-t border-white/10 p-4">
          <div className="mb-3 flex items-center gap-3">
            <div className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full bg-violet-500/30 font-bold text-gold-300">
              {user.displayName.charAt(0).toUpperCase()}
            </div>
            <div className="min-w-0">
              <p className="truncate text-sm font-semibold text-white">{user.displayName}</p>
              <p className="truncate text-sm text-white/60">{user.email}</p>
            </div>
          </div>
          <Button variant="dark-glass" size="sm" className="min-h-[44px] w-full md:min-h-0" onClick={handleLogout}>
            <LogOut className="h-4 w-4" /> Sign Out
          </Button>
        </div>
      </aside>

      {sidebarOpen && (
        <div
          aria-hidden="true"
          className="fixed inset-0 z-30 bg-indigo-950/60 md:hidden"
          onClick={() => setSidebarOpen(false)}
        />
      )}

      <div className="sc-portal-main-scroll flex h-full min-w-0 flex-1 flex-col overflow-y-auto overflow-x-hidden">
        <header className="sc-portal-header sticky top-0 z-20 flex h-16 shrink-0 items-center justify-between gap-2 border-b border-surface-border bg-white/90 px-3 backdrop-blur-md sm:px-6 lg:px-8">
          <button
            type="button"
            onClick={() => setSidebarOpen(true)}
            className="inline-flex min-h-[44px] min-w-[44px] items-center justify-center rounded-xl p-2 text-ink-primary hover:bg-surface-subtle md:hidden"
            aria-label="Open navigation menu"
            aria-expanded={sidebarOpen}
          >
            <Menu className="h-6 w-6" />
          </button>

          <div className="hidden min-w-0 items-center gap-2 text-sm text-ink-muted md:flex">
            <span className="shrink-0">Welcome back,</span>
            <span className="truncate font-bold text-ink-primary">{user.displayName}</span>
          </div>

          <div className="flex shrink-0 items-center gap-2 sm:gap-3">
            <ThemeToggle />
            {role === 'STUDENT' && (
              <div className="hidden items-center gap-2 lg:flex">
                <span className="rounded-full border border-gold-400/50 bg-gold-100 px-3 py-1 font-numeric text-sm font-bold text-warning-600">
                  {(user.cumulativeXp ?? 0).toLocaleString()} XP
                </span>
                <span className="rounded-full border border-electric-400/40 bg-electric-100 px-3 py-1 font-numeric text-sm font-bold text-electric-600">
                  {user.profileLevel !== null ? `LVL ${user.profileLevel}` : 'Pre-Lv 1'}
                </span>
              </div>
            )}
            {role !== 'ADMIN' && (
              <Link
                to={notifPath}
                className="relative inline-flex min-h-[44px] min-w-[44px] items-center justify-center rounded-xl p-2 text-ink-secondary hover:bg-violet-50 hover:text-indigo-900 md:min-h-0 md:min-w-0"
                aria-label="Notifications"
              >
                <Bell className="h-5 w-5" />
                {unreadCount > 0 && (
                  <span className="absolute right-0.5 top-0.5 flex min-h-5 min-w-5 items-center justify-center rounded-full bg-gold-400 px-1 font-numeric text-sm font-bold leading-none text-indigo-950">
                    {unreadCount}
                  </span>
                )}
              </Link>
            )}
          </div>
        </header>

        <main className="sc-portal-main mx-auto w-full min-w-0 max-w-7xl flex-1">
          <Outlet />
        </main>
      </div>
    </div>
  );
}
