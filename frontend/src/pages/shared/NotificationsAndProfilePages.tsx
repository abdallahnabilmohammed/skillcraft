import React, { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Bell, CheckCheck, KeyRound, Mail, Upload, User as UserIcon } from 'lucide-react';
import { authApi, notificationApi } from '../../api/endpoints';
import { extractErrorMessage } from '../../api/client';
import { useAuth } from '../../auth/AuthContext';
import { useToast } from '../../components/ui/ToastContext';
import { Badge, Button, Card, EmptyState, FormField, Pagination, Spinner, inputClassName } from '../../components/ui/Primitives';

export function NotificationsPage() {
  const [unreadOnly, setUnreadOnly] = useState(false);
  const [page, setPage] = useState(0);
  const { showToast } = useToast();
  const queryClient = useQueryClient();

  const { data, isLoading } = useQuery({
    queryKey: ['notifications', { unreadOnly, page }],
    queryFn: () => notificationApi.list(unreadOnly, page, 20),
  });

  const invalidate = () => {
    queryClient.invalidateQueries({ queryKey: ['notifications'] });
  };

  const markReadMutation = useMutation({
    mutationFn: (id: number) => notificationApi.markRead(id),
    onSuccess: invalidate,
  });

  const markAllMutation = useMutation({
    mutationFn: () => notificationApi.markAllRead(),
    onSuccess: (res) => {
      invalidate();
      showToast(`Marked ${res.updatedCount} notifications as read.`, 'success');
    },
  });

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="font-display text-2xl text-indigo-900">Notifications</h1>
          <p className="mt-1 text-sm text-ink-muted">Enrollment updates, course approvals, and Final Boss milestones.</p>
        </div>

        <div className="flex items-center gap-2">
          <Button
            variant={unreadOnly ? 'primary' : 'secondary'}
            size="sm"
            onClick={() => {
              setUnreadOnly((v) => !v);
              setPage(0);
            }}
          >
            {unreadOnly ? 'Showing Unread' : 'Unread Only'}
          </Button>
          <Button variant="secondary" size="sm" loading={markAllMutation.isPending} onClick={() => markAllMutation.mutate()}>
            <CheckCheck className="h-4 w-4" /> Mark All Read
          </Button>
        </div>
      </div>

      {isLoading ? (
        <Spinner />
      ) : !data || data.content.length === 0 ? (
        <EmptyState
          icon={<Bell className="h-7 w-7" />}
          title="All Caught Up!"
          description={unreadOnly ? 'You have no unread notifications.' : 'No notifications yet.'}
        />
      ) : (
        <div className="space-y-3">
          {data.content.map((n) => (
            <Card
              key={n.id}
              className={`flex flex-wrap items-start justify-between gap-4 p-4 ${
                !n.read ? 'border-violet-400/60 bg-violet-50/40' : ''
              }`}
            >
              <div className="space-y-1">
                <div className="flex items-center gap-2">
                  {!n.read && <span className="h-2 w-2 rounded-full bg-violet-600" />}
                  <h2 className="text-sm font-bold text-ink-primary">{n.title}</h2>
                  <Badge tone="neutral">{n.type.replaceAll('_', ' ')}</Badge>
                </div>
                <p className="text-sm text-ink-secondary">{n.message}</p>
                <p className="text-xs text-ink-muted">{new Date(n.createdAt).toLocaleString()}</p>
              </div>
              {!n.read && (
                <Button variant="ghost" size="sm" onClick={() => markReadMutation.mutate(n.id)}>
                  Mark Read
                </Button>
              )}
            </Card>
          ))}
          <Pagination page={data.page} totalPages={data.totalPages} onPageChange={setPage} />
        </div>
      )}
    </div>
  );
}

export function ProfileSettingsPage() {
  const { user, refreshProfile, clearLocalSession } = useAuth();
  const navigate = useNavigate();
  const { showToast } = useToast();

  const [displayNameDraft, setDisplayNameDraft] = useState<string | null>(null);
  const [bioDraft, setBioDraft] = useState<string | null>(null);
  const displayName = displayNameDraft ?? user?.displayName ?? '';
  const bio = bioDraft ?? user?.bio ?? '';
  const [currentPassword, setCurrentPassword] = useState('');
  const [newPassword, setNewPassword] = useState('');
  const [confirmNewPassword, setConfirmNewPassword] = useState('');
  const [newEmail, setNewEmail] = useState('');

  const avatarSrc = user?.avatarPublicId
    ? `/api/v1/media/files/${user.avatarPublicId}`
    : user?.avatarUrl ?? null;

  const profileMutation = useMutation({
    mutationFn: () =>
      authApi.updateProfile({
        displayName,
        bio: user?.role === 'INSTRUCTOR' ? bio : undefined,
      }),
    onSuccess: () => {
      setDisplayNameDraft(null);
      setBioDraft(null);
      refreshProfile();
      showToast('Profile updated!', 'success');
    },
    onError: (err) => showToast(extractErrorMessage(err), 'error'),
  });

  const avatarMutation = useMutation({
    mutationFn: (file: File) => authApi.uploadAvatar(file),
    onSuccess: () => {
      refreshProfile();
      showToast('Avatar updated!', 'success');
    },
    onError: (err) => showToast(extractErrorMessage(err), 'error'),
  });

  const passwordMutation = useMutation({
    mutationFn: () =>
      authApi.changePassword({
        currentPassword,
        newPassword,
        newPasswordConfirmation: confirmNewPassword,
      }),
    onSuccess: () => {
      setCurrentPassword('');
      setNewPassword('');
      setConfirmNewPassword('');
      // H9.4: Backend revokes ALL sessions (including current) and clears refresh cookie per FR-AUTH-11
      clearLocalSession(true);
      showToast('Password changed successfully! All sessions have been signed out; please sign in again.', 'success');
      navigate('/login', { replace: true });
    },
    onError: (err) => showToast(extractErrorMessage(err), 'error'),
  });

  const emailMutation = useMutation({
    mutationFn: () => authApi.requestEmailChange(newEmail),
    onSuccess: () => {
      setNewEmail('');
      refreshProfile();
      showToast('Verification link sent to your new email address.', 'success');
    },
    onError: (err) => showToast(extractErrorMessage(err), 'error'),
  });

  const cancelEmailMutation = useMutation({
    mutationFn: () => authApi.cancelEmailChange(),
    onSuccess: () => {
      refreshProfile();
      showToast('Pending email change request cancelled.', 'info');
    },
    onError: (err) => showToast(extractErrorMessage(err), 'error'),
  });

  const handleAvatarChange = (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (file) avatarMutation.mutate(file);
    e.target.value = '';
  };

  return (
    <div className="mx-auto max-w-3xl space-y-6">
      <div>
        <h1 className="font-display text-2xl text-indigo-900">Profile Settings</h1>
        <p className="mt-1 text-sm text-ink-muted">
          Manage your identity, avatar (JPG/PNG/WebP up to 5 MB), password, and verified email.
        </p>
      </div>

      {/* Profile Info + Avatar */}
      <Card className="p-6">
        <div className="mb-6 flex flex-wrap items-center gap-4">
          <div className="flex h-16 w-16 items-center justify-center overflow-hidden rounded-2xl bg-violet-100 text-purple-800">
            {avatarSrc ? (
              <img src={avatarSrc} alt={user?.displayName ?? 'Profile avatar'} className="h-full w-full object-cover" />
            ) : (
              <UserIcon className="h-8 w-8" />
            )}
          </div>
          <div>
            <p className="font-bold text-ink-primary">{user?.displayName}</p>
            <p className="text-xs text-ink-muted">{user?.email}</p>
            <label className="mt-2 inline-flex cursor-pointer items-center gap-1.5 rounded-lg border border-surface-border-strong bg-white px-3 py-1 text-xs font-semibold text-indigo-900 hover:bg-violet-50">
              <Upload className="h-3.5 w-3.5" />
              {avatarMutation.isPending ? 'Uploading...' : 'Change Avatar'}
              <input type="file" accept="image/png,image/jpeg,image/webp" className="hidden" onChange={handleAvatarChange} />
            </label>
          </div>
        </div>

        <form
          onSubmit={(e) => {
            e.preventDefault();
            profileMutation.mutate();
          }}
          className="space-y-4"
        >
          <FormField label="Display Name">
            <input type="text" required maxLength={120} value={displayName} onChange={(e) => setDisplayNameDraft(e.target.value)} className={inputClassName} />
          </FormField>

          {user?.role === 'INSTRUCTOR' && (
            <FormField label="Instructor Bio" hint="Up to 500 characters">
              <textarea rows={3} maxLength={500} value={bio} onChange={(e) => setBioDraft(e.target.value)} className={inputClassName} />
            </FormField>
          )}

          <Button type="submit" loading={profileMutation.isPending}>
            Save Profile Changes
          </Button>
        </form>
      </Card>

      {/* Change Password */}
      <Card className="p-6">
        <h2 className="mb-4 flex items-center gap-2 text-base font-bold text-ink-primary">
          <KeyRound className="h-4 w-4 text-violet-600" /> Change Password
        </h2>
        <form
          onSubmit={(e) => {
            e.preventDefault();
            if (newPassword !== confirmNewPassword) {
              showToast('New password and confirmation do not match.', 'error');
              return;
            }
            passwordMutation.mutate();
          }}
          className="space-y-4"
        >
          <FormField label="Current Password">
            <input type="password" required value={currentPassword} onChange={(e) => setCurrentPassword(e.target.value)} className={inputClassName} />
          </FormField>
          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
            <FormField label="New Password">
              <input type="password" required minLength={8} value={newPassword} onChange={(e) => setNewPassword(e.target.value)} className={inputClassName} />
            </FormField>
            <FormField label="Confirm New Password">
              <input type="password" required minLength={8} value={confirmNewPassword} onChange={(e) => setConfirmNewPassword(e.target.value)} className={inputClassName} />
            </FormField>
          </div>
          <Button type="submit" variant="secondary" loading={passwordMutation.isPending}>
            Update Password
          </Button>
        </form>
      </Card>

      {/* Request Email Change */}
      <Card className="p-6">
        <h2 className="mb-4 flex items-center gap-2 text-base font-bold text-ink-primary">
          <Mail className="h-4 w-4 text-violet-600" /> Change Email Address
        </h2>
        {user?.pendingEmailChange && (
          <div className="mb-4 flex flex-wrap items-center justify-between gap-3 rounded-xl border border-violet-300/60 bg-violet-50 px-4 py-3 text-xs text-indigo-900">
            <span>
              Pending verification for: <strong>{user.pendingEmailChange}</strong>
            </span>
            <Button
              type="button"
              variant="ghost"
              size="sm"
              loading={cancelEmailMutation.isPending}
              onClick={() => cancelEmailMutation.mutate()}
            >
              Cancel Pending Change
            </Button>
          </div>
        )}
        <form
          onSubmit={(e) => {
            e.preventDefault();
            emailMutation.mutate();
          }}
          className="space-y-4"
        >
          <FormField label="New Email Address">
            <input type="email" required value={newEmail} onChange={(e) => setNewEmail(e.target.value)} className={inputClassName} />
          </FormField>
          <Button type="submit" variant="secondary" loading={emailMutation.isPending}>
            Send Verification to New Email
          </Button>
        </form>
      </Card>
    </div>
  );
}
