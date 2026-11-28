import { Link, useNavigate, useParams } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  ArrowLeft,
  BookOpen,
  CheckCircle2,
  Clock,
  FileText,
  Heart,
  Play,
  Shield,
  Sparkles,
  Star,
  Trophy,
  Video,
} from 'lucide-react';
import { discoveryApi, studentApi } from '../../api/endpoints';
import { extractErrorMessage } from '../../api/client';
import { useAuth } from '../../auth/AuthContext';
import { useToast } from '../../components/ui/ToastContext';
import { Badge, Button, Card, Spinner } from '../../components/ui/Primitives';
import { DifficultyBadge, XpBadge } from '../../components/gamification/GamificationComponents';

export function CourseDetailPage() {
  const { courseId } = useParams();
  const id = Number(courseId);
  const { user } = useAuth();
  const navigate = useNavigate();
  const { showToast } = useToast();
  const queryClient = useQueryClient();

  const { data: course, isLoading } = useQuery({
    queryKey: ['course', id, user?.userId],
    queryFn: () => discoveryApi.getCourseDetail(id),
    enabled: Number.isFinite(id),
  });

  const { data: enrollment } = useQuery({
    queryKey: ['student', 'enrollment', id],
    queryFn: async () => {
      try {
        return await studentApi.getEnrollment(id);
      } catch {
        return null;
      }
    },
    enabled: user?.role === 'STUDENT' && Number.isFinite(id),
  });

  const invalidateAll = () => {
    queryClient.invalidateQueries({ queryKey: ['course', id] });
    queryClient.invalidateQueries({ queryKey: ['student', 'enrollment', id] });
    queryClient.invalidateQueries({ queryKey: ['student', 'adventures'] });
    queryClient.invalidateQueries({ queryKey: ['student', 'requests'] });
  };

  const requestMutation = useMutation({
    mutationFn: () => studentApi.requestEnrollment(id),
    onSuccess: () => {
      invalidateAll();
      showToast('Enrollment request submitted! Awaiting instructor approval.', 'success');
    },
    onError: (err) => showToast(extractErrorMessage(err), 'error'),
  });

  const cancelMutation = useMutation({
    mutationFn: () => studentApi.cancelRequest(id),
    onSuccess: () => {
      invalidateAll();
      showToast('Pending enrollment request cancelled.', 'info');
    },
    onError: (err) => showToast(extractErrorMessage(err), 'error'),
  });

  const startMutation = useMutation({
    mutationFn: () => studentApi.startAdventure(id),
    onSuccess: () => {
      invalidateAll();
      showToast('Adventure started! Entering your classroom...', 'success');
      navigate(`/learn/${id}`);
    },
    onError: (err) => showToast(extractErrorMessage(err), 'error'),
  });

  const favMutation = useMutation({
    mutationFn: async () => {
      if (course?.favorited) {
        await discoveryApi.removeFavorite(id);
        return false;
      }
      await discoveryApi.addFavorite(id);
      return true;
    },
    onSuccess: (added) => {
      invalidateAll();
      queryClient.invalidateQueries({ queryKey: ['favorites'] });
      showToast(added ? 'Saved to favorites.' : 'Removed from favorites.', 'success');
    },
    onError: (err) => showToast(extractErrorMessage(err), 'error'),
  });

  if (isLoading) return <Spinner label="Loading adventure blueprint..." />;
  if (!course) {
    return (
      <div className="mx-auto max-w-3xl px-4 py-20 text-center">
        <h1 className="font-display text-2xl text-indigo-900">Adventure Not Found</h1>
        <p className="mt-2 text-sm text-ink-muted">This course may be unpublished or unavailable.</p>
        <Link to="/explore" className="mt-5 inline-block">
          <Button>Back to Explore</Button>
        </Link>
      </div>
    );
  }

  return (
    <div>
      {/* === DARK FANTASY COURSE BANNER === */}
      <section className="bg-dark-fantasy py-12 text-white">
        <div className="mx-auto max-w-7xl px-4 sm:px-6 lg:px-8">
          <Link to="/explore" className="mb-5 inline-flex items-center gap-1.5 text-xs font-semibold text-white/75 hover:text-gold-300">
            <ArrowLeft className="h-3.5 w-3.5" /> Back to Explore Adventures
          </Link>

          <div className="grid grid-cols-1 gap-8 lg:grid-cols-12">
            <div className="space-y-4 lg:col-span-8">
              <div className="flex flex-wrap items-center gap-2">
                <span className="rounded-full bg-violet-500/30 px-3 py-1 text-xs font-bold text-violet-200">
                  {course.category.name}
                </span>
                <DifficultyBadge level={course.difficultyLevel} />
                <XpBadge xp={course.totalRequiredLessonXp + 40} size="sm" />
              </div>

              <h1 className="font-display text-3xl leading-tight sm:text-4xl">{course.name}</h1>
              <p className="text-sm leading-relaxed text-white/85 sm:text-base">{course.description}</p>

              <div className="flex flex-wrap items-center gap-5 pt-2 text-sm text-white/80">
                <span>
                  Crafted by <strong className="text-white">{course.instructorName}</strong>
                </span>
                <span className="font-numeric font-bold text-electric-400">
                  {course.lessonCount} Lessons • {course.materialCount} Optional Materials
                </span>
                {course.ratingCount > 0 && course.averageRating !== null && (
                  <span className="inline-flex items-center gap-1 font-numeric font-bold text-gold-300">
                    <Star className="h-4 w-4 fill-gold-400 text-gold-400" />
                    {Number(course.averageRating).toFixed(1)} / 10 ({course.ratingCount})
                  </span>
                )}
              </div>
            </div>

            <div className="lg:col-span-4">
              <div className="overflow-hidden rounded-2xl border border-white/15 bg-indigo-950/70 shadow-2xl">
                {course.courseImageUrl ? (
                  <img src={course.courseImageUrl} alt={course.name} className="aspect-[16/9] w-full object-cover" />
                ) : (
                  <div className="flex aspect-[16/9] items-center justify-center bg-purple-800/40">
                    <BookOpen className="h-12 w-12 text-violet-300" />
                  </div>
                )}

                <div className="space-y-3 p-5">
                  {!user ? (
                    <Link to="/login" className="block">
                      <Button variant="gold" size="lg" className="w-full">
                        Sign In to Enroll
                      </Button>
                    </Link>
                  ) : user.role !== 'STUDENT' ? (
                    <p className="text-center text-xs text-white/75">
                      Enrollments are available to Student accounts.
                    </p>
                  ) : enrollment?.status === 'COMPLETED' ? (
                    <div className="space-y-2">
                      <Badge tone="gold" className="w-full justify-center py-1.5">
                        <Trophy className="h-4 w-4" /> Adventure Completed!
                      </Badge>
                      <Link to={`/learn/${course.courseId}`} className="block">
                        <Button variant="dark-glass" className="w-full">
                          Review Classroom
                        </Button>
                      </Link>
                    </div>
                  ) : enrollment?.status === 'IN_PROGRESS' ? (
                    <Link to={`/learn/${course.courseId}`} className="block">
                      <Button variant="gold" size="lg" className="w-full">
                        <Play className="h-4 w-4" /> Continue Adventure ({Math.round(enrollment.progressPercentage)}%)
                      </Button>
                    </Link>
                  ) : enrollment?.status === 'NOT_STARTED' ? (
                    <Button
                      variant="gold"
                      size="lg"
                      className="w-full"
                      loading={startMutation.isPending}
                      onClick={() => startMutation.mutate()}
                    >
                      <Sparkles className="h-4 w-4" /> Start Adventure
                    </Button>
                  ) : enrollment?.status === 'PENDING' ? (
                    <div className="space-y-2">
                      <div className="flex items-center justify-center gap-2 rounded-xl bg-gold-400/20 px-3 py-2 text-xs font-bold text-gold-300">
                        <Clock className="h-4 w-4" /> Enrollment Request Pending Approval
                      </div>
                      <Button
                        variant="dark-glass"
                        size="sm"
                        className="w-full"
                        loading={cancelMutation.isPending}
                        onClick={() => cancelMutation.mutate()}
                      >
                        Cancel Request
                      </Button>
                    </div>
                  ) : (
                    <Button
                      variant="gold"
                      size="lg"
                      className="w-full"
                      loading={requestMutation.isPending}
                      onClick={() => requestMutation.mutate()}
                    >
                      {enrollment?.hasStarted ? 'Request Re-Enrollment' : 'Request Enrollment'}
                    </Button>
                  )}

                  {user?.role === 'STUDENT' && (
                    <Button
                      variant="dark-glass"
                      size="sm"
                      className="w-full"
                      loading={favMutation.isPending}
                      onClick={() => favMutation.mutate()}
                    >
                      <Heart className={`h-4 w-4 ${course.favorited ? 'fill-pink-400 text-pink-400' : ''}`} />
                      {course.favorited ? 'Saved in Favorites' : 'Bookmark Adventure'}
                    </Button>
                  )}
                </div>
              </div>
            </div>
          </div>
        </div>
      </section>

      {/* === LIGHT FANTASY: SYLLABUS & REWARD BREAKDOWN === */}
      <section className="mx-auto grid max-w-7xl grid-cols-1 gap-8 px-4 py-12 sm:px-6 lg:grid-cols-12 lg:px-8">
        <div className="space-y-6 lg:col-span-8">
          <Card className="p-6">
            <h2 className="text-lg font-bold text-ink-primary">Target Audience</h2>
            <p className="mt-2 text-sm leading-relaxed text-ink-secondary">{course.targetAudience}</p>
          </Card>

          <Card className="p-6">
            <div className="mb-4 flex items-center justify-between">
              <h2 className="text-lg font-bold text-ink-primary">Adventure Syllabus</h2>
              <span className="font-numeric text-sm font-bold text-violet-600">
                {course.syllabus.length} Quests
              </span>
            </div>

            <div className="divide-y divide-surface-border">
              {course.syllabus.map((lesson) => (
                <div key={lesson.lessonKey} className="flex items-start gap-4 py-4 first:pt-0 last:pb-0">
                  <div className="flex h-9 w-9 shrink-0 items-center justify-center rounded-xl bg-violet-100 font-numeric text-base font-bold text-purple-800">
                    {lesson.displayOrder}
                  </div>
                  <div className="min-w-0 flex-1">
                    <h3 className="text-sm font-bold text-ink-primary">{lesson.title}</h3>
                    {lesson.description && (
                      <p className="mt-0.5 text-xs text-ink-muted">{lesson.description}</p>
                    )}
                    <div className="mt-2 flex flex-wrap gap-2 text-[11px] font-semibold text-ink-muted">
                      <span className="inline-flex items-center gap-1 rounded-md bg-surface-subtle px-2 py-0.5">
                        <Video className="h-3 w-3 text-violet-500" /> Video (+10 XP)
                      </span>
                      <span className="inline-flex items-center gap-1 rounded-md bg-surface-subtle px-2 py-0.5">
                        <CheckCircle2 className="h-3 w-3 text-electric-600" /> 5Q Check (+10 XP)
                      </span>
                      <span className="inline-flex items-center gap-1 rounded-md bg-surface-subtle px-2 py-0.5">
                        <FileText className="h-3 w-3 text-gold-600" /> Gated Exercise (+20 XP)
                      </span>
                    </div>
                  </div>
                </div>
              ))}
            </div>
          </Card>
        </div>

        <div className="space-y-6 lg:col-span-4">
          <Card className="p-6">
            <h3 className="text-base font-bold text-ink-primary">XP &amp; Mastery Rewards</h3>
            <ul className="mt-4 space-y-3 text-sm text-ink-secondary">
              <li className="flex items-center justify-between">
                <span>Lesson Videos &amp; Assessments</span>
                <span className="font-numeric font-bold text-indigo-900">{course.totalRequiredLessonXp} XP</span>
              </li>
              <li className="flex items-center justify-between">
                <span className="inline-flex items-center gap-1.5">
                  <Shield className="h-4 w-4 text-purple-800" /> Final Boss Completion Bonus
                </span>
                <span className="font-numeric font-bold text-warning-600">+40 XP</span>
              </li>
              <li className="flex items-center justify-between border-t border-surface-border pt-3 font-bold text-ink-primary">
                <span>Total Adventure XP</span>
                <XpBadge xp={course.totalRequiredLessonXp + 40} size="sm" />
              </li>
            </ul>
          </Card>

          <Card className="p-6">
            <h3 className="text-base font-bold text-ink-primary">About the Instructor</h3>
            <p className="mt-2 font-semibold text-purple-800">{course.instructorName}</p>
            <p className="mt-1 text-sm leading-relaxed text-ink-muted">
              {course.instructorBio || 'Verified SkillCraft instructor crafting structured gamified courses.'}
            </p>
          </Card>
        </div>
      </section>
    </div>
  );
}
