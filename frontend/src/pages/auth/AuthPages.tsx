import React, { useState } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import {
  CheckCircle2,
  KeyRound,
  Lock,
  LogIn,
  Mail,
  Send,
  Shield,
  Sparkles,
  Star,
  Trophy,
  User as UserIcon,
} from 'lucide-react';
import { authApi } from '../../api/endpoints';
import { extractErrorMessage } from '../../api/client';
import { useAuth } from '../../auth/AuthContext';
import { useTheme } from '../../theme/ThemeContext';
import { useToast } from '../../components/ui/ToastContext';
import { SkillCraftLogo } from '../../components/brand/SkillCraftLogo';
import { Button, FormField, inputClassName } from '../../components/ui/Primitives';

function AuthShell({ title, subtitle, children }: { title: string; subtitle: string; children: React.ReactNode }) {
  const { theme } = useTheme();
  const isAdventure = theme === 'adventure';

  return (
    <div className="sc-section-pad relative flex min-h-[calc(100dvh-4rem)] flex-col items-center justify-center gap-6 bg-dark-fantasy">
      <div className="sc-auth-card w-full rounded-3xl border border-white/15 bg-white shadow-2xl md:max-w-[420px]">
        <div className="mb-6 flex flex-col items-center text-center">
          <SkillCraftLogo variant="stacked" size="sm" to="/" />
          <h1 className="mt-4 font-display text-indigo-900">{title}</h1>
          <p className="mt-1 text-sm text-ink-muted">{subtitle}</p>
        </div>
        {children}
      </div>

      {isAdventure && (
        <div className="sc-feature-chips-grid grid w-full grid-cols-1 gap-3 md:max-w-[420px] md:grid-cols-3">
          <div className="sc-feature-chip flex items-center gap-2.5 sm:flex-col sm:items-start sm:gap-1.5">
            <span className="sc-feature-chip-icon flex h-8 w-8 shrink-0 items-center justify-center rounded-lg">
              <Star className="h-4 w-4" />
            </span>
            <div>
              <p className="sc-feature-chip-title">Earn XP</p>
              <p className="sc-feature-chip-caption">Every quest counts</p>
            </div>
          </div>
          <div className="sc-feature-chip flex items-center gap-2.5 sm:flex-col sm:items-start sm:gap-1.5">
            <span className="sc-feature-chip-icon flex h-8 w-8 shrink-0 items-center justify-center rounded-lg">
              <Trophy className="h-4 w-4" />
            </span>
            <div>
              <p className="sc-feature-chip-title">Level Up</p>
              <p className="sc-feature-chip-caption">Climb levels 1–21</p>
            </div>
          </div>
          <div className="sc-feature-chip flex items-center gap-2.5 sm:flex-col sm:items-start sm:gap-1.5">
            <span className="sc-feature-chip-icon flex h-8 w-8 shrink-0 items-center justify-center rounded-lg">
              <Shield className="h-4 w-4" />
            </span>
            <div>
              <p className="sc-feature-chip-title">Final Boss</p>
              <p className="sc-feature-chip-caption">Prove your mastery</p>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}

export function LoginPage() {
  const { login } = useAuth();
  const { theme } = useTheme();
  const isAdventure = theme === 'adventure';
  const { showToast } = useToast();
  const navigate = useNavigate();
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(false);

  const onSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError('');
    setLoading(true);
    try {
      const me = await login(email, password);
      showToast(`Welcome back, ${me.displayName}!`, 'success');
      if (me.role === 'ADMIN') navigate('/admin');
      else if (me.role === 'INSTRUCTOR') {
        navigate(me.instructorApprovalStatus === 'APPROVED' ? '/instructor' : '/instructor/status');
      } else {
        navigate('/student');
      }
    } catch (err) {
      setError(extractErrorMessage(err, 'Invalid email or password.'));
    } finally {
      setLoading(false);
    }
  };

  const fieldInputClass = isAdventure ? `${inputClassName} sc-input-has-icon` : inputClassName;

  return (
    <AuthShell title="Welcome Back" subtitle="Sign in to continue your SkillCraft adventure.">
      <form onSubmit={onSubmit} className="space-y-4">
        {error && (
          <div role="alert" aria-live="polite" className="rounded-xl border border-danger-500/30 bg-danger-100 px-3.5 py-2.5 text-xs font-semibold text-danger-600">
            {error}
          </div>
        )}
        <FormField label="Email Address" icon={isAdventure ? <Mail className="h-[18px] w-[18px]" /> : undefined}>
          <input
            type="email"
            required
            value={email}
            onChange={(e) => setEmail(e.target.value)}
            className={fieldInputClass}
            placeholder="adventurer@example.com"
          />
        </FormField>
        <FormField label="Password" icon={isAdventure ? <Lock className="h-[18px] w-[18px]" /> : undefined}>
          <input
            type="password"
            required
            value={password}
            onChange={(e) => setPassword(e.target.value)}
            className={fieldInputClass}
            placeholder="••••••••"
          />
        </FormField>
        <div className="flex justify-end">
          <Link to="/forgot-password" className="text-xs font-semibold text-violet-600 hover:underline">
            Forgot password?
          </Link>
        </div>
        <Button type="submit" size="lg" className="sc-auth-submit w-full" loading={loading}>
          {isAdventure && !loading && <LogIn className="h-4 w-4" />}
          Sign In
        </Button>
      </form>
      <div className="mt-6 space-y-2 border-t border-surface-border pt-5 text-center text-xs text-ink-muted">
        <p>
          New learner?{' '}
          <Link to="/register" className="font-bold text-violet-600 hover:underline">
            Create Student Account
          </Link>
        </p>
        <p>
          Want to teach?{' '}
          <Link to="/register/instructor" className="font-bold text-purple-800 hover:underline">
            Apply as Instructor
          </Link>
        </p>
      </div>
    </AuthShell>
  );
}

export function RegisterPage({ role }: { role: 'STUDENT' | 'INSTRUCTOR' }) {
  const { theme } = useTheme();
  const isAdventure = theme === 'adventure';
  const { showToast } = useToast();
  const [displayName, setDisplayName] = useState('');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [passwordConfirmation, setPasswordConfirmation] = useState('');
  const [error, setError] = useState('');
  const [done, setDone] = useState(false);
  const [loading, setLoading] = useState(false);

  const onSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError('');
    if (password !== passwordConfirmation) {
      setError('Password confirmation does not match.');
      return;
    }
    setLoading(true);
    try {
      const payload = { displayName, email, password, passwordConfirmation };
      if (role === 'INSTRUCTOR') await authApi.registerInstructor(payload);
      else await authApi.registerStudent(payload);
      setDone(true);
      showToast('Account created! Please check your email to verify.', 'success');
    } catch (err) {
      setError(extractErrorMessage(err));
    } finally {
      setLoading(false);
    }
  };

  if (done) {
    return (
      <AuthShell title="Verify Your Email" subtitle="One quick step before your adventure begins.">
        <div className="space-y-4 text-center">
          <div className="mx-auto flex h-14 w-14 items-center justify-center rounded-2xl bg-violet-100 text-violet-600">
            <Mail className="h-7 w-7" />
          </div>
          <p className="text-sm text-ink-secondary">
            We sent a verification token to <strong>{email}</strong>.
            {role === 'INSTRUCTOR' &&
              ' After verifying your email, an administrator will review your instructor application.'}
          </p>
          <Link to="/verify-email" className="block">
            <Button className="sc-auth-submit w-full">Enter Verification Token</Button>
          </Link>
        </div>
      </AuthShell>
    );
  }

  const fieldInputClass = isAdventure ? `${inputClassName} sc-input-has-icon` : inputClassName;

  return (
    <AuthShell
      title={role === 'INSTRUCTOR' ? 'Become an Instructor' : 'Start Your Adventure'}
      subtitle={
        role === 'INSTRUCTOR'
          ? 'Apply to craft gamified courses on SkillCraft.'
          : 'Create your free SkillCraft learner account.'
      }
    >
      <form onSubmit={onSubmit} className="space-y-4">
        {error && (
          <div role="alert" aria-live="polite" className="rounded-xl border border-danger-500/30 bg-danger-100 px-3.5 py-2.5 text-xs font-semibold text-danger-600">
            {error}
          </div>
        )}
        <FormField label="Full Display Name" icon={isAdventure ? <UserIcon className="h-[18px] w-[18px]" /> : undefined}>
          <input
            type="text"
            required
            maxLength={120}
            value={displayName}
            onChange={(e) => setDisplayName(e.target.value)}
            className={fieldInputClass}
            placeholder="Alex Rivera"
          />
        </FormField>
        <FormField label="Email Address" icon={isAdventure ? <Mail className="h-[18px] w-[18px]" /> : undefined}>
          <input
            type="email"
            required
            value={email}
            onChange={(e) => setEmail(e.target.value)}
            className={fieldInputClass}
            placeholder="alex@example.com"
          />
        </FormField>
        <FormField label="Password" hint="8–72 UTF-8 bytes with uppercase, lowercase, number, and symbol" icon={isAdventure ? <Lock className="h-[18px] w-[18px]" /> : undefined}>
          <input
            type="password"
            required
            minLength={8}
            value={password}
            onChange={(e) => setPassword(e.target.value)}
            className={fieldInputClass}
          />
        </FormField>
        <FormField label="Confirm Password" icon={isAdventure ? <Lock className="h-[18px] w-[18px]" /> : undefined}>
          <input
            type="password"
            required
            minLength={8}
            value={passwordConfirmation}
            onChange={(e) => setPasswordConfirmation(e.target.value)}
            className={fieldInputClass}
          />
        </FormField>
        <Button type="submit" variant={role === 'STUDENT' ? 'gold' : 'primary'} size="lg" className="sc-auth-submit w-full" loading={loading}>
          {isAdventure && !loading && <Sparkles className="h-4 w-4" />}
          {role === 'INSTRUCTOR' ? 'Submit Instructor Application' : 'Create Account'}
        </Button>
      </form>
      <p className="mt-5 text-center text-xs text-ink-muted">
        Already have an account?{' '}
        <Link to="/login" className="font-bold text-violet-600 hover:underline">
          Sign In
        </Link>
      </p>
    </AuthShell>
  );
}

export function VerifyEmailPage() {
  const { theme } = useTheme();
  const isAdventure = theme === 'adventure';
  const { showToast } = useToast();
  const [params] = useSearchParams();
  const [token, setToken] = useState(params.get('token') ?? '');
  const [verified, setVerified] = useState(false);
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(false);
  const [resendOpen, setResendOpen] = useState(false);
  const [resendEmail, setResendEmail] = useState('');
  const [resending, setResending] = useState(false);

  const onSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError('');
    setLoading(true);
    try {
      await authApi.verifyEmail(token.trim());
      setVerified(true);
    } catch (err) {
      setError(extractErrorMessage(err));
    } finally {
      setLoading(false);
    }
  };

  const onResend = async (e: React.FormEvent) => {
    e.preventDefault();
    setResending(true);
    try {
      const res = await authApi.resendVerification(resendEmail.trim());
      showToast(res.message || 'If an unverified account exists, a new verification link has been sent.', 'success');
      setResendOpen(false);
      setResendEmail('');
    } catch (err) {
      showToast(extractErrorMessage(err), 'error');
    } finally {
      setResending(false);
    }
  };

  const fieldInputClass = isAdventure ? `${inputClassName} sc-input-has-icon` : inputClassName;

  return (
    <AuthShell title="Email Verification" subtitle="Paste the verification token from your email.">
      {verified ? (
        <div className="space-y-4 text-center">
          <CheckCircle2 className="mx-auto h-12 w-12 text-success-600" />
          <p className="text-sm font-semibold text-ink-primary">Your email has been verified!</p>
          <Link to="/login" className="block">
            <Button variant="gold" className="sc-auth-submit w-full">Proceed to Sign In</Button>
          </Link>
        </div>
      ) : (
        <div className="space-y-4">
          <form onSubmit={onSubmit} className="space-y-4">
            {error && (
              <div role="alert" aria-live="polite" className="rounded-xl border border-danger-500/30 bg-danger-100 px-3.5 py-2.5 text-xs font-semibold text-danger-600">
                {error}
              </div>
            )}
            <FormField label="Verification Token" icon={isAdventure ? <KeyRound className="h-[18px] w-[18px]" /> : undefined}>
              <input
                type="text"
                required
                value={token}
                onChange={(e) => setToken(e.target.value)}
                className={fieldInputClass}
                placeholder="Paste token..."
              />
            </FormField>
            <Button type="submit" className="sc-auth-submit w-full" loading={loading}>
              {isAdventure && !loading && <CheckCircle2 className="h-4 w-4" />}
              Verify Email
            </Button>
          </form>

          <div className="border-t border-surface-border pt-4 text-center">
            {!resendOpen ? (
              <button
                type="button"
                onClick={() => setResendOpen(true)}
                className="text-xs font-semibold text-violet-600 hover:underline cursor-pointer"
              >
                Didn&apos;t receive a token? Resend verification email
              </button>
            ) : (
              <form onSubmit={onResend} className="space-y-3 text-left">
                <FormField label="Account Email" icon={isAdventure ? <Mail className="h-[18px] w-[18px]" /> : undefined}>
                  <input
                    type="email"
                    required
                    value={resendEmail}
                    onChange={(e) => setResendEmail(e.target.value)}
                    className={fieldInputClass}
                    placeholder="you@example.com"
                  />
                </FormField>
                <div className="flex gap-2">
                  <Button type="button" variant="secondary" size="sm" onClick={() => setResendOpen(false)}>
                    Cancel
                  </Button>
                  <Button type="submit" size="sm" className="flex-1" loading={resending}>
                    Resend Link
                  </Button>
                </div>
              </form>
            )}
          </div>
        </div>
      )}
    </AuthShell>
  );
}

export function ForgotPasswordPage() {
  const { theme } = useTheme();
  const isAdventure = theme === 'adventure';
  const [email, setEmail] = useState('');
  const [sent, setSent] = useState(false);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');

  const onSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError('');
    setLoading(true);
    try {
      await authApi.forgotPassword(email);
      setSent(true);
    } catch (err) {
      setError(extractErrorMessage(err));
    } finally {
      setLoading(false);
    }
  };

  const fieldInputClass = isAdventure ? `${inputClassName} sc-input-has-icon` : inputClassName;

  return (
    <AuthShell title="Password Recovery" subtitle="Request a 1-hour single-use password reset token.">
      {sent ? (
        <div className="space-y-4 text-center">
          <p className="text-sm text-ink-secondary">
            If an eligible account exists for <strong>{email}</strong>, a recovery link has been dispatched.
          </p>
          <Link to="/reset-password" className="block">
            <Button className="sc-auth-submit w-full">Enter Reset Token</Button>
          </Link>
        </div>
      ) : (
        <form onSubmit={onSubmit} className="space-y-4">
          {error && (
            <div role="alert" aria-live="polite" className="rounded-xl border border-danger-500/30 bg-danger-100 px-3.5 py-2.5 text-xs font-semibold text-danger-600">
              {error}
            </div>
          )}
          <FormField label="Account Email" icon={isAdventure ? <Mail className="h-[18px] w-[18px]" /> : undefined}>
            <input
              type="email"
              required
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              className={fieldInputClass}
            />
          </FormField>
          <Button type="submit" className="sc-auth-submit w-full" loading={loading}>
            {isAdventure && !loading && <Send className="h-4 w-4" />}
            Send Reset Link
          </Button>
        </form>
      )}
    </AuthShell>
  );
}

export function ResetPasswordPage() {
  const { user, clearLocalSession } = useAuth();
  const { theme } = useTheme();
  const isAdventure = theme === 'adventure';
  const [params] = useSearchParams();
  const [token, setToken] = useState(params.get('token') ?? '');
  const [newPassword, setNewPassword] = useState('');
  const [confirmNewPassword, setConfirmNewPassword] = useState('');
  const [done, setDone] = useState(false);
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(false);

  const onSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError('');
    if (newPassword !== confirmNewPassword) {
      setError('Password confirmation does not match.');
      return;
    }
    setLoading(true);
    try {
      await authApi.resetPassword({
        token: token.trim(),
        newPassword,
        newPasswordConfirmation: confirmNewPassword,
      });
      if (user) {
        clearLocalSession(true);
      }
      setDone(true);
    } catch (err) {
      setError(extractErrorMessage(err));
    } finally {
      setLoading(false);
    }
  };

  const fieldInputClass = isAdventure ? `${inputClassName} sc-input-has-icon` : inputClassName;

  return (
    <AuthShell title="Reset Password" subtitle="Choose a strong new password for your account.">
      {done ? (
        <div className="space-y-4 text-center">
          <CheckCircle2 className="mx-auto h-12 w-12 text-success-600" />
          <p className="text-sm font-semibold text-ink-primary">Password updated! All prior sessions were revoked.</p>
          <Link to="/login" className="block">
            <Button variant="gold" className="sc-auth-submit w-full">Sign In Now</Button>
          </Link>
        </div>
      ) : (
        <form onSubmit={onSubmit} className="space-y-4">
          {error && (
            <div role="alert" aria-live="polite" className="rounded-xl border border-danger-500/30 bg-danger-100 px-3.5 py-2.5 text-xs font-semibold text-danger-600">
              {error}
            </div>
          )}
          <FormField label="Reset Token" icon={isAdventure ? <KeyRound className="h-[18px] w-[18px]" /> : undefined}>
            <input type="text" required value={token} onChange={(e) => setToken(e.target.value)} className={fieldInputClass} />
          </FormField>
          <FormField label="New Password" hint="8–72 UTF-8 bytes with uppercase, lowercase, number, and symbol" icon={isAdventure ? <Lock className="h-[18px] w-[18px]" /> : undefined}>
            <input type="password" required minLength={8} value={newPassword} onChange={(e) => setNewPassword(e.target.value)} className={fieldInputClass} />
          </FormField>
          <FormField label="Confirm New Password" icon={isAdventure ? <Lock className="h-[18px] w-[18px]" /> : undefined}>
            <input type="password" required minLength={8} value={confirmNewPassword} onChange={(e) => setConfirmNewPassword(e.target.value)} className={fieldInputClass} />
          </FormField>
          <Button type="submit" className="sc-auth-submit w-full" loading={loading}>
            {isAdventure && !loading && <KeyRound className="h-4 w-4" />}
            Update Password
          </Button>
        </form>
      )}
    </AuthShell>
  );
}

export function VerifyEmailChangePage() {
  const { user, refreshProfile } = useAuth();
  const { theme } = useTheme();
  const isAdventure = theme === 'adventure';
  const [params] = useSearchParams();
  const [token, setToken] = useState(params.get('token') ?? '');
  const [verified, setVerified] = useState(false);
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(false);

  const onSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError('');
    setLoading(true);
    try {
      await authApi.verifyEmailChange(token.trim());
      if (user) {
        await refreshProfile();
      }
      setVerified(true);
    } catch (err) {
      setError(extractErrorMessage(err));
    } finally {
      setLoading(false);
    }
  };

  const fieldInputClass = isAdventure ? `${inputClassName} sc-input-has-icon` : inputClassName;

  return (
    <AuthShell title="Confirm Email Change" subtitle="Verify your new email address using the single-use token.">
      {verified ? (
        <div className="space-y-4 text-center">
          <CheckCircle2 className="mx-auto h-12 w-12 text-success-600" />
          <p className="text-sm font-semibold text-ink-primary">Your email address has been updated and verified!</p>
          <Link to={user ? '/' : '/login'} className="block">
            <Button variant="gold" className="sc-auth-submit w-full">
              {user ? 'Return to SkillCraft' : 'Proceed to Sign In'}
            </Button>
          </Link>
        </div>
      ) : (
        <form onSubmit={onSubmit} className="space-y-4">
          {error && (
            <div role="alert" className="rounded-xl border border-danger-500/30 bg-danger-100 px-3.5 py-2.5 text-xs font-semibold text-danger-600">
              {error}
            </div>
          )}
          <FormField label="Verification Token" icon={isAdventure ? <KeyRound className="h-[18px] w-[18px]" /> : undefined}>
            <input
              type="text"
              required
              value={token}
              onChange={(e) => setToken(e.target.value)}
              className={fieldInputClass}
              placeholder="Paste email change token..."
            />
          </FormField>
          <Button type="submit" className="sc-auth-submit w-full" loading={loading}>
            {isAdventure && !loading && <CheckCircle2 className="h-4 w-4" />}
            Confirm New Email
          </Button>
        </form>
      )}
    </AuthShell>
  );
}
