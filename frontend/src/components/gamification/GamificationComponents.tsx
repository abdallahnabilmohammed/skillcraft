import { BookOpen, Heart, Shield, Sparkles, Star, Trophy } from 'lucide-react';
import { Link } from 'react-router-dom';
import type { CourseCatalogItem } from '../../types/api';
import { Badge } from '../ui/Primitives';

export function XpBadge({ xp, size = 'md' }: { xp: number; size?: 'sm' | 'md' | 'lg' }) {
  const sizing =
    size === 'lg'
      ? 'px-3.5 py-1.5 text-base gap-2'
      : size === 'sm'
      ? 'px-2 py-0.5 text-xs gap-1'
      : 'px-2.5 py-1 text-sm gap-1.5';

  return (
    <span
      className={`inline-flex items-center rounded-full border border-gold-400/50 bg-gold-100 font-numeric font-bold text-warning-600 ${sizing}`}
    >
      <Star className={size === 'lg' ? 'h-4 w-4 fill-gold-400 text-gold-600' : 'h-3.5 w-3.5 fill-gold-400 text-gold-600'} />
      {xp.toLocaleString()} XP
    </span>
  );
}

/**
 * Strictly numeric Profile Levels 1..21 (NULL before 1st completed course per D8).
 */
export function LevelIndicator({
  level,
  completedCoursesCount,
  dark = false,
}: {
  level: number | null;
  completedCoursesCount?: number | null;
  dark?: boolean;
}) {
  if (level === null) {
    return (
      <div
        className={`inline-flex items-center gap-2.5 rounded-2xl border px-3.5 py-2 ${
          dark
            ? 'border-electric-400/30 bg-white/10 text-white'
            : 'border-surface-border bg-violet-50 text-indigo-900'
        }`}
      >
        <div className="flex h-9 w-9 items-center justify-center rounded-xl bg-electric-500/20 text-electric-400">
          <Sparkles className="h-5 w-5" />
        </div>
        <div>
          <p className="font-numeric text-xs font-bold uppercase tracking-wider opacity-75">Profile Level</p>
          <p className="text-xs font-semibold">Complete your first adventure to reach Level 1</p>
        </div>
      </div>
    );
  }

  return (
    <div
      className={`inline-flex items-center gap-3 rounded-2xl border px-4 py-2 ${
        dark
          ? 'border-electric-400/40 bg-electric-500/15 text-white shadow-[0_0_20px_rgba(93,155,255,0.2)]'
          : 'border-electric-400/40 bg-electric-100/70 text-indigo-900'
      }`}
    >
      <div className="flex h-10 w-10 items-center justify-center rounded-xl bg-magic-gradient text-white shadow-sm">
        <Trophy className="h-5 w-5 text-gold-300" />
      </div>
      <div>
        <div className="flex items-baseline gap-1.5">
          <span className="font-numeric text-xs font-bold uppercase tracking-wider opacity-75">Level</span>
          <span className="font-numeric text-2xl font-bold leading-none text-gold-400">
            {level}
          </span>
          <span className="font-numeric text-xs font-semibold opacity-70">/ 21</span>
        </div>
        {typeof completedCoursesCount === 'number' && (
          <p className="text-xs opacity-80">
            {completedCoursesCount} {completedCoursesCount === 1 ? 'adventure' : 'adventures'} completed
          </p>
        )}
      </div>
    </div>
  );
}

export function CourseProgressBar({
  percentage,
  label,
  showFinalBossReady = false,
}: {
  percentage: number;
  label?: string;
  showFinalBossReady?: boolean;
}) {
  const clamped = Math.max(0, Math.min(100, Number(percentage) || 0));
  return (
    <div className="space-y-1.5">
      <div className="flex items-center justify-between text-xs">
        <span className="font-medium text-ink-muted">{label ?? 'Adventure Progress'}</span>
        <span className="font-numeric text-sm font-bold text-indigo-900">{clamped.toFixed(0)}%</span>
      </div>
      <div className="h-2.5 w-full overflow-hidden rounded-full bg-surface-subtle">
        <div
          className="h-full rounded-full bg-xp-bar-gradient transition-all duration-500"
          style={{ width: `${clamped}%` }}
        />
      </div>
      {showFinalBossReady && clamped >= 100 && (
        <p className="inline-flex items-center gap-1 text-xs font-bold text-purple-800">
          <Shield className="h-3.5 w-3.5 text-gold-600" /> Final Boss Unlocked!
        </p>
      )}
    </div>
  );
}

export function DifficultyBadge({ level }: { level: number }) {
  const labels = ['', 'Lv 1 • Beginner', 'Lv 2 • Foundation', 'Lv 3 • Intermediate', 'Lv 4 • Advanced', 'Lv 5 • Master'];
  return <Badge tone="neutral">{labels[level] ?? `Difficulty ${level}`}</Badge>;
}

export function CourseCard({
  course,
  onToggleFavorite,
  showFavoriteButton = false,
}: {
  course: CourseCatalogItem;
  onToggleFavorite?: (course: CourseCatalogItem) => void;
  showFavoriteButton?: boolean;
}) {
  return (
    <article className="sc-course-card group relative flex cursor-pointer flex-col overflow-hidden rounded-2xl border border-surface-border bg-white shadow-[var(--shadow-soft)] transition-all duration-200 hover:-translate-y-1 hover:border-violet-400/60 hover:shadow-[var(--shadow-card-hover)]">
      <div className="relative aspect-[16/9] overflow-hidden bg-dark-fantasy">
        {course.courseImageUrl ? (
          <img
            src={course.courseImageUrl}
            alt={course.name}
            className="h-full w-full object-cover transition-transform duration-300 group-hover:scale-105"
          />
        ) : (
          <div className="flex h-full w-full items-center justify-center">
            <BookOpen className="h-12 w-12 text-violet-400/60" />
          </div>
        )}
        <div className="absolute left-3 top-3 flex flex-wrap gap-1.5">
          <span className="rounded-full bg-indigo-950/80 px-2.5 py-0.5 text-xs font-semibold text-white backdrop-blur-sm">
            {course.category.name}
          </span>
        </div>
        {showFavoriteButton && onToggleFavorite && (
          <button
            type="button"
            onClick={(e) => {
              e.stopPropagation();
              e.preventDefault();
              onToggleFavorite(course);
            }}
            aria-label={course.favorited ? 'Remove from favorites' : 'Add to favorites'}
            className="absolute right-3 top-3 z-20 flex h-11 w-11 items-center justify-center rounded-full bg-indigo-950/70 text-white backdrop-blur-sm transition hover:bg-indigo-900 cursor-pointer md:h-9 md:w-9"
          >
            <Heart className={`h-4 w-4 ${course.favorited ? 'fill-pink-400 text-pink-400' : 'text-white'}`} />
          </button>
        )}
      </div>

      <div className="flex flex-1 flex-col p-5">
        <div className="mb-2 flex items-center justify-between gap-2">
          <DifficultyBadge level={course.difficultyLevel} />
          <XpBadge xp={course.totalRequiredLessonXp + 40} size="sm" />
        </div>

        <Link
          to={`/courses/${course.courseId}`}
          className="group-hover:text-violet-600 transition-colors focus:outline-none after:absolute after:inset-0 after:z-10 after:content-['']"
        >
          <h3 className="line-clamp-2 text-base font-bold text-ink-primary group-hover:text-violet-600 transition-colors">
            {course.name}
          </h3>
        </Link>
        <p className="mt-1.5 line-clamp-2 text-xs leading-relaxed text-ink-muted">{course.description}</p>

        <div className="mt-auto flex items-center justify-between border-t border-surface-border pt-3.5 text-xs text-ink-muted">
          <span className="truncate font-medium text-ink-secondary">{course.instructorName}</span>
          <div className="flex shrink-0 items-center gap-3">
            <span className="font-numeric font-bold text-ink-secondary">
              {course.lessonCount} {course.lessonCount === 1 ? 'lesson' : 'lessons'}
            </span>
            {course.ratingCount > 0 && course.averageRating !== null && (
              <span className="inline-flex items-center gap-1 font-numeric font-bold text-warning-600">
                <Star className="h-3.5 w-3.5 fill-gold-400 text-gold-500" />
                {Number(course.averageRating).toFixed(1)}/10
              </span>
            )}
          </div>
        </div>
      </div>
    </article>
  );
}

/**
 * FR-RATE-01..04: One-time immutable numeric 1..10 rating picker (no written reviews).
 */
export function Rating10Picker({
  value,
  onChange,
}: {
  value: number;
  onChange: (n: number) => void;
}) {
  return (
    <div className="space-y-2">
      <div className="grid grid-cols-5 gap-2 sm:grid-cols-10">
        {Array.from({ length: 10 }, (_, i) => i + 1).map((n) => {
          const active = value === n;
          return (
            <button
              key={n}
              type="button"
              onClick={() => onChange(n)}
              className={`flex h-11 items-center justify-center rounded-xl border font-numeric text-base font-bold transition cursor-pointer ${
                active
                  ? 'border-gold-500 bg-gold-gradient text-indigo-950 shadow-[var(--shadow-gold)]'
                  : 'border-surface-border-strong bg-white text-ink-secondary hover:border-violet-400 hover:bg-violet-50'
              }`}
            >
              {n}
            </button>
          );
        })}
      </div>
      <div className="flex justify-between text-xs text-ink-muted">
        <span>1 — Needs Improvement</span>
        <span>10 — Legendary Adventure</span>
      </div>
    </div>
  );
}
