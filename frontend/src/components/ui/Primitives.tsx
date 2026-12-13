import React, { useEffect, useId } from 'react';
import { Link, type LinkProps } from 'react-router-dom';
import { AlertTriangle, Loader2, RefreshCw, X } from 'lucide-react';

type ButtonVariant = 'primary' | 'gold' | 'secondary' | 'ghost' | 'danger' | 'dark-glass';
type ButtonSize = 'sm' | 'md' | 'lg';

const BUTTON_BASE =
  'inline-flex items-center justify-center gap-2 font-semibold rounded-xl transition-all duration-150 cursor-pointer focus:outline-none focus-visible:ring-2 focus-visible:ring-violet-500 focus-visible:ring-offset-2 disabled:opacity-55 disabled:cursor-not-allowed';

const BUTTON_VARIANTS: Record<ButtonVariant, string> = {
  primary: 'sc-btn-primary bg-magic-gradient text-white shadow-sm hover:brightness-108 active:scale-[0.99]',
  gold: 'sc-btn-gold bg-gold-gradient text-indigo-950 font-bold shadow-sm hover:brightness-105 active:scale-[0.99]',
  secondary: 'sc-btn-secondary bg-white text-indigo-900 border border-surface-border-strong hover:bg-violet-50 hover:border-violet-400',
  ghost: 'sc-btn-ghost bg-transparent text-ink-secondary hover:bg-violet-50 hover:text-indigo-900',
  danger: 'sc-btn-danger bg-danger-600 text-white hover:bg-danger-500',
  'dark-glass': 'sc-btn-dark-glass bg-white/12 text-white border border-white/20 hover:bg-white/20 backdrop-blur-md',
};

const BUTTON_SIZES: Record<ButtonSize, string> = {
  sm: 'sc-btn-sm px-3 py-1.5 text-xs',
  md: 'sc-btn-md px-4 py-2.5 text-sm',
  lg: 'sc-btn-lg px-6 py-3 text-base',
};

interface ButtonProps extends React.ButtonHTMLAttributes<HTMLButtonElement> {
  variant?: ButtonVariant;
  size?: ButtonSize;
  loading?: boolean;
}

export function Button({
  variant = 'primary',
  size = 'md',
  loading = false,
  disabled,
  className = '',
  children,
  ...rest
}: ButtonProps) {
  return (
    <button
      disabled={disabled || loading}
      className={`${BUTTON_BASE} ${BUTTON_VARIANTS[variant]} ${BUTTON_SIZES[size]} ${className}`}
      {...rest}
    >
      {loading && <Loader2 className="h-4 w-4 animate-spin" />}
      {children}
    </button>
  );
}

interface LinkButtonProps extends LinkProps {
  variant?: ButtonVariant;
  size?: ButtonSize;
}

export function LinkButton({
  variant = 'primary',
  size = 'md',
  className = '',
  children,
  ...rest
}: LinkButtonProps) {
  return (
    <Link
      className={`${BUTTON_BASE} ${BUTTON_VARIANTS[variant]} ${BUTTON_SIZES[size]} ${className}`}
      {...rest}
    >
      {children}
    </Link>
  );
}

interface CardProps {
  children: React.ReactNode;
  className?: string;
  surface?: 'light' | 'dark' | 'pro';
}

export function Card({ children, className = '', surface = 'light' }: CardProps) {
  const styles =
    surface === 'dark'
      ? 'glass-dark text-white rounded-2xl shadow-lg'
      : surface === 'pro'
      ? 'sc-card bg-surface-card border border-surface-border rounded-2xl shadow-xs'
      : 'sc-card bg-surface-card border border-surface-border rounded-2xl shadow-[var(--shadow-soft)]';
  return <div className={`${styles} ${className}`}>{children}</div>;
}

type BadgeTone = 'violet' | 'gold' | 'electric' | 'success' | 'danger' | 'warning' | 'neutral';

export function Badge({
  children,
  tone = 'violet',
  className = '',
}: {
  children: React.ReactNode;
  tone?: BadgeTone;
  className?: string;
}) {
  const tones: Record<BadgeTone, string> = {
    violet: 'bg-violet-100 text-purple-800 border-violet-400/30',
    gold: 'bg-gold-100 text-warning-600 border-gold-400/50',
    electric: 'bg-electric-100 text-electric-600 border-electric-400/40',
    success: 'bg-success-100 text-success-600 border-success-500/30',
    danger: 'bg-danger-100 text-danger-600 border-danger-500/30',
    warning: 'bg-warning-100 text-warning-600 border-gold-500/30',
    neutral: 'bg-surface-subtle text-ink-secondary border-surface-border',
  };

  return (
    <span
      className={`inline-flex items-center gap-1 rounded-full border px-2.5 py-0.5 text-xs font-semibold ${tones[tone]} ${className}`}
    >
      {children}
    </span>
  );
}

export function Modal({
  open,
  onClose,
  title,
  children,
  dark = false,
  maxWidth = 'max-w-lg',
}: {
  open: boolean;
  onClose: () => void;
  title: string;
  children: React.ReactNode;
  dark?: boolean;
  maxWidth?: string;
}) {
  const titleId = useId();

  useEffect(() => {
    if (!open) return;
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        onClose();
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [open, onClose]);

  if (!open) return null;
  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-indigo-950/70 p-4 backdrop-blur-xs"
      role="dialog"
      aria-modal="true"
      aria-labelledby={titleId}
      onClick={(e) => {
        if (e.target === e.currentTarget) {
          onClose();
        }
      }}
    >
      <div
        className={`relative w-full ${maxWidth} max-h-[90vh] overflow-y-auto rounded-2xl border p-6 shadow-2xl ${
          dark
            ? 'border-violet-400/30 bg-indigo-900 text-white'
            : 'sc-modal-light border-surface-border bg-white text-ink-primary'
        }`}
      >
        <div className="mb-4 flex items-center justify-between gap-4">
          <h2 id={titleId} className={`text-lg font-bold ${dark ? 'font-display text-white' : 'text-ink-primary'}`}>
            {title}
          </h2>
          <button
            type="button"
            onClick={onClose}
            className="inline-flex min-h-[44px] min-w-[44px] items-center justify-center rounded-lg p-1.5 opacity-70 hover:bg-violet-500/15 hover:opacity-100 cursor-pointer md:min-h-0 md:min-w-0"
            aria-label="Close modal"
          >
            <X className="h-5 w-5" />
          </button>
        </div>
        {children}
      </div>
    </div>
  );
}

export function Spinner({ label = 'Loading...' }: { label?: string }) {
  return (
    <div className="flex flex-col items-center justify-center gap-3 py-16 text-ink-muted">
      <Loader2 className="h-8 w-8 animate-spin text-violet-500" />
      <p className="text-sm font-medium">{label}</p>
    </div>
  );
}

export function EmptyState({
  icon,
  title,
  description,
  action,
}: {
  icon: React.ReactNode;
  title: string;
  description: string;
  action?: React.ReactNode;
}) {
  return (
    <div className="sc-empty-state flex flex-col items-center justify-center rounded-2xl border border-dashed border-surface-border-strong bg-white/80 px-6 py-14 text-center">
      <div className="mb-3 flex h-14 w-14 items-center justify-center rounded-2xl bg-violet-100 text-purple-800">
        {icon}
      </div>
      <h3 className="text-base font-bold text-ink-primary">{title}</h3>
      <p className="mt-1 max-w-md text-sm text-ink-muted">{description}</p>
      {action && <div className="mt-5">{action}</div>}
    </div>
  );
}

export function FormField({
  label,
  hint,
  error,
  icon,
  children,
}: {
  label: string;
  hint?: string;
  error?: string;
  icon?: React.ReactNode;
  children: React.ReactNode;
}) {
  return (
    <label className="block space-y-1.5">
      <span className="block text-sm font-semibold text-ink-primary">{label}</span>
      {icon ? (
        <div className="relative">
          <span
            aria-hidden="true"
            className="sc-input-icon pointer-events-none absolute left-3.5 top-1/2 -translate-y-1/2 flex items-center justify-center text-ink-muted"
          >
            {icon}
          </span>
          {children}
        </div>
      ) : (
        children
      )}
      {hint && !error && <span className="block text-xs text-ink-muted">{hint}</span>}
      {error && <span className="block text-xs font-medium text-danger-600">{error}</span>}
    </label>
  );
}

export const inputClassName =
  'w-full rounded-xl border border-surface-border-strong bg-white px-3.5 py-2.5 text-sm text-ink-primary placeholder:text-ink-muted/70 focus:border-violet-500 focus:outline-none focus:ring-2 focus:ring-violet-500/20 transition-colors';

export function QueryErrorState({
  title = 'Unable to load data',
  message,
  onRetry,
  action,
}: {
  title?: string;
  message: string;
  onRetry?: () => void;
  action?: React.ReactNode;
}) {
  return (
    <div
      role="alert"
      className="sc-error-state flex flex-col items-center justify-center rounded-2xl border border-danger-500/35 bg-danger-100/50 px-6 py-12 text-center"
    >
      <div className="mb-3 flex h-12 w-12 items-center justify-center rounded-2xl bg-danger-100 text-danger-600">
        <AlertTriangle className="h-6 w-6" />
      </div>
      <h3 className="text-base font-bold text-ink-primary">{title}</h3>
      <p className="mt-1 max-w-md text-sm text-danger-600">{message}</p>
      <div className="mt-5 flex flex-wrap items-center justify-center gap-2">
        {onRetry && (
          <Button variant="secondary" size="sm" onClick={onRetry}>
            <RefreshCw className="h-4 w-4" /> Try Again
          </Button>
        )}
        {action}
      </div>
    </div>
  );
}

export function Pagination({
  page,
  totalPages,
  onPageChange,
}: {
  page: number;
  totalPages: number;
  onPageChange: (nextPage: number) => void;
}) {
  if (totalPages <= 1) return null;
  return (
    <div className="mt-6 flex items-center justify-center gap-3">
      <Button variant="secondary" size="sm" disabled={page <= 0} onClick={() => onPageChange(page - 1)}>
        Previous
      </Button>
      <span className="font-numeric text-sm font-bold text-ink-secondary">
        Page {page + 1} / {totalPages}
      </span>
      <Button variant="secondary" size="sm" disabled={page + 1 >= totalPages} onClick={() => onPageChange(page + 1)}>
        Next
      </Button>
    </div>
  );
}
