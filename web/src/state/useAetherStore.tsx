import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from 'react';
import {
  CATALOG,
  contrastOnAccent,
  hexToRgbTuple,
  type CategoryId,
  type CatalogSetting,
  type GuiTabId,
  type Lang,
  type SceneMode,
} from '../data/types';

export interface HudPlacement {
  x: number;
  y: number;
  scale: number;
}

export interface SimToast {
  id: number;
  title: string;
  body: string;
  color: string;
}

export interface SimWaypoint {
  id: string;
  name: string;
  x: number;
  y: number;
  z: number;
  color: string;
  world: string;
}

export interface SavedSnapshot {
  enabledModules: Record<string, boolean>;
  settingValues: Record<string, Record<string, boolean | number | string>>;
  hudLayout: Record<string, HudPlacement>;
}

const DEFAULT_WAYPOINTS: SimWaypoint[] = [
  { id: 'wp-1', name: 'Base Portal', x: 128, y: 68, z: -240, color: '#7C5CFF', world: 'overworld' },
  { id: 'wp-2', name: 'PvP Arena', x: -84, y: 72, z: 16, color: '#FB7185', world: 'overworld' },
  { id: 'wp-3', name: 'End Gate', x: 1024, y: 54, z: -412, color: '#38BDF8', world: 'overworld' },
];

const DEFAULT_FRIENDS = ['KairoMC', 'LuminaDev', 'VortexPlay'];

function buildDefaultEnabled(): Record<string, boolean> {
  const map: Record<string, boolean> = {};
  for (const m of CATALOG.modules) {
    map[m.id] = m.defaultEnabled;
  }
  return map;
}

function buildDefaultSettings(): Record<string, Record<string, boolean | number | string>> {
  const map: Record<string, Record<string, boolean | number | string>> = {};
  for (const m of CATALOG.modules) {
    const inner: Record<string, boolean | number | string> = {};
    for (const s of m.settings) {
      inner[s.key] = s.defaultValue;
    }
    map[m.id] = inner;
  }
  return map;
}

function buildDefaultHudLayout(): Record<string, HudPlacement> {
  const map: Record<string, HudPlacement> = {};
  for (const w of CATALOG.hudWidgets) {
    map[w.id] = { x: w.x, y: w.y, scale: 1 };
  }
  return map;
}

export function isSettingVisible(
  setting: CatalogSetting,
  modId: string,
  values: Record<string, Record<string, boolean | number | string>>
): boolean {
  if (!setting.visibleIf) return true;
  const expr = setting.visibleIf.trim();
  if (!expr || expr === '(') return true;
  const modDef = CATALOG.modules.find((m) => m.id === modId);
  if (!modDef) return true;

  const evalAtom = (rawAtom: string): boolean => {
    const atom = rawAtom.trim().replace(/^\(\s*\)\s*->\s*/, '').replace(/^\((.*)\)$/, '$1').trim();
    const refMatch = atom.match(/^(!?)(\w+)::isEnabled$/);
    if (refMatch) {
      const targetSetting = modDef.settings.find((s) => s.fieldName === refMatch[2]);
      if (!targetSetting) return true;
      const val = Boolean(values[modId]?.[targetSetting.key] ?? targetSetting.defaultValue);
      return refMatch[1] === '!' ? !val : val;
    }
    const isMatch = atom.match(/^(!?)(\w+)\.is\s*\(\s*"((?:\\.|[^"\\])*)"\s*\)$/);
    if (isMatch) {
      const targetSetting = modDef.settings.find((s) => s.fieldName === isMatch[2]);
      if (!targetSetting) return true;
      const val = String(values[modId]?.[targetSetting.key] ?? targetSetting.defaultValue);
      const eq = val === isMatch[3];
      return isMatch[1] === '!' ? !eq : eq;
    }
    const eqMatch = atom.match(/^(\w+)\.getValue\(\)\.equals\("((?:\\.|[^"\\])*)"\)$/);
    if (eqMatch) {
      const targetSetting = modDef.settings.find((s) => s.fieldName === eqMatch[1]);
      if (!targetSetting) return true;
      return String(values[modId]?.[targetSetting.key] ?? targetSetting.defaultValue) === eqMatch[2];
    }
    return true;
  };

  const body = expr.replace(/^\(\s*\)\s*->\s*/, '').trim();
  return body
    .split('||')
    .some((orPart) => orPart.split('&&').every((andPart) => evalAtom(andPart)));
}

function useAetherStoreImpl() {
  const [lang, setLang] = useState<Lang>('RU');
  const [darkMode, setDarkMode] = useState(true);
  const [themePresetId, setThemePresetId] = useState('obsidian_violet');
  const [accentHex, setAccentHex] = useState('#7C5CFF');
  const [secondaryHex, setSecondaryHex] = useState('#C084FC');
  const [glassMaterialId, setGlassMaterialId] = useState('liquid_glass');
  const [blurRadius, setBlurRadius] = useState(14);
  const [glassOpacity, setGlassOpacity] = useState(0.74);
  const [cornerRadius, setCornerRadius] = useState(14);

  const [enabledModules, setEnabledModules] = useState<Record<string, boolean>>(buildDefaultEnabled);
  const [favoriteModules, setFavoriteModules] = useState<Record<string, boolean>>({
    targethud: true,
    crosshair: true,
    custom_sky: true,
    pearl_predict: true,
    china_hat: true,
    custom_bossbar: true,
  });
  const [settingValues, setSettingValues] = useState<Record<string, Record<string, boolean | number | string>>>(
    buildDefaultSettings
  );
  const [hudLayout, setHudLayout] = useState<Record<string, HudPlacement>>(buildDefaultHudLayout);

  const [guiOpen, setGuiOpen] = useState(true);
  const [guiExpanded, setGuiExpanded] = useState(false);
  const [hudEditMode, setHudEditMode] = useState(false);
  const [hudGridEnabled, setHudGridEnabled] = useState(true);
  const [selectedHudId, setSelectedHudId] = useState<string | null>(null);
  const [activeGuiTab, setActiveGuiTab] = useState<GuiTabId>('modules');
  const [selectedCategory, setSelectedCategory] = useState<'ALL' | 'FAVORITES' | CategoryId>('ALL');
  const [selectedModuleId, setSelectedModuleId] = useState<string | null>(null);
  const [highlightedSettingKey, setHighlightedSettingKey] = useState<string | null>(null);
  const [commandPaletteOpen, setCommandPaletteOpen] = useState(false);

  const [sceneMode, setSceneMode] = useState<SceneMode>('aurora');
  const [simHp, setSimHp] = useState(16.5);
  const [simTargetHp, setSimTargetHp] = useState(13.8);
  const [simCombo, setSimCombo] = useState(4);
  const [simReach, setSimReach] = useState(2.84);
  const [simTotemFlash, setSimTotemFlash] = useState(0);
  const [simMediaPlaying, setSimMediaPlaying] = useState(true);
  const [simZooming, setSimZooming] = useState(false);
  const [simStopwatchRunning, setSimStopwatchRunning] = useState(true);
  const [canvasPaused, setCanvasPaused] = useState(false);

  const [waypoints, setWaypoints] = useState<SimWaypoint[]>(DEFAULT_WAYPOINTS);
  const [friends, setFriends] = useState<string[]>(DEFAULT_FRIENDS);
  const [toasts, setToasts] = useState<SimToast[]>([]);
  const [presetBackup, setPresetBackup] = useState<SavedSnapshot | null>(null);

  // Sync dynamic CSS variables, lang, and theme-color to :root
  useEffect(() => {
    const root = document.documentElement;
    root.dataset.theme = darkMode ? 'dark' : 'light';
    root.dataset.material = glassMaterialId;
    root.lang = lang === 'EN' ? 'en' : 'ru';
    root.style.setProperty('--aether-accent', accentHex);
    root.style.setProperty('--aether-secondary', secondaryHex);
    root.style.setProperty('--aether-accent-rgb', hexToRgbTuple(accentHex));
    root.style.setProperty('--aether-secondary-rgb', hexToRgbTuple(secondaryHex));
    root.style.setProperty('--aether-on-accent', contrastOnAccent(accentHex));
    const matBlur = glassMaterialId === 'oled_dark' ? Math.max(4, blurRadius * 0.45) : blurRadius;
    root.style.setProperty('--aether-blur', `${matBlur}px`);
    root.style.setProperty('--aether-opacity', String(glassOpacity));
    root.style.setProperty('--aether-radius', `${cornerRadius}px`);
    const metaTheme = document.querySelector('meta[name="theme-color"]');
    if (metaTheme) metaTheme.setAttribute('content', darkMode ? '#090b12' : '#eef0f6');
  }, [darkMode, lang, glassMaterialId, accentHex, secondaryHex, blurRadius, glassOpacity, cornerRadius]);

  // Global keyboard shortcuts (Ctrl+K spotlight, RShift ClickGUI toggle, Esc close modal/HUD editor)
  useEffect(() => {
    const onKeyDown = (e: KeyboardEvent) => {
      const target = e.target as HTMLElement | null;
      const inInput = target && (target.tagName === 'INPUT' || target.tagName === 'TEXTAREA' || target.isContentEditable);
      if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === 'k') {
        e.preventDefault();
        setCommandPaletteOpen((v) => !v);
        return;
      }
      if (e.code === 'ShiftRight' && !e.ctrlKey && !e.altKey && !e.metaKey && !inInput && !commandPaletteOpen) {
        e.preventDefault();
        setHudEditMode(false);
        setGuiOpen((v) => !v);
        return;
      }
      if (e.key === 'Escape') {
        if (commandPaletteOpen) {
          setCommandPaletteOpen(false);
        } else if (hudEditMode) {
          setHudEditMode(false);
          setSelectedHudId(null);
        }
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [commandPaletteOpen, hudEditMode]);

  // Totem flash decay
  useEffect(() => {
    if (simTotemFlash <= 0) return;
    const t = window.setTimeout(() => setSimTotemFlash(0), 650);
    return () => window.clearTimeout(t);
  }, [simTotemFlash]);

  const pushToast = useCallback((title: string, body: string, color?: string) => {
    const id = Date.now() + Math.floor(Math.random() * 1000);
    setToasts((prev) => [...prev.slice(-3), { id, title, body, color: color || '#7C5CFF' }]);
    window.setTimeout(() => {
      setToasts((prev) => prev.filter((item) => item.id !== id));
    }, 2800);
  }, []);

  const tr = useCallback((ru: string, en: string) => (lang === 'EN' ? en : ru), [lang]);

  const toggleModule = useCallback(
    (modId: string) => {
      const mod = CATALOG.modules.find((m) => m.id === modId);
      setEnabledModules((prev) => {
        const next = !prev[modId];
        if (mod) {
          pushToast(
            lang === 'EN' ? mod.nameEn : mod.nameRu,
            next ? (lang === 'EN' ? 'Enabled' : 'Включено') : lang === 'EN' ? 'Disabled' : 'Выключено',
            next ? accentHex : '#FB7185'
          );
        }
        return { ...prev, [modId]: next };
      });
    },
    [accentHex, lang, pushToast]
  );

  const toggleFavorite = useCallback((modId: string) => {
    setFavoriteModules((prev) => ({ ...prev, [modId]: !prev[modId] }));
  }, []);

  const getSettingValue = useCallback(
    (modId: string, key: string): boolean | number | string => {
      const cur = settingValues[modId]?.[key];
      if (cur !== undefined) return cur;
      const mod = CATALOG.modules.find((m) => m.id === modId);
      return mod?.settings.find((s) => s.key === key)?.defaultValue ?? false;
    },
    [settingValues]
  );

  const setSettingValue = useCallback(
    (modId: string, key: string, value: boolean | number | string) => {
      setSettingValues((prev) => ({
        ...prev,
        [modId]: {
          ...(prev[modId] || {}),
          [key]: value,
        },
      }));
    },
    []
  );

  const isSettingModified = useCallback(
    (modId: string, setting: CatalogSetting): boolean => {
      const cur = settingValues[modId]?.[setting.key];
      if (cur === undefined) return false;
      if (typeof cur === 'number' && typeof setting.defaultValue === 'number') {
        return Math.abs(cur - setting.defaultValue) > 1e-4;
      }
      return cur !== setting.defaultValue;
    },
    [settingValues]
  );

  const countModifiedSettings = useCallback(
    (modId: string): number => {
      const mod = CATALOG.modules.find((m) => m.id === modId);
      if (!mod) return 0;
      let count = 0;
      for (const s of mod.settings) {
        if (isSettingModified(modId, s)) count++;
      }
      return count;
    },
    [isSettingModified]
  );

  const resetSetting = useCallback(
    (modId: string, key: string) => {
      const mod = CATALOG.modules.find((m) => m.id === modId);
      const setting = mod?.settings.find((s) => s.key === key);
      if (!setting) return;
      setSettingValue(modId, key, setting.defaultValue);
      pushToast(
        lang === 'EN' ? setting.nameEn : setting.nameRu,
        lang === 'EN' ? 'Reset to default' : 'Сброшено по умолчанию',
        '#FBBF24'
      );
    },
    [lang, pushToast, setSettingValue]
  );

  const resetModule = useCallback(
    (modId: string) => {
      const mod = CATALOG.modules.find((m) => m.id === modId);
      if (!mod) return;
      const defaults: Record<string, boolean | number | string> = {};
      for (const s of mod.settings) defaults[s.key] = s.defaultValue;
      setSettingValues((prev) => ({ ...prev, [modId]: defaults }));
      pushToast(
        lang === 'EN' ? mod.nameEn : mod.nameRu,
        lang === 'EN' ? 'All settings reset' : 'Все настройки сброшены',
        '#FBBF24'
      );
    },
    [lang, pushToast]
  );

  const applyThemePreset = useCallback(
    (presetId: string) => {
      const preset = CATALOG.themePresets.find((p) => p.id === presetId);
      if (!preset) return;
      setThemePresetId(preset.id);
      setAccentHex(preset.seedHex);
      setSecondaryHex(preset.secondaryHex);
      setDarkMode(preset.defaultDarkMode);
      pushToast(
        lang === 'EN' ? preset.nameEn : preset.nameRu,
        lang === 'EN' ? 'Theme applied across site & GUI' : 'Палитра применена ко всему интерфейсу',
        preset.seedHex
      );
    },
    [lang, pushToast]
  );

  const applyConfigPreset = useCallback(
    (presetId: string) => {
      const preset = CATALOG.configPresets.find((p) => p.id === presetId);
      if (!preset) return;
      setPresetBackup({
        enabledModules: { ...enabledModules },
        settingValues: JSON.parse(JSON.stringify(settingValues)),
        hudLayout: JSON.parse(JSON.stringify(hudLayout)),
      });
      const nextEnabled: Record<string, boolean> = {};
      for (const m of CATALOG.modules) {
        nextEnabled[m.id] = m.id === 'clickgui' || preset.enabledModuleIds.includes(m.id);
      }
      setEnabledModules(nextEnabled);
      pushToast(
        lang === 'EN' ? preset.nameEn : preset.nameRu,
        lang === 'EN'
          ? `Preset loaded (${preset.enabledModuleIds.length} modules)`
          : `Загружен пресет (${preset.enabledModuleIds.length} модулей)`,
        accentHex
      );
    },
    [accentHex, enabledModules, hudLayout, lang, pushToast, settingValues]
  );

  const undoLastPreset = useCallback(() => {
    if (!presetBackup) return;
    setEnabledModules(presetBackup.enabledModules);
    setSettingValues(presetBackup.settingValues);
    setHudLayout(presetBackup.hudLayout);
    setPresetBackup(null);
    pushToast(
      lang === 'EN' ? 'Undo Preset' : 'Откат пресета',
      lang === 'EN' ? 'Previous setup restored' : 'Предыдущая конфигурация восстановлена',
      '#34D399'
    );
  }, [lang, presetBackup, pushToast]);

  const updateHudWidget = useCallback((hudId: string, patch: Partial<HudPlacement>) => {
    setHudLayout((prev) => ({
      ...prev,
      [hudId]: {
        ...(prev[hudId] || { x: 20, y: 20, scale: 1 }),
        ...patch,
      },
    }));
  }, []);

  const resetHudLayout = useCallback(() => {
    setHudLayout(buildDefaultHudLayout());
    pushToast(
      lang === 'EN' ? 'HUD Layout Reset' : 'HUD сброшен',
      lang === 'EN' ? 'All 23 widgets returned to default spots' : 'Все 23 виджета на исходных позициях',
      '#34D399'
    );
  }, [lang, pushToast]);

  const openModuleInStudio = useCallback((modId: string, settingKey?: string) => {
    setGuiOpen(true);
    setHudEditMode(false);
    setActiveGuiTab('modules');
    setSelectedModuleId(modId);
    if (settingKey) {
      setHighlightedSettingKey(settingKey);
      window.setTimeout(() => setHighlightedSettingKey((cur) => (cur === settingKey ? null : cur)), 2000);
    }
    const studio = document.getElementById('studio');
    studio?.scrollIntoView({ behavior: 'smooth', block: 'center' });
  }, []);

  const triggerHit = useCallback(() => {
    setSimCombo((c) => Math.min(24, c + 1));
    setSimTargetHp((hp) => (hp <= 2.2 ? 20 : Math.max(0.5, Math.round((hp - 2.6) * 10) / 10)));
    setSimReach(Math.round((2.42 + Math.random() * 0.56) * 100) / 100);
  }, []);

  const triggerDamage = useCallback(() => {
    setSimHp((hp) => (hp <= 4.5 ? 20 : Math.max(2, Math.round((hp - 3.8) * 10) / 10)));
    setSimCombo(0);
    pushToast(
      lang === 'EN' ? 'Low Durability Warning' : 'Внимание: прочность',
      lang === 'EN' ? 'Elytra at 14% durability' : 'Элитры на 14% прочности',
      '#FB7185'
    );
  }, [lang, pushToast]);

  const triggerTotem = useCallback(() => {
    setSimTotemFlash(Date.now());
    setSimHp(12);
    pushToast(
      lang === 'EN' ? 'Totem Popped' : 'Тотем сработал',
      lang === 'EN' ? 'TotemEffects + absorption active' : 'Эффект тотема и поглощение активны',
      '#FBBF24'
    );
  }, [lang, pushToast]);

  const exportAetherCode = useCallback(() => {
    const enabled = Object.entries(enabledModules)
      .filter(([, v]) => v)
      .map(([k]) => k);
    const modified: Record<string, Record<string, boolean | number | string>> = {};
    for (const m of CATALOG.modules) {
      for (const s of m.settings) {
        if (isSettingModified(m.id, s)) {
          modified[m.id] = modified[m.id] || {};
          modified[m.id][s.key] = settingValues[m.id][s.key];
        }
      }
    }
    const payload = JSON.stringify({
      v: '1.3.1',
      theme: { preset: themePresetId, accent: accentHex, dark: darkMode, material: glassMaterialId },
      enabled,
      modified,
      hudLayout,
    });
    const bytes = new TextEncoder().encode(payload);
    let bin = '';
    for (let i = 0; i < bytes.length; i++) bin += String.fromCharCode(bytes[i]);
    return 'aether://' + btoa(bin);
  }, [accentHex, darkMode, enabledModules, glassMaterialId, hudLayout, isSettingModified, settingValues, themePresetId]);

  const importAetherCode = useCallback((raw: string): boolean => {
    try {
      const trimmed = raw.trim();
      if (!trimmed.startsWith('aether://')) return false;
      const b64 = trimmed.slice('aether://'.length);
      const bin = atob(b64);
      const bytes = new Uint8Array(bin.length);
      for (let i = 0; i < bin.length; i++) bytes[i] = bin.charCodeAt(i);
      const parsed = JSON.parse(new TextDecoder().decode(bytes)) as {
        theme?: { preset?: string; accent?: string; dark?: boolean; material?: string };
        enabled?: string[];
        modified?: Record<string, Record<string, boolean | number | string>>;
        hudLayout?: Record<string, HudPlacement>;
      };
      if (parsed.theme?.preset) setThemePresetId(parsed.theme.preset);
      if (parsed.theme?.accent) setAccentHex(parsed.theme.accent);
      if (typeof parsed.theme?.dark === 'boolean') setDarkMode(parsed.theme.dark);
      if (parsed.theme?.material) setGlassMaterialId(parsed.theme.material);
      if (Array.isArray(parsed.enabled)) {
        const next: Record<string, boolean> = {};
        for (const m of CATALOG.modules) next[m.id] = parsed.enabled.includes(m.id);
        setEnabledModules(next);
      }
      if (parsed.modified && typeof parsed.modified === 'object') {
        setSettingValues((prev) => {
          const merged = { ...prev };
          for (const [mid, map] of Object.entries(parsed.modified!)) {
            if (merged[mid]) merged[mid] = { ...merged[mid], ...map };
          }
          return merged;
        });
      }
      if (parsed.hudLayout && typeof parsed.hudLayout === 'object') {
        setHudLayout((prev) => ({ ...prev, ...parsed.hudLayout }));
      }
      pushToast('aether://', lang === 'EN' ? 'Config imported!' : 'Конфиг импортирован!', '#34D399');
      return true;
    } catch {
      pushToast('aether://', lang === 'EN' ? 'Invalid config code' : 'Неверный код конфига', '#FB7185');
      return false;
    }
  }, [lang, pushToast]);

  const enabledCount = useMemo(
    () => Object.values(enabledModules).filter(Boolean).length,
    [enabledModules]
  );

  return {
    lang,
    setLang,
    tr,
    darkMode,
    setDarkMode,
    themePresetId,
    accentHex,
    setAccentHex,
    secondaryHex,
    setSecondaryHex,
    glassMaterialId,
    setGlassMaterialId,
    blurRadius,
    setBlurRadius,
    glassOpacity,
    setGlassOpacity,
    cornerRadius,
    setCornerRadius,
    enabledModules,
    enabledCount,
    favoriteModules,
    settingValues,
    hudLayout,
    guiOpen,
    setGuiOpen,
    guiExpanded,
    setGuiExpanded,
    hudEditMode,
    setHudEditMode,
    hudGridEnabled,
    setHudGridEnabled,
    selectedHudId,
    setSelectedHudId,
    activeGuiTab,
    setActiveGuiTab,
    selectedCategory,
    setSelectedCategory,
    selectedModuleId,
    setSelectedModuleId,
    highlightedSettingKey,
    commandPaletteOpen,
    setCommandPaletteOpen,
    sceneMode,
    setSceneMode,
    simHp,
    setSimHp,
    simTargetHp,
    simCombo,
    simReach,
    simTotemFlash,
    simMediaPlaying,
    setSimMediaPlaying,
    simZooming,
    setSimZooming,
    simStopwatchRunning,
    setSimStopwatchRunning,
    canvasPaused,
    setCanvasPaused,
    waypoints,
    setWaypoints,
    friends,
    setFriends,
    toasts,
    pushToast,
    presetBackup,
    toggleModule,
    toggleFavorite,
    getSettingValue,
    setSettingValue,
    isSettingModified,
    countModifiedSettings,
    resetSetting,
    resetModule,
    applyThemePreset,
    applyConfigPreset,
    undoLastPreset,
    updateHudWidget,
    resetHudLayout,
    openModuleInStudio,
    triggerHit,
    triggerDamage,
    triggerTotem,
    exportAetherCode,
    importAetherCode,
  };
}

export type AetherStore = ReturnType<typeof useAetherStoreImpl>;

const AetherStoreContext = createContext<AetherStore | null>(null);

export function AetherStoreProvider({ children }: { children: ReactNode }) {
  const store = useAetherStoreImpl();
  return <AetherStoreContext.Provider value={store}>{children}</AetherStoreContext.Provider>;
}

export function useAetherStore(): AetherStore {
  const ctx = useContext(AetherStoreContext);
  if (!ctx) throw new Error('useAetherStore must be used inside AetherStoreProvider');
  return ctx;
}
