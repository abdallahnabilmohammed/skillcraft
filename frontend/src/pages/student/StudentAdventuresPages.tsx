import { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Compass, Heart, Play, Sparkles, Star, Trophy, XCircle } from 'lucide-react';
import { discoveryApi, studentApi } from '../../api/endpoints';
import { extractErrorMessage } from '../../api/client';
import { useToast } from '../../components/ui/ToastContext';
import { Badge, Button, Card, EmptyState, Modal, Pagination, QueryErrorState, Spinner } from '../../components/ui/Primitives';
import {
  CourseCard,
  CourseProgressBar,
  Rating10Picker,
  XpBadge,
} from '../../components/gamification/GamificationComponents';
import type { CourseCatalogItem, StudentEnrollment } from '../../types/api';

export function MyAdventuresPage() {
  const [tab, setTab] = useState<'active' | 'requests'>('active');
  const [activePage, setActivePage] = useState(0);
  const [requestsPage, setRequestsPage] = useState(0);
  const navigate = useNavigate();
  const { showToast } = useToast();
  const queryClient = useQueryClient();

  const {
    data: active,
    isLoading: loadingActive,
    isError: activeError,
    error: activeErrObj,
    refetch: refetchActive,
  } = useQuery({
    queryKey: ['student', 'adventures', { page: activePage, size: 20 }],
    queryFn: () => studentApi.listMyAdventures(activePage, 20),
  });

  const {
    data: requests,
    isLoading: loadingRequests,
    isError: requestsError,
    error: requestsErrObj,
    refetch: refetchRequests,
  } = useQuery({
    queryKey: ['student', 'requests', { page: requestsPage, size: 20 }],
    queryFn: () => studentApi.listMyRequests(requestsPage, 20),
  });

  const invalidate = () => {
    queryClient.invalidateQueries({ queryKey: ['student', 'adventures'] });
    queryClient.invalidateQueries({ queryKey: ['student', 'requests'] });
  };

  const startMutation = useMutation({
    mutationFn: (courseId: number) => studentApi.startAdventure(courseId),
    onSuccess: (enr) => {
      invalidate();
      showToast('Adventure started!', 'success');
      navigate(`/learn/${enr.courseId}`);
    },
    onError: (err) => showToast(extractErrorMessage(err), 'error'),
  });

  const unenrollMutation = useMutation({
    mutationFn: (courseId: number) => studentApi.unenroll(courseId),
    onSuccess: () => {
      invalidate();
      showToast('Unenrolled from course. Your earned progress is preserved if you return.', 'info');
    },
    onError: (err) => showToast(extractErrorMessage(err), 'error'),
  });

  const cancelMutation = useMutation({
    mutationFn: (courseId: number) => studentApi.cancelRequest(courseId),
    onSuccess: () => {
      invalidate();
      showToast('Pending enrollment request cancelled.', 'info');
    },
    onError: (err) => showToast(extractErrorMessage(err), 'error'),
  });

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="font-display text-2xl text-indigo-900">My Adventures</h1>
          <p className="mt-1 text-sm text-ink-muted">
            Your active courses (sorted A–Z) and pending enrollment requests.
          </p>
        </div>

        <div className="sc-segmented-track inline-flex rounded-xl border border-surface-border bg-white p-1">
          <button
            type="button"
            onClick={() => setTab('active')}
            className={`sc-segmented-tab rounded-lg px-4 py-1.5 text-sm font-semibold transition cursor-pointer ${
              tab === 'active' ? 'sc-segmented-tab-active bg-magic-gradient text-white' : 'text-ink-secondary hover:bg-violet-50'
            }`}
          >
            Active ({active?.totalElements ?? 0})
          </button>
          <button
            type="button"
            onClick={() => setTab('requests')}
            className={`sc-segmented-tab rounded-lg px-4 py-1.5 text-sm font-semibold transition cursor-pointer ${
              tab === 'requests' ? 'sc-segmented-tab-active bg-magic-gradient text-white' : 'text-ink-secondary hover:bg-violet-50'
            }`}
          >
            Requests ({requests?.totalElements ?? 0})
          </button>
        </div>
      </div>

      {tab === 'active' ? (
        loadingActive ? (
          <Spinner />
        ) : activeError ? (
          <QueryErrorState
            title="Unable to load active adventures"
            message={extractErrorMessage(activeErrObj)}
            onRetry={() => refetchActive()}
          />
        ) : !active || active.content.length === 0 ? (
          <EmptyState
            icon={<Compass className="h-7 w-7" />}
            title="No Active Adventures"
            description="Request enrollment in a published course and start your adventure once approved."
            action={
              <Link to="/explore">
                <Button variant="gold">Browse Catalog</Button>
              </Link>
            }
          />
        ) : (
          <>
            <div className="grid grid-cols-1 gap-5 md:grid-cols-2">
              {active.content.map((item) => (
              <Card key={item.enrollmentId} className="flex flex-col p-5">
                <div className="mb-3 flex items-center justify-between gap-2">
                  <Badge tone={item.status === 'IN_PROGRESS' ? 'electric' : 'violet'}>
                    {item.status === 'IN_PROGRESS' ? `Cycle ${item.activeCycleNumber ?? 1} • In Progress` : 'Approved • Not Started'}
                  </Badge>
                  <XpBadge xp={item.currentCourseXp} size="sm" />
                </div>

                <h2 className="text-lg font-bold text-ink-primary">{item.courseName}</h2>
                <p className="text-xs text-ink-muted">
                  {item.categoryName} • Instructor: {item.instructorName}
                </p>

                <div className="my-4">
                  <CourseProgressBar percentage={item.progressPercentage} showFinalBossReady={item.finalBossUnlocked} />
                </div>

                <div className="mt-auto flex flex-wrap items-center gap-2 pt-2">
                  {item.status === 'IN_PROGRESS' ? (
                    <>
                      <Link to={`/learn/${item.courseId}`} className="flex-1">
                        <Button className="w-full" size="sm">
                          <Play className="h-4 w-4" /> Enter Classroom
                        </Button>
                      </Link>
                      {item.finalBossUnlocked && (
                        <Link to={`/learn/${item.courseId}/final-boss`}>
                          <Button variant="gold" size="sm">Final Boss</Button>
                        </Link>
                      )}
                    </>
                  ) : (
                    <Button
                      variant="gold"
                      size="sm"
                      className="flex-1"
                      loading={startMutation.isPending}
                      onClick={() => startMutation.mutate(item.courseId)}
                    >
                      <Sparkles className="h-4 w-4" /> Start Adventure
                    </Button>
                  )}

                  <Button
                    variant="ghost"
                    size="sm"
                    onClick={() => {
                      if (window.confirm('Unenroll from this adventure? Your progress will be saved if you re-enroll later.')) {
                        unenrollMutation.mutate(item.courseId);
                      }
                    }}
                  >
                    Unenroll
                  </Button>
                </div>
              </Card>
            ))}
            </div>
            <Pagination page={active.page} totalPages={active.totalPages} onPageChange={setActivePage} />
          </>
        )
      ) : loadingRequests ? (
        <Spinner />
      ) : requestsError ? (
        <QueryErrorState
          title="Unable to load enrollment requests"
          message={extractErrorMessage(requestsErrObj)}
          onRetry={() => refetchRequests()}
        />
      ) : !requests || requests.content.length === 0 ? (
        <EmptyState
          icon={<XCircle className="h-7 w-7" />}
          title="No Enrollment Requests"
          description="Pending, declined, cancelled, and unenrolled requests appear here."
        />
      ) : (
        <>
          <div className="space-y-3">
            {requests.content.map((req) => (
              <Card key={req.enrollmentId} className="flex flex-wrap items-center justify-between gap-4 p-4">
                <div>
                  <div className="flex items-center gap-2">
                    <Badge
                      tone={
                        req.status === 'PENDING'
                          ? 'warning'
                          : req.status === 'REJECTED'
                          ? 'danger'
                          : 'neutral'
                      }
                    >
                      {req.status}
                    </Badge>
                    <Link to={`/courses/${req.courseId}`} className="font-bold text-ink-primary hover:text-violet-600">
                      {req.courseName}
                    </Link>
                  </div>
                  <p className="mt-1 text-xs text-ink-muted">Instructor: {req.instructorName}</p>
                </div>
                {req.status === 'PENDING' ? (
                  <Button variant="secondary" size="sm" onClick={() => cancelMutation.mutate(req.courseId)}>
                    Cancel Request
                  </Button>
                ) : (
                  <Link to={`/courses/${req.courseId}`}>
                    <Button variant="secondary" size="sm">View Course</Button>
                  </Link>
                )}
              </Card>
            ))}
          </div>
          <Pagination page={requests.page} totalPages={requests.totalPages} onPageChange={setRequestsPage} />
        </>
      )}
    </div>
  );
}

export function CompletedAdventuresPage() {
  const { showToast } = useToast();
  const queryClient = useQueryClient();
  const [page, setPage] = useState(0);
  const [ratingTarget, setRatingTarget] = useState<StudentEnrollment | null>(null);
  const [ratingValue, setRatingValue] = useState(10);

  const { data, isLoading, isError, error, refetch } = useQuery({
    queryKey: ['student', 'completed', { page, size: 20 }],
    queryFn: () => studentApi.listCompletedAdventures(page, 20),
  });

  const rateMutation = useMutation({
    mutationFn: ({ courseId, rating }: { courseId: number; rating: number }) =>
      studentApi.submitRating(courseId, rating),
    onSuccess: (res) => {
      queryClient.invalidateQueries({ queryKey: ['student', 'completed'] });
      queryClient.invalidateQueries({ queryKey: ['courses'] });
      showToast(`Thank you! Rated ${res.rating}/10 (New course avg: ${Number(res.courseAverageRating).toFixed(1)}/10).`, 'success');
      setRatingTarget(null);
    },
    onError: (err) => showToast(extractErrorMessage(err), 'error'),
  });

  return (
    <div className="space-y-6">
      <div>
        <h1 className="font-display text-2xl text-indigo-900">Completed Adventures</h1>
        <p className="mt-1 text-sm text-ink-muted">
          Permanently recorded victories — review materials anytime or submit your one-time 1–10 course rating.
        </p>
      </div>

      {isLoading ? (
        <Spinner />
      ) : isError ? (
        <QueryErrorState
          title="Unable to load completed adventures"
          message={extractErrorMessage(error)}
          onRetry={() => refetch()}
        />
      ) : !data || data.content.length === 0 ? (
        <EmptyState
          icon={<Trophy className="h-7 w-7" />}
          title="No Completed Adventures Yet"
          description="Pass a course's Final Boss exam to earn +40 bonus XP and level up your profile!"
        />
      ) : (
        <>
          <div className="grid grid-cols-1 gap-5 md:grid-cols-2">
            {data.content.map((item) => (
              <Card key={item.enrollmentId} className="border-gold-400/45 p-5">
                <div className="mb-3 flex items-center justify-between gap-2">
                  <Badge tone="gold">
                    <Trophy className="h-3.5 w-3.5" /> Completed
                  </Badge>
                  <XpBadge xp={item.completedCourseXp ?? item.currentCourseXp} size="sm" />
                </div>
                <h2 className="text-lg font-bold text-ink-primary">{item.courseName}</h2>
                <p className="mt-1 text-xs text-ink-muted">
                  Instructor: {item.instructorName} • Completed{' '}
                  {item.completedAt ? new Date(item.completedAt).toLocaleDateString() : ''}
                </p>

                <div className="mt-5 flex flex-wrap gap-2">
                  <Link to={`/learn/${item.courseId}`} className="flex-1">
                    <Button variant="secondary" size="sm" className="w-full">
                      Review Classroom
                    </Button>
                  </Link>
                  <Button
                    variant="gold"
                    size="sm"
                    onClick={() => {
                      setRatingValue(10);
                      setRatingTarget(item);
                    }}
                  >
                    <Star className="h-4 w-4" /> Rate (1–10)
                  </Button>
                </div>
              </Card>
            ))}
          </div>
          <Pagination page={data.page} totalPages={data.totalPages} onPageChange={setPage} />
        </>
      )}

      <Modal
        open={!!ratingTarget}
        onClose={() => setRatingTarget(null)}
        title={`Rate "${ratingTarget?.courseName ?? ''}"`}
      >
        <div className="space-y-5">
          <p className="text-sm text-ink-muted">
            Select a score from <strong>1 to 10</strong>. Course ratings are one-time and cannot be changed once submitted.
          </p>
          <Rating10Picker value={ratingValue} onChange={setRatingValue} />
          <div className="flex justify-end gap-2">
            <Button variant="secondary" onClick={() => setRatingTarget(null)}>
              Cancel
            </Button>
            <Button
              variant="gold"
              loading={rateMutation.isPending}
              onClick={() => ratingTarget && rateMutation.mutate({ courseId: ratingTarget.courseId, rating: ratingValue })}
            >
              Submit {ratingValue}/10 Rating
            </Button>
          </div>
        </div>
      </Modal>
    </div>
  );
}

export function FavoritesPage() {
  const { showToast } = useToast();
  const queryClient = useQueryClient();
  const [page, setPage] = useState(0);

  const { data, isLoading, isError, error, refetch } = useQuery({
    queryKey: ['favorites', { page, size: 18 }],
    queryFn: () => discoveryApi.listFavorites(page, 18),
  });

  const removeMutation = useMutation({
    mutationFn: (course: CourseCatalogItem) => discoveryApi.removeFavorite(course.courseId),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['favorites'] });
      queryClient.invalidateQueries({ queryKey: ['courses'] });
      showToast('Removed from favorites.', 'info');
    },
    onError: (err) => showToast(extractErrorMessage(err), 'error'),
  });

  return (
    <div className="space-y-6">
      <div>
        <h1 className="font-display text-2xl text-indigo-900">Favorite Adventures</h1>
        <p className="mt-1 text-sm text-ink-muted">Bookmarked courses saved for later exploration.</p>
      </div>

      {isLoading ? (
        <Spinner />
      ) : isError ? (
        <QueryErrorState
          title="Unable to load favorites"
          message={extractErrorMessage(error)}
          onRetry={() => refetch()}
        />
      ) : !data || data.content.length === 0 ? (
        <EmptyState
          icon={<Heart className="h-7 w-7" />}
          title="No Bookmarked Courses"
          description="Click the heart icon on any published adventure to save it here."
          action={
            <Link to="/explore">
              <Button variant="gold">Explore Courses</Button>
            </Link>
          }
        />
      ) : (
        <>
          <div className="grid grid-cols-1 gap-6 md:grid-cols-2 lg:grid-cols-3">
            {data.content.map((course) => (
              <CourseCard
                key={course.courseId}
                course={course}
                showFavoriteButton
                onToggleFavorite={(c) => removeMutation.mutate(c)}
              />
            ))}
          </div>
          <Pagination page={data.page} totalPages={data.totalPages} onPageChange={setPage} />
        </>
      )}
    </div>
  );
}
