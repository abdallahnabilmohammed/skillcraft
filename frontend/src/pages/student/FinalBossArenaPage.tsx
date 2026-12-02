import { useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { AlertTriangle, ArrowLeft, Lock, RotateCcw, Shield, Sparkles, Trophy } from 'lucide-react';
import { studentApi } from '../../api/endpoints';
import { extractErrorMessage } from '../../api/client';
import { useAuth } from '../../auth/AuthContext';
import { useToast } from '../../components/ui/ToastContext';
import { Badge, Button, Modal, QueryErrorState, Spinner } from '../../components/ui/Primitives';
import type { FinalBossAttemptView, FinalBossSubmissionResult } from '../../types/api';

export function FinalBossArenaPage() {
  const { courseId } = useParams();
  const id = Number(courseId);
  const { refreshProfile } = useAuth();
  const { showToast } = useToast();
  const queryClient = useQueryClient();

  const [activeAttempt, setActiveAttempt] = useState<FinalBossAttemptView | null>(null);
  const [answers, setAnswers] = useState<Record<number, number>>({});
  const [result, setResult] = useState<FinalBossSubmissionResult | null>(null);

  const {
    data: status,
    isLoading,
    isError,
    error,
    refetch,
  } = useQuery({
    queryKey: ['finalBoss', id],
    queryFn: () => studentApi.getFinalBossStatus(id),
    enabled: Number.isFinite(id),
  });

  const startMutation = useMutation({
    mutationFn: () => studentApi.startFinalBoss(id),
    onSuccess: (attempt) => {
      setActiveAttempt(attempt);
      setAnswers({});
      setResult(null);
      queryClient.invalidateQueries({ queryKey: ['finalBoss', id] });
    },
    onError: (err) => showToast(extractErrorMessage(err), 'error'),
  });

  const submitMutation = useMutation({
    mutationFn: () => {
      const payload = (activeAttempt?.questions ?? []).map((q) => ({
        questionId: q.questionId,
        selectedOptionId: answers[q.questionId] ?? null,
      }));
      return studentApi.submitFinalBoss(id, activeAttempt!.attemptId, payload);
    },
    onSuccess: (res) => {
      setResult(res);
      setActiveAttempt(null);
      queryClient.invalidateQueries({ queryKey: ['finalBoss', id] });
      queryClient.invalidateQueries({ queryKey: ['classroom', id] });
      queryClient.invalidateQueries({ queryKey: ['student', 'adventures'] });
      queryClient.invalidateQueries({ queryKey: ['student', 'completed'] });
      refreshProfile();
    },
    onError: (err) => showToast(extractErrorMessage(err), 'error'),
  });

  const handleSubmitFinalBoss = () => {
    if (!activeAttempt) return;
    const total = activeAttempt.questions.length;
    const answered = activeAttempt.questions.filter((q) => answers[q.questionId] != null).length;
    const unanswered = total - answered;
    if (unanswered > 0) {
      const ok = window.confirm(
        `Warning: You have ${unanswered} unanswered question${unanswered === 1 ? '' : 's'} (${answered}/${total} answered). Unanswered questions are marked incorrect, and failing 3 Final Boss attempts resets your course progress to 0%. Submit anyway?`
      );
      if (!ok) return;
    }
    submitMutation.mutate();
  };

  if (isLoading) return <Spinner label="Entering the Final Boss sanctuary..." />;
  if (isError || !status) {
    return (
      <QueryErrorState
        title="Unable to load Final Boss status"
        message={isError ? extractErrorMessage(error) : 'Could not retrieve Final Boss exam details.'}
        onRetry={() => refetch()}
        action={
          <Link to={`/learn/${id}`}>
            <Button size="sm">Return to Classroom</Button>
          </Link>
        }
      />
    );
  }

  return (
    <div className="relative min-h-[calc(100vh-8rem)] overflow-hidden rounded-3xl bg-indigo-950 text-white shadow-2xl">
      <div
        className="absolute inset-0 bg-cover bg-center opacity-45"
        style={{ backgroundImage: "url('/assets/final-boss-arena-bg.jpg')" }}
      />
      <div className="absolute inset-0 bg-gradient-to-b from-indigo-950/75 via-indigo-950/70 to-indigo-950/95" />

      <div className="relative z-10 mx-auto max-w-4xl px-5 py-10 sm:px-8">
        <Link
          to={`/learn/${id}`}
          className="mb-6 inline-flex items-center gap-1.5 text-xs font-semibold text-white/75 hover:text-gold-300"
        >
          <ArrowLeft className="h-3.5 w-3.5" /> Return to Classroom
        </Link>

        {/* Header */}
        <div className="mb-8 flex flex-wrap items-center justify-between gap-4">
          <div>
            <p className="inline-flex items-center gap-1.5 font-numeric text-xs font-bold uppercase tracking-widest text-electric-400">
              <Shield className="h-4 w-4 text-gold-400" /> Final Boss Chamber
            </p>
            <h1 className="mt-1 font-display text-3xl text-white sm:text-4xl">Prove Your Mastery</h1>
          </div>

          {status && !status.completed && (
            <div className="flex gap-3">
              <div className="glass-dark rounded-2xl px-4 py-2.5 text-center">
                <p className="font-numeric text-[11px] font-bold uppercase text-white/70">Active Cycle</p>
                <p className="font-numeric text-xl font-bold text-electric-400">#{status.activeCycleNumber ?? 1}</p>
              </div>
              <div className="glass-dark rounded-2xl px-4 py-2.5 text-center">
                <p className="font-numeric text-[11px] font-bold uppercase text-white/70">Attempts Left</p>
                <p className="font-numeric text-xl font-bold text-gold-400">
                  {status.attemptsRemainingInActiveCycle} / 3
                </p>
              </div>
            </div>
          )}
        </div>

        {/* Completed State */}
        {status?.completed && !result && (
          <div className="glass-dark rounded-3xl p-8 text-center">
            <div className="mx-auto mb-4 flex h-16 w-16 items-center justify-center rounded-2xl bg-gold-400/20 text-gold-300 shadow-[var(--shadow-gold)]">
              <Trophy className="h-9 w-9" />
            </div>
            <h2 className="font-display text-2xl text-gold-300">Final Boss Defeated!</h2>
            <p className="mt-2 text-sm text-white/80">
              You conquered this adventure and earned{' '}
              <strong className="font-numeric text-base text-gold-300">{status.completedCourseXp} XP</strong>.
            </p>
            <div className="mt-6 flex justify-center gap-3">
              <Link to="/student/completed">
                <Button variant="gold">View Completed Adventures &amp; Rate</Button>
              </Link>
              <Link to={`/learn/${id}`}>
                <Button variant="dark-glass">Review Classroom</Button>
              </Link>
            </div>
          </div>
        )}

        {/* Active Exam Runner */}
        {activeAttempt && (
          <div className="space-y-6">
            <div className="glass-dark flex flex-wrap items-center justify-between gap-3 rounded-2xl px-5 py-3.5 text-sm">
              <span className="font-semibold">
                Attempt <strong className="font-numeric text-gold-300">#{activeAttempt.attemptNumber} of 3</strong> •{' '}
                {activeAttempt.totalQuestions} Questions
              </span>
              <span className="font-numeric font-bold text-electric-400">
                Passing Score: {Number(activeAttempt.passingPercentage).toFixed(0)}%
              </span>
            </div>

            <div className="space-y-4">
              {activeAttempt.questions.map((q) => (
                <div key={q.questionId} className="glass-dark rounded-2xl p-5">
                  <p className="mb-3.5 text-sm font-bold text-white whitespace-pre-wrap break-words">
                    {q.displayOrder}. {q.questionText}
                  </p>
                  <div className="space-y-2">
                    {q.options.map((opt) => {
                      const checked = answers[q.questionId] === opt.optionId;
                      return (
                        <label
                          key={opt.optionId}
                          className={`flex cursor-pointer items-center gap-3 rounded-xl border px-4 py-3 text-sm transition ${
                            checked
                              ? 'border-gold-400 bg-violet-500/35 text-white font-semibold'
                              : 'border-white/15 bg-indigo-950/55 text-white/85 hover:border-violet-400/60'
                          }`}
                        >
                          <input
                            type="radio"
                            name={`boss-q-${q.questionId}`}
                            checked={checked}
                            onChange={() => setAnswers((prev) => ({ ...prev, [q.questionId]: opt.optionId }))}
                            className="accent-gold-400"
                          />
                          <span>{opt.optionText}</span>
                        </label>
                      );
                    })}
                  </div>
                </div>
              ))}
            </div>

            <div className="flex flex-wrap items-center justify-between gap-3">
              <span className="text-xs font-semibold text-white/80">
                Answered{' '}
                <strong className="font-numeric text-gold-300">
                  {activeAttempt.questions.filter((q) => answers[q.questionId] != null).length} / {activeAttempt.questions.length}
                </strong>
              </span>
              <Button
                variant="gold"
                size="lg"
                className="shadow-[var(--shadow-gold)]"
                loading={submitMutation.isPending}
                onClick={handleSubmitFinalBoss}
              >
                <Shield className="h-4 w-4" /> Submit Final Boss Exam
              </Button>
            </div>
          </div>
        )}

        {/* Failure / Incorrect Review Feedback (FR-EXAM-07 & FR-EXAM-09) */}
        {result && !result.passed && (
          <div className="space-y-6">
            <div className="glass-dark rounded-3xl border-danger-500/40 p-6">
              <div className="flex items-start gap-4">
                <div className="flex h-12 w-12 shrink-0 items-center justify-center rounded-2xl bg-danger-500/20 text-pink-300">
                  {result.cycleResetTriggered ? <RotateCcw className="h-6 w-6" /> : <AlertTriangle className="h-6 w-6" />}
                </div>
                <div className="space-y-1">
                  <h2 className="font-display text-xl text-white">
                    {result.cycleResetTriggered ? 'Cycle Reset Triggered (3/3 Attempts Used)' : 'Defeated — Rise Again!'}
                  </h2>
                  <p className="text-sm text-white/80">
                    Score:{' '}
                    <strong className="font-numeric text-base text-gold-300">
                      {result.correctCount}/{result.totalQuestions} ({Number(result.scorePercentage).toFixed(0)}%)
                    </strong>{' '}
                    — Passing threshold: {Number(result.passingPercentage).toFixed(0)}%.
                  </p>
                  {result.cycleResetTriggered ? (
                    <p className="text-xs text-pink-200">
                      Cycle #{result.nextCycleNumber} has begun! Course progress reset to 0%, while your Cumulative Profile XP ({result.updatedCumulativeXp.toLocaleString()} XP) is preserved.
                    </p>
                  ) : (
                    <p className="text-xs text-electric-400">
                      You have {result.attemptsRemainingInCycle} unused exam model(s) remaining in Cycle #{result.cycleNumber}.
                    </p>
                  )}
                </div>
              </div>

              {result.incorrectAnswers.length > 0 && (
                <div className="mt-6 space-y-2.5 border-t border-white/15 pt-5">
                  <h3 className="text-xs font-bold uppercase tracking-wider text-gold-300">
                    Questions You Missed ({result.incorrectAnswers.length})
                  </h3>
                  {result.incorrectAnswers.map((item) => (
                    <div key={item.questionId} className="rounded-xl bg-indigo-950/70 p-3.5 text-xs">
                      <p className="font-semibold text-white whitespace-pre-wrap break-words">{item.questionText}</p>
                      <p className="mt-1 text-pink-300">
                        Your answer: {item.selectedOptionText ?? 'Unanswered'}
                      </p>
                    </div>
                  ))}
                </div>
              )}

              <div className="mt-6 flex flex-wrap gap-3">
                {result.cycleResetTriggered ? (
                  <Link to={`/learn/${id}`}>
                    <Button variant="gold">Return to Classroom (Cycle #{result.nextCycleNumber})</Button>
                  </Link>
                ) : (
                  <Button variant="gold" loading={startMutation.isPending} onClick={() => startMutation.mutate()}>
                    Challenge Next Model
                  </Button>
                )}
              </div>
            </div>
          </div>
        )}

        {/* Pre-Challenge Lobby */}
        {status && !status.completed && !activeAttempt && !result && (
          <div className="glass-dark rounded-3xl p-8 text-center">
            {!status.unlocked ? (
              <>
                <Lock className="mx-auto h-12 w-12 text-violet-300" />
                <h2 className="mt-4 font-display text-2xl text-white">Gate Sealed</h2>
                <p className="mx-auto mt-2 max-w-md text-sm text-white/80">
                  Reach 100% progress across all lesson videos, 5-question checks, and exercises to unseal the Final Boss exam.
                </p>
                <Link to={`/learn/${id}`} className="mt-6 inline-block">
                  <Button variant="gold">Back to Lessons</Button>
                </Link>
              </>
            ) : (
              <>
                <div className="mx-auto mb-4 flex h-16 w-16 items-center justify-center rounded-2xl bg-violet-500/30 text-gold-300 shadow-[var(--shadow-magic)]">
                  <Shield className="h-9 w-9" />
                </div>
                <h2 className="font-display text-2xl text-white">The Gate Stands Open</h2>
                <p className="mx-auto mt-2 max-w-lg text-sm text-white/80">
                  Each challenge draws a random unused exam model ({status.questionsPerModel} questions,{' '}
                  {Number(status.passingPercentage).toFixed(0)}% to pass). Defeat it to claim{' '}
                  <strong className="text-gold-300">+40 Bonus XP</strong> and level up!
                </p>
                <div className="mt-6">
                  <Button
                    variant="gold"
                    size="lg"
                    className="shadow-[var(--shadow-gold)]"
                    loading={startMutation.isPending}
                    onClick={() => startMutation.mutate()}
                  >
                    <Sparkles className="h-4 w-4" />
                    {status.hasInProgressAttempt ? 'Resume Final Boss Attempt' : 'Begin Final Boss Challenge'}
                  </Button>
                </div>
              </>
            )}
          </div>
        )}
      </div>

      {/* === LEVEL-UP & COURSE COMPLETED CELEBRATION MODAL === */}
      <Modal
        open={!!result?.passed}
        onClose={() => setResult(null)}
        title="VICTORY! ADVENTURE COMPLETED"
        dark
      >
        {result && (
          <div className="space-y-5 text-center">
            <div className="mx-auto flex h-20 w-20 items-center justify-center rounded-3xl bg-gold-gradient text-indigo-950 shadow-[var(--shadow-gold)]">
              <Trophy className="h-10 w-10" />
            </div>
            <div className="space-y-1">
              <p className="font-display text-2xl text-gold-300">
                Level {result.updatedProfileLevel ?? 1} Reached!
              </p>
              <p className="text-sm text-white/85">
                Final Boss Score:{' '}
                <strong className="font-numeric text-base text-electric-400">
                  {result.correctCount}/{result.totalQuestions} ({Number(result.scorePercentage).toFixed(0)}%)
                </strong>
              </p>
            </div>
            <div className="grid grid-cols-2 gap-3">
              <div className="rounded-2xl bg-white/10 p-3">
                <p className="text-xs text-white/70">Final Boss Bonus</p>
                <p className="font-numeric text-xl font-bold text-gold-300">+{result.finalBossBonusXpAwarded} XP</p>
              </div>
              <div className="rounded-2xl bg-white/10 p-3">
                <p className="text-xs text-white/70">Cumulative Profile XP</p>
                <p className="font-numeric text-xl font-bold text-electric-400">
                  {result.updatedCumulativeXp.toLocaleString()} XP
                </p>
              </div>
            </div>
            <Badge tone="gold" className="mx-auto">
              Grades Permanently Locked • Completion Recorded
            </Badge>
            <div className="flex justify-center gap-3 pt-2">
              <Link to="/student/completed">
                <Button variant="gold">Rate This Adventure (1–10)</Button>
              </Link>
              <Link to="/student">
                <Button variant="dark-glass">Dashboard</Button>
              </Link>
            </div>
          </div>
        )}
      </Modal>
    </div>
  );
}
