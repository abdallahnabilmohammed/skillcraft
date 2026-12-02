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
import { Button, Spinner } from '../ui/Primitives';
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
    <div className="flex min-h-screen flex-col">
      <header className="sticky top-0 z-40 border-b border-white/10 bg-indigo-950/92 text-white backdrop-blur-md">
        <div className="mx-auto flex h-16 max-w-7xl items-center justify-between px-4 sm:px-6 lg:px-8">
          <div className="flex items-center gap-8">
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

          <div className="hidden items-center gap-3 md:flex">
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
                <Link to="/login">
                  <Button variant="dark-glass" size="sm">
                    Sign In
                  </Button>
                </Link>
                <Link to="/register">
                  <Button variant="gold" size="sm">
                    Start Adventure
                  </Button>
                </Link>
              </>
            )}
          </div>

          <button
            type="button"
            onClick={() => setMobileOpen((o) => !o)}
            className="rounded-xl p-2 text-white hover:bg-white/10 md:hidden"
            aria-label="Toggle navigation"
          >
            {mobileOpen ? <X className="h-6 w-6" /> : <Menu className="h-6 w-6" />}
          </button>
        </div>

        {mobileOpen && (
          <div className="border-t border-white/10 bg-indigo-950 px-4 py-4 md:hidden">
            <div className="flex flex-col gap-2">
              <Link to="/explore" onClick={() => setMobileOpen(false)} className="rounded-xl px-3 py-2 text-sm font-semibold text-white/90 hover:bg-white/10">
                Explore Adventures
              </Link>
              {user ? (
                <>
                  <Link
                    to={homeRouteForRole(user.role, user.instructorApprovalStatus)}
                    onClick={() => setMobileOpen(false)}
                    className="rounded-xl px-3 py-2 text-sm font-semibold text-gold-300 hover:bg-white/10"
                  >
                    My Portal ({user.displayName})
                  </Link>
                  <button
                    type="button"
                    onClick={() => {
                      setMobileOpen(false);
                      handleLogout();
                    }}
                    className="rounded-xl px-3 py-2 text-left text-sm font-semibold text-white/80 hover:bg-white/10"
                  >
                    Logout
                  </button>
                </>
              ) : (
                <div className="mt-2 flex gap-2">
                  <Link to="/login" className="flex-1" onClick={() => setMobileOpen(false)}>
                    <Button variant="dark-glass" size="sm" className="w-full">Sign In</Button>
                  </Link>
                  <Link to="/register" className="flex-1" onClick={() => setMobileOpen(false)}>
                    <Button variant="gold" size="sm" className="w-full">Start Adventure</Button>
                  </Link>
                </div>
              )}
            </div>
          </div>
        )}
      </header>

      <main className="flex-1">
        <Outlet />
      </main>

      <footer className="border-t border-surface-border bg-indigo-950 py-10 text-white/75">
        <div className="mx-auto flex max-w-7xl flex-col items-center justify-between gap-4 px-4 sm:flex-row sm:px-6 lg:px-8">
          <div className="flex flex-col items-center gap-1.5 sm:items-start">
            <SkillCraftLogo variant="horizontal" size="sm" to="/" />
            <p className="text-xs text-white/60">Your learning adventure awaits! • Gamified LMS</p>
          </div>
          <div className="flex items-center gap-6 text-xs">
            <Link to="/explore" className="hover:text-gold-300">Explore Courses</Link>
            <Link to="/register" className="hover:text-gold-300">Join as Student</Link>
            <Link to="/register/instructor" className="hover:text-gold-300">Teach on SkillCraft</Link>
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
    <div className="flex min-h-screen bg-surface-canvas">
      {/* Desktop & Mobile Sidebar (Deep Indigo Professional/Fantasy Anchor) */}
      <aside
        className={`fixed inset-y-0 left-0 z-40 flex w-64 flex-col bg-indigo-950 text-white transition-transform duration-200 lg:static lg:translate-x-0 ${
          sidebarOpen ? 'translate-x-0' : '-translate-x-full'
        }`}
      >
        <div className="flex h-16 items-center justify-between border-b border-white/10 px-5">
          <SkillCraftLogo variant="horizontal" size="sm" to="/" />
          <button
            type="button"
            onClick={() => setSidebarOpen(false)}
            className="rounded-lg p-1.5 text-white/70 hover:bg-white/10 lg:hidden"
            aria-label="Close sidebar"
          >
            <X className="h-5 w-5" />
          </button>
        </div>

        <div className="px-4 py-3">
          <span className="inline-flex items-center rounded-full bg-white/10 px-2.5 py-0.5 text-[11px] font-bold uppercase tracking-wider text-gold-300">
            {role === 'STUDENT' ? 'Student Guild' : role === 'INSTRUCTOR' ? 'Instructor Studio' : 'Admin Console'}
          </span>
        </div>

        <nav className="flex-1 space-y-1 overflow-y-auto px-3 py-2">
          {navItems.map((item) => (
            <NavLink
              key={item.to}
              to={item.to}
              end={item.end}
              onClick={() => setSidebarOpen(false)}
              className={({ isActive }) =>
                `flex items-center justify-between rounded-xl px-3.5 py-2.5 text-sm font-semibold transition ${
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
                <span className="rounded-full bg-gold-400 px-2 py-0.5 font-numeric text-xs font-bold text-indigo-950">
                  {unreadCount}
                </span>
              )}
            </NavLink>
          ))}
        </nav>

        <div className="border-t border-white/10 p-4">
          <div className="mb-3 flex items-center gap-3">
            <div className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full bg-violet-500/30 font-bold text-gold-300">
              {user.displayName.charAt(0).toUpperCase()}
            </div>
            <div className="min-w-0">
              <p className="truncate text-sm font-semibold text-white">{user.displayName}</p>
              <p className="truncate text-xs text-white/60">{user.email}</p>
            </div>
          </div>
          <Button variant="dark-glass" size="sm" className="w-full" onClick={handleLogout}>
            <LogOut className="h-4 w-4" /> Sign Out
          </Button>
        </div>
      </aside>

      {sidebarOpen && (
        <div
          className="fixed inset-0 z-30 bg-indigo-950/60 lg:hidden"
          onClick={() => setSidebarOpen(false)}
        />
      )}

      <div className="flex min-w-0 flex-1 flex-col">
        <header className="sticky top-0 z-20 flex h-16 items-center justify-between border-b border-surface-border bg-white/90 px-4 backdrop-blur-md sm:px-6 lg:px-8">
          <button
            type="button"
            onClick={() => setSidebarOpen(true)}
            className="rounded-xl p-2 text-ink-primary hover:bg-surface-subtle lg:hidden"
            aria-label="Open navigation menu"
          >
            <Menu className="h-6 w-6" />
          </button>

          <div className="hidden items-center gap-2 text-sm text-ink-muted lg:flex">
            <span>Welcome back,</span>
            <span className="font-bold text-ink-primary">{user.displayName}</span>
          </div>

          <div className="flex items-center gap-3">
            {role === 'STUDENT' && (
              <div className="hidden items-center gap-2 sm:flex">
                <span className="rounded-full border border-gold-400/50 bg-gold-100 px-3 py-1 font-numeric text-xs font-bold text-warning-600">
                  {(user.cumulativeXp ?? 0).toLocaleString()} XP
                </span>
                <span className="rounded-full border border-electric-400/40 bg-electric-100 px-3 py-1 font-numeric text-xs font-bold text-electric-600">
                  {user.profileLevel !== null ? `LVL ${user.profileLevel}` : 'Pre-Lv 1'}
                </span>
              </div>
            )}
            {role !== 'ADMIN' && (
              <Link
                to={notifPath}
                className="relative rounded-xl p-2 text-ink-secondary hover:bg-violet-50 hover:text-indigo-900"
                aria-label="Notifications"
              >
                <Bell className="h-5 w-5" />
                {unreadCount > 0 && (
                  <span className="absolute right-1 top-1 flex h-4 min-w-4 items-center justify-center rounded-full bg-gold-400 px-1 font-numeric text-[10px] font-bold text-indigo-950">
                    {unreadCount}
                  </span>
                )}
              </Link>
            )}
          </div>
        </header>

        <main className="mx-auto w-full max-w-7xl flex-1 p-4 sm:p-6 lg:p-8">
          <Outlet />
        </main>
      </div>
    </div>
  );
}
