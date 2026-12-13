import { useEffect, useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { BookOpen, Check, Eye, GraduationCap, Search, ShieldCheck, UserX, Users, X } from 'lucide-react';
import { adminApi } from '../../api/endpoints';
import { extractErrorMessage } from '../../api/client';
import { useToast } from '../../components/ui/ToastContext';
import { Badge, Button, Card, EmptyState, Modal, Pagination, QueryErrorState, Spinner, inputClassName } from '../../components/ui/Primitives';

export function AdminDashboardPage() {
  const { data: stats, isLoading, isError, error, refetch } = useQuery({
    queryKey: ['admin', 'stats'],
    queryFn: adminApi.getStats,
  });
  const { data: pendingApps } = useQuery({
    queryKey: ['admin', 'instructorApps', { page: 0, size: 5 }],
    queryFn: () => adminApi.listInstructorApps(0, 5),
  });
  const { data: pendingCourses } = useQuery({
    queryKey: ['admin', 'courseSubmissions', { page: 0, size: 5 }],
    queryFn: () => adminApi.listCourseSubmissions(0, 5),
  });

  if (isLoading) return <Spinner />;
  if (isError) {
    return (
      <QueryErrorState
        title="Unable to load admin stats"
        message={extractErrorMessage(error)}
        onRetry={() => refetch()}
      />
    );
  }

  return (
    <div className="space-y-6">
      <div>
        <h1 className="font-display text-2xl text-indigo-900">Admin Console</h1>
        <p className="mt-1 text-sm text-ink-muted">Platform governance, approval queues, and account administration.</p>
      </div>

      <div className="grid grid-cols-1 gap-4 md:grid-cols-2 lg:grid-cols-3">
        <Card surface="pro" className="p-6">
          <div className="flex items-center justify-between">
            <p className="text-xs font-bold uppercase tracking-wider text-ink-muted">Total Students</p>
            <Users className="h-5 w-5 text-electric-600" />
          </div>
          <p className="mt-2 font-numeric text-4xl font-bold text-indigo-900">{stats?.totalStudents ?? 0}</p>
        </Card>
        <Card surface="pro" className="p-6">
          <div className="flex items-center justify-between">
            <p className="text-xs font-bold uppercase tracking-wider text-ink-muted">Total Instructors</p>
            <GraduationCap className="h-5 w-5 text-violet-600" />
          </div>
          <p className="mt-2 font-numeric text-4xl font-bold text-indigo-900">{stats?.totalInstructors ?? 0}</p>
        </Card>
        <Card surface="pro" className="p-6">
          <div className="flex items-center justify-between">
            <p className="text-xs font-bold uppercase tracking-wider text-ink-muted">Published Courses</p>
            <BookOpen className="h-5 w-5 text-gold-600" />
          </div>
          <p className="mt-2 font-numeric text-4xl font-bold text-indigo-900">{stats?.currentlyPublishedCourses ?? 0}</p>
        </Card>
      </div>

      <div className="grid grid-cols-1 gap-5 md:grid-cols-2">
        <Card surface="pro" className="p-5">
          <h2 className="text-sm font-bold text-ink-primary">
            Pending Instructor Applications ({pendingApps?.totalElements ?? 0})
          </h2>
          <p className="mt-1 text-xs text-ink-muted">Oldest submissions appear first for review.</p>
        </Card>
        <Card surface="pro" className="p-5">
          <h2 className="text-sm font-bold text-ink-primary">
            Pending Course Submissions ({pendingCourses?.totalElements ?? 0})
          </h2>
          <p className="mt-1 text-xs text-ink-muted">Initial v1 publications and v2+ content updates.</p>
        </Card>
      </div>
    </div>
  );
}

export function AdminInstructorApprovalsPage() {
  const { showToast } = useToast();
  const queryClient = useQueryClient();
  const [page, setPage] = useState(0);

  const { data, isLoading, isError, error, refetch } = useQuery({
    queryKey: ['admin', 'instructorApps', { page, size: 20 }],
    queryFn: () => adminApi.listInstructorApps(page, 20),
  });

  const invalidate = () => {
    queryClient.invalidateQueries({ queryKey: ['admin', 'instructorApps'] });
    queryClient.invalidateQueries({ queryKey: ['admin', 'stats'] });
  };

  const approveMutation = useMutation({
    mutationFn: (id: number) => adminApi.approveInstructor(id),
    onSuccess: () => {
      invalidate();
      showToast('Instructor application approved!', 'success');
    },
    onError: (err) => showToast(extractErrorMessage(err), 'error'),
  });

  const rejectMutation = useMutation({
    mutationFn: ({ id, reason }: { id: number; reason: string }) => adminApi.rejectInstructor(id, reason),
    onSuccess: () => {
      invalidate();
      showToast('Instructor application rejected.', 'info');
    },
    onError: (err) => showToast(extractErrorMessage(err), 'error'),
  });

  return (
    <div className="space-y-6">
      <div>
        <h1 className="font-display text-2xl text-indigo-900">Instructor Approvals</h1>
        <p className="mt-1 text-sm text-ink-muted">Approve verified instructor applicants or decline with a mandatory reason.</p>
      </div>

      {isLoading ? (
        <Spinner />
      ) : isError ? (
        <QueryErrorState
          title="Unable to load instructor applications"
          message={extractErrorMessage(error)}
          onRetry={() => refetch()}
        />
      ) : !data || data.content.length === 0 ? (
        <EmptyState
          icon={<GraduationCap className="h-7 w-7" />}
          title="No Pending Instructor Applications"
          description="All instructor applications have been processed."
        />
      ) : (
        <div className="space-y-3">
          {data.content.map((app) => (
            <Card key={app.applicationId} surface="pro" className="flex flex-wrap items-center justify-between gap-4 p-4">
              <div>
                <p className="font-bold text-ink-primary">{app.displayName}</p>
                <p className="text-xs text-ink-muted">
                  {app.email} • Submitted {new Date(app.submittedAt).toLocaleString()}
                </p>
              </div>
              <div className="flex items-center gap-2">
                <Button size="sm" loading={approveMutation.isPending} onClick={() => approveMutation.mutate(app.applicationId)}>
                  <Check className="h-4 w-4" /> Approve
                </Button>
                <Button
                  variant="danger"
                  size="sm"
                  onClick={() => {
                    const reason = window.prompt('Enter mandatory rejection reason:');
                    if (reason && reason.trim()) {
                      rejectMutation.mutate({ id: app.applicationId, reason: reason.trim() });
                    }
                  }}
                >
                  <X className="h-4 w-4" /> Reject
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

export function AdminCourseApprovalsPage() {
  const { showToast } = useToast();
  const queryClient = useQueryClient();
  const [page, setPage] = useState(0);
  const [inspectVersionId, setInspectVersionId] = useState<number | null>(null);

  const { data, isLoading, isError, error, refetch } = useQuery({
    queryKey: ['admin', 'courseSubmissions', { page, size: 20 }],
    queryFn: () => adminApi.listCourseSubmissions(page, 20),
  });

  const { data: inspected, isLoading: loadingInspect } = useQuery({
    queryKey: ['admin', 'submissionDetail', inspectVersionId],
    queryFn: () => adminApi.getCourseSubmission(inspectVersionId!),
    enabled: inspectVersionId !== null,
  });

  const invalidate = () => {
    queryClient.invalidateQueries({ queryKey: ['admin', 'courseSubmissions'] });
    queryClient.invalidateQueries({ queryKey: ['admin', 'stats'] });
  };

  const approveMutation = useMutation({
    mutationFn: (versionId: number) => adminApi.approveCourseSubmission(versionId),
    onSuccess: () => {
      invalidate();
      setInspectVersionId(null);
      showToast('Course version approved and published!', 'success');
    },
    onError: (err) => showToast(extractErrorMessage(err), 'error'),
  });

  const rejectMutation = useMutation({
    mutationFn: ({ versionId, reason }: { versionId: number; reason: string }) =>
      adminApi.rejectCourseSubmission(versionId, reason),
    onSuccess: () => {
      invalidate();
      setInspectVersionId(null);
      showToast('Course submission rejected with feedback.', 'info');
    },
    onError: (err) => showToast(extractErrorMessage(err), 'error'),
  });

  return (
    <div className="space-y-6">
      <div>
        <h1 className="font-display text-2xl text-indigo-900">Course Approval Queue</h1>
        <p className="mt-1 text-sm text-ink-muted">Inspect syllabus, checks, exercises, and Final Boss models before publishing.</p>
      </div>

      {isLoading ? (
        <Spinner />
      ) : isError ? (
        <QueryErrorState
          title="Unable to load course submissions"
          message={extractErrorMessage(error)}
          onRetry={() => refetch()}
        />
      ) : !data || data.content.length === 0 ? (
        <EmptyState
          icon={<ShieldCheck className="h-7 w-7" />}
          title="No Pending Course Submissions"
          description="All submitted courses have been reviewed."
        />
      ) : (
        <div className="space-y-3">
          {data.content.map((sub) => (
            <Card key={sub.versionId} surface="pro" className="flex flex-wrap items-center justify-between gap-4 p-4">
              <div>
                <div className="flex flex-wrap items-center gap-2">
                  <span className="font-bold text-ink-primary">{sub.name}</span>
                  <Badge tone={sub.updateVersion ? 'electric' : 'violet'}>
                    v{sub.versionNumber} {sub.updateVersion ? 'Update' : 'Initial'}
                  </Badge>
                </div>
                <p className="mt-1 text-xs text-ink-muted">
                  By {sub.instructorName} ({sub.instructorEmail}) • {sub.categoryName} • {sub.lessonCount} Lessons ({sub.totalRequiredLessonXp} XP)
                </p>
              </div>
              <div className="flex items-center gap-2">
                <Button variant="secondary" size="sm" onClick={() => setInspectVersionId(sub.versionId)}>
                  <Eye className="h-4 w-4" /> Inspect
                </Button>
                <Button size="sm" onClick={() => approveMutation.mutate(sub.versionId)}>
                  <Check className="h-4 w-4" /> Approve
                </Button>
              </div>
            </Card>
          ))}
          <Pagination page={data.page} totalPages={data.totalPages} onPageChange={setPage} />
        </div>
      )}

      <Modal
        open={inspectVersionId !== null}
        onClose={() => setInspectVersionId(null)}
        title={inspected ? `Inspect: ${inspected.name} (v${inspected.versionNumber})` : 'Loading Submission...'}
        maxWidth="max-w-3xl"
      >
        {loadingInspect || !inspected ? (
          <Spinner />
        ) : (
          <div className="space-y-4">
            <p className="text-sm text-ink-secondary">{inspected.description}</p>
            <div className="grid grid-cols-2 gap-3 rounded-xl bg-surface-canvas p-3 text-xs">
              <div><strong>Instructor:</strong> {inspected.instructorName}</div>
              <div><strong>Category:</strong> {inspected.category.name}</div>
              <div><strong>Lessons:</strong> {inspected.lessons.length}</div>
              <div><strong>Final Boss:</strong> {inspected.finalBossModels.length} models ({inspected.finalBossConfig?.questionsPerModel} Qs, {inspected.finalBossConfig?.passingPercentage}%)</div>
            </div>
            <div className="space-y-2">
              {inspected.lessons.map((l) => (
                <div key={l.id} className="rounded-xl border border-surface-border p-3 text-xs">
                  <p className="font-bold text-ink-primary">{l.displayOrder}. {l.title}</p>
                  <p className="text-ink-muted">
                    Video: {l.videoSourceType} • Check: {l.lessonCheck?.questions.length ?? 0} Qs • Exercise: {l.lessonExercise?.questions.length ?? 0} Qs (Pass {l.lessonExercise?.passingCorrectCount})
                  </p>
                </div>
              ))}
            </div>
            <div className="flex justify-end gap-2 pt-2">
              <Button
                variant="danger"
                onClick={() => {
                  const reason = window.prompt('Enter mandatory rejection reason:');
                  if (reason && reason.trim()) {
                    rejectMutation.mutate({ versionId: inspected.versionId, reason: reason.trim() });
                  }
                }}
              >
                Reject
              </Button>
              <Button loading={approveMutation.isPending} onClick={() => approveMutation.mutate(inspected.versionId)}>
                Approve &amp; Publish
              </Button>
            </div>
          </div>
        )}
      </Modal>
    </div>
  );
}

export function AdminUsersPage() {
  const { showToast } = useToast();
  const queryClient = useQueryClient();
  const [q, setQ] = useState('');
  const [debouncedQ, setDebouncedQ] = useState('');
  const [role, setRole] = useState('');
  const [status, setStatus] = useState('');
  const [page, setPage] = useState(0);

  useEffect(() => {
    const timer = window.setTimeout(() => {
      setDebouncedQ(q);
    }, 300);
    return () => window.clearTimeout(timer);
  }, [q]);

  const { data, isLoading, isError, error, refetch } = useQuery({
    queryKey: ['admin', 'users', { q: debouncedQ, role, status, page }],
    queryFn: () =>
      adminApi.listUsers({
        q: debouncedQ.trim() || undefined,
        role: role || undefined,
        status: status || undefined,
        page,
        size: 20,
      }),
  });

  const invalidate = () => {
    queryClient.invalidateQueries({ queryKey: ['admin', 'users'] });
    queryClient.invalidateQueries({ queryKey: ['admin', 'stats'] });
  };

  const deactivateMutation = useMutation({
    mutationFn: (userId: number) => adminApi.deactivateUser(userId),
    onSuccess: () => {
      invalidate();
      showToast('Account deactivated and all active sessions revoked.', 'info');
    },
    onError: (err) => showToast(extractErrorMessage(err), 'error'),
  });

  const reactivateMutation = useMutation({
    mutationFn: (userId: number) => adminApi.reactivateUser(userId),
    onSuccess: () => {
      invalidate();
      showToast('Account reactivated!', 'success');
    },
    onError: (err) => showToast(extractErrorMessage(err), 'error'),
  });

  return (
    <div className="space-y-6">
      <div>
        <h1 className="font-display text-2xl text-indigo-900">User Management</h1>
        <p className="mt-1 text-sm text-ink-muted">Search users, inspect verification &amp; status, and deactivate/reactivate accounts.</p>
      </div>

      <div className="grid grid-cols-1 gap-3 md:grid-cols-4">
        <div className="relative md:col-span-2">
          <Search className="pointer-events-none absolute left-3 top-3 h-4 w-4 text-ink-muted" />
          <input
            type="search"
            value={q}
            onChange={(e) => {
              setQ(e.target.value);
              setPage(0);
            }}
            placeholder="Search by name or email..."
            className={`${inputClassName} pl-9`}
          />
        </div>
        <select value={role} onChange={(e) => { setRole(e.target.value); setPage(0); }} className={inputClassName}>
          <option value="">All Roles</option>
          <option value="STUDENT">Student</option>
          <option value="INSTRUCTOR">Instructor</option>
          <option value="ADMIN">Admin</option>
        </select>
        <select value={status} onChange={(e) => { setStatus(e.target.value); setPage(0); }} className={inputClassName}>
          <option value="">All Statuses</option>
          <option value="ACTIVE">Active</option>
          <option value="DEACTIVATED">Deactivated</option>
        </select>
      </div>

      {isLoading ? (
        <Spinner />
      ) : isError ? (
        <QueryErrorState
          title="Unable to load users"
          message={extractErrorMessage(error)}
          onRetry={() => refetch()}
        />
      ) : (
        <Card surface="pro" className="overflow-hidden">
          <div className="sc-table-scroll">
            <table className="w-full min-w-[640px] text-left text-sm">
            <thead className="border-b border-surface-border bg-surface-subtle/60 text-xs font-bold uppercase text-ink-muted">
              <tr>
                <th className="px-4 py-3">User</th>
                <th className="px-4 py-3">Role</th>
                <th className="px-4 py-3">Status</th>
                <th className="px-4 py-3 text-right">Action</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-surface-border">
              {(data?.content ?? []).map((u) => (
                <tr key={u.userId}>
                  <td className="px-4 py-3">
                    <p className="font-bold text-ink-primary">{u.displayName}</p>
                    <p className="text-xs text-ink-muted">{u.email}</p>
                  </td>
                  <td className="px-4 py-3">
                    <Badge tone="violet">{u.role}</Badge>
                    {u.instructorApprovalStatus && (
                      <Badge tone="neutral" className="ml-1.5">{u.instructorApprovalStatus}</Badge>
                    )}
                  </td>
                  <td className="px-4 py-3">
                    <Badge tone={u.accountStatus === 'ACTIVE' ? 'success' : 'danger'}>{u.accountStatus}</Badge>
                  </td>
                  <td className="px-4 py-3 text-right">
                    {u.role !== 'ADMIN' &&
                      (u.accountStatus === 'ACTIVE' ? (
                        <Button
                          variant="danger"
                          size="sm"
                          onClick={() => {
                            const msg =
                              u.role === 'INSTRUCTOR'
                                ? 'Deactivate this instructor? All their published courses will be unpublished and pending enrollment requests auto-rejected.'
                                : 'Deactivate this user account and revoke all active sessions?';
                            if (window.confirm(msg)) deactivateMutation.mutate(u.userId);
                          }}
                        >
                          <UserX className="h-3.5 w-3.5" /> Deactivate
                        </Button>
                      ) : (
                        <Button variant="secondary" size="sm" onClick={() => reactivateMutation.mutate(u.userId)}>
                          Reactivate
                        </Button>
                      ))}
                  </td>
                </tr>
              ))}
            </tbody>
            </table>
          </div>
          {data && (
            <div className="p-4">
              <Pagination page={data.page} totalPages={data.totalPages} onPageChange={setPage} />
            </div>
          )}
        </Card>
      )}
    </div>
  );
}
