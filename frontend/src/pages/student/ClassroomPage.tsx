import { useEffect, useRef, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  ArrowLeft,
  CheckCircle2,
  Download,
  FileText,
  Lock,
  PlayCircle,
  Shield,
  Sparkles,
  Trophy,
} from 'lucide-react';
import { authApi, studentApi } from '../../api/endpoints';
import { extractErrorMessage } from '../../api/client';
import { useAuth } from '../../auth/AuthContext';
import { useToast } from '../../components/ui/ToastContext';
import { Badge, Button, Card, QueryErrorState, Spinner } from '../../components/ui/Primitives';
import { CourseProgressBar, XpBadge } from '../../components/gamification/GamificationComponents';
import type { AssessmentSubmissionResult, StudentAssessmentView } from '../../types/api';

type LessonTab = 'video' | 'check' | 'exercise';

export function ClassroomPage() {
  const { courseId } = useParams();
  const id = Number(courseId);
  const { refreshProfile } = useAuth();
  const { showToast } = useToast();
  const queryClient = useQueryClient();

  const [selectedLessonKey, setSelectedLessonKey] = useState<string | null>(null);
  const [activeTab, setActiveTab] = useState<LessonTab>('video');
  const [selectedAnswers, setSelectedAnswers] = useState<Record<number, number>>({});
  const [lastResult, setLastResult] = useState<AssessmentSubmissionResult | null>(null);
  const heartbeatIntervalRef = useRef<number | null>(null);

  const {
    data: classroom,
    isLoading,
    isError: classroomError,
    error: classroomErrObj,
    refetch: refetchClassroom,
  } = useQuery({
    queryKey: ['classroom', id],
    queryFn: () => studentApi.getClassroom(id),
    enabled: Number.isFinite(id),
  });

  const activeLesson =
    classroom?.lessons.find((l) => l.lessonKey === selectedLessonKey) ?? classroom?.lessons[0] ?? null;

  const stopVideoHeartbeat = () => {
    if (heartbeatIntervalRef.current) {
      window.clearInterval(heartbeatIntervalRef.current);
      heartbeatIntervalRef.current = null;
    }
  };

  const startVideoHeartbeat = () => {
    if (heartbeatIntervalRef.current) return;
    heartbeatIntervalRef.current = window.setInterval(() => {
      if (document.visibilityState === 'visible') {
        authApi.heartbeat().catch(() => undefined);
      }
    }, 10 * 60 * 1000);
  };

  // M8: Always stop heartbeat on lesson/tab change or unmount; keep session alive while viewing YouTube/Vimeo iframes
  useEffect(() => {
    stopVideoHeartbeat();
    if (
      activeTab === 'video' &&
      activeLesson?.videoSourceType === 'EXTERNAL_URL' &&
      activeLesson.externalVideoEmbedUrl
    ) {
      startVideoHeartbeat();
    }
    return () => {
      stopVideoHeartbeat();
    };
  }, [activeTab, activeLesson?.lessonKey, activeLesson?.videoSourceType, activeLesson?.externalVideoEmbedUrl]);

  const {
    data: assessment,
    isLoading: loadingAssessment,
    isError: assessmentError,
    error: assessmentErrObj,
    refetch: refetchAssessment,
  } = useQuery<StudentAssessmentView>({
    queryKey: ['classroom', id, activeLesson?.lessonKey, activeTab],
    queryFn: () =>
      activeTab === 'check'
        ? studentApi.getLessonCheck(id, activeLesson!.lessonKey)
        : studentApi.getLessonExercise(id, activeLesson!.lessonKey),
    enabled:
      !!activeLesson &&
      activeLesson.unlocked &&
      (activeTab === 'check' || (activeTab === 'exercise' && activeLesson.exerciseUnlocked)),
  });

  const markVideoMutation = useMutation({
    mutationFn: () => studentApi.markVideoCompleted(id, activeLesson!.lessonKey),
    onSuccess: (res) => {
      queryClient.invalidateQueries({ queryKey: ['classroom', id] });
      queryClient.invalidateQueries({ queryKey: ['student', 'adventures'] });
      refreshProfile();
      showToast(
        res.alreadyCompleted
          ? 'Video already marked completed.'
          : `Video completed! ${res.profileXpDelta > 0 ? `+${res.profileXpDelta} XP earned!` : 'Progress updated!'}`,
        'success'
      );
    },
    onError: (err) => showToast(extractErrorMessage(err), 'error'),
  });

  const submitAssessmentMutation = useMutation({
    mutationFn: () => {
      const answers = (assessment?.questions ?? []).map((q) => ({
        questionId: q.questionId,
        selectedOptionId: selectedAnswers[q.questionId] ?? null,
      }));
      return activeTab === 'check'
        ? studentApi.submitLessonCheck(id, activeLesson!.lessonKey, answers)
        : studentApi.submitLessonExercise(id, activeLesson!.lessonKey, answers);
    },
    onSuccess: (res) => {
      setLastResult(res);
      queryClient.invalidateQueries({ queryKey: ['classroom', id] });
      queryClient.invalidateQueries({ queryKey: ['student', 'adventures'] });
      refreshProfile();
      if (res.passed) {
        showToast(
          res.reviewPractice
            ? `Review Practice passed (${res.correctCount}/${res.totalQuestions}) — 0 XP.`
            : `Passed ${res.correctCount}/${res.totalQuestions}! ${res.profileXpDelta > 0 ? `+${res.profileXpDelta} XP!` : ''}`,
          'success'
        );
      } else {
        showToast(`Scored ${res.correctCount}/${res.totalQuestions}. Need ${res.passingCorrectCount} to pass — try again!`, 'info');
      }
    },
    onError: (err) => showToast(extractErrorMessage(err), 'error'),
  });

  const switchLesson = (lessonKey: string) => {
    stopVideoHeartbeat();
    setSelectedLessonKey(lessonKey);
    setActiveTab('video');
    setSelectedAnswers({});
    setLastResult(null);
  };

  const switchTab = (tab: LessonTab) => {
    if (tab !== 'video') stopVideoHeartbeat();
    setActiveTab(tab);
    setSelectedAnswers({});
    setLastResult(null);
  };

  const handleSubmitAssessment = () => {
    const total = assessment?.questions.length ?? 0;
    const answered = (assessment?.questions ?? []).filter((q) => selectedAnswers[q.questionId] != null).length;
    const unanswered = total - answered;
    if (unanswered > 0) {
      const ok = window.confirm(
        `You have ${unanswered} unanswered question${unanswered === 1 ? '' : 's'} (${answered}/${total} answered). Unanswered questions are graded as incorrect. Submit anyway?`
      );
      if (!ok) return;
    }
    submitAssessmentMutation.mutate();
  };

  if (isLoading) return <Spinner label="Entering your classroom..." />;
  if (classroomError || !classroom) {
    return (
      <QueryErrorState
        title="Unable to load classroom"
        message={
          classroomError
            ? extractErrorMessage(classroomErrObj)
            : 'Ensure you have started this adventure before entering the classroom.'
        }
        onRetry={() => refetchClassroom()}
        action={
          <Link to="/student/adventures">
            <Button size="sm">Back to My Adventures</Button>
          </Link>
        }
      />
    );
  }

  return (
    <div className="space-y-6">
      {/* Top Progress Strip */}
      <div className="sc-classroom-panel flex flex-wrap items-center justify-between gap-4 rounded-2xl border border-surface-border bg-white p-5 shadow-[var(--shadow-soft)]">
        <div className="space-y-1">
          <Link to="/student/adventures" className="inline-flex items-center gap-1 text-xs font-semibold text-violet-600 hover:underline">
            <ArrowLeft className="h-3.5 w-3.5" /> My Adventures
          </Link>
          <h1 className="text-xl font-bold text-ink-primary">{classroom.courseName}</h1>
          <p className="text-xs text-ink-muted">
            Version {classroom.versionNumber} • Cycle {classroom.activeCycleNumber ?? 1} • Instructor: {classroom.instructorName}
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-4">
          <div className="w-52">
            <CourseProgressBar
              percentage={classroom.progressPercentage}
              label={`${classroom.currentCourseXp} / ${classroom.totalRequiredLessonXp} Lesson XP`}
            />
          </div>

          {classroom.enrollmentStatus === 'COMPLETED' ? (
            <Badge tone="gold" className="px-3 py-1.5">
              <Trophy className="h-4 w-4" /> Completed
            </Badge>
          ) : classroom.finalBossUnlocked ? (
            <Link to={`/learn/${classroom.courseId}/final-boss`}>
              <Button variant="gold" className="shadow-[var(--shadow-gold)]">
                <Shield className="h-4 w-4" /> Enter Final Boss Arena
              </Button>
            </Link>
          ) : (
            <Link to={`/learn/${classroom.courseId}/final-boss`}>
              <Button variant="secondary" size="sm">
                <Lock className="h-3.5 w-3.5" /> Final Boss (100% Required)
              </Button>
            </Link>
          )}
        </div>
      </div>

      {/* Main 2-Column Light Fantasy Focus Workspace */}
      <div className="grid grid-cols-1 gap-6 lg:grid-cols-12">
        {/* Left Sidebar: Lessons & Materials */}
        <aside className="space-y-5 lg:col-span-4">
          <Card className="p-4">
            <h2 className="mb-3 text-sm font-bold uppercase tracking-wider text-ink-muted">
              Lessons ({classroom.lessons.length})
            </h2>
            <div className="space-y-2">
              {classroom.lessons.map((lesson, idx) => {
                const isSelected = activeLesson?.lessonKey === lesson.lessonKey;
                const locked = !lesson.unlocked;
                const fullyDone = lesson.videoCompleted && lesson.checkPassed && lesson.exercisePassed;
                const prevLesson = idx > 0 ? classroom.lessons[idx - 1] : null;
                return (
                  <button
                    key={lesson.lessonKey}
                    type="button"
                    onClick={() => {
                      if (locked) {
                        showToast(
                          prevLesson
                            ? `Complete Lesson ${prevLesson.displayOrder}'s video and pass its 5-question Check to unlock Lesson ${lesson.displayOrder}.`
                            : 'Complete the previous lesson video and 5-question Check first.',
                          'info'
                        );
                        return;
                      }
                      switchLesson(lesson.lessonKey);
                    }}
                    className={`w-full rounded-xl border p-3 text-left transition ${
                      locked
                        ? 'cursor-not-allowed border-surface-border bg-surface-subtle/60 opacity-65'
                        : isSelected
                        ? 'cursor-pointer border-violet-500 bg-violet-50 shadow-xs'
                        : 'cursor-pointer border-surface-border bg-white hover:border-violet-300'
                    }`}
                  >
                    <div className="flex items-start justify-between gap-2">
                      <span className="text-sm font-bold text-ink-primary">
                        {lesson.displayOrder}. {lesson.title}
                      </span>
                      {locked ? (
                        <Lock className="h-4 w-4 shrink-0 text-ink-muted" />
                      ) : fullyDone ? (
                        <CheckCircle2 className="h-4 w-4 shrink-0 text-success-600" />
                      ) : (
                        <span className="font-numeric text-xs font-bold text-warning-600">{lesson.lessonXpEarned}/40 XP</span>
                      )}
                    </div>
                    {locked ? (
                      <p className="mt-1.5 text-[11px] font-semibold text-ink-muted">
                        🔒 Finish previous video &amp; 5-question Check to unlock
                      </p>
                    ) : (
                      <div className="mt-2 flex flex-wrap gap-1.5 text-[11px] font-semibold">
                        <span className={lesson.videoCompleted ? 'text-success-600' : 'text-ink-muted'}>
                          {lesson.videoCompleted ? '✓ Video' : '○ Video'}
                        </span>
                        <span className="text-surface-border-strong">•</span>
                        <span className={lesson.checkPassed ? 'text-success-600' : 'text-ink-muted'}>
                          {lesson.checkPassed ? '✓ Check' : '○ Check'}
                        </span>
                        <span className="text-surface-border-strong">•</span>
                        <span className={lesson.exercisePassed ? 'text-success-600' : 'text-ink-muted'}>
                          {lesson.exercisePassed ? '✓ Exercise' : lesson.exerciseUnlocked ? '○ Exercise' : '🔒 Exercise'}
                        </span>
                      </div>
                    )}
                  </button>
                );
              })}
            </div>
          </Card>

          {classroom.materials.length > 0 && (
            <Card className="p-4">
              <h2 className="mb-3 text-sm font-bold uppercase tracking-wider text-ink-muted">
                Optional Materials (0 XP)
              </h2>
              <div className="space-y-2">
                {classroom.materials.map((m) => (
                  <a
                    key={m.materialId}
                    href={m.downloadUrl}
                    target="_blank"
                    rel="noreferrer"
                    className="flex items-center justify-between gap-2 rounded-xl border border-surface-border p-3 text-sm hover:border-violet-400 hover:bg-violet-50/50"
                  >
                    <div className="min-w-0">
                      <p className="truncate font-semibold text-ink-primary">{m.title}</p>
                      <p className="truncate text-xs text-ink-muted">{m.originalFilename}</p>
                    </div>
                    <Download className="h-4 w-4 shrink-0 text-violet-600" />
                  </a>
                ))}
              </div>
            </Card>
          )}
        </aside>

        {/* Right Main Learning Panel */}
        <div className="space-y-5 lg:col-span-8">
          {activeLesson && !activeLesson.unlocked ? (
            <Card className="p-8 text-center">
              <Lock className="mx-auto h-10 w-10 text-ink-muted" />
              <h2 className="mt-3 text-lg font-bold text-ink-primary">Lesson Locked</h2>
              <p className="mt-1 text-sm text-ink-muted">
                Complete the previous lesson&apos;s video and pass its 5-question Lesson Check to unlock this lesson.
              </p>
            </Card>
          ) : activeLesson && (
            <>
              {/* Lesson Tabs */}
              <div className="sc-segmented-track flex flex-wrap items-center gap-2 rounded-2xl border border-surface-border bg-white p-2">
                <button
                  type="button"
                  onClick={() => switchTab('video')}
                  className={`sc-segmented-tab inline-flex items-center gap-2 rounded-xl px-4 py-2 text-sm font-semibold transition cursor-pointer ${
                    activeTab === 'video' ? 'sc-segmented-tab-active bg-magic-gradient text-white' : 'text-ink-secondary hover:bg-violet-50'
                  }`}
                >
                  <PlayCircle className="h-4 w-4" /> Video (+10 XP)
                </button>
                <button
                  type="button"
                  onClick={() => switchTab('check')}
                  className={`sc-segmented-tab inline-flex items-center gap-2 rounded-xl px-4 py-2 text-sm font-semibold transition cursor-pointer ${
                    activeTab === 'check' ? 'sc-segmented-tab-active bg-magic-gradient text-white' : 'text-ink-secondary hover:bg-violet-50'
                  }`}
                >
                  <CheckCircle2 className="h-4 w-4" /> Lesson Check (+10 XP)
                </button>
                <button
                  type="button"
                  disabled={!activeLesson.exerciseUnlocked}
                  onClick={() => switchTab('exercise')}
                  className={`sc-segmented-tab inline-flex items-center gap-2 rounded-xl px-4 py-2 text-sm font-semibold transition ${
                    !activeLesson.exerciseUnlocked
                      ? 'cursor-not-allowed opacity-50 text-ink-muted'
                      : activeTab === 'exercise'
                      ? 'sc-segmented-tab-active bg-magic-gradient text-white cursor-pointer'
                      : 'text-ink-secondary hover:bg-violet-50 cursor-pointer'
                  }`}
                >
                  {activeLesson.exerciseUnlocked ? <FileText className="h-4 w-4" /> : <Lock className="h-4 w-4" />}
                  Exercise (+20 XP)
                </button>
              </div>

              {activeTab === 'video' ? (
                <Card className="overflow-hidden">
                  <div className="aspect-video w-full bg-indigo-950">
                    {activeLesson.videoSourceType === 'UPLOADED_FILE' && activeLesson.videoStreamUrl ? (
                      <video
                        key={activeLesson.lessonKey}
                        controls
                        className="h-full w-full"
                        src={activeLesson.videoStreamUrl}
                        onPlay={startVideoHeartbeat}
                        onPause={stopVideoHeartbeat}
                        onEnded={stopVideoHeartbeat}
                      />
                    ) : activeLesson.externalVideoEmbedUrl ? (
                      <iframe
                        key={activeLesson.lessonKey}
                        src={activeLesson.externalVideoEmbedUrl}
                        title={activeLesson.title}
                        className="h-full w-full border-0"
                        allow="accelerometer; autoplay; clipboard-write; encrypted-media; gyroscope; picture-in-picture"
                        allowFullScreen
                      />
                    ) : (
                      <div className="flex h-full items-center justify-center text-white/60">
                        Video unavailable
                      </div>
                    )}
                  </div>

                  <div className="flex flex-wrap items-center justify-between gap-4 p-6">
                    <div>
                      <h2 className="text-lg font-bold text-ink-primary">{activeLesson.title}</h2>
                      {activeLesson.description && (
                        <p className="mt-1 text-sm text-ink-muted">{activeLesson.description}</p>
                      )}
                    </div>

                    {activeLesson.videoCompleted ? (
                      <Badge tone="success" className="px-3.5 py-1.5 text-sm">
                        <CheckCircle2 className="h-4 w-4" /> Video Completed (+10 XP)
                      </Badge>
                    ) : (
                      <Button
                        variant="gold"
                        loading={markVideoMutation.isPending}
                        onClick={() => markVideoMutation.mutate()}
                      >
                        <Sparkles className="h-4 w-4" /> Mark Video Completed (+10 XP)
                      </Button>
                    )}
                  </div>
                </Card>
              ) : loadingAssessment ? (
                <Spinner label="Preparing questions..." />
              ) : assessment ? (
                <Card className="space-y-6 p-6">
                  <div className="flex flex-wrap items-center justify-between gap-3 border-b border-surface-border pb-4">
                    <div>
                      <div className="flex items-center gap-2">
                        <h2 className="text-lg font-bold text-ink-primary">
                          {activeTab === 'check' ? 'Lesson Check (5 Questions)' : 'Lesson Exercise'}
                        </h2>
                        {assessment.reviewPracticeMode && (
                          <Badge tone="electric">Review Practice Mode (0 XP)</Badge>
                        )}
                      </div>
                      <p className="mt-1 text-xs text-ink-muted">
                        Passing requirement: <strong>{assessment.passingCorrectCount} / {assessment.totalQuestions}</strong> correct answers.
                      </p>
                    </div>
                    <XpBadge xp={activeTab === 'check' ? 10 : 20} size="sm" />
                  </div>

                  {lastResult && (
                    <div
                      className={`rounded-2xl border p-4 ${
                        lastResult.passed
                          ? 'border-success-500/40 bg-success-100/70 text-success-600'
                          : 'border-gold-500/40 bg-warning-100/70 text-warning-600'
                      }`}
                    >
                      <p className="font-bold">
                        {lastResult.passed ? 'Passed!' : 'Not Quite Yet'} — Score:{' '}
                        <span className="font-numeric text-base">
                          {lastResult.correctCount}/{lastResult.totalQuestions} ({Number(lastResult.scorePercentage).toFixed(0)}%)
                        </span>
                      </p>
                      <p className="mt-0.5 text-xs">
                        {lastResult.reviewPractice
                          ? 'Recorded as Review Practice (0 XP). Your graded pass remains untouched.'
                          : lastResult.passed
                          ? activeTab === 'check'
                            ? 'Lesson Exercise is now unlocked!'
                            : 'Great work! Course XP and progress updated.'
                          : 'Review your answers and retake whenever you are ready.'}
                      </p>
                    </div>
                  )}

                  <div className="space-y-5">
                    {assessment.questions.map((q) => {
                      const fb = lastResult?.feedback.find((f) => f.questionId === q.questionId);
                      return (
                        <div key={q.questionId} className="rounded-2xl border border-surface-border bg-surface-canvas/50 p-4">
                          <div className="mb-3 flex items-start justify-between gap-2">
                            <p className="text-sm font-bold text-ink-primary whitespace-pre-wrap break-words">
                              {q.displayOrder}. {q.questionText}
                            </p>
                            {fb && (
                              <Badge tone={fb.correct ? 'success' : 'danger'}>
                                {fb.correct ? 'Correct' : 'Incorrect'}
                              </Badge>
                            )}
                          </div>
                          <div className="space-y-2">
                            {q.options.map((opt) => {
                              const checked = selectedAnswers[q.questionId] === opt.optionId;
                              return (
                                <label
                                  key={opt.optionId}
                                  className={`flex cursor-pointer items-center gap-3 rounded-xl border px-3.5 py-2.5 text-sm transition ${
                                    checked
                                      ? 'border-violet-500 bg-violet-50 font-semibold text-indigo-900'
                                      : 'border-surface-border bg-white text-ink-secondary hover:border-violet-300'
                                  }`}
                                >
                                  <input
                                    type="radio"
                                    name={`q-${q.questionId}`}
                                    checked={checked}
                                    onChange={() =>
                                      setSelectedAnswers((prev) => ({ ...prev, [q.questionId]: opt.optionId }))
                                    }
                                    className="accent-violet-600"
                                  />
                                  <span>{opt.optionText}</span>
                                </label>
                              );
                            })}
                          </div>
                        </div>
                      );
                    })}
                  </div>

                  <div className="flex flex-wrap items-center justify-between gap-3">
                    <span className="text-xs font-semibold text-ink-muted">
                      Answered{' '}
                      <strong className="font-numeric text-ink-primary">
                        {assessment.questions.filter((q) => selectedAnswers[q.questionId] != null).length} / {assessment.questions.length}
                      </strong>
                    </span>
                    <Button
                      variant={activeTab === 'check' ? 'primary' : 'gold'}
                      size="lg"
                      loading={submitAssessmentMutation.isPending}
                      onClick={handleSubmitAssessment}
                    >
                      Submit {activeTab === 'check' ? 'Lesson Check' : 'Exercise'}
                    </Button>
                  </div>
                </Card>
              ) : assessmentError ? (
                <QueryErrorState
                  title="Unable to load assessment"
                  message={extractErrorMessage(assessmentErrObj)}
                  onRetry={() => refetchAssessment()}
                />
              ) : null}
            </>
          )}
        </div>
      </div>
    </div>
  );
}
