import { useMemo, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  AlertTriangle,
  ArrowLeft,
  BookOpen,
  Check,
  Clock,
  Edit3,
  EyeOff,
  FilePlus2,
  GitBranch,
  Plus,
  RefreshCw,
  Trash2,
  UserCheck,
  Users,
  X,
} from 'lucide-react';
import { authApi, discoveryApi, instructorApi } from '../../api/endpoints';
import { extractErrorMessage } from '../../api/client';
import { useAuth } from '../../auth/AuthContext';
import { useToast } from '../../components/ui/ToastContext';
import {
  Badge,
  Button,
  Card,
  EmptyState,
  FormField,
  Modal,
  Pagination,
  QueryErrorState,
  Spinner,
  inputClassName,
} from '../../components/ui/Primitives';

export function InstructorStatusPage() {
  const { user, refreshProfile } = useAuth();
  const { showToast } = useToast();

  const reapplyMutation = useMutation({
    mutationFn: authApi.reapplyInstructor,
    onSuccess: () => {
      refreshProfile();
      showToast('New instructor application submitted for review!', 'success');
    },
    onError: (err) => showToast(extractErrorMessage(err), 'error'),
  });

  const status = user?.instructorApprovalStatus;

  return (
    <div className="mx-auto max-w-2xl space-y-6">
      <Card className="p-8 text-center">
        <div className="mx-auto mb-4 flex h-16 w-16 items-center justify-center rounded-2xl bg-violet-100 text-purple-800">
          {status === 'REJECTED' ? <AlertTriangle className="h-8 w-8 text-danger-600" /> : <Clock className="h-8 w-8" />}
        </div>
        <h1 className="font-display text-2xl text-indigo-900">
          {status === 'REJECTED' ? 'Application Declined' : 'Instructor Application Pending'}
        </h1>
        <p className="mt-2 text-sm text-ink-secondary">
          {status === 'REJECTED'
            ? 'Your previous instructor application was not approved. You may update your profile and submit a new application.'
            : 'Your instructor account is verified and awaiting administrator review. You will receive an email and in-app notification once approved.'}
        </p>

        {user?.latestRejectionReason && status === 'REJECTED' && (
          <div className="mt-4 rounded-xl border border-danger-500/30 bg-danger-100/70 p-4 text-left text-sm text-danger-600">
            <strong>Rejection Reason:</strong> {user.latestRejectionReason}
          </div>
        )}

        {status === 'REJECTED' && (
          <div className="mt-6">
            <Button loading={reapplyMutation.isPending} onClick={() => reapplyMutation.mutate()}>
              <RefreshCw className="h-4 w-4" /> Submit New Application
            </Button>
          </div>
        )}
      </Card>
    </div>
  );
}

export function InstructorDashboardPage() {
  const {
    data: courses,
    isLoading: loadingCourses,
    isError: coursesError,
    error: coursesErrObj,
    refetch: refetchCourses,
  } = useQuery({
    queryKey: ['instructor', 'courses', { page: 0, size: 50 }],
    queryFn: () => instructorApi.listMyCourses(0, 50),
  });
  const { data: pendingReqs } = useQuery({
    queryKey: ['instructor', 'pendingRequests', { page: 0, size: 10 }],
    queryFn: () => instructorApi.listPendingEnrollments(undefined, 0, 10),
  });

  const publishedCount = (courses?.content ?? []).filter((c) => c.publicationStatus === 'PUBLISHED').length;

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="font-display text-2xl text-indigo-900">Instructor Studio</h1>
          <p className="mt-1 text-sm text-ink-muted">
            Build structured multi-version courses, approve student enrollments, and govern grades.
          </p>
        </div>
        <Link to="/instructor/courses">
          <Button>
            <Plus className="h-4 w-4" /> Manage Courses
          </Button>
        </Link>
      </div>

      <div className="grid grid-cols-1 gap-4 md:grid-cols-2 lg:grid-cols-3">
        <Card surface="pro" className="p-5">
          <p className="text-xs font-bold uppercase tracking-wider text-ink-muted">Total Courses</p>
          <p className="mt-2 font-numeric text-3xl font-bold text-indigo-900">{courses?.totalElements ?? 0}</p>
        </Card>
        <Card surface="pro" className="p-5">
          <p className="text-xs font-bold uppercase tracking-wider text-ink-muted">Live Published</p>
          <p className="mt-2 font-numeric text-3xl font-bold text-success-600">{publishedCount}</p>
        </Card>
        <Card surface="pro" className="p-5">
          <p className="text-xs font-bold uppercase tracking-wider text-ink-muted">Pending Enrollments</p>
          <p className="mt-2 font-numeric text-3xl font-bold text-violet-600">{pendingReqs?.totalElements ?? 0}</p>
        </Card>
      </div>

      {loadingCourses ? (
        <Spinner />
      ) : coursesError ? (
        <QueryErrorState
          title="Unable to load instructor courses"
          message={extractErrorMessage(coursesErrObj)}
          onRetry={() => refetchCourses()}
        />
      ) : (
        <Card surface="pro" className="p-6">
          <div className="mb-4 flex items-center justify-between">
            <h2 className="text-base font-bold text-ink-primary">Recent Courses</h2>
            <Link to="/instructor/courses" className="text-xs font-bold text-violet-600 hover:underline">
              View All
            </Link>
          </div>
          {!courses || courses.content.length === 0 ? (
            <EmptyState
              icon={<BookOpen className="h-6 w-6" />}
              title="No Courses Yet"
              description="Create your first draft course to start adding video lessons, checks, exercises, and Final Boss models."
              action={
                <Link to="/instructor/courses">
                  <Button>Create First Course</Button>
                </Link>
              }
            />
          ) : (
            <div className="divide-y divide-surface-border">
              {courses.content.slice(0, 6).map((c) => (
                <div key={c.courseId} className="flex flex-wrap items-center justify-between gap-3 py-3.5">
                  <div>
                    <p className="font-bold text-ink-primary">{c.name}</p>
                    <p className="text-xs text-ink-muted">
                      {c.categoryName} • v{c.latestVersionNumber} ({c.latestApprovalStatus}) • {c.lessonCount} lessons
                    </p>
                  </div>
                  <div className="flex items-center gap-2">
                    <Badge tone={c.publicationStatus === 'PUBLISHED' ? 'success' : c.publicationStatus === 'UNPUBLISHED' ? 'warning' : 'neutral'}>
                      {c.publicationStatus}
                    </Badge>
                    {c.latestVersionId && (
                      <Link to={`/instructor/courses/${c.courseId}/versions/${c.latestVersionId}`}>
                        <Button variant="secondary" size="sm">Open Builder</Button>
                      </Link>
                    )}
                    {c.hasEverBeenPublished && (
                      <Link to={`/instructor/courses/${c.courseId}/students`}>
                        <Button variant="ghost" size="sm">Roster</Button>
                      </Link>
                    )}
                  </div>
                </div>
              ))}
            </div>
          )}
        </Card>
      )}
    </div>
  );
}

export function InstructorCoursesPage() {
  const navigate = useNavigate();
  const { showToast } = useToast();
  const queryClient = useQueryClient();
  const [page, setPage] = useState(0);
  const [createOpen, setCreateOpen] = useState(false);

  const [name, setName] = useState('');
  const [description, setDescription] = useState('');
  const [categoryId, setCategoryId] = useState('');
  const [targetAudience, setTargetAudience] = useState('');
  const [difficultyLevel, setDifficultyLevel] = useState(2);

  const { data: categories = [] } = useQuery({
    queryKey: ['categories'],
    queryFn: discoveryApi.listCategories,
  });

  const { data: courses, isLoading, isError, error, refetch } = useQuery({
    queryKey: ['instructor', 'courses', { page, size: 20 }],
    queryFn: () => instructorApi.listMyCourses(page, 20),
  });

  const invalidate = () => queryClient.invalidateQueries({ queryKey: ['instructor', 'courses'] });

  const createMutation = useMutation({
    mutationFn: () =>
      instructorApi.createCourse({
        name,
        description,
        categoryId: Number(categoryId || categories[0]?.id),
        targetAudience,
        difficultyLevel,
      }),
    onSuccess: (created) => {
      invalidate();
      setCreateOpen(false);
      showToast('Draft course created! Opening builder...', 'success');
      navigate(`/instructor/courses/${created.courseId}/versions/${created.versionId}`);
    },
    onError: (err) => showToast(extractErrorMessage(err), 'error'),
  });

  const deleteDraftMutation = useMutation({
    mutationFn: (courseId: number) => instructorApi.deleteDraftCourse(courseId),
    onSuccess: () => {
      invalidate();
      showToast('Draft course deleted.', 'info');
    },
    onError: (err) => showToast(extractErrorMessage(err), 'error'),
  });

  const unpublishMutation = useMutation({
    mutationFn: (courseId: number) => instructorApi.unpublishCourse(courseId),
    onSuccess: () => {
      invalidate();
      showToast('Course unpublished (pending enrollment requests auto-rejected).', 'info');
    },
    onError: (err) => showToast(extractErrorMessage(err), 'error'),
  });

  const republishMutation = useMutation({
    mutationFn: (courseId: number) => instructorApi.republishCourse(courseId),
    onSuccess: () => {
      invalidate();
      showToast('Course republished!', 'success');
    },
    onError: (err) => showToast(extractErrorMessage(err), 'error'),
  });

  const createV2Mutation = useMutation({
    mutationFn: (courseId: number) => instructorApi.createUpdateVersion(courseId),
    onSuccess: (v2) => {
      invalidate();
      showToast(`Created editable draft v${v2.versionNumber}!`, 'success');
      navigate(`/instructor/courses/${v2.courseId}/versions/${v2.versionId}`);
    },
    onError: (err) => showToast(extractErrorMessage(err), 'error'),
  });

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="font-display text-2xl text-indigo-900">My Courses</h1>
          <p className="mt-1 text-sm text-ink-muted">Create drafts, submit for admin approval, and manage v2+ updates.</p>
        </div>
        <Button onClick={() => setCreateOpen(true)}>
          <FilePlus2 className="h-4 w-4" /> New Draft Course
        </Button>
      </div>

      {isLoading ? (
        <Spinner />
      ) : isError ? (
        <QueryErrorState
          title="Unable to load courses"
          message={extractErrorMessage(error)}
          onRetry={() => refetch()}
        />
      ) : !courses || courses.content.length === 0 ? (
        <EmptyState
          icon={<BookOpen className="h-7 w-7" />}
          title="No Courses Created"
          description="Start building your first SkillCraft adventure."
          action={<Button onClick={() => setCreateOpen(true)}>Create Draft Course</Button>}
        />
      ) : (
        <div className="space-y-4">
          {courses.content.map((c) => {
            const canDelete = c.publicationStatus === 'DRAFT_ONLY' && !c.hasEverBeenPublished && c.latestApprovalStatus === 'DRAFT';
            const canCreateV2 = c.hasEverBeenPublished && c.latestApprovalStatus === 'APPROVED_PUBLISHED';
            return (
              <Card key={c.courseId} surface="pro" className="flex flex-wrap items-center justify-between gap-4 p-5">
                <div className="space-y-1">
                  <div className="flex flex-wrap items-center gap-2">
                    <h2 className="text-base font-bold text-ink-primary">{c.name}</h2>
                    <Badge tone={c.publicationStatus === 'PUBLISHED' ? 'success' : c.publicationStatus === 'UNPUBLISHED' ? 'warning' : 'neutral'}>
                      {c.publicationStatus}
                    </Badge>
                    <Badge tone={c.latestApprovalStatus === 'REJECTED' ? 'danger' : c.latestApprovalStatus === 'PENDING' ? 'warning' : 'violet'}>
                      v{c.latestVersionNumber} • {c.latestApprovalStatus}
                    </Badge>
                  </div>
                  <p className="text-xs text-ink-muted">
                    {c.categoryName} • Difficulty {c.difficultyLevel} • {c.lessonCount} lessons
                  </p>
                </div>

                <div className="flex flex-wrap items-center gap-2">
                  {c.latestVersionId && (
                    <Link to={`/instructor/courses/${c.courseId}/versions/${c.latestVersionId}`}>
                      <Button variant="secondary" size="sm">
                        <Edit3 className="h-3.5 w-3.5" /> Builder (v{c.latestVersionNumber})
                      </Button>
                    </Link>
                  )}
                  {canCreateV2 && (
                    <Button variant="secondary" size="sm" onClick={() => createV2Mutation.mutate(c.courseId)}>
                      <GitBranch className="h-3.5 w-3.5" /> New Update Version
                    </Button>
                  )}
                  {c.hasEverBeenPublished && (
                    <Link to={`/instructor/courses/${c.courseId}/students`}>
                      <Button variant="ghost" size="sm">
                        <Users className="h-3.5 w-3.5" /> Students &amp; Grades
                      </Button>
                    </Link>
                  )}
                  {c.publicationStatus === 'PUBLISHED' && (
                    <Button
                      variant="ghost"
                      size="sm"
                      onClick={() => {
                        if (window.confirm('Unpublish this course? Pending enrollment requests will be auto-rejected.')) {
                          unpublishMutation.mutate(c.courseId);
                        }
                      }}
                    >
                      <EyeOff className="h-3.5 w-3.5" /> Unpublish
                    </Button>
                  )}
                  {c.publicationStatus === 'UNPUBLISHED' && (
                    <Button variant="secondary" size="sm" onClick={() => republishMutation.mutate(c.courseId)}>
                      Republish
                    </Button>
                  )}
                  {canDelete && (
                    <Button
                      variant="danger"
                      size="sm"
                      onClick={() => {
                        if (window.confirm('Permanently delete this unsubmitted draft course?')) {
                          deleteDraftMutation.mutate(c.courseId);
                        }
                      }}
                    >
                      <Trash2 className="h-3.5 w-3.5" />
                    </Button>
                  )}
                </div>
              </Card>
            );
          })}
          <Pagination page={courses.page} totalPages={courses.totalPages} onPageChange={setPage} />
        </div>
      )}

      <Modal open={createOpen} onClose={() => setCreateOpen(false)} title="Create New Draft Course">
        <form
          onSubmit={(e) => {
            e.preventDefault();
            createMutation.mutate();
          }}
          className="space-y-4"
        >
          <FormField label="Course Title">
            <input required maxLength={200} value={name} onChange={(e) => setName(e.target.value)} className={inputClassName} placeholder="e.g. Modern Java 21 & Spring Boot" />
          </FormField>
          <FormField label="Category">
            <select required value={categoryId || String(categories[0]?.id ?? '')} onChange={(e) => setCategoryId(e.target.value)} className={inputClassName}>
              {categories.map((cat) => (
                <option key={cat.id} value={cat.id}>
                  {cat.name}
                </option>
              ))}
            </select>
          </FormField>
          <FormField label="Difficulty Level (1–5)">
            <select value={difficultyLevel} onChange={(e) => setDifficultyLevel(Number(e.target.value))} className={inputClassName}>
              {[1, 2, 3, 4, 5].map((lv) => (
                <option key={lv} value={lv}>
                  Level {lv}
                </option>
              ))}
            </select>
          </FormField>
          <FormField label="Target Audience">
            <input required maxLength={500} value={targetAudience} onChange={(e) => setTargetAudience(e.target.value)} className={inputClassName} placeholder="CS students and aspiring backend engineers" />
          </FormField>
          <FormField label="Course Description">
            <textarea required rows={4} value={description} onChange={(e) => setDescription(e.target.value)} className={inputClassName} />
          </FormField>
          <div className="flex justify-end gap-2">
            <Button type="button" variant="secondary" onClick={() => setCreateOpen(false)}>Cancel</Button>
            <Button type="submit" loading={createMutation.isPending}>Create Draft</Button>
          </div>
        </form>
      </Modal>
    </div>
  );
}

export function InstructorEnrollmentRequestsPage() {
  const { showToast } = useToast();
  const queryClient = useQueryClient();
  const [page, setPage] = useState(0);

  const { data, isLoading, isError, error, refetch } = useQuery({
    queryKey: ['instructor', 'pendingRequests', { page, size: 20 }],
    queryFn: () => instructorApi.listPendingEnrollments(undefined, page, 20),
  });

  const invalidate = () => {
    queryClient.invalidateQueries({ queryKey: ['instructor', 'pendingRequests'] });
  };

  const approveMutation = useMutation({
    mutationFn: (id: number) => instructorApi.approveEnrollment(id),
    onSuccess: () => {
      invalidate();
      showToast('Enrollment request approved!', 'success');
    },
    onError: (err) => showToast(extractErrorMessage(err), 'error'),
  });

  const rejectMutation = useMutation({
    mutationFn: ({ id, notes }: { id: number; notes?: string }) => instructorApi.rejectEnrollment(id, notes),
    onSuccess: () => {
      invalidate();
      showToast('Enrollment request declined.', 'info');
    },
    onError: (err) => showToast(extractErrorMessage(err), 'error'),
  });

  return (
    <div className="space-y-6">
      <div>
        <h1 className="font-display text-2xl text-indigo-900">Enrollment Requests</h1>
        <p className="mt-1 text-sm text-ink-muted">Review and approve student requests to join your published courses.</p>
      </div>

      {isLoading ? (
        <Spinner />
      ) : isError ? (
        <QueryErrorState
          title="Unable to load enrollment requests"
          message={extractErrorMessage(error)}
          onRetry={() => refetch()}
        />
      ) : !data || data.content.length === 0 ? (
        <EmptyState
          icon={<UserCheck className="h-7 w-7" />}
          title="No Pending Enrollment Requests"
          description="New student enrollment requests will appear here."
        />
      ) : (
        <div className="space-y-3">
          {data.content.map((req) => (
            <Card key={req.enrollmentId} surface="pro" className="flex flex-wrap items-center justify-between gap-4 p-4">
              <div>
                <div className="flex flex-wrap items-center gap-2">
                  <span className="font-bold text-ink-primary">{req.studentName}</span>
                  <span className="text-xs text-ink-muted">({req.studentEmail})</span>
                  {req.returningStudent && (
                    <Badge tone="electric">Returning Student • {req.preservedCourseXp} XP Saved</Badge>
                  )}
                </div>
                <p className="mt-1 text-xs text-ink-secondary">
                  Course: <strong>{req.courseName}</strong> • Requested {new Date(req.requestedAt).toLocaleString()}
                </p>
              </div>
              <div className="flex items-center gap-2">
                <Button size="sm" loading={approveMutation.isPending} onClick={() => approveMutation.mutate(req.enrollmentId)}>
                  <Check className="h-4 w-4" /> Approve
                </Button>
                <Button
                  variant="danger"
                  size="sm"
                  onClick={() => {
                    const notes = window.prompt('Optional note for declining this request:');
                    if (notes === null) return;
                    rejectMutation.mutate({ id: req.enrollmentId, notes: notes.trim() || undefined });
                  }}
                >
                  <X className="h-4 w-4" /> Decline
                </Button>
              </div>
            </Card>
          ))}
          <Pagination page={data.page} totalPages={data.totalPages} onPageChange={setPage} />
        </div>
      )}
    </div>
  );
}

export function InstructorCourseRosterPage() {
  const { courseId } = useParams();
  const id = Number(courseId);
  const [page, setPage] = useState(0);

  const { data, isLoading, isError, error, refetch } = useQuery({
    queryKey: ['instructor', 'roster', id, { page, size: 20 }],
    queryFn: () => instructorApi.listCourseStudents(id, undefined, page, 20),
    enabled: Number.isFinite(id),
  });

  return (
    <div className="space-y-6">
      <div>
        <Link to="/instructor/courses" className="inline-flex items-center gap-1 text-xs font-semibold text-violet-600 hover:underline">
          <ArrowLeft className="h-3.5 w-3.5" /> Back to My Courses
        </Link>
        <h1 className="mt-1 font-display text-2xl text-indigo-900">Enrolled Students &amp; Gradebooks</h1>
      </div>

      {isLoading ? (
        <Spinner />
      ) : isError ? (
        <QueryErrorState
          title="Unable to load course roster"
          message={extractErrorMessage(error)}
          onRetry={() => refetch()}
        />
      ) : !data || data.content.length === 0 ? (
        <EmptyState icon={<Users className="h-7 w-7" />} title="No Enrolled Students Yet" description="Approved students will appear here." />
      ) : (
        <>
          <Card surface="pro" className="overflow-hidden">
            <div className="sc-table-scroll">
              <table className="w-full min-w-[640px] text-left text-sm">
              <thead className="border-b border-surface-border bg-surface-subtle/60 text-xs font-bold uppercase text-ink-muted">
                <tr>
                  <th className="px-4 py-3">Student</th>
                  <th className="px-4 py-3">Status</th>
                  <th className="px-4 py-3">Progress</th>
                  <th className="px-4 py-3">Course XP</th>
                  <th className="px-4 py-3 text-right">Gradebook</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-surface-border">
                {data.content.map((s) => (
                  <tr key={s.enrollmentId} className="hover:bg-violet-50/30">
                    <td className="px-4 py-3">
                      <p className="font-bold text-ink-primary">{s.studentName}</p>
                      <p className="text-xs text-ink-muted">{s.studentEmail}</p>
                    </td>
                    <td className="px-4 py-3">
                      <Badge tone={s.status === 'COMPLETED' ? 'gold' : s.status === 'IN_PROGRESS' ? 'electric' : 'neutral'}>
                        {s.status}
                      </Badge>
                    </td>
                    <td className="px-4 py-3 font-numeric font-bold">{Number(s.progressPercentage).toFixed(0)}%</td>
                    <td className="px-4 py-3 font-numeric font-bold text-warning-600">{s.currentCourseXp} XP</td>
                    <td className="px-4 py-3 text-right">
                      <Link to={`/instructor/courses/${id}/enrollments/${s.enrollmentId}/grades`}>
                        <Button variant="secondary" size="sm">Open Gradebook</Button>
                      </Link>
                    </td>
                  </tr>
                ))}
              </tbody>
              </table>
            </div>
          </Card>
          <Pagination page={data.page} totalPages={data.totalPages} onPageChange={setPage} />
        </>
      )}
    </div>
  );
}

export function StudentGradebookPage() {
  const { courseId, enrollmentId } = useParams();
  const cId = Number(courseId);
  const eId = Number(enrollmentId);
  const { showToast } = useToast();
  const queryClient = useQueryClient();

  const [editTarget, setEditTarget] = useState<{ attemptId: number; current: number; max: number; label: string } | null>(null);
  const [newCorrectCount, setNewCorrectCount] = useState(0);
  const [reason, setReason] = useState('');

  const {
    data: gradebook,
    isLoading,
    isError,
    error,
    refetch,
  } = useQuery({
    queryKey: ['instructor', 'gradebook', cId, eId],
    queryFn: () => instructorApi.getGradebook(cId, eId),
    enabled: Number.isFinite(cId) && Number.isFinite(eId),
  });

  // M12: Load course versions to map lessonKey -> human-readable lesson order & title
  const { data: versions = [] } = useQuery({
    queryKey: ['instructor', 'versions', cId],
    queryFn: () => instructorApi.listVersions(cId),
    enabled: Number.isFinite(cId),
  });

  const lessonLabelByKey = useMemo(() => {
    const map = new Map<string, string>();
    // versions are ordered newest-first; keep newest title if lesson exists across versions
    for (const v of versions) {
      for (const l of v.lessons) {
        if (!map.has(l.lessonKey)) {
          map.set(l.lessonKey, `Lesson ${l.displayOrder}: ${l.title}`);
        }
      }
    }
    return map;
  }, [versions]);

  const editMutation = useMutation({
    mutationFn: () => instructorApi.editGrade(editTarget!.attemptId, newCorrectCount, reason),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['instructor', 'gradebook', cId, eId] });
      setEditTarget(null);
      setReason('');
      showToast('Grade updated and audit log recorded!', 'success');
    },
    onError: (err) => showToast(extractErrorMessage(err), 'error'),
  });

  if (isLoading) return <Spinner />;
  if (isError || !gradebook) {
    return (
      <QueryErrorState
        title="Unable to load student gradebook"
        message={isError ? extractErrorMessage(error) : 'The requested student gradebook could not be found.'}
        onRetry={() => refetch()}
        action={
          <Link to={`/instructor/courses/${cId}/students`}>
            <Button size="sm">Back to Course Roster</Button>
          </Link>
        }
      />
    );
  }

  return (
    <div className="space-y-6">
      <div>
        <Link to={`/instructor/courses/${cId}/students`} className="inline-flex items-center gap-1 text-xs font-semibold text-violet-600 hover:underline">
          <ArrowLeft className="h-3.5 w-3.5" /> Back to Course Roster
        </Link>
        <div className="mt-1 flex flex-wrap items-center justify-between gap-4">
          <div>
            <h1 className="font-display text-2xl text-indigo-900">Gradebook: {gradebook.studentName}</h1>
            <p className="text-xs text-ink-muted">
              {gradebook.studentEmail} • Cycle {gradebook.activeCycleNumber ?? '-'} • {gradebook.currentCourseXp} XP ({Number(gradebook.progressPercentage).toFixed(0)}%)
            </p>
          </div>
          {gradebook.gradesLocked && <Badge tone="gold">Completed • Grades Permanently Locked</Badge>}
        </div>
      </div>

      <Card surface="pro" className="overflow-hidden">
        <div className="border-b border-surface-border px-5 py-3.5">
          <h2 className="text-sm font-bold text-ink-primary">Active Cycle Submitted Attempts</h2>
        </div>
        <div className="sc-table-scroll">
          <table className="w-full min-w-[640px] text-left text-sm">
          <thead className="border-b border-surface-border bg-surface-subtle/60 text-xs font-bold uppercase text-ink-muted">
            <tr>
              <th className="px-4 py-3">Assessment</th>
              <th className="px-4 py-3">Attempt</th>
              <th className="px-4 py-3">Score</th>
              <th className="px-4 py-3">Outcome</th>
              <th className="px-4 py-3 text-right">Action</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-surface-border">
            {gradebook.activeCycleAttempts.map((a) => {
              const typeLabel =
                a.assessmentType === 'LESSON_CHECK'
                  ? 'Lesson Check'
                  : a.assessmentType === 'LESSON_EXERCISE'
                  ? 'Lesson Exercise'
                  : 'Final Boss Exam';
              const contextLabel =
                a.assessmentType === 'FINAL_BOSS_MODEL'
                  ? a.modelSlot != null
                    ? `Model #${a.modelSlot}`
                    : 'Final Boss Model'
                  : a.lessonKey
                  ? lessonLabelByKey.get(a.lessonKey) ?? `Lesson (${a.lessonKey.slice(0, 8)})`
                  : null;
              const fullLabel = contextLabel ? `${typeLabel} — ${contextLabel}` : typeLabel;
              return (
                <tr key={a.attemptId}>
                  <td className="px-4 py-3">
                    <div className="flex flex-wrap items-center gap-1.5">
                      <span className="font-semibold text-ink-primary">{typeLabel}</span>
                      {contextLabel && <Badge tone={a.assessmentType === 'FINAL_BOSS_MODEL' ? 'violet' : 'electric'}>{contextLabel}</Badge>}
                      {a.reviewPractice && <Badge tone="neutral">Review Practice</Badge>}
                      {a.gradeOverridden && <Badge tone="warning">Overridden</Badge>}
                    </div>
                    {a.submittedAt && (
                      <p className="mt-0.5 text-[11px] text-ink-muted">
                        Submitted {new Date(a.submittedAt).toLocaleString()}
                      </p>
                    )}
                  </td>
                  <td className="px-4 py-3 font-numeric font-bold">#{a.attemptNumber}</td>
                  <td className="px-4 py-3 font-numeric font-bold">
                    {a.effectiveCorrectCount}/{a.totalQuestions} ({Number(a.effectiveScorePercentage).toFixed(0)}%)
                  </td>
                  <td className="px-4 py-3">
                    <Badge tone={a.passed ? 'success' : 'danger'}>{a.passed ? 'Passed' : 'Failed'}</Badge>
                  </td>
                  <td className="px-4 py-3 text-right">
                    {a.editable ? (
                      <Button
                        variant="secondary"
                        size="sm"
                        onClick={() => {
                          setEditTarget({
                            attemptId: a.attemptId,
                            current: a.effectiveCorrectCount,
                            max: a.totalQuestions,
                            label: fullLabel,
                          });
                          setNewCorrectCount(a.effectiveCorrectCount);
                        }}
                      >
                        Edit Grade
                      </Button>
                    ) : (
                      <span className="text-xs text-ink-muted">Locked</span>
                    )}
                  </td>
                </tr>
              );
            })}
          </tbody>
          </table>
        </div>
      </Card>

      <Card surface="pro" className="p-5">
        <h2 className="mb-3 text-sm font-bold text-ink-primary">Immutable Grade Audit Log ({gradebook.auditLogs.length})</h2>
        {gradebook.auditLogs.length === 0 ? (
          <p className="text-xs text-ink-muted">No grade edits recorded for this enrollment.</p>
        ) : (
          <div className="space-y-2.5">
            {gradebook.auditLogs.map((log) => (
              <div key={log.id} className="rounded-xl border border-surface-border bg-surface-canvas/50 p-3 text-xs">
                <p className="font-semibold text-ink-primary">
                  Attempt #{log.attemptId}: {log.oldCorrectCount} → {log.newCorrectCount} ({log.oldPassed ? 'Passed' : 'Failed'} → {log.newPassed ? 'Passed' : 'Failed'})
                </p>
                {log.reason && <p className="mt-0.5 text-ink-secondary">Reason: {log.reason}</p>}
                <p className="mt-0.5 text-ink-muted">
                  By {log.actorName} • {new Date(log.createdAt).toLocaleString()}
                </p>
              </div>
            ))}
          </div>
        )}
      </Card>

      <Modal open={!!editTarget} onClose={() => setEditTarget(null)} title={`Edit Grade: ${editTarget?.label ?? ''}`}>
        {editTarget && (
          <form
            onSubmit={(e) => {
              e.preventDefault();
              editMutation.mutate();
            }}
            className="space-y-4"
          >
            <div className="rounded-xl border border-gold-500/40 bg-warning-100/70 p-3 text-xs text-warning-600">
              <strong>XP &amp; Prerequisite Governance (D3):</strong> Lowering a Lesson Check below passing deducts 10 XP and suspends dependent Exercise 20 XP. Raising a Final Boss attempt to pass completes and permanently locks the course.
            </div>
            <FormField label={`New Correct Count (0 – ${editTarget.max})`}>
              <input
                type="number"
                min={0}
                max={editTarget.max}
                required
                value={newCorrectCount}
                onChange={(e) => setNewCorrectCount(Number(e.target.value))}
                className={inputClassName}
              />
            </FormField>
            <FormField label="Audit Reason (Recommended)">
              <textarea
                rows={3}
                maxLength={1000}
                value={reason}
                onChange={(e) => setReason(e.target.value)}
                className={inputClassName}
                placeholder="Explain the grading adjustment..."
              />
            </FormField>
            <div className="flex justify-end gap-2">
              <Button type="button" variant="secondary" onClick={() => setEditTarget(null)}>Cancel</Button>
              <Button type="submit" loading={editMutation.isPending}>Apply Audited Override</Button>
            </div>
          </form>
        )}
      </Modal>
    </div>
  );
}
