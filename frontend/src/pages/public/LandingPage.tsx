import { Link } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { ArrowRight, BookOpen, Compass, GraduationCap, Shield, Sparkles, Star, Trophy } from 'lucide-react';
import { discoveryApi } from '../../api/endpoints';
import { useAuth } from '../../auth/AuthContext';
import { Button, Card } from '../../components/ui/Primitives';
import { CourseCard } from '../../components/gamification/GamificationComponents';

export function LandingPage() {
  const { user } = useAuth();
  const { data: categories = [] } = useQuery({
    queryKey: ['categories'],
    queryFn: discoveryApi.listCategories,
  });
  const { data: featured } = useQuery({
    queryKey: ['courses', 'featured'],
    queryFn: () => discoveryApi.searchCourses({ sort: 'newest', page: 0, size: 6 }),
  });

  return (
    <div className="flex flex-col">
      {/* === DARK FANTASY HERO === */}
      <section className="relative overflow-hidden bg-indigo-950 text-white">
        <div
          className="absolute inset-0 bg-cover bg-center opacity-95"
          style={{ backgroundImage: "url('/assets/hero-adventure-bg.jpg')" }}
        />
        <div
          className="absolute inset-0"
          style={{
            background:
              'linear-gradient(90deg, rgba(22,16,75,0.92) 0%, rgba(36,27,115,0.72) 48%, rgba(36,27,115,0.18) 100%)',
          }}
        />

        <div className="relative mx-auto flex min-h-[580px] max-w-7xl flex-col justify-between px-4 py-16 sm:px-6 lg:px-8 lg:py-20">
          <div className="max-w-xl space-y-6">
            <span className="inline-flex items-center gap-2 rounded-full border border-white/20 bg-white/10 px-3.5 py-1 text-xs font-semibold text-gold-300 backdrop-blur-md">
              <Sparkles className="h-3.5 w-3.5" /> Gamified Learning Management System
            </span>

            <h1 className="font-display text-4xl leading-tight tracking-tight text-white sm:text-5xl lg:text-[3.4rem]">
              Your learning adventure{' '}
              <span className="bg-gradient-to-r from-electric-400 via-violet-400 to-pink-400 bg-clip-text text-transparent">
                awaits!
              </span>
            </h1>

            <p className="text-base leading-relaxed text-white/85 sm:text-lg">
              Master real-world tech &amp; career skills through structured video quests, interactive checks,
              gated exercises, and 3-model Final Boss exams — earning XP and climbing from Level 1 to Level 21.
            </p>

            <div className="flex flex-wrap items-center gap-3 pt-2">
              <Link to={user ? '/explore' : '/register'}>
                <Button variant="gold" size="lg" className="shadow-[var(--shadow-gold)]">
                  {user ? 'Explore Adventures' : 'Begin Your Adventure'}
                  <ArrowRight className="h-4 w-4" />
                </Button>
              </Link>
              <Link to="/explore">
                <Button variant="dark-glass" size="lg">
                  <Compass className="h-4 w-4" /> Browse Courses
                </Button>
              </Link>
            </div>
          </div>

          {/* Glassmorphic 3-Pillar Gamification Bar (inspired directly by reference banner) */}
          <div className="mt-12 grid max-w-3xl grid-cols-1 gap-3 rounded-2xl glass-dark p-4 sm:grid-cols-3 sm:divide-x sm:divide-white/15">
            <div className="flex items-center gap-3 px-2 py-1">
              <div className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl bg-gold-400/20 text-gold-300">
                <Star className="h-5 w-5 fill-gold-400 text-gold-400" />
              </div>
              <div>
                <p className="font-semibold text-white">Earn XP</p>
                <p className="text-xs text-white/70">Every lesson, check &amp; exercise counts</p>
              </div>
            </div>
            <div className="flex items-center gap-3 px-2 py-1 sm:pl-5">
              <div className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl bg-electric-500/20 text-electric-400">
                <Trophy className="h-5 w-5" />
              </div>
              <div>
                <p className="font-semibold text-white">Level Up (1–21)</p>
                <p className="text-xs text-white/70">Complete adventures to advance</p>
              </div>
            </div>
            <div className="flex items-center gap-3 px-2 py-1 sm:pl-5">
              <div className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl bg-pink-400/20 text-pink-300">
                <Shield className="h-5 w-5" />
              </div>
              <div>
                <p className="font-semibold text-white">Final Boss</p>
                <p className="text-xs text-white/70">3 exam models to prove mastery</p>
              </div>
            </div>
          </div>
        </div>
      </section>

      {/* === LIGHT FANTASY: CATEGORIES STRIP (10 D7 CATEGORIES) === */}
      <section className="mx-auto w-full max-w-7xl px-4 py-14 sm:px-6 lg:px-8">
        <div className="mb-6 flex flex-wrap items-end justify-between gap-4">
          <div>
            <p className="font-numeric text-xs font-bold uppercase tracking-widest text-violet-600">
              10 Realms of Knowledge
            </p>
            <h2 className="mt-1 font-display text-2xl text-indigo-900 sm:text-3xl">
              Choose Your Path
            </h2>
          </div>
          <Link to="/explore" className="inline-flex items-center gap-1.5 text-sm font-bold text-violet-600 hover:text-purple-800">
            View All Adventures <ArrowRight className="h-4 w-4" />
          </Link>
        </div>

        <div className="grid grid-cols-2 gap-3 sm:grid-cols-3 lg:grid-cols-5">
          {categories.map((cat) => (
            <Link
              key={cat.id}
              to={`/explore?category=${encodeURIComponent(cat.slug)}`}
              className="group rounded-2xl border border-surface-border bg-white p-4 shadow-[var(--shadow-soft)] transition hover:-translate-y-0.5 hover:border-violet-400 hover:bg-violet-50/50"
            >
              <p className="text-sm font-bold text-ink-primary group-hover:text-violet-600">{cat.name}</p>
              <p className="mt-1 line-clamp-2 text-xs text-ink-muted">{cat.description}</p>
            </Link>
          ))}
        </div>
      </section>

      {/* === LIGHT FANTASY: FEATURED PUBLISHED ADVENTURES === */}
      <section className="mx-auto w-full max-w-7xl px-4 pb-16 sm:px-6 lg:px-8">
        <div className="mb-6 flex flex-wrap items-end justify-between gap-4">
          <div>
            <p className="font-numeric text-xs font-bold uppercase tracking-widest text-violet-600">
              Curated &amp; Admin-Verified
            </p>
            <h2 className="mt-1 font-display text-2xl text-indigo-900 sm:text-3xl">
              Featured Adventures
            </h2>
          </div>
          <Link to="/explore">
            <Button variant="secondary" size="sm">Explore Catalog</Button>
          </Link>
        </div>

        {featured && featured.content.length > 0 ? (
          <div className="grid grid-cols-1 gap-6 sm:grid-cols-2 lg:grid-cols-3">
            {featured.content.map((course) => (
              <CourseCard key={course.courseId} course={course} />
            ))}
          </div>
        ) : (
          <Card className="p-10 text-center">
            <BookOpen className="mx-auto h-10 w-10 text-violet-500" />
            <h3 className="mt-3 text-base font-bold text-ink-primary">New Adventures Are Being Forged</h3>
            <p className="mt-1 text-sm text-ink-muted">
              Approved instructors are publishing courses soon. Register as a Student or Instructor to get started!
            </p>
          </Card>
        )}
      </section>

      {/* === DARK FANTASY DUAL-ROLE CTA BAND === */}
      <section className="bg-dark-fantasy py-16 text-white">
        <div className="mx-auto grid max-w-7xl grid-cols-1 gap-6 px-4 sm:px-6 md:grid-cols-2 lg:px-8">
          <div className="glass-dark rounded-2xl p-8">
            <div className="mb-4 inline-flex h-12 w-12 items-center justify-center rounded-2xl bg-gold-400/20 text-gold-300">
              <Sparkles className="h-6 w-6" />
            </div>
            <h3 className="font-display text-xl text-white">For Learners</h3>
            <p className="mt-2 text-sm leading-relaxed text-white/80">
              Track your XP across lessons, unlock exercises by mastering 5-question checks, and defeat
              the Final Boss to level up your profile.
            </p>
            <Link to="/register" className="mt-5 inline-block">
              <Button variant="gold">Create Student Account</Button>
            </Link>
          </div>

          <div className="glass-dark rounded-2xl p-8">
            <div className="mb-4 inline-flex h-12 w-12 items-center justify-center rounded-2xl bg-violet-500/30 text-violet-300">
              <GraduationCap className="h-6 w-6" />
            </div>
            <h3 className="font-display text-xl text-white">For Instructors</h3>
            <p className="mt-2 text-sm leading-relaxed text-white/80">
              Design structured multi-version courses with video lessons, exercises, 3-model Final Boss exams,
              enrollment approvals, and audited gradebooks.
            </p>
            <Link to="/register/instructor" className="mt-5 inline-block">
              <Button variant="dark-glass">Apply as Instructor</Button>
            </Link>
          </div>
        </div>
      </section>
    </div>
  );
}
