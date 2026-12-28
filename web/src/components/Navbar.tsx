import { Command, Moon, Sun } from 'lucide-react';
import { CATALOG } from '../data/types';
import { useAetherStore } from '../state/useAetherStore';

export function Navbar() {
  const {
    lang,
    setLang,
    tr,
    darkMode,
    setDarkMode,
    themePresetId,
    applyThemePreset,
    setCommandPaletteOpen,
  } = useAetherStore();

  const cycleTheme = () => {
    const idx = CATALOG.themePresets.findIndex((p) => p.id === themePresetId);
    const next = CATALOG.themePresets[(idx + 1) % CATALOG.themePresets.length];
    applyThemePreset(next.id);
  };

  const navLinks = [
    { href: '#studio', label: tr('GUI Студия', 'GUI Studio') },
    { href: '#explorer', label: tr('Модули (77)', 'Modules (77)') },
    { href: '#launcher', label: tr('Лаунчер', 'Launcher') },
    { href: '#download', label: tr('Скачать', 'Download') },
  ];

  return (
    <header className="fixed top-0 inset-x-0 z-40 px-4 pt-3 pointer-events-none">
      <div className="mx-auto max-w-7xl glass-panel rounded-2xl px-3.5 py-2 flex items-center justify-between gap-3 pointer-events-auto">
        <a href="#top" className="flex items-center gap-2.5 shrink-0">
          <img
            src="./aether_logo.png"
            alt="AetherClient"
            width={32}
            height={32}
            className="w-8 h-8 rounded-lg object-cover border border-[var(--border-strong)]"
          />
          <div className="leading-tight" translate="no">
            <span className="font-display text-sm font-semibold tracking-tight block">AetherClient</span>
            <span className="text-[10.5px] font-mono-num text-[var(--fg-muted)] block">v{CATALOG.meta.version} · Fabric 1.21.11</span>
          </div>
        </a>

        <nav className="hidden md:flex items-center gap-1" aria-label={tr('Навигация', 'Navigation')}>
          {navLinks.map((link) => (
            <a
              key={link.href}
              href={link.href}
              className="aether-btn px-3 py-1.5 rounded-lg text-[13px] font-medium text-[var(--fg-secondary)] hover:text-[var(--fg-primary)] hover:bg-[var(--bg-control)]"
            >
              {link.label}
            </a>
          ))}
        </nav>

        <div className="flex items-center gap-1.5">
          <button
            type="button"
            onClick={() => setCommandPaletteOpen(true)}
            className="aether-btn hidden sm:flex items-center gap-2 px-2.5 py-1.5 rounded-lg bg-[var(--bg-control)] border border-[var(--border-subtle)] text-[12px] text-[var(--fg-secondary)] hover:text-[var(--fg-primary)] hover:border-[var(--aether-accent)] cursor-pointer"
            title={tr('Быстрый поиск по всем 77 модулям и 854 настройкам', 'Search all 77 modules & 854 settings')}
          >
            <Command className="w-3.5 h-3.5" />
            <span className="hidden lg:inline">{tr('Поиск...', 'Search...')}</span>
            <kbd className="font-mono-num text-[10px] px-1.5 py-0.5 rounded bg-[var(--bg-canvas)]/60 border border-[var(--border-subtle)]">
              Ctrl+K
            </kbd>
          </button>

          <button
            type="button"
            onClick={cycleTheme}
            aria-label={tr('Сменить фирменную палитру', 'Cycle signature palette')}
            title={tr('Сменить фирменную палитру', 'Cycle signature palette')}
            className="aether-btn w-8 h-8 rounded-lg flex items-center justify-center bg-[var(--bg-control)] border border-[var(--border-subtle)] hover:border-[var(--aether-accent)] cursor-pointer"
          >
            <span
              className="w-3.5 h-3.5 rounded-full"
              style={{
                background: 'linear-gradient(135deg, var(--aether-accent), var(--aether-secondary))',
                boxShadow: '0 0 0 2px rgba(255,255,255,0.2)',
              }}
            />
          </button>

          <button
            type="button"
            onClick={() => setDarkMode(!darkMode)}
            aria-label={tr('Тёмная / светлая тема', 'Toggle dark/light mode')}
            className="aether-btn w-8 h-8 rounded-lg flex items-center justify-center bg-[var(--bg-control)] border border-[var(--border-subtle)] text-[var(--fg-secondary)] hover:text-[var(--fg-primary)] hover:border-[var(--aether-accent)] cursor-pointer"
          >
            {darkMode ? <Sun className="w-4 h-4" /> : <Moon className="w-4 h-4" />}
          </button>

          <button
            type="button"
            onClick={() => setLang(lang === 'RU' ? 'EN' : 'RU')}
            aria-label={tr('Переключить язык интерфейса', 'Switch UI language')}
            className="aether-btn h-8 px-2.5 rounded-lg bg-[var(--bg-control)] border border-[var(--border-subtle)] font-mono-num text-[11.5px] font-semibold text-[var(--fg-primary)] hover:border-[var(--aether-accent)] cursor-pointer"
          >
            {lang}
          </button>
        </div>
      </div>
    </header>
  );
}
