import rawCatalog from '../data/aetherCatalog.json';

export type Lang = 'RU' | 'EN';
export type SettingType = 'boolean' | 'number' | 'mode' | 'color' | 'keybind';
export type CategoryId = 'VISUAL' | 'WORLD' | 'PLAYER' | 'HUD' | 'UTILITY' | 'CLIENT';
export type SceneMode = 'dusk' | 'aurora' | 'pvp' | 'end';
export type GuiTabId = 'modules' | 'hud' | 'theme' | 'waypoints' | 'configs' | 'friends' | 'info';

export interface CatalogSetting {
  fieldName: string;
  key: string;
  nameRu: string;
  nameEn: string;
  groupRu: string;
  groupEn: string;
  descRu: string;
  descEn: string;
  visibleIf: string | null;
  type: SettingType;
  defaultValue: boolean | number | string;
  defaultAlpha?: number;
  min?: number;
  max?: number;
  step?: number;
  options?: string[];
  optionsRu?: string[];
  optionsEn?: string[];
}

export interface CatalogModule {
  id: string;
  className: string;
  nameRu: string;
  nameEn: string;
  descRu: string;
  descEn: string;
  category: CategoryId;
  defaultEnabled: boolean;
  whereRu: string;
  whereEn: string;
  whenRu: string;
  whenEn: string;
  settings: CatalogSetting[];
}

export interface HudWidgetDef {
  id: string;
  nameRu: string;
  nameEn: string;
  toggleField: string;
  moduleToggle?: string;
  scaleField: string;
  x: number;
  y: number;
  w: number;
  h: number;
  descRu: string;
  descEn: string;
  category: string;
}

export interface ThemePresetDef {
  enumName: string;
  id: string;
  nameEn: string;
  nameRu: string;
  seedHex: string;
  secondaryHex: string;
  defaultDarkMode: boolean;
}

export interface GlassMaterialDef {
  enumName: string;
  id: string;
  nameEn: string;
  nameRu: string;
  opacityBias: number;
  blurWeight: number;
}

export interface ConfigPresetDef {
  enumName: string;
  id: string;
  nameRu: string;
  nameEn: string;
  descRu: string;
  descEn: string;
  moduleCountHint: number;
  enabledModuleIds: string[];
}

export interface DownloadDef {
  id: string;
  name: string;
  platform: string;
  descRu: string;
  descEn: string;
  size: string;
  url: string;
}

export interface AetherCatalog {
  meta: {
    version: string;
    minecraft: string;
    loader: string;
    moduleCount: number;
    settingCount: number;
    hudWidgetCount: number;
    hookedClasses: number;
    compatibleMods: string;
    generatedAt: string;
    downloads: DownloadDef[];
    compatibleModList: string[];
  };
  categories: { id: CategoryId; nameRu: string; nameEn: string }[];
  themePresets: ThemePresetDef[];
  glassMaterials: GlassMaterialDef[];
  configPresets: ConfigPresetDef[];
  hudWidgets: HudWidgetDef[];
  chatCommands: { cmd: string; ru: string; en: string }[];
  modules: CatalogModule[];
}

export const CATALOG = rawCatalog as unknown as AetherCatalog;

export function getModuleById(id: string): CatalogModule | undefined {
  return CATALOG.modules.find((m) => m.id === id);
}

export function hexToRgbTuple(hex: string): string {
  const clean = hex.replace('#', '');
  const full = clean.length === 3 ? clean.split('').map((c) => c + c).join('') : clean.padEnd(6, '0').slice(0, 6);
  const r = parseInt(full.slice(0, 2), 16) || 124;
  const g = parseInt(full.slice(2, 4), 16) || 92;
  const b = parseInt(full.slice(4, 6), 16) || 255;
  return `${r}, ${g}, ${b}`;
}

export function contrastOnAccent(hex: string): string {
  const clean = hex.replace('#', '').padEnd(6, '0').slice(0, 6);
  const toLinear = (v: number) => (v <= 0.03928 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4));
  const r = toLinear(parseInt(clean.slice(0, 2), 16) / 255);
  const g = toLinear(parseInt(clean.slice(2, 4), 16) / 255);
  const b = toLinear(parseInt(clean.slice(4, 6), 16) / 255);
  const lum = 0.2126 * r + 0.7152 * g + 0.0722 * b;
  return lum > 0.179 ? '#0d1017' : '#ffffff';
}

export function settingDisplayOption(setting: CatalogSetting, rawValue: string, lang: Lang): string {
  if (!setting.options) return rawValue;
  const idx = setting.options.indexOf(rawValue);
  if (idx === -1) return rawValue;
  return (lang === 'EN' ? setting.optionsEn?.[idx] : setting.optionsRu?.[idx]) || rawValue;
}
