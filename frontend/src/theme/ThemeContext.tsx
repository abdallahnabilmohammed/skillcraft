import React, { createContext, useCallback, useContext, useEffect, useState } from 'react';

export type SkillCraftTheme = 'classic' | 'adventure';

const STORAGE_KEY = 'skillcraft-theme';

interface ThemeContextValue {
  theme: SkillCraftTheme;
  setTheme: (next: SkillCraftTheme) => void;
  toggleTheme: () => void;
}

const ThemeContext = createContext<ThemeContextValue | null>(null);

function readInitialTheme(): SkillCraftTheme {
  if (typeof window === 'undefined') return 'classic';
  try {
    const saved = window.localStorage.getItem(STORAGE_KEY);
    if (saved === 'adventure' || saved === 'classic') {
      return saved;
    }
  } catch {
    // Ignore storage access errors
  }
  return 'classic';
}

export function ThemeProvider({ children }: { children: React.ReactNode }) {
  const [theme, setThemeState] = useState<SkillCraftTheme>(readInitialTheme);

  useEffect(() => {
    document.documentElement.dataset.theme = theme;
    try {
      window.localStorage.setItem(STORAGE_KEY, theme);
    } catch {
      // Ignore storage access errors
    }
  }, [theme]);

  const setTheme = useCallback((next: SkillCraftTheme) => {
    setThemeState(next);
  }, []);

  const toggleTheme = useCallback(() => {
    setThemeState((prev) => (prev === 'classic' ? 'adventure' : 'classic'));
  }, []);

  return (
    <ThemeContext.Provider value={{ theme, setTheme, toggleTheme }}>
      {children}
    </ThemeContext.Provider>
  );
}

export function useTheme() {
  const ctx = useContext(ThemeContext);
  if (!ctx) {
    throw new Error('useTheme must be used within ThemeProvider');
  }
  return ctx;
}
