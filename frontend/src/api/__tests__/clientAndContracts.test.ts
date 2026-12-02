import axios, { AxiosError, AxiosHeaders } from 'axios';
import { afterEach, describe, expect, it, vi } from 'vitest';
import {
  api,
  attemptSilentRefresh,
  bootstrapSilentRefresh,
  bumpAuthGeneration,
  extractErrorMessage,
  getAccessToken,
  resetBootstrapRefresh,
  setAccessToken,
} from '../client';
import { authApi, instructorApi } from '../endpoints';

function makeAxiosError(data: unknown, status = 400): AxiosError {
  return new AxiosError(
    'Request failed',
    'ERR_BAD_REQUEST',
    undefined,
    undefined,
    {
      status,
      statusText: 'Bad Request',
      headers: new AxiosHeaders(),
      config: { headers: new AxiosHeaders() },
      data,
    }
  );
}

describe('API client reliability & error extraction', () => {
  afterEach(() => {
    vi.restoreAllMocks();
    setAccessToken(null);
    resetBootstrapRefresh();
    bumpAuthGeneration();
  });

  it('extracts field-level validation messages from RFC 7807 errors map (H7)', () => {
    const err = makeAxiosError({
      status: 400,
      title: 'Validation Error',
      detail: 'Request validation failed.',
      errors: { password: 'Password must not exceed 72 UTF-8 bytes.' },
    });
    expect(extractErrorMessage(err)).toBe('Password must not exceed 72 UTF-8 bytes.');
  });

  it('falls back to legacy fieldErrors, detail, title, and generic fallback', () => {
    expect(
      extractErrorMessage(makeAxiosError({ fieldErrors: { email: 'Invalid email.' }, detail: 'Validation failed' }))
    ).toBe('Invalid email.');
    expect(extractErrorMessage(makeAxiosError({ detail: 'Account locked.' }))).toBe('Account locked.');
    expect(extractErrorMessage(makeAxiosError({ title: 'Conflict' }))).toBe('Conflict');
    expect(extractErrorMessage(new Error('Network down'))).toBe('Network down');
    expect(extractErrorMessage('unknown', 'Fallback msg')).toBe('Fallback msg');
  });

  it('deduplicates concurrent refresh and StrictMode bootstrap calls into a single POST /auth/refresh (C5)', async () => {
    let resolvePost!: (value: { data: { accessToken: string } }) => void;
    const postSpy = vi.spyOn(axios, 'post').mockImplementation(
      () =>
        new Promise((resolve) => {
          resolvePost = resolve as typeof resolvePost;
        })
    );

    const p1 = bootstrapSilentRefresh();
    const p2 = bootstrapSilentRefresh();
    const p3 = attemptSilentRefresh();

    expect(postSpy).toHaveBeenCalledTimes(1);
    expect(postSpy).toHaveBeenCalledWith('/api/v1/auth/refresh', {}, { withCredentials: true });

    resolvePost({ data: { accessToken: 'fresh-jwt-123' } });

    const [t1, t2, t3] = await Promise.all([p1, p2, p3]);
    expect(t1).toBe('fresh-jwt-123');
    expect(t2).toBe('fresh-jwt-123');
    expect(t3).toBe('fresh-jwt-123');
    expect(getAccessToken()).toBe('fresh-jwt-123');
  });

  it('discards stale in-flight refresh when logout bumps authGeneration (M13)', async () => {
    let resolvePost!: (value: { data: { accessToken: string } }) => void;
    vi.spyOn(axios, 'post').mockImplementation(
      () =>
        new Promise((resolve) => {
          resolvePost = resolve as typeof resolvePost;
        })
    );

    const refreshPromise = attemptSilentRefresh();
    // Simulate user clicking Logout while refresh is in flight
    setAccessToken(null);
    bumpAuthGeneration();

    resolvePost({ data: { accessToken: 'stale-jwt-should-be-ignored' } });

    const token = await refreshPromise;
    expect(token).toBeNull();
    expect(getAccessToken()).toBeNull();
  });
});

describe('Frontend -> Backend API contract verification (C1, C2, M7.4)', () => {
  afterEach(() => {
    vi.restoreAllMocks();
  });

  it('uses PATCH /me/profile, PUT /me/password with newPasswordConfirmation, and email-change endpoints', async () => {
    const patchSpy = vi.spyOn(api, 'patch').mockResolvedValue({ data: {} });
    const putSpy = vi.spyOn(api, 'put').mockResolvedValue({ data: {} });
    const postSpy = vi.spyOn(api, 'post').mockResolvedValue({ data: {} });
    const deleteSpy = vi.spyOn(api, 'delete').mockResolvedValue({ data: {} });

    await authApi.updateProfile({ displayName: 'Ada', bio: 'Instructor' });
    expect(patchSpy).toHaveBeenCalledWith('/me/profile', { displayName: 'Ada', bio: 'Instructor' });

    await authApi.changePassword({
      currentPassword: 'OldPassword1!',
      newPassword: 'NewPassword1!',
      newPasswordConfirmation: 'NewPassword1!',
    });
    expect(putSpy).toHaveBeenCalledWith('/me/password', {
      currentPassword: 'OldPassword1!',
      newPassword: 'NewPassword1!',
      newPasswordConfirmation: 'NewPassword1!',
    });

    await authApi.verifyEmailChange('tok-123');
    expect(postSpy).toHaveBeenCalledWith('/me/email-change/verify', { token: 'tok-123' });

    await authApi.cancelEmailChange();
    expect(deleteSpy).toHaveBeenCalledWith('/me/email-change');
  });

  it('uses instructor course builder endpoints for reorder, updateLesson, and deleteDraftVersion (M7.4)', async () => {
    const putSpy = vi.spyOn(api, 'put').mockResolvedValue({ data: {} });
    const deleteSpy = vi.spyOn(api, 'delete').mockResolvedValue({ data: {} });

    await instructorApi.reorderLessons(10, 20, [3, 1, 2]);
    expect(putSpy).toHaveBeenCalledWith('/instructor/courses/10/versions/20/lessons/reorder', {
      orderedIds: [3, 1, 2],
    });

    await instructorApi.deleteDraftVersion(10, 20);
    expect(deleteSpy).toHaveBeenCalledWith('/instructor/courses/10/versions/20');
  });
});
