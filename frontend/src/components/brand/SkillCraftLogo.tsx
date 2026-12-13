import { Link } from 'react-router-dom';
import { useTheme } from '../../theme/ThemeContext';

interface SkillCraftLogoProps {
  variant?: 'horizontal' | 'stacked' | 'mark';
  size?: 'sm' | 'md' | 'lg';
  to?: string;
}

export function SkillCraftLogo({ variant = 'horizontal', size = 'md', to = '/' }: SkillCraftLogoProps) {
  const { theme } = useTheme();
  const isAdventure = theme === 'adventure';

  const content =
    variant === 'stacked' ? (
      isAdventure ? (
        <span className="inline-flex flex-col items-center gap-2.5 select-none">
          <img
            src="/assets/skillcraft-logo-mark.png"
            alt=""
            aria-hidden="true"
            className={size === 'lg' ? 'h-16 w-16 object-contain drop-shadow-md' : size === 'sm' ? 'h-12 w-12 object-contain drop-shadow-sm' : 'h-14 w-14 object-contain drop-shadow-sm'}
          />
          <span className="sc-brand-wordmark text-[var(--bg-deep)]">
            SKILLCRAFT
          </span>
        </span>
      ) : (
        <img
          src="/assets/skillcraft-logo-full.png"
          alt="SkillCraft"
          className={size === 'lg' ? 'h-32 w-auto object-contain' : size === 'sm' ? 'h-16 w-auto object-contain' : 'h-24 w-auto object-contain'}
        />
      )
    ) : variant === 'mark' ? (
      <img
        src="/assets/skillcraft-logo-mark.png"
        alt="SkillCraft"
        className={size === 'lg' ? 'h-12 w-12 object-contain' : 'h-9 w-9 object-contain'}
      />
    ) : (
      <span className="inline-flex items-center gap-1.5 sm:gap-2.5 select-none">
        <img
          src="/assets/skillcraft-logo-mark.png"
          alt=""
          aria-hidden="true"
          className={size === 'lg' ? 'h-11 w-11 object-contain drop-shadow-md' : size === 'sm' ? 'h-7 w-7 object-contain' : 'h-7 w-7 sm:h-9 sm:w-9 object-contain drop-shadow-sm'}
        />
        {isAdventure ? (
          <span className="sc-brand-wordmark text-white">
            SKILLCRAFT
          </span>
        ) : (
          <img
            src="/assets/skillcraft-wordmark.png"
            alt="SkillCraft"
            className={size === 'lg' ? 'h-7 w-auto object-contain' : size === 'sm' ? 'h-5 w-auto object-contain' : 'h-5 sm:h-6 w-auto object-contain'}
          />
        )}
      </span>
    );

  if (!to) return content;
  return (
    <Link to={to} className="inline-flex items-center focus:outline-none focus-visible:ring-2 focus-visible:ring-violet-400 rounded-xl">
      {content}
    </Link>
  );
}
