import { useEffect, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Compass, Search, SlidersHorizontal } from 'lucide-react';
import { discoveryApi } from '../../api/endpoints';
import { extractErrorMessage } from '../../api/client';
import { useAuth } from '../../auth/AuthContext';
import { useToast } from '../../components/ui/ToastContext';
import { EmptyState, Pagination, QueryErrorState, Spinner } from '../../components/ui/Primitives';
import { CourseCard } from '../../components/gamification/GamificationComponents';
import type { CourseCatalogItem } from '../../types/api';

export function ExplorePage() {
  const { user } = useAuth();
  const { showToast } = useToast();
  const queryClient = useQueryClient();
  const [searchParams, setSearchParams] = useSearchParams();

  const [q, setQ] = useState(searchParams.get('q') ?? '');
  const [debouncedQ, setDebouncedQ] = useState(q);
  const [categorySlug, setCategorySlug] = useState(searchParams.get('category') ?? '');
  const [difficultyLevel, setDifficultyLevel] = useState<string>(searchParams.get('difficulty') ?? '');
  const [sort, setSort] = useState(searchParams.get('sort') ?? 'newest');
  const [page, setPage] = useState(0);

  useEffect(() => {
    const timer = window.setTimeout(() => {
      setDebouncedQ(q);
    }, 300);
    return () => window.clearTimeout(timer);
  }, [q]);

  const { data: categories = [] } = useQuery({
    queryKey: ['categories'],
    queryFn: discoveryApi.listCategories,
  });

  const { data, isLoading, isError, error, refetch } = useQuery({
    queryKey: ['courses', 'explore', { q: debouncedQ, categorySlug, difficultyLevel, sort, page, userId: user?.userId }],
    queryFn: () =>
      discoveryApi.searchCourses({
        q: debouncedQ.trim() || undefined,
        categorySlug: categorySlug || undefined,
        difficultyLevel: difficultyLevel ? Number(difficultyLevel) : undefined,
        sort,
        page,
        size: 12,
      }),
  });

  const favMutation = useMutation({
    mutationFn: async (course: CourseCatalogItem) => {
      if (course.favorited) {
        await discoveryApi.removeFavorite(course.courseId);
        return false;
      }
      await discoveryApi.addFavorite(course.courseId);
      return true;
    },
    onSuccess: (added) => {
      queryClient.invalidateQueries({ queryKey: ['courses'] });
      queryClient.invalidateQueries({ queryKey: ['favorites'] });
      showToast(added ? 'Added to favorites.' : 'Removed from favorites.', 'success');
    },
    onError: (err) => showToast(extractErrorMessage(err), 'error'),
  });

  const updateCategory = (slug: string) => {
    setCategorySlug(slug);
    setPage(0);
    const next = new URLSearchParams(searchParams);
    if (slug) next.set('category', slug);
    else next.delete('category');
    setSearchParams(next, { replace: true });
  };

  return (
    <div>
      {/* === DARK FANTASY EXPLORE HEADER === */}
      <section className="sc-section-pad bg-dark-fantasy text-white">
        <div className="mx-auto max-w-7xl">
          <div className="max-w-2xl">
            <p className="inline-flex items-center gap-1.5 font-numeric text-xs font-bold uppercase tracking-widest text-gold-300">
              <Compass className="h-4 w-4" /> Explore Adventures
            </p>
            <h1 className="mt-2 font-display">Find Your Next Quest</h1>
            <p className="mt-2 text-sm text-white/80">
              Search verified courses by title, topic, or instructor and filter across SkillCraft&apos;s 10 realms.
            </p>
          </div>

          <div className="mt-6 grid grid-cols-1 gap-3 rounded-2xl glass-dark p-4 md:grid-cols-12">
            <div className="relative md:col-span-5">
              <Search className="pointer-events-none absolute left-3.5 top-1/2 h-[18px] w-[18px] -translate-y-1/2 text-white/60" />
              <input
                type="search"
                value={q}
                onChange={(e) => {
                  setQ(e.target.value);
                  setPage(0);
                }}
                placeholder="Search courses or instructors..."
                className="sc-dark-input w-full rounded-xl border border-white/20 bg-indigo-950/60 py-2.5 pl-10 pr-4 text-sm text-white placeholder:text-white/50 focus:border-violet-400 focus:outline-none"
              />
            </div>

            <div className="md:col-span-3">
              <select
                value={categorySlug}
                onChange={(e) => updateCategory(e.target.value)}
                aria-label="Filter by category"
                className="sc-dark-input w-full rounded-xl border border-white/20 bg-indigo-950/80 px-3.5 py-2.5 text-sm text-white focus:border-violet-400 focus:outline-none"
              >
                <option value="">All 10 Categories</option>
                {categories.map((c) => (
                  <option key={c.id} value={c.slug}>
                    {c.name}
                  </option>
                ))}
              </select>
            </div>

            <div className="md:col-span-2">
              <select
                value={difficultyLevel}
                onChange={(e) => {
                  setDifficultyLevel(e.target.value);
                  setPage(0);
                }}
                aria-label="Filter by difficulty"
                className="sc-dark-input w-full whitespace-nowrap rounded-xl border border-white/20 bg-indigo-950/80 px-3 py-2.5 text-sm text-white focus:border-violet-400 focus:outline-none"
              >
                <option value="">All Levels</option>
                {[1, 2, 3, 4, 5].map((lv) => (
                  <option key={lv} value={String(lv)}>
                    Difficulty {lv}
                  </option>
                ))}
              </select>
            </div>

            <div className="md:col-span-2">
              <select
                value={sort}
                onChange={(e) => {
                  setSort(e.target.value);
                  setPage(0);
                }}
                aria-label="Sort courses"
                className="sc-dark-input w-full rounded-xl border border-white/20 bg-indigo-950/80 px-3.5 py-2.5 text-sm text-white focus:border-violet-400 focus:outline-none"
              >
                <option value="newest">Newest</option>
                <option value="rating">Top Rated</option>
                <option value="title">Title A–Z</option>
                <option value="difficulty_asc">Difficulty ↑</option>
              </select>
            </div>
          </div>
        </div>
      </section>

      {/* === LIGHT FANTASY RESULTS GRID === */}
      <section className="sc-section-pad mx-auto max-w-7xl">
        <div className="mb-6 flex items-center justify-between text-sm text-ink-muted">
          <span className="inline-flex items-center gap-2 font-medium">
            <SlidersHorizontal className="h-4 w-4 text-violet-500" />
            {data
              ? `${data.totalElements} published ${data.totalElements === 1 ? 'adventure' : 'adventures'} found`
              : 'Loading catalog...'}
          </span>
        </div>

        {isLoading ? (
          <Spinner label="Scanning realms for adventures..." />
        ) : isError ? (
          <QueryErrorState
            title="Unable to load course catalog"
            message={extractErrorMessage(error)}
            onRetry={() => refetch()}
          />
        ) : !data || data.content.length === 0 ? (
          <EmptyState
            icon={<Compass className="h-7 w-7" />}
            title="No Adventures Match Your Filters"
            description="Try clearing your search keyword or exploring a different category."
          />
        ) : (
          <>
            <div className="grid grid-cols-1 gap-6 md:grid-cols-2 lg:grid-cols-3">
              {data.content.map((course) => (
                <CourseCard
                  key={course.courseId}
                  course={course}
                  showFavoriteButton={user?.role === 'STUDENT'}
                  onToggleFavorite={(c) => favMutation.mutate(c)}
                />
              ))}
            </div>
            <Pagination page={data.page} totalPages={data.totalPages} onPageChange={setPage} />
          </>
        )}
      </section>
    </div>
  );
}
