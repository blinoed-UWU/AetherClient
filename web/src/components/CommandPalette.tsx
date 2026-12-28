import { useEffect, useMemo, useRef, useState } from 'react';
import {
  LayoutGrid,
  Palette,
  Search,
  Settings2,
  Sliders,
  Sparkles,
  X,
} from 'lucide-react';
import { CATALOG, type CatalogSetting } from '../data/types';
import { useAetherStore } from '../state/useAetherStore';

interface PaletteItem {
  id: string;
  group: string;
  title: string;
  subtitle: string;
  badge: string;
  action: () => void;
}

export function CommandPalette() {
  const {
    commandPaletteOpen,
    setCommandPaletteOpen,
    lang,
    tr,
    darkMode,
    setDarkMode,
    setLang,
    setGuiOpen,
    setHudEditMode,
    setActiveGuiTab,
    openModuleInStudio,
    applyConfigPreset,
    resetHudLayout,
    enabledModules,
  } = useAetherStore();

  const [query, setQuery] = useState('');
  const [selectedIndex, setSelectedIndex] = useState(0);
  const inputRef = useRef<HTMLInputElement | null>(null);
  const prevFocusRef = useRef<HTMLElement | null>(null);
  const listRef = useRef<HTMLDivElement | null>(null);

  useEffect(() => {
    if (commandPaletteOpen) {
      prevFocusRef.current = document.activeElement as HTMLElement | null;
      document.body.style.overflow = 'hidden';
      setQuery('');
      setSelectedIndex(0);
      requestAnimationFrame(() => inputRef.current?.focus());
      return () => {
        document.body.style.overflow = '';
        prevFocusRef.current?.focus?.();
      };
    }
  }, [commandPaletteOpen]);

  useEffect(() => {
    if (!commandPaletteOpen || !listRef.current) return;
    const activeEl = listRef.current.querySelector(`[data-idx="${selectedIndex}"]`) as HTMLElement | null;
    activeEl?.scrollIntoView({ block: 'nearest' });
  }, [commandPaletteOpen, selectedIndex]);

  const items = useMemo<PaletteItem[]>(() => {
    const q = query.trim().toLowerCase();
    const results: PaletteItem[] = [];

    // Quick actions
    const actions: PaletteItem[] = [
      {
        id: 'act-hud',
        group: tr('Действия', 'Actions'),
        title: tr('Открыть редактор HUD (Drag & Drop)', 'Open HUD Editor (Drag & Drop)'),
        subtitle: tr('Перетаскивание 23 виджетов, сетка и инспектор', 'Drag 23 widgets, grid guides & inspector'),
        badge: 'HUD',
        action: () => {
          setGuiOpen(false);
          setHudEditMode(true);
          document.getElementById('studio')?.scrollIntoView({ behavior: 'smooth', block: 'center' });
        },
      },
      {
        id: 'act-theme',
        group: tr('Действия', 'Actions'),
        title: tr('Галерея тем и материалов стекла', 'Theme Gallery & Glass Materials'),
        subtitle: tr('6 палитр · Liquid Glass / Frosted Matte / OLED Dark', '6 palettes · Liquid Glass / Frosted Matte / OLED Dark'),
        badge: 'Theme',
        action: () => {
          setGuiOpen(true);
          setHudEditMode(false);
          setActiveGuiTab('theme');
          document.getElementById('studio')?.scrollIntoView({ behavior: 'smooth', block: 'center' });
        },
      },
      {
        id: 'act-dark',
        group: tr('Действия', 'Actions'),
        title: darkMode ? tr('Включить светлую тему', 'Switch to Light Mode') : tr('Включить тёмную тему', 'Switch to Dark Mode'),
        subtitle: tr('Синхронно обновляет сайт, ClickGUI и лаунчер', 'Syncs website, ClickGUI & launcher instantly'),
        badge: 'UI',
        action: () => setDarkMode(!darkMode),
      },
      {
        id: 'act-lang',
        group: tr('Действия', 'Actions'),
        title: tr('Switch language to English', 'Переключить язык на Русский'),
        subtitle: tr('Локализация всех модулей, настроек и команд', 'Localizes every module, setting & command'),
        badge: 'I18N',
        action: () => setLang(lang === 'RU' ? 'EN' : 'RU'),
      },
      {
        id: 'act-reset-hud',
        group: tr('Действия', 'Actions'),
        title: tr('Сбросить позиции всех HUD-виджетов', 'Reset all HUD widget positions'),
        subtitle: tr('Вернуть все 23 виджета по умолчанию', 'Restore default coordinates for 23 widgets'),
        badge: 'Reset',
        action: resetHudLayout,
      },
    ];

    for (const a of actions) {
      if (!q || a.title.toLowerCase().includes(q) || a.subtitle.toLowerCase().includes(q)) {
        results.push(a);
      }
    }

    // Presets
    for (const p of CATALOG.configPresets) {
      const title = lang === 'EN' ? p.nameEn : p.nameRu;
      const desc = lang === 'EN' ? p.descEn : p.descRu;
      if (!q || title.toLowerCase().includes(q) || desc.toLowerCase().includes(q) || 'preset'.includes(q)) {
        results.push({
          id: `preset-${p.id}`,
          group: tr('Пресеты', 'Presets'),
          title,
          subtitle: desc,
          badge: `${p.enabledModuleIds.length} mods`,
          action: () => applyConfigPreset(p.id),
        });
      }
    }

    // Modules (77)
    for (const m of CATALOG.modules) {
      const title = lang === 'EN' ? m.nameEn : m.nameRu;
      const alt = lang === 'EN' ? m.nameRu : m.nameEn;
      const desc = lang === 'EN' ? m.descEn : m.descRu;
      const hay = `${title} ${alt} ${m.id} ${m.category} ${desc}`.toLowerCase();
      if (!q || hay.includes(q)) {
        results.push({
          id: `mod-${m.id}`,
          group: tr('Модули', 'Modules'),
          title,
          subtitle: desc,
          badge: enabledModules[m.id] ? 'ON' : m.category,
          action: () => openModuleInStudio(m.id),
        });
      }
    }

    // Settings (854) when searching
    if (q.length >= 2) {
      let sAdded = 0;
      for (const m of CATALOG.modules) {
        for (const s of m.settings as CatalogSetting[]) {
          const sTitle = lang === 'EN' ? s.nameEn : s.nameRu;
          const mTitle = lang === 'EN' ? m.nameEn : m.nameRu;
          const hay = `${sTitle} ${s.nameEn} ${s.nameRu} ${s.key} ${s.descRu} ${s.descEn}`.toLowerCase();
          if (hay.includes(q)) {
            results.push({
              id: `set-${m.id}-${s.key}`,
              group: tr('Настройки', 'Settings'),
              title: `${mTitle} → ${sTitle}`,
              subtitle: (lang === 'EN' ? s.descEn : s.descRu) || `${s.type.toUpperCase()} · ${lang === 'EN' ? s.groupEn : s.groupRu}`,
              badge: s.type,
              action: () => openModuleInStudio(m.id, s.key),
            });
            sAdded++;
            if (sAdded >= 18) break;
          }
        }
        if (sAdded >= 18) break;
      }
    }

    return results.slice(0, 40);
  }, [applyConfigPreset, darkMode, enabledModules, lang, openModuleInStudio, query, resetHudLayout, setActiveGuiTab, setDarkMode, setGuiOpen, setHudEditMode, setLang, tr]);

  useEffect(() => {
    setSelectedIndex(0);
  }, [query]);

  if (!commandPaletteOpen) return null;

  const runSelected = (idx: number) => {
    const item = items[idx];
    if (!item) return;
    setCommandPaletteOpen(false);
    item.action();
  };

  return (
    <div
      className="fixed inset-0 z-50 flex items-start justify-center pt-[12vh] px-4 bg-black/55 backdrop-blur-sm"
      onMouseDown={(e) => {
        if (e.target === e.currentTarget) setCommandPaletteOpen(false);
      }}
      role="dialog"
      aria-modal="true"
      aria-label={tr('Командная палитра AetherClient', 'AetherClient Command Palette')}
    >
      <div className="w-full max-w-2xl glass-panel rounded-2xl overflow-hidden border border-[var(--border-strong)]">
        <div className="flex items-center gap-3 px-4 py-3.5 border-b border-[var(--border-subtle)]">
          <Search className="w-4 h-4 text-[var(--aether-accent)] shrink-0" />
          <input
            ref={inputRef}
            type="text"
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            onKeyDown={(e) => {
              if (e.key === 'ArrowDown') {
                e.preventDefault();
                setSelectedIndex((i) => Math.min(items.length - 1, i + 1));
              } else if (e.key === 'ArrowUp') {
                e.preventDefault();
                setSelectedIndex((i) => Math.max(0, i - 1));
              } else if (e.key === 'Enter') {
                e.preventDefault();
                runSelected(selectedIndex);
              }
            }}
            placeholder={tr('Поиск по 77 модулям, 854 настройкам, HUD и пресетам…', 'Search 77 modules, 854 settings, HUD & presets…')}
            spellCheck={false}
            autoComplete="off"
            aria-controls="aether-palette-list"
            aria-activedescendant={items[selectedIndex] ? `palette-opt-${items[selectedIndex].id}` : undefined}
            className="w-full bg-transparent text-sm text-[var(--fg-primary)] placeholder:text-[var(--fg-muted)] outline-none"
          />
          <button
            type="button"
            onClick={() => setCommandPaletteOpen(false)}
            aria-label={tr('Закрыть поиск', 'Close search')}
            className="aether-btn p-1 rounded-md text-[var(--fg-muted)] hover:text-[var(--fg-primary)] hover:bg-[var(--bg-control)] cursor-pointer"
          >
            <X className="w-4 h-4" />
          </button>
        </div>

        <div
          id="aether-palette-list"
          ref={listRef}
          role="listbox"
          aria-label={tr('Результаты поиска', 'Search results')}
          className="max-h-[55vh] overflow-y-auto aether-scroll p-2 space-y-1"
        >
          {items.length === 0 ? (
            <div className="py-10 text-center text-sm text-[var(--fg-muted)]">
              {tr('Ничего не найдено по запросу', 'No matching modules or settings')}
            </div>
          ) : (
            items.map((item, idx) => {
              const active = idx === selectedIndex;
              const Icon =
                item.group === tr('Настройки', 'Settings')
                  ? Sliders
                  : item.group === tr('Пресеты', 'Presets')
                    ? Sparkles
                    : item.id === 'act-hud'
                      ? LayoutGrid
                      : item.id === 'act-theme'
                        ? Palette
                        : Settings2;
              return (
                <button
                  key={item.id}
                  id={`palette-opt-${item.id}`}
                  data-idx={idx}
                  role="option"
                  aria-selected={active}
                  type="button"
                  onMouseEnter={() => setSelectedIndex(idx)}
                  onClick={() => runSelected(idx)}
                  className="w-full text-left flex items-center gap-3 px-3 py-2.5 rounded-xl cursor-pointer transition-colors"
                  style={{
                    background: active ? 'rgba(var(--aether-accent-rgb), 0.16)' : 'transparent',
                    border: active ? '1px solid rgba(var(--aether-accent-rgb), 0.36)' : '1px solid transparent',
                  }}
                >
                  <div className="w-7 h-7 rounded-lg flex items-center justify-center bg-[var(--bg-control)] shrink-0">
                    <Icon className="w-3.5 h-3.5 text-[var(--aether-accent)]" />
                  </div>
                  <div className="min-w-0 flex-1">
                    <div className="text-[13px] font-semibold text-[var(--fg-primary)] truncate">{item.title}</div>
                    <div className="text-[11.5px] text-[var(--fg-secondary)] truncate">{item.subtitle}</div>
                  </div>
                  <span className="font-mono-num text-[10px] px-2 py-0.5 rounded-full bg-[var(--bg-control)] text-[var(--fg-secondary)] shrink-0">
                    {item.badge}
                  </span>
                </button>
              );
            })
          )}
        </div>

        <div className="px-4 py-2 border-t border-[var(--border-subtle)] flex items-center justify-between text-[11px] text-[var(--fg-muted)]">
          <span>↑/↓ {tr('выбор', 'navigate')} · Enter {tr('открыть в ClickGUI', 'open in ClickGUI')}</span>
          <span>Esc {tr('закрыть', 'close')}</span>
        </div>
      </div>
    </div>
  );
}
