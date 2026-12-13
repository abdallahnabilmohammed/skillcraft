import { Moon, Sun } from 'lucide-react';
import { useTheme } from '../../theme/ThemeContext';

interface ThemeToggleProps {
  /** Use "dark" when rendered inside an always-dark navbar (PublicLayout header). */
  surface?: 'dark' | 'auto';
  className?: string;
}

/**
 * Day/Night pill switcher between the original Classic theme (Sun)
 * and the Learning Adventure theme (Moon).
 */
export function ThemeToggle({ surface = 'auto', className = '' }: ThemeToggleProps) {
  const { theme, setTheme } = useTheme();
  const isAdventure = theme === 'adventure';

  const trackClass =
    surface === 'dark'
      ? 'sc-theme-toggle sc-theme-toggle-dark inline-flex items-center gap-0.5 rounded-full border border-white/20 bg-white/10 p-0.5 backdrop-blur-md md:gap-1 md:p-1'
      : 'sc-theme-toggle inline-flex items-center gap-0.5 rounded-full border border-surface-border-strong bg-surface-subtle p-0.5 md:gap-1 md:p-1';

  return (
    <div
      role="group"
      aria-label="Switch theme"
      title={isAdventure ? 'Theme: Learning Adventure (click Sun for Classic)' : 'Theme: Classic (click Moon for Learning Adventure)'}
      className={`${trackClass} ${className}`}
    >
      <button
        type="button"
        onClick={() => setTheme('classic')}
        aria-label="Classic theme"
        aria-pressed={!isAdventure}
        className={`sc-theme-toggle-btn inline-flex h-11 w-11 items-center justify-center rounded-full transition-all duration-200 cursor-pointer md:h-7 md:w-7 ${
          !isAdventure
            ? 'sc-theme-toggle-active bg-white text-indigo-950 shadow-sm ring-2 ring-[#4877E1] shadow-[0_0_12px_rgba(72,119,225,0.65)]'
            : surface === 'dark'
            ? 'text-white/70 hover:text-white'
            : 'text-ink-muted hover:text-ink-primary'
        }`}
      >
        <Sun className="h-4 w-4 md:h-3.5 md:w-3.5" />
      </button>
      <button
        type="button"
        onClick={() => setTheme('adventure')}
        aria-label="Learning Adventure theme"
        aria-pressed={isAdventure}
        className={`sc-theme-toggle-btn inline-flex h-11 w-11 items-center justify-center rounded-full transition-all duration-200 cursor-pointer md:h-7 md:w-7 ${
          isAdventure
            ? 'sc-theme-toggle-active bg-[#0A1C42] text-[#FAE58A] ring-2 ring-[#4877E1] shadow-[0_0_14px_rgba(72,119,225,0.85)]'
            : surface === 'dark'
            ? 'text-white/70 hover:text-white'
            : 'text-ink-muted hover:text-ink-primary'
        }`}
      >
        <Moon className="h-4 w-4 md:h-3.5 md:w-3.5" />
      </button>
    </div>
  );
}
