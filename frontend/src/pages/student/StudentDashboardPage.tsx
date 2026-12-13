import { Link } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { ArrowRight, Compass, Play, Sparkles, Trophy } from 'lucide-react';
import { studentApi } from '../../api/endpoints';
import { extractErrorMessage } from '../../api/client';
import { useAuth } from '../../auth/AuthContext';
import { Badge, Button, Card, EmptyState, QueryErrorState, Spinner } from '../../components/ui/Primitives';
import { CourseProgressBar, LevelIndicator, XpBadge } from '../../components/gamification/GamificationComponents';

export function StudentDashboardPage() {
  const { user } = useAuth();
  const { data: adventures, isLoading, isError, error, refetch } = useQuery({
    queryKey: ['student', 'adventures', { page: 0, size: 6 }],
    queryFn: () => studentApi.listMyAdventures(0, 6),
  });
  const { data: completed } = useQuery({
    queryKey: ['student', 'completed', { page: 0, size: 3 }],
    queryFn: () => studentApi.listCompletedAdventures(0, 3),
  });

  return (
    <div className="space-y-8">
      {/* === DARK FANTASY STUDENT HERO STRIP === */}
      <section className="relative overflow-hidden rounded-3xl bg-dark-fantasy p-6 text-white shadow-lg sm:p-8">
        <div className="relative z-10 flex flex-col justify-between gap-6 lg:flex-row lg:items-center">
          <div className="space-y-2">
            <p className="inline-flex items-center gap-1.5 font-numeric text-xs font-bold uppercase tracking-widest text-gold-300">
              <Sparkles className="h-4 w-4" /> Adventurer Status
            </p>
            <h1 className="font-display text-2xl sm:text-3xl">
              Ready for your next quest, {user?.displayName}?
            </h1>
            <p className="max-w-xl text-sm text-white/80">
              Complete lesson videos, pass 5-question checks, conquer gated exercises, and defeat each Final Boss to level up.
            </p>
          </div>

          <div className="flex flex-wrap items-center gap-3">
            <LevelIndicator
              level={user?.profileLevel ?? null}
              completedCoursesCount={user?.completedCoursesCount ?? 0}
              dark
            />
            <div className="rounded-2xl border border-gold-400/35 bg-gold-400/15 px-4 py-2.5">
              <p className="font-numeric text-xs font-bold uppercase tracking-wider text-gold-300">Cumulative XP</p>
              <p className="font-numeric text-2xl font-bold text-white">
                {(user?.cumulativeXp ?? 0).toLocaleString()} XP
              </p>
            </div>
          </div>
        </div>
      </section>

      {/* === LIGHT FANTASY ACTIVE ADVENTURES === */}
      <section className="space-y-4">
        <div className="flex items-center justify-between">
          <div>
            <h2 className="text-xl font-bold text-ink-primary">Active Adventures</h2>
            <p className="text-xs text-ink-muted">Sorted alphabetically A–Z</p>
          </div>
          <Link to="/student/adventures" className="inline-flex items-center gap-1 text-sm font-bold text-violet-600 hover:underline">
            View All <ArrowRight className="h-4 w-4" />
          </Link>
        </div>

        {isLoading ? (
          <Spinner label="Loading your adventures..." />
        ) : isError ? (
          <QueryErrorState
            title="Unable to load active adventures"
            message={extractErrorMessage(error)}
            onRetry={() => refetch()}
          />
        ) : !adventures || adventures.content.length === 0 ? (
          <EmptyState
            icon={<Compass className="h-7 w-7" />}
            title="No Active Adventures Yet"
            description="Browse SkillCraft's verified courses and submit an enrollment request to begin learning."
            action={
              <Link to="/explore">
                <Button variant="gold">Explore Adventures</Button>
              </Link>
            }
          />
        ) : (
          <div className="grid grid-cols-1 gap-5 md:grid-cols-2 lg:grid-cols-3">
            {adventures.content.map((item) => (
              <Card key={item.enrollmentId} className="flex flex-col p-5">
                <div className="mb-3 flex items-center justify-between gap-2">
                  <Badge tone={item.status === 'IN_PROGRESS' ? 'electric' : 'violet'}>
                    {item.status === 'IN_PROGRESS' ? 'In Progress' : 'Approved • Ready'}
                  </Badge>
                  <XpBadge xp={item.currentCourseXp} size="sm" />
                </div>

                <h3 className="line-clamp-2 text-base font-bold text-ink-primary">{item.courseName}</h3>
                <p className="mt-0.5 text-xs text-ink-muted">by {item.instructorName}</p>

                <div className="my-4">
                  <CourseProgressBar
                    percentage={item.progressPercentage}
                    showFinalBossReady={item.finalBossUnlocked}
                  />
                </div>

                <div className="mt-auto pt-2">
                  {item.status === 'IN_PROGRESS' ? (
                    <Link to={`/learn/${item.courseId}`} className="block">
                      <Button className="w-full" size="sm">
                        <Play className="h-4 w-4" /> Continue Adventure
                      </Button>
                    </Link>
                  ) : (
                    <Link to={`/courses/${item.courseId}`} className="block">
                      <Button variant="gold" className="w-full" size="sm">
                        <Sparkles className="h-4 w-4" /> Start Adventure
                      </Button>
                    </Link>
                  )}
                </div>
              </Card>
            ))}
          </div>
        )}
      </section>

      {/* === COMPLETED SUMMARY === */}
      {completed && completed.content.length > 0 && (
        <section className="space-y-4">
          <div className="flex items-center justify-between">
            <h2 className="text-xl font-bold text-ink-primary">Recent Completed Adventures</h2>
            <Link to="/student/completed" className="inline-flex items-center gap-1 text-sm font-bold text-violet-600 hover:underline">
              All Completed <ArrowRight className="h-4 w-4" />
            </Link>
          </div>
          <div className="grid grid-cols-1 gap-4 md:grid-cols-2 lg:grid-cols-3">
            {completed.content.map((c) => (
              <Card key={c.enrollmentId} className="flex items-center gap-4 border-gold-400/40 p-4">
                <div className="flex h-12 w-12 shrink-0 items-center justify-center rounded-2xl bg-gold-100 text-gold-600">
                  <Trophy className="h-6 w-6" />
                </div>
                <div className="min-w-0">
                  <p className="truncate text-sm font-bold text-ink-primary">{c.courseName}</p>
                  <p className="font-numeric text-xs font-bold text-warning-600">
                    {c.completedCourseXp ?? c.currentCourseXp} XP Earned
                  </p>
                </div>
              </Card>
            ))}
          </div>
        </section>
      )}
    </div>
  );
}
