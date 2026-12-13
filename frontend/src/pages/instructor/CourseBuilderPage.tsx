import { useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  ArrowDown,
  ArrowLeft,
  ArrowUp,
  CheckCircle2,
  Edit3,
  FileText,
  Plus,
  Send,
  Shield,
  Trash2,
  Upload,
  Video,
} from 'lucide-react';
import { discoveryApi, instructorApi, type QuestionDraftInput } from '../../api/endpoints';
import { extractErrorMessage } from '../../api/client';
import { useToast } from '../../components/ui/ToastContext';
import {
  Badge,
  Button,
  Card,
  FormField,
  Modal,
  QueryErrorState,
  Spinner,
  inputClassName,
} from '../../components/ui/Primitives';
import type { LessonDetail, VideoSourceType } from '../../types/api';

function makeEmptyQuestion(idx: number): QuestionDraftInput {
  return {
    questionType: 'MULTIPLE_CHOICE',
    questionText: `Question ${idx}`,
    options: [
      { optionText: 'Option A', correct: true },
      { optionText: 'Option B', correct: false },
    ],
  };
}

export function CourseBuilderPage() {
  const { courseId, versionId } = useParams();
  const navigate = useNavigate();
  const cId = Number(courseId);
  const vId = Number(versionId);
  const { showToast } = useToast();
  const queryClient = useQueryClient();

  const { data: categories = [] } = useQuery({
    queryKey: ['categories'],
    queryFn: discoveryApi.listCategories,
  });

  const {
    data: version,
    isLoading,
    isError,
    error,
    refetch,
  } = useQuery({
    queryKey: ['instructor', 'version', cId, vId],
    queryFn: () => instructorApi.getVersion(cId, vId),
    enabled: Number.isFinite(cId) && Number.isFinite(vId),
  });

  // Edit course metadata modal state (M7.4)
  const [metadataModalOpen, setMetadataModalOpen] = useState(false);
  const [metaName, setMetaName] = useState('');
  const [metaDesc, setMetaDesc] = useState('');
  const [metaCategoryId, setMetaCategoryId] = useState('');
  const [metaAudience, setMetaAudience] = useState('');
  const [metaDifficulty, setMetaDifficulty] = useState(2);

  // Add / Edit lesson modal state (M7.1, M7.4)
  const [lessonModalOpen, setLessonModalOpen] = useState(false);
  const [editingLesson, setEditingLesson] = useState<LessonDetail | null>(null);
  const [lessonTitle, setLessonTitle] = useState('');
  const [lessonDesc, setLessonDesc] = useState('');
  const [videoType, setVideoType] = useState<VideoSourceType>('EXTERNAL_URL');
  const [externalUrl, setExternalUrl] = useState('');
  const [uploadedVideoPublicId, setUploadedVideoPublicId] = useState('');

  // Question editor modal state
  const [assessmentModal, setAssessmentModal] = useState<
    | { kind: 'check'; lesson: LessonDetail }
    | { kind: 'exercise'; lesson: LessonDetail }
    | { kind: 'boss'; slot: number }
    | null
  >(null);
  const [questionsDraft, setQuestionsDraft] = useState<QuestionDraftInput[]>([]);
  const [exercisePassCount, setExercisePassCount] = useState(1);

  // Final Boss config draft state (H9.1: derived from server config unless actively edited)
  const [bossQDraft, setBossQDraft] = useState<number | null>(null);
  const [bossPassDraft, setBossPassDraft] = useState<number | null>(null);
  const bossQPerModel = bossQDraft ?? version?.finalBossConfig?.questionsPerModel ?? 5;
  const bossPassPct =
    bossPassDraft ?? (version?.finalBossConfig ? Number(version.finalBossConfig.passingPercentage) : 70);

  // Material upload state
  const [materialTitle, setMaterialTitle] = useState('');

  const invalidate = () => {
    queryClient.invalidateQueries({ queryKey: ['instructor', 'version', cId, vId] });
    queryClient.invalidateQueries({ queryKey: ['instructor', 'courses'] });
  };

  const openMetadataModal = () => {
    if (!version) return;
    setMetaName(version.name);
    setMetaDesc(version.description);
    setMetaCategoryId(String(version.category.id));
    setMetaAudience(version.targetAudience);
    setMetaDifficulty(version.difficultyLevel);
    setMetadataModalOpen(true);
  };

  const openAddLessonModal = () => {
    setEditingLesson(null);
    setLessonTitle('');
    setLessonDesc('');
    setVideoType('EXTERNAL_URL');
    setExternalUrl('');
    setUploadedVideoPublicId('');
    setLessonModalOpen(true);
  };

  const openEditLessonModal = (lesson: LessonDetail) => {
    setEditingLesson(lesson);
    setLessonTitle(lesson.title);
    setLessonDesc(lesson.description ?? '');
    setVideoType(lesson.videoSourceType);
    setExternalUrl(lesson.externalVideoEmbedUrl ?? '');
    setUploadedVideoPublicId(lesson.videoMediaPublicId ?? '');
    setLessonModalOpen(true);
  };

  const updateMetadataMutation = useMutation({
    mutationFn: () =>
      instructorApi.updateMetadata(cId, vId, {
        name: metaName.trim(),
        description: metaDesc.trim(),
        categoryId: Number(metaCategoryId || version?.category.id),
        targetAudience: metaAudience.trim(),
        difficultyLevel: metaDifficulty,
      }),
    onSuccess: () => {
      invalidate();
      setMetadataModalOpen(false);
      showToast('Course details updated!', 'success');
    },
    onError: (err) => showToast(extractErrorMessage(err), 'error'),
  });

  const deleteDraftVersionMutation = useMutation({
    mutationFn: () => instructorApi.deleteDraftVersion(cId, vId),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['instructor', 'courses'] });
      showToast('Draft update version deleted.', 'info');
      navigate('/instructor/courses');
    },
    onError: (err) => showToast(extractErrorMessage(err), 'error'),
  });

  const imageMutation = useMutation({
    mutationFn: (file: File) => instructorApi.uploadCourseImage(cId, vId, file),
    onSuccess: () => {
      invalidate();
      showToast('Course cover image uploaded!', 'success');
    },
    onError: (err) => showToast(extractErrorMessage(err), 'error'),
  });

  const videoUploadMutation = useMutation({
    mutationFn: (file: File) => instructorApi.uploadMedia('COURSE_VIDEO', file),
    onSuccess: (res) => {
      setUploadedVideoPublicId(res.publicId);
      showToast(`Video '${res.originalFilename}' uploaded!`, 'success');
    },
    onError: (err) => showToast(extractErrorMessage(err), 'error'),
  });

  const saveLessonMutation = useMutation({
    mutationFn: () => {
      const payload = {
        title: lessonTitle.trim(),
        description: lessonDesc.trim() || undefined,
        videoSourceType: videoType,
        videoMediaPublicId: videoType === 'UPLOADED_FILE' ? uploadedVideoPublicId : undefined,
        externalVideoUrl: videoType === 'EXTERNAL_URL' ? externalUrl.trim() : undefined,
      };
      return editingLesson
        ? instructorApi.updateLesson(cId, vId, editingLesson.id, payload)
        : instructorApi.addLesson(cId, vId, payload);
    },
    onSuccess: () => {
      invalidate();
      setLessonModalOpen(false);
      setEditingLesson(null);
      setLessonTitle('');
      setLessonDesc('');
      setExternalUrl('');
      setUploadedVideoPublicId('');
      showToast(editingLesson ? 'Lesson updated!' : 'Lesson added!', 'success');
    },
    onError: (err) => showToast(extractErrorMessage(err), 'error'),
  });

  const reorderLessonsMutation = useMutation({
    mutationFn: (orderedIds: number[]) => instructorApi.reorderLessons(cId, vId, orderedIds),
    onSuccess: () => {
      invalidate();
      showToast('Lesson order updated.', 'success');
    },
    onError: (err) => showToast(extractErrorMessage(err), 'error'),
  });

  const deleteLessonMutation = useMutation({
    mutationFn: (lessonId: number) => instructorApi.deleteLesson(cId, vId, lessonId),
    onSuccess: () => {
      invalidate();
      showToast('Lesson deleted.', 'info');
    },
    onError: (err) => showToast(extractErrorMessage(err), 'error'),
  });

  const saveAssessmentMutation = useMutation({
    mutationFn: () => {
      if (!assessmentModal) throw new Error('No assessment open');
      if (assessmentModal.kind === 'check') {
        return instructorApi.upsertCheck(cId, vId, assessmentModal.lesson.id, questionsDraft);
      }
      if (assessmentModal.kind === 'exercise') {
        return instructorApi.upsertExercise(cId, vId, assessmentModal.lesson.id, exercisePassCount, questionsDraft);
      }
      return instructorApi.upsertBossModel(cId, vId, assessmentModal.slot, questionsDraft);
    },
    onSuccess: () => {
      invalidate();
      setAssessmentModal(null);
      showToast('Assessment saved!', 'success');
    },
    onError: (err) => showToast(extractErrorMessage(err), 'error'),
  });

  const bossConfigMutation = useMutation({
    mutationFn: () => instructorApi.upsertBossConfig(cId, vId, bossQPerModel, bossPassPct),
    onSuccess: () => {
      setBossQDraft(null);
      setBossPassDraft(null);
      invalidate();
      showToast('Final Boss configuration saved!', 'success');
    },
    onError: (err) => showToast(extractErrorMessage(err), 'error'),
  });

  const addMaterialMutation = useMutation({
    mutationFn: async (file: File) => {
      const uploaded = await instructorApi.uploadMedia('LEARNING_MATERIAL', file);
      return instructorApi.addMaterial(cId, vId, {
        title: materialTitle.trim() || uploaded.originalFilename,
        mediaPublicId: uploaded.publicId,
      });
    },
    onSuccess: () => {
      invalidate();
      setMaterialTitle('');
      showToast('Optional learning material added!', 'success');
    },
    onError: (err) => showToast(extractErrorMessage(err), 'error'),
  });

  const deleteMaterialMutation = useMutation({
    mutationFn: (materialId: number) => instructorApi.deleteMaterial(cId, vId, materialId),
    onSuccess: () => {
      invalidate();
      showToast('Material removed.', 'info');
    },
    onError: (err) => showToast(extractErrorMessage(err), 'error'),
  });

  const submitVersionMutation = useMutation({
    mutationFn: () => instructorApi.submitVersion(cId, vId),
    onSuccess: () => {
      invalidate();
      showToast('Course version submitted for administrator approval!', 'success');
    },
    onError: (err) => showToast(extractErrorMessage(err), 'error'),
  });

  if (isLoading) return <Spinner label="Loading course builder..." />;
  if (isError || !version) {
    return (
      <QueryErrorState
        title="Unable to load course version"
        message={isError ? extractErrorMessage(error) : 'The requested course version could not be found.'}
        onRetry={() => refetch()}
        action={
          <Link to="/instructor/courses">
            <Button size="sm">Back to My Courses</Button>
          </Link>
        }
      />
    );
  }

  const editable = version.approvalStatus === 'DRAFT' || version.approvalStatus === 'REJECTED';
  const canDeleteDraftVersion = version.versionNumber > 1 && version.approvalStatus === 'DRAFT';

  const handleMoveLesson = (index: number, direction: -1 | 1) => {
    const targetIdx = index + direction;
    if (targetIdx < 0 || targetIdx >= version.lessons.length) return;
    const ids = version.lessons.map((l) => l.id);
    const [moved] = ids.splice(index, 1);
    ids.splice(targetIdx, 0, moved);
    reorderLessonsMutation.mutate(ids);
  };

  const handleSaveBossConfig = () => {
    const existingConfiguredCount = version.finalBossModels.reduce((acc, m) => acc + m.questions.length, 0);
    const previousQCount = version.finalBossConfig?.questionsPerModel;
    if (previousQCount !== undefined && bossQPerModel !== previousQCount && existingConfiguredCount > 0) {
      const ok = window.confirm(
        `Changing Questions per Model from ${previousQCount} to ${bossQPerModel} requires adjusting your existing Final Boss models (${
          bossQPerModel < previousQCount
            ? 'extra questions past the new count will be trimmed when you re-save each model'
            : 'existing questions will be kept and new blank slots added'
        }). Continue?`
      );
      if (!ok) return;
    }
    bossConfigMutation.mutate();
  };

  const openCheckEditor = (lesson: LessonDetail) => {
    const existing = lesson.lessonCheck?.questions ?? [];
    const mapped = existing.slice(0, 5).map((q) => ({
      questionType: q.questionType,
      questionText: q.questionText,
      options: q.options.map((o) => ({ optionText: o.optionText, correct: o.correct })),
    }));
    while (mapped.length < 5) {
      mapped.push(makeEmptyQuestion(mapped.length + 1));
    }
    setQuestionsDraft(mapped);
    setAssessmentModal({ kind: 'check', lesson });
  };

  const openExerciseEditor = (lesson: LessonDetail) => {
    const existing = lesson.lessonExercise?.questions ?? [];
    setQuestionsDraft(
      existing.length > 0
        ? existing.map((q) => ({
            questionType: q.questionType,
            questionText: q.questionText,
            options: q.options.map((o) => ({ optionText: o.optionText, correct: o.correct })),
          }))
        : [makeEmptyQuestion(1), makeEmptyQuestion(2)]
    );
    setExercisePassCount(lesson.lessonExercise?.passingCorrectCount ?? 1);
    setAssessmentModal({ kind: 'exercise', lesson });
  };

  // M7.2: Preserve existing questions instead of wiping them when questionsPerModel changes
  const openBossModelEditor = (slot: number) => {
    const targetCount = Math.max(1, version.finalBossConfig?.questionsPerModel ?? bossQPerModel);
    const existing = version.finalBossModels.find((m) => m.modelSlot === slot)?.questions ?? [];
    const preserved: QuestionDraftInput[] = existing.slice(0, targetCount).map((q) => ({
      questionType: q.questionType,
      questionText: q.questionText,
      options: q.options.map((o) => ({ optionText: o.optionText, correct: o.correct })),
    }));
    while (preserved.length < targetCount) {
      preserved.push(makeEmptyQuestion(preserved.length + 1));
    }
    if (existing.length > targetCount) {
      showToast(
        `Model #${slot} had ${existing.length} questions; kept the first ${targetCount} to match your updated config.`,
        'info'
      );
    } else if (existing.length > 0 && existing.length < targetCount) {
      showToast(
        `Preserved your ${existing.length} existing question(s) and added ${targetCount - existing.length} new slot(s).`,
        'info'
      );
    }
    setQuestionsDraft(preserved);
    setAssessmentModal({ kind: 'boss', slot });
  };

  return (
    <div className="space-y-6">
      {/* Header */}
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <Link to="/instructor/courses" className="inline-flex items-center gap-1 text-xs font-semibold text-violet-600 hover:underline">
            <ArrowLeft className="h-3.5 w-3.5" /> Back to My Courses
          </Link>
          <div className="mt-1 flex flex-wrap items-center gap-2">
            <h1 className="font-display text-2xl text-indigo-900">{version.name}</h1>
            <Badge tone="violet">v{version.versionNumber}</Badge>
            <Badge tone={version.approvalStatus === 'REJECTED' ? 'danger' : version.approvalStatus === 'APPROVED_PUBLISHED' ? 'success' : 'warning'}>
              {version.approvalStatus}
            </Badge>
          </div>
          <p className="mt-1 text-xs text-ink-muted">
            {version.category.name} • {version.lessons.length} Lessons • {version.totalRequiredLessonXp} Lesson XP (+40 Final Boss)
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          {canDeleteDraftVersion && (
            <Button
              variant="danger"
              size="sm"
              loading={deleteDraftVersionMutation.isPending}
              onClick={() => {
                if (window.confirm(`Permanently delete draft update version v${version.versionNumber}? Your published version will remain untouched.`)) {
                  deleteDraftVersionMutation.mutate();
                }
              }}
            >
              <Trash2 className="h-4 w-4" /> Delete Draft v{version.versionNumber}
            </Button>
          )}
          {editable && (
            <Button variant="gold" loading={submitVersionMutation.isPending} onClick={() => submitVersionMutation.mutate()}>
              <Send className="h-4 w-4" /> Submit v{version.versionNumber} for Admin Approval
            </Button>
          )}
        </div>
      </div>

      {version.rejectionReason && (
        <div className="rounded-2xl border border-danger-500/40 bg-danger-100/70 p-4 text-sm text-danger-600">
          <strong>Previous Rejection Feedback:</strong> {version.rejectionReason}
        </div>
      )}

      {/* Cover Image & Metadata Summary */}
      <Card surface="pro" className="grid grid-cols-1 gap-6 p-6 md:grid-cols-12">
        <div className="md:col-span-4">
          <div className="aspect-video overflow-hidden rounded-xl border border-surface-border bg-dark-fantasy">
            {version.courseImageUrl ? (
              <img src={version.courseImageUrl} alt={version.name} className="h-full w-full object-cover" />
            ) : (
              <div className="flex h-full items-center justify-center text-xs text-white/70">No Cover Image Yet</div>
            )}
          </div>
          {editable && (
            <label className="mt-3 flex cursor-pointer items-center justify-center gap-2 rounded-xl border border-surface-border-strong bg-white px-3 py-2 text-xs font-semibold text-indigo-900 hover:bg-violet-50">
              <Upload className="h-4 w-4" />
              {imageMutation.isPending ? 'Uploading Cover...' : 'Upload Cover Image (JPG/PNG/WebP)'}
              <input
                type="file"
                accept="image/jpeg,image/png,image/webp"
                className="hidden"
                onChange={(e) => {
                  const f = e.target.files?.[0];
                  if (f) imageMutation.mutate(f);
                  e.target.value = '';
                }}
              />
            </label>
          )}
        </div>
        <div className="space-y-3 md:col-span-8">
          <div className="flex flex-wrap items-start justify-between gap-2">
            <h2 className="text-base font-bold text-ink-primary">Course Details</h2>
            {editable && (
              <Button variant="secondary" size="sm" onClick={openMetadataModal}>
                <Edit3 className="h-3.5 w-3.5" /> Edit Details
              </Button>
            )}
          </div>
          <p className="text-sm text-ink-secondary">{version.description}</p>
          <p className="text-xs text-ink-muted">
            <strong>Target Audience:</strong> {version.targetAudience} • <strong>Difficulty:</strong> {version.difficultyLevel}/5
          </p>
          <p className="text-xs text-ink-muted">
            <strong>Category:</strong> {version.category.name}
          </p>
        </div>
      </Card>

      {/* Lessons Section */}
      <Card surface="pro" className="p-6">
        <div className="mb-4 flex items-center justify-between">
          <div>
            <h2 className="text-base font-bold text-ink-primary">Lessons ({version.lessons.length})</h2>
            <p className="text-xs text-ink-muted">Each lesson requires a video, a 5-question Lesson Check, and a Lesson Exercise.</p>
          </div>
          {editable && (
            <Button size="sm" onClick={openAddLessonModal}>
              <Plus className="h-4 w-4" /> Add Lesson
            </Button>
          )}
        </div>

        <div className="space-y-3">
          {version.lessons.map((lesson, idx) => (
            <div key={lesson.id} className="flex flex-wrap items-center justify-between gap-4 rounded-xl border border-surface-border p-4">
              <div>
                <p className="font-bold text-ink-primary">
                  {lesson.displayOrder}. {lesson.title}
                </p>
                {lesson.description && <p className="mt-0.5 text-xs text-ink-muted">{lesson.description}</p>}
                <div className="mt-1.5 flex flex-wrap gap-2 text-xs">
                  <Badge tone="neutral">
                    <Video className="h-3 w-3" /> {lesson.videoSourceType === 'UPLOADED_FILE' ? 'Uploaded Video' : lesson.externalVideoProvider}
                  </Badge>
                  <Badge tone={lesson.lessonCheck?.questions.length === 5 ? 'success' : 'warning'}>
                    Check: {lesson.lessonCheck?.questions.length ?? 0}/5 Qs
                  </Badge>
                  <Badge tone={(lesson.lessonExercise?.questions.length ?? 0) > 0 ? 'success' : 'warning'}>
                    Exercise: {lesson.lessonExercise?.questions.length ?? 0} Qs (Pass {lesson.lessonExercise?.passingCorrectCount ?? '-'})
                  </Badge>
                </div>
              </div>
              {editable && (
                <div className="flex flex-wrap items-center gap-2">
                  {version.lessons.length > 1 && (
                    <div className="inline-flex items-center gap-1">
                      <Button
                        variant="ghost"
                        size="sm"
                        disabled={idx === 0 || reorderLessonsMutation.isPending}
                        onClick={() => handleMoveLesson(idx, -1)}
                        aria-label={`Move ${lesson.title} up`}
                        title="Move up"
                      >
                        <ArrowUp className="h-3.5 w-3.5" />
                      </Button>
                      <Button
                        variant="ghost"
                        size="sm"
                        disabled={idx === version.lessons.length - 1 || reorderLessonsMutation.isPending}
                        onClick={() => handleMoveLesson(idx, 1)}
                        aria-label={`Move ${lesson.title} down`}
                        title="Move down"
                      >
                        <ArrowDown className="h-3.5 w-3.5" />
                      </Button>
                    </div>
                  )}
                  <Button variant="secondary" size="sm" onClick={() => openEditLessonModal(lesson)}>
                    <Edit3 className="h-3.5 w-3.5" /> Edit Lesson
                  </Button>
                  <Button variant="secondary" size="sm" onClick={() => openCheckEditor(lesson)}>
                    <CheckCircle2 className="h-3.5 w-3.5" /> Edit Check
                  </Button>
                  <Button variant="secondary" size="sm" onClick={() => openExerciseEditor(lesson)}>
                    <FileText className="h-3.5 w-3.5" /> Edit Exercise
                  </Button>
                  <Button
                    variant="danger"
                    size="sm"
                    onClick={() => {
                      if (
                        window.confirm(
                          `Delete lesson "${lesson.title}" along with its Lesson Check and Exercise? This cannot be undone.`
                        )
                      ) {
                        deleteLessonMutation.mutate(lesson.id);
                      }
                    }}
                  >
                    <Trash2 className="h-3.5 w-3.5" />
                  </Button>
                </div>
              )}
            </div>
          ))}
        </div>
      </Card>

      {/* Optional Materials */}
      <Card surface="pro" className="p-6">
        <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
          <div>
            <h2 className="text-base font-bold text-ink-primary">Optional Learning Materials ({version.materials.length})</h2>
            <p className="text-xs text-ink-muted">PDF, DOCX, PPTX, or ZIP up to 25 MB (0 XP).</p>
          </div>
          {editable && (
            <div className="flex items-center gap-2">
              <input
                type="text"
                value={materialTitle}
                onChange={(e) => setMaterialTitle(e.target.value)}
                placeholder="Material title..."
                className="rounded-xl border border-surface-border-strong px-3 py-1.5 text-xs"
              />
              <label className="inline-flex cursor-pointer items-center gap-1.5 rounded-xl bg-magic-gradient px-3 py-2 text-xs font-semibold text-white">
                <Upload className="h-3.5 w-3.5" />
                {addMaterialMutation.isPending ? 'Uploading...' : 'Upload Material'}
                <input
                  type="file"
                  accept=".pdf,.docx,.pptx,.zip"
                  className="hidden"
                  onChange={(e) => {
                    const f = e.target.files?.[0];
                    if (f) addMaterialMutation.mutate(f);
                    e.target.value = '';
                  }}
                />
              </label>
            </div>
          )}
        </div>
        <div className="space-y-2">
          {version.materials.map((m) => (
            <div key={m.id} className="flex items-center justify-between rounded-xl border border-surface-border px-4 py-2.5 text-sm">
              <span>
                <strong>{m.title}</strong> <span className="text-xs text-ink-muted">({m.originalFilename})</span>
              </span>
              {editable && (
                <Button
                  variant="ghost"
                  size="sm"
                  onClick={() => {
                    if (window.confirm(`Remove learning material "${m.title}"?`)) {
                      deleteMaterialMutation.mutate(m.id);
                    }
                  }}
                >
                  <Trash2 className="h-4 w-4 text-danger-600" />
                </Button>
              )}
            </div>
          ))}
        </div>
      </Card>

      {/* Final Boss Config & 3 Models */}
      <Card surface="pro" className="space-y-4 p-6">
        <div className="flex items-center gap-2">
          <Shield className="h-5 w-5 text-purple-800" />
          <h2 className="text-base font-bold text-ink-primary">Final Boss Exam (3 Equal Models)</h2>
        </div>

        {editable && (
          <div className="flex flex-col items-stretch gap-3 rounded-xl bg-surface-canvas p-4 md:flex-row md:flex-wrap md:items-end">
            <FormField label="Questions per Model">
              <input
                type="number"
                min={1}
                value={bossQPerModel}
                onChange={(e) => setBossQDraft(Number(e.target.value))}
                className="w-full rounded-xl border border-surface-border-strong bg-white px-3 py-2 text-sm md:w-32"
              />
            </FormField>
            <FormField label="Passing %">
              <input
                type="number"
                min={1}
                max={100}
                value={bossPassPct}
                onChange={(e) => setBossPassDraft(Number(e.target.value))}
                className="w-full rounded-xl border border-surface-border-strong bg-white px-3 py-2 text-sm md:w-32"
              />
            </FormField>
            <Button size="sm" className="w-full md:w-auto" loading={bossConfigMutation.isPending} onClick={handleSaveBossConfig}>
              Save Config
            </Button>
          </div>
        )}

        <div className="grid grid-cols-1 gap-3 md:grid-cols-2 lg:grid-cols-3">
          {[1, 2, 3].map((slot) => {
            const m = version.finalBossModels.find((x) => x.modelSlot === slot);
            const configured = m?.questions.length ?? 0;
            const expected = version.finalBossConfig?.questionsPerModel ?? bossQPerModel;
            return (
              <div key={slot} className="rounded-xl border border-surface-border p-4">
                <p className="font-bold text-ink-primary">Final Boss Model #{slot}</p>
                <p className="mt-1 text-xs text-ink-muted">
                  {configured} / {expected} questions configured
                </p>
                {configured > 0 && configured !== expected && (
                  <p className="mt-1 text-[11px] font-semibold text-warning-600">
                    Open &amp; re-save to sync with {expected} questions/model
                  </p>
                )}
                {editable && (
                  <Button variant="secondary" size="sm" className="mt-3 w-full" onClick={() => openBossModelEditor(slot)}>
                    Edit Model #{slot}
                  </Button>
                )}
              </div>
            );
          })}
        </div>
      </Card>

      {/* Edit Metadata Modal (M7.4) */}
      <Modal open={metadataModalOpen} onClose={() => setMetadataModalOpen(false)} title="Edit Course Details">
        <form
          onSubmit={(e) => {
            e.preventDefault();
            updateMetadataMutation.mutate();
          }}
          className="space-y-4"
        >
          <FormField label="Course Title">
            <input required maxLength={200} value={metaName} onChange={(e) => setMetaName(e.target.value)} className={inputClassName} />
          </FormField>
          <FormField label="Category">
            <select required value={metaCategoryId} onChange={(e) => setMetaCategoryId(e.target.value)} className={inputClassName}>
              {categories.map((cat) => (
                <option key={cat.id} value={cat.id}>
                  {cat.name}
                </option>
              ))}
            </select>
          </FormField>
          <FormField label="Difficulty Level (1–5)">
            <select value={metaDifficulty} onChange={(e) => setMetaDifficulty(Number(e.target.value))} className={inputClassName}>
              {[1, 2, 3, 4, 5].map((lv) => (
                <option key={lv} value={lv}>
                  Level {lv}
                </option>
              ))}
            </select>
          </FormField>
          <FormField label="Target Audience">
            <input required maxLength={500} value={metaAudience} onChange={(e) => setMetaAudience(e.target.value)} className={inputClassName} />
          </FormField>
          <FormField label="Course Description">
            <textarea required rows={4} value={metaDesc} onChange={(e) => setMetaDesc(e.target.value)} className={inputClassName} />
          </FormField>
          <div className="flex justify-end gap-2">
            <Button type="button" variant="secondary" onClick={() => setMetadataModalOpen(false)}>Cancel</Button>
            <Button type="submit" loading={updateMetadataMutation.isPending}>Save Details</Button>
          </div>
        </form>
      </Modal>

      {/* Add / Edit Lesson Modal (M7.1, M7.4) */}
      <Modal
        open={lessonModalOpen}
        onClose={() => setLessonModalOpen(false)}
        title={editingLesson ? `Edit Lesson: ${editingLesson.title}` : 'Add Lesson'}
      >
        <form
          onSubmit={(e) => {
            e.preventDefault();
            if (videoType === 'UPLOADED_FILE' && !uploadedVideoPublicId) {
              showToast('Please upload a video file first before saving the lesson.', 'error');
              return;
            }
            saveLessonMutation.mutate();
          }}
          className="space-y-4"
        >
          <FormField label="Lesson Title">
            <input required value={lessonTitle} onChange={(e) => setLessonTitle(e.target.value)} className={inputClassName} />
          </FormField>
          <FormField label="Description (Optional)">
            <textarea rows={2} value={lessonDesc} onChange={(e) => setLessonDesc(e.target.value)} className={inputClassName} />
          </FormField>
          <FormField label="Video Source">
            <select value={videoType} onChange={(e) => setVideoType(e.target.value as VideoSourceType)} className={inputClassName}>
              <option value="EXTERNAL_URL">YouTube or Vimeo Link</option>
              <option value="UPLOADED_FILE">Upload MP4 / WebM Video (up to 500 MB)</option>
            </select>
          </FormField>
          {videoType === 'EXTERNAL_URL' ? (
            <FormField label="YouTube or Vimeo HTTPS URL">
              <input
                required
                type="url"
                value={externalUrl}
                onChange={(e) => setExternalUrl(e.target.value)}
                className={inputClassName}
                placeholder="https://www.youtube.com/watch?v=..."
              />
            </FormField>
          ) : (
            <FormField label="Upload Video File">
              <input
                type="file"
                accept="video/mp4,video/webm"
                onChange={(e) => {
                  const f = e.target.files?.[0];
                  if (f) videoUploadMutation.mutate(f);
                  e.target.value = '';
                }}
              />
              {videoUploadMutation.isPending && (
                <span className="block text-xs font-semibold text-violet-600">Uploading video... please wait.</span>
              )}
              {uploadedVideoPublicId ? (
                <span className="block text-xs font-semibold text-success-600">Video file ready!</span>
              ) : (
                <span className="block text-xs text-warning-600">Select and upload an MP4 or WebM video before saving.</span>
              )}
            </FormField>
          )}
          <div className="flex justify-end gap-2">
            <Button type="button" variant="secondary" onClick={() => setLessonModalOpen(false)}>Cancel</Button>
            <Button
              type="submit"
              loading={saveLessonMutation.isPending}
              disabled={videoType === 'UPLOADED_FILE' && (!uploadedVideoPublicId || videoUploadMutation.isPending)}
            >
              {editingLesson ? 'Save Lesson' : 'Add Lesson'}
            </Button>
          </div>
        </form>
      </Modal>

      {/* Assessment Question Editor Modal */}
      <Modal
        open={!!assessmentModal}
        onClose={() => setAssessmentModal(null)}
        title={
          assessmentModal?.kind === 'check'
            ? `Lesson Check (5 Qs): ${assessmentModal.lesson.title}`
            : assessmentModal?.kind === 'exercise'
            ? `Lesson Exercise: ${assessmentModal.lesson.title}`
            : `Final Boss Model #${assessmentModal?.slot ?? ''}`
        }
        maxWidth="max-w-2xl"
      >
        <div className="space-y-4">
          {assessmentModal?.kind === 'exercise' && (
            <FormField
              label="Passing Correct Count"
              hint={version.versionNumber > 1 ? 'Note: Passing thresholds of previously published exercises cannot be changed.' : undefined}
            >
              <input
                type="number"
                min={1}
                max={questionsDraft.length}
                value={exercisePassCount}
                onChange={(e) => setExercisePassCount(Number(e.target.value))}
                className={inputClassName}
              />
            </FormField>
          )}

          {questionsDraft.map((q, qIdx) => (
            <div key={qIdx} className="space-y-2 rounded-xl border border-surface-border bg-surface-canvas/60 p-4">
              <div className="flex items-center justify-between gap-2">
                <span className="text-xs font-bold text-purple-800">Question #{qIdx + 1}</span>
                <select
                  value={q.questionType}
                  onChange={(e) => {
                    const nextType = e.target.value as 'MULTIPLE_CHOICE' | 'TRUE_FALSE';
                    setQuestionsDraft((prev) =>
                      prev.map((item, idx) =>
                        idx !== qIdx
                          ? item
                          : {
                              ...item,
                              questionType: nextType,
                              options:
                                nextType === 'TRUE_FALSE'
                                  ? [
                                      { optionText: 'True', correct: true },
                                      { optionText: 'False', correct: false },
                                    ]
                                  : item.options,
                            }
                      )
                    );
                  }}
                  className="rounded-lg border border-surface-border-strong bg-white px-2 py-1 text-xs"
                >
                  <option value="MULTIPLE_CHOICE">Multiple Choice</option>
                  <option value="TRUE_FALSE">True / False</option>
                </select>
              </div>
              <textarea
                rows={3}
                maxLength={2000}
                value={q.questionText}
                onChange={(e) =>
                  setQuestionsDraft((prev) =>
                    prev.map((item, idx) => (idx === qIdx ? { ...item, questionText: e.target.value } : item))
                  )
                }
                className={`${inputClassName} resize-y`}
                placeholder="Question prompt... (Press Enter for multiple lines, e.g. code snippets or expected output)"
              />
              <div className="space-y-1.5">
                {q.options.map((opt, oIdx) => (
                  <div key={oIdx} className="flex items-center gap-2">
                    <input
                      type="radio"
                      name={`correct-${qIdx}`}
                      checked={opt.correct}
                      onChange={() =>
                        setQuestionsDraft((prev) =>
                          prev.map((item, idx) =>
                            idx !== qIdx
                              ? item
                              : {
                                  ...item,
                                  options: item.options.map((o, i) => ({ ...o, correct: i === oIdx })),
                                }
                          )
                        )
                      }
                    />
                    <input
                      value={opt.optionText}
                      onChange={(e) =>
                        setQuestionsDraft((prev) =>
                          prev.map((item, idx) =>
                            idx !== qIdx
                              ? item
                              : {
                                  ...item,
                                  options: item.options.map((o, i) =>
                                    i === oIdx ? { ...o, optionText: e.target.value } : o
                                  ),
                                }
                          )
                        )
                      }
                      className="flex-1 rounded-lg border border-surface-border bg-white px-2.5 py-1.5 text-xs"
                    />
                  </div>
                ))}
                {q.questionType === 'MULTIPLE_CHOICE' && q.options.length < 6 && (
                  <button
                    type="button"
                    onClick={() =>
                      setQuestionsDraft((prev) =>
                        prev.map((item, idx) =>
                          idx !== qIdx
                            ? item
                            : { ...item, options: [...item.options, { optionText: `Option ${item.options.length + 1}`, correct: false }] }
                        )
                      )
                    }
                    className="text-xs font-semibold text-violet-600 hover:underline cursor-pointer"
                  >
                    + Add Option
                  </button>
                )}
              </div>
            </div>
          ))}

          {assessmentModal?.kind === 'exercise' && (
            <Button
              type="button"
              variant="secondary"
              size="sm"
              onClick={() => setQuestionsDraft((prev) => [...prev, makeEmptyQuestion(prev.length + 1)])}
            >
              <Plus className="h-3.5 w-3.5" /> Add Question
            </Button>
          )}

          <div className="flex justify-end gap-2 pt-2">
            <Button variant="secondary" onClick={() => setAssessmentModal(null)}>Cancel</Button>
            <Button loading={saveAssessmentMutation.isPending} onClick={() => saveAssessmentMutation.mutate()}>
              Save Assessment
            </Button>
          </div>
        </div>
      </Modal>
    </div>
  );
}
