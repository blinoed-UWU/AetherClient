import { useEffect, useMemo, useRef, useState } from 'react';
import {
  ArrowLeft,
  Bookmark,
  ChevronDown,
  ChevronRight,
  Command,
  Copy,
  Info,
  Keyboard,
  LayoutGrid,
  MapPin,
  Maximize2,
  Minimize2,
  Moon,
  Palette,
  Plus,
  RotateCcw,
  Search,
  Settings2,
  Sliders,
  Star,
  Sun,
  Trash2,
  Undo2,
  Users,
  X,
} from 'lucide-react';
import {
  CATALOG,
  settingDisplayOption,
  type CatalogModule,
  type CatalogSetting,
  type GuiTabId,
} from '../data/types';
import { isSettingVisible, useAetherStore } from '../state/useAetherStore';

/* ---------- Color Conversion Helpers for Real HSB + Alpha + HEX Picker ---------- */
function hexToRgb(hex: string): [number, number, number] {
  const c = hex.replace('#', '').padEnd(6, '0').slice(0, 6);
  return [
    parseInt(c.slice(0, 2), 16) || 124,
    parseInt(c.slice(2, 4), 16) || 92,
    parseInt(c.slice(4, 6), 16) || 255,
  ];
}

function rgbToHex(r: number, g: number, b: number): string {
  return (
    '#' +
    [r, g, b]
      .map((v) => Math.max(0, Math.min(255, Math.round(v))).toString(16).padStart(2, '0'))
      .join('')
      .toUpperCase()
  );
}

function rgbToHsv(r: number, g: number, b: number): [number, number, number] {
  r /= 255; g /= 255; b /= 255;
  const max = Math.max(r, g, b);
  const min = Math.min(r, g, b);
  const d = max - min;
  let h = 0;
  if (d !== 0) {
    if (max === r) h = ((g - b) / d + (g < b ? 6 : 0)) / 6;
    else if (max === g) h = ((b - r) / d + 2) / 6;
    else h = ((r - g) / d + 4) / 6;
  }
  return [h * 360, max === 0 ? 0 : d / max, max];
}

function hsvToRgb(h: number, s: number, v: number): [number, number, number] {
  const c = v * s;
  const x = c * (1 - Math.abs(((h / 60) % 2) - 1));
  const m = v - c;
  let r = 0, g = 0, b = 0;
  if (h < 60) { r = c; g = x; }
  else if (h < 120) { r = x; g = c; }
  else if (h < 180) { g = c; b = x; }
  else if (h < 240) { g = x; b = c; }
  else if (h < 300) { r = x; b = c; }
  else { r = c; b = x; }
  return [(r + m) * 255, (g + m) * 255, (b + m) * 255];
}

function ColorPickerPopover({
  value,
  onChange,
  onClose,
}: {
  value: string;
  onChange: (hex: string) => void;
  onClose: () => void;
}) {
  const cleanHex = value.startsWith('#') ? value.slice(0, 7) : '#7C5CFF';
  const [rgb, setRgb] = useState<[number, number, number]>(() => hexToRgb(cleanHex));
  const [alpha, setAlpha] = useState(100);
  const [hexDraft, setHexDraft] = useState(cleanHex.toUpperCase());
  const [hsv, setHsv] = useState<[number, number, number]>(() => rgbToHsv(...hexToRgb(cleanHex)));
  const svRef = useRef<HTMLDivElement | null>(null);

  useEffect(() => {
    const extHex = value.startsWith('#') ? value.slice(0, 7).toUpperCase() : '#7C5CFF';
    if (extHex !== hexDraft && /^#[0-9A-F]{6}$/.test(extHex)) {
      const nr = hexToRgb(extHex);
      setRgb(nr);
      setHsv(rgbToHsv(...nr));
      setHexDraft(extHex);
    }
  }, [value]);

  useEffect(() => {
    const [r, g, b] = rgb;
    const h = rgbToHex(r, g, b);
    setHexDraft(h);
  }, [rgb]);

  const applyHsv = (nextH: number, nextS: number, nextV: number) => {
    setHsv([nextH, nextS, nextV]);
    const nextRgb = hsvToRgb(nextH, nextS, nextV);
    setRgb(nextRgb);
    onChange(rgbToHex(...nextRgb));
  };

  const handleSvPointer = (clientX: number, clientY: number) => {
    const box = svRef.current?.getBoundingClientRect();
    if (!box) return;
    const s = Math.max(0, Math.min(1, (clientX - box.left) / box.width));
    const v = Math.max(0, Math.min(1, 1 - (clientY - box.top) / box.height));
    applyHsv(hsv[0], s, v);
  };

  const swatches = ['#7C5CFF', '#38BDF8', '#F472B6', '#34D399', '#FBBF24', '#FB7185', '#FFFFFF'];

  return (
    <div
      className="mt-2 p-2.5 rounded-xl bg-[var(--bg-elevated)] border border-[var(--border-strong)] shadow-xl space-y-2"
      onClick={(e) => e.stopPropagation()}
    >
      <div
        ref={svRef}
        className="relative h-24 w-full rounded-lg cursor-crosshair overflow-hidden"
        style={{
          background: `linear-gradient(to top, #000, transparent), linear-gradient(to right, #fff, hsl(${hsv[0]}, 100%, 50%))`,
        }}
        onPointerDown={(e) => {
          e.currentTarget.setPointerCapture(e.pointerId);
          handleSvPointer(e.clientX, e.clientY);
        }}
        onPointerMove={(e) => {
          if (e.buttons === 1) handleSvPointer(e.clientX, e.clientY);
        }}
      >
        <span
          className="absolute w-3.5 h-3.5 rounded-full border-2 border-white shadow -translate-x-1/2 -translate-y-1/2 pointer-events-none"
          style={{ left: `${hsv[1] * 100}%`, top: `${(1 - hsv[2]) * 100}%` }}
        />
      </div>

      {/* Hue Slider */}
      <input
        type="range"
        min={0}
        max={359}
        value={Math.round(hsv[0])}
        onChange={(e) => applyHsv(Number(e.target.value), hsv[1], hsv[2])}
        className="w-full h-2.5 rounded-full appearance-none cursor-pointer"
        style={{
          background:
            'linear-gradient(to right, #ff0000, #ffff00, #00ff00, #00ffff, #0000ff, #ff00ff, #ff0000)',
        }}
        aria-label="Hue"
      />

      {/* Alpha Slider */}
      <div className="alpha-checker rounded-full p-0.5">
        <input
          type="range"
          min={10}
          max={100}
          value={alpha}
          onChange={(e) => setAlpha(Number(e.target.value))}
          className="w-full h-2 rounded-full appearance-none cursor-pointer bg-transparent"
          style={{
            background: `linear-gradient(to right, transparent, ${hexDraft})`,
          }}
          aria-label="Alpha"
        />
      </div>

      <div className="flex items-center gap-2">
        <input
          type="text"
          value={hexDraft}
          onChange={(e) => {
            const v = e.target.value;
            setHexDraft(v);
            if (/^#[0-9a-fA-F]{6}$/.test(v)) {
              const nr = hexToRgb(v);
              setRgb(nr);
              setHsv(rgbToHsv(...nr));
              onChange(v.toUpperCase());
            }
          }}
          className="w-24 px-2 py-1 rounded-md bg-[var(--bg-control)] border border-[var(--border-subtle)] font-mono-num text-[11px] outline-none"
        />
        <span className="font-mono-num text-[10.5px] text-[var(--fg-muted)]">{alpha}%</span>
        <button
          type="button"
          onClick={onClose}
          className="ml-auto px-2 py-1 rounded-md bg-[var(--bg-control)] text-[10.5px] font-medium cursor-pointer hover:bg-[var(--bg-card-hover)]"
        >
          OK
        </button>
      </div>

      <div className="flex items-center gap-1.5">
        {swatches.map((sw) => (
          <button
            key={sw}
            type="button"
            onClick={() => {
              const nr = hexToRgb(sw);
              setRgb(nr);
              setHsv(rgbToHsv(...nr));
              onChange(sw);
            }}
            className="w-5 h-5 rounded-full border border-white/25 cursor-pointer"
            style={{ background: sw }}
            aria-label={sw}
          />
        ))}
      </div>
    </div>
  );
}

/* ---------- 8 Live Module Preview Banners (mirrors ModuleSettingsView.java) ---------- */
function ModuleLivePreview({ modId }: { modId: string }) {
  const { accentHex, secondaryHex, simTargetHp, simHp, tr } = useAetherStore();

  switch (modId) {
    case 'targethud':
      return (
        <div className="rounded-xl p-3 bg-[#0d1019] border border-white/12 flex items-center justify-between gap-3">
          <div className="flex items-center gap-2.5">
            <div
              className="w-9 h-9 rounded-lg flex items-center justify-center text-xs font-bold text-white"
              style={{ background: `linear-gradient(135deg, ${accentHex}, ${secondaryHex})` }}
            >
              KM
            </div>
            <div>
              <div className="text-[12px] font-semibold text-white">KairoMC</div>
              <div className="w-28 h-1.5 rounded-full bg-white/15 mt-1 overflow-hidden">
                <div
                  className="h-full rounded-full"
                  style={{ width: `${(simTargetHp / 20) * 100}%`, background: accentHex }}
                />
              </div>
            </div>
          </div>
          <span className="font-mono-num text-[11px] text-emerald-400">{simTargetHp.toFixed(1)} HP</span>
        </div>
      );
    case 'crosshair':
      return (
        <div className="h-16 rounded-xl bg-[#0d1019] border border-white/12 flex items-center justify-center relative">
          <div className="relative w-10 h-10 flex items-center justify-center">
            <span className="absolute w-3 h-[2px] -left-0.5 rounded-full" style={{ background: accentHex }} />
            <span className="absolute w-3 h-[2px] -right-0.5 rounded-full" style={{ background: accentHex }} />
            <span className="absolute h-3 w-[2px] -top-0.5 rounded-full" style={{ background: accentHex }} />
            <span className="absolute h-3 w-[2px] -bottom-0.5 rounded-full" style={{ background: accentHex }} />
            <span className="w-1 h-1 rounded-full bg-white" />
          </div>
          <span className="absolute right-3 bottom-1.5 text-[10px] font-mono-num text-white/45">
            {tr('Live прицел', 'Live crosshair')}
          </span>
        </div>
      );
    case 'hud':
    case 'watermark':
      return (
        <div className="h-14 rounded-xl bg-[#0d1019] border border-white/12 flex items-center px-4">
          <div className="px-3 py-1.5 rounded-lg bg-white/8 border border-white/12 flex items-center gap-2 text-[11px]">
            <span className="w-2 h-2 rounded-full" style={{ background: accentHex }} />
            <span className="font-display font-semibold text-white">Aether</span>
            <span className="font-mono-num text-emerald-400">244 fps</span>
            <span className="font-mono-num text-white/60">24 ms</span>
          </div>
        </div>
      );
    case 'custom_hotbar':
      return (
        <div className="h-16 rounded-xl bg-[#0d1019] border border-white/12 flex flex-col items-center justify-center gap-1.5">
          <span className="text-[10px] font-mono-num text-rose-400">♥ {simHp.toFixed(0)}/20</span>
          <div className="flex gap-1">
            {Array.from({ length: 7 }, (_, i) => (
              <div
                key={i}
                className="w-6 h-6 rounded-md border flex items-center justify-center text-[9.5px] font-mono-num"
                style={{
                  borderColor: i === 2 ? accentHex : 'rgba(255,255,255,0.12)',
                  background: i === 2 ? `${accentHex}38` : 'rgba(255,255,255,0.06)',
                  color: '#fff',
                }}
              >
                {i + 1}
              </div>
            ))}
          </div>
        </div>
      );
    case 'custom_bossbar':
      return (
        <div className="rounded-xl p-3 bg-[#0d1019] border border-white/12">
          <div className="flex justify-between text-[10.5px] text-white/90 mb-1">
            <span>{tr('Дракон Края', 'Ender Dragon')}</span>
            <span className="font-mono-num text-white/60">72%</span>
          </div>
          <div className="h-2 rounded-full bg-white/12 overflow-hidden">
            <div className="h-full w-[72%] rounded-full" style={{ background: `linear-gradient(90deg, ${accentHex}, ${secondaryHex})` }} />
          </div>
        </div>
      );
    case 'china_hat':
      return (
        <div className="h-16 rounded-xl bg-[#0d1019] border border-white/12 flex items-center justify-center gap-4">
          <svg width="72" height="44" viewBox="0 0 72 44" aria-hidden="true">
            <polygon points="36,4 8,32 64,32" fill={`${accentHex}66`} stroke={secondaryHex} strokeWidth="1.8" />
            <ellipse cx="36" cy="32" rx="28" ry="7" fill="none" stroke={secondaryHex} strokeWidth="1.5" />
          </svg>
          <span className="text-[11px] text-white/75">{tr('3D конус с вращением и градиентом', '3D gradient cone preview')}</span>
        </div>
      );
    case 'scoreboard':
    case 'custom_scoreboard':
      return (
        <div className="rounded-xl p-2.5 bg-[#0d1019] border border-white/12 text-[10.5px] font-mono-num space-y-1">
          <div className="font-semibold text-white text-center" style={{ color: accentHex }}>AETHER SMP</div>
          <div className="flex justify-between text-white/80"><span>{tr('Ранг', 'Rank')}</span><span>Titan</span></div>
          <div className="flex justify-between text-white/80"><span>{tr('Пинг', 'Ping')}</span><span>24 ms</span></div>
        </div>
      );
    case 'jump_circles':
      return (
        <div className="h-16 rounded-xl bg-[#0d1019] border border-white/12 flex items-center justify-center gap-4">
          <svg width="86" height="42" viewBox="0 0 86 42" aria-hidden="true">
            <ellipse cx="43" cy="22" rx="34" ry="12" fill="none" stroke={accentHex} strokeWidth="1.5" strokeOpacity="0.4" />
            <ellipse cx="43" cy="22" rx="22" ry="8" fill="none" stroke={secondaryHex} strokeWidth="2" strokeOpacity="0.9" />
          </svg>
          <span className="text-[11px] text-white/75">{tr('Пульсирующие кольца прыжка', 'Expanding jump ripple rings')}</span>
        </div>
      );
    default:
      return null;
  }
}

export function InteractiveClickGui() {
  const store = useAetherStore();
  const {
    lang,
    tr,
    darkMode,
    setDarkMode,
    themePresetId,
    applyThemePreset,
    accentHex,
    setAccentHex,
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
    toggleModule,
    toggleFavorite,
    getSettingValue,
    setSettingValue,
    isSettingModified,
    countModifiedSettings,
    resetSetting,
    resetModule,
    settingValues,
    guiExpanded,
    setGuiExpanded,
    activeGuiTab,
    setActiveGuiTab,
    selectedCategory,
    setSelectedCategory,
    selectedModuleId,
    setSelectedModuleId,
    highlightedSettingKey,
    setCommandPaletteOpen,
    setHudEditMode,
    setSelectedHudId,
    setGuiOpen,
    resetHudLayout,
    applyConfigPreset,
    presetBackup,
    undoLastPreset,
    exportAetherCode,
    importAetherCode,
    waypoints,
    setWaypoints,
    friends,
    setFriends,
    pushToast,
  } = store;

  const [search, setSearch] = useState('');
  const [statusFilter, setStatusFilter] = useState<'ALL' | 'ON' | 'OFF' | 'MOD'>('ALL');
  const [collapsedGroups, setCollapsedGroups] = useState<Record<string, boolean>>({});
  const [openColorKey, setOpenColorKey] = useState<string | null>(null);
  const [bindingKey, setBindingKey] = useState<string | null>(null);

  const [wpName, setWpName] = useState('');
  const [wpX, setWpX] = useState('0');
  const [wpY, setWpY] = useState('64');
  const [wpZ, setWpZ] = useState('0');
  const [friendInput, setFriendInput] = useState('');
  const [shareCode, setShareCode] = useState<string | null>(null);
  const [importDraft, setImportDraft] = useState('');
  const [cmdInput, setCmdInput] = useState('');
  const [cmdOutput, setCmdOutput] = useState<string[]>([
    'AetherClient v1.3.1 — type .help',
  ]);

  const runChatCommand = (raw: string) => {
    const line = raw.trim();
    if (!line) return;
    const parts = line.split(/\s+/);
    const cmd = parts[0].toLowerCase();
    let reply = '';
    if (cmd === '.help') {
      reply = '.toggle <id> · .preset <id|undo> · .wp add <name> <x> <y> <z> · .friend add <nick>';
    } else if (cmd === '.toggle' && parts[1]) {
      const target = CATALOG.modules.find(
        (m) => m.id === parts[1].toLowerCase() || m.nameEn.toLowerCase() === parts[1].toLowerCase()
      );
      if (target) {
        toggleModule(target.id);
        reply = `Toggled ${target.nameEn} (${enabledModules[target.id] ? 'OFF' : 'ON'})`;
      } else {
        reply = `Unknown module: ${parts[1]}`;
      }
    } else if (cmd === '.preset' && parts[1]) {
      if (parts[1].toLowerCase() === 'undo') {
        undoLastPreset();
        reply = 'Restored previous preset snapshot.';
      } else {
        applyConfigPreset(parts[1].toLowerCase());
        reply = `Applied preset: ${parts[1]}`;
      }
    } else if (cmd === '.wp' && parts[1] === 'add' && parts[2]) {
      const nx = Number(parts[3] || 0);
      const ny = Number(parts[4] || 64);
      const nz = Number(parts[5] || 0);
      setWaypoints((p) => [...p, { id: `wp-${Date.now()}`, name: parts[2], x: nx, y: ny, z: nz, color: accentHex, world: 'overworld' }]);
      reply = `Added waypoint "${parts[2]}" at ${nx}, ${ny}, ${nz}`;
    } else if (cmd === '.friend' && parts[1] === 'add' && parts[2]) {
      setFriends((p) => (p.includes(parts[2]) ? p : [...p, parts[2]]));
      reply = `Added friend: ${parts[2]}`;
    } else if (cmd === '.friend' && parts[1] === 'remove' && parts[2]) {
      setFriends((p) => p.filter((n) => n !== parts[2]));
      reply = `Removed friend: ${parts[2]}`;
    } else {
      reply = `Unknown or incomplete command: ${line} (try .help)`;
    }
    setCmdOutput((prev) => [...prev.slice(-6), `> ${line}`, reply]);
    setCmdInput('');
  };

  // Keybind recorder
  useEffect(() => {
    if (!bindingKey || !selectedModuleId) return;
    const onKey = (e: KeyboardEvent) => {
      e.preventDefault();
      e.stopPropagation();
      if (e.key === 'Escape') {
        setSettingValue(selectedModuleId, bindingKey, 'NONE');
      } else if (e.key === ' ') {
        setSettingValue(selectedModuleId, bindingKey, 'SPACE');
      } else {
        setSettingValue(selectedModuleId, bindingKey, e.key.toUpperCase());
      }
      setBindingKey(null);
    };
    window.addEventListener('keydown', onKey, true);
    return () => window.removeEventListener('keydown', onKey, true);
  }, [bindingKey, selectedModuleId, setSettingValue]);

  const selectedModule: CatalogModule | undefined = useMemo(
    () => (selectedModuleId ? CATALOG.modules.find((m) => m.id === selectedModuleId) : undefined),
    [selectedModuleId]
  );

  const filteredModules = useMemo(() => {
    const q = search.trim().toLowerCase();
    return CATALOG.modules.filter((m) => {
      if (selectedCategory === 'FAVORITES' && !favoriteModules[m.id]) return false;
      if (selectedCategory !== 'ALL' && selectedCategory !== 'FAVORITES' && m.category !== selectedCategory) return false;
      if (statusFilter === 'ON' && !enabledModules[m.id]) return false;
      if (statusFilter === 'OFF' && enabledModules[m.id]) return false;
      if (statusFilter === 'MOD' && countModifiedSettings(m.id) === 0) return false;
      if (!q) return true;
      return `${m.nameRu} ${m.nameEn} ${m.id} ${m.descRu} ${m.descEn}`.toLowerCase().includes(q);
    });
  }, [countModifiedSettings, enabledModules, favoriteModules, search, selectedCategory, statusFilter]);

  const activeMaterial = CATALOG.glassMaterials.find((g) => g.id === glassMaterialId) || CATALOG.glassMaterials[0];

  const tabs: { id: GuiTabId; label: string; icon: typeof Settings2 }[] = [
    { id: 'modules', label: tr('Модули', 'Modules'), icon: Sliders },
    { id: 'hud', label: 'HUD', icon: LayoutGrid },
    { id: 'theme', label: tr('Темы', 'Theme'), icon: Palette },
    { id: 'configs', label: tr('Пресеты', 'Configs'), icon: Bookmark },
    { id: 'waypoints', label: tr('Метки', 'Points'), icon: MapPin },
    { id: 'friends', label: tr('Друзья', 'Friends'), icon: Users },
    { id: 'info', label: tr('Инфо', 'Info'), icon: Info },
  ];

  const renderSettingRow = (mod: CatalogModule, setting: CatalogSetting) => {
    if (!isSettingVisible(setting, mod.id, settingValues)) return null;
    const val = getSettingValue(mod.id, setting.key);
    const modified = isSettingModified(mod.id, setting);
    const highlighted = highlightedSettingKey === setting.key;

    return (
      <div
        key={setting.key}
        onContextMenu={(e) => {
          e.preventDefault();
          resetSetting(mod.id, setting.key);
        }}
        title={(lang === 'EN' ? setting.descEn : setting.descRu) || tr('ПКМ — сброс по умолчанию', 'RMB — reset to default')}
        className={`rounded-xl px-3 py-2 border transition-colors ${
          highlighted ? 'ring-2 ring-[var(--aether-accent)]' : ''
        }`}
        style={{
          background: highlighted ? 'rgba(var(--aether-accent-rgb), 0.14)' : 'var(--bg-card)',
          borderColor: modified ? 'rgba(var(--aether-accent-rgb), 0.34)' : 'var(--border-subtle)',
        }}
      >
        <div className="flex items-center justify-between gap-3">
          <div className="min-w-0 flex-1">
            <div className="flex items-center gap-1.5">
              {modified && (
                <button
                  type="button"
                  onClick={() => resetSetting(mod.id, setting.key)}
                  title={tr('Изменено. Нажмите, чтобы сбросить', 'Modified. Click to reset')}
                  className="w-2 h-2 rounded-full shrink-0 cursor-pointer"
                  style={{ background: '#FBBF24' }}
                />
              )}
              <span className="text-[12px] font-semibold text-[var(--fg-primary)] truncate">
                {lang === 'EN' ? setting.nameEn : setting.nameRu}
              </span>
            </div>
            {(lang === 'EN' ? setting.descEn : setting.descRu) && (
              <p className="text-[10.5px] text-[var(--fg-muted)] truncate">
                {lang === 'EN' ? setting.descEn : setting.descRu}
              </p>
            )}
          </div>

          {setting.type === 'boolean' && (
            <button
              type="button"
              role="switch"
              aria-checked={Boolean(val)}
              onClick={() => setSettingValue(mod.id, setting.key, !val)}
              className="aether-btn w-9 h-5 rounded-full p-0.5 shrink-0 cursor-pointer"
              style={{
                background: val ? accentHex : 'var(--bg-control)',
                border: val ? '1px solid transparent' : '1px solid var(--border-strong)',
              }}
            >
              <span
                className="block w-3.5 h-3.5 rounded-full bg-white transition-transform duration-150"
                style={{ transform: val ? 'translateX(16px)' : 'translateX(0px)' }}
              />
            </button>
          )}

          {setting.type === 'number' && (
            <span className="font-mono-num text-[11px] font-semibold text-[var(--fg-primary)] shrink-0">
              {Number(val).toFixed(setting.step && setting.step < 1 ? (setting.step < 0.1 ? 2 : 1) : 0)}
            </span>
          )}

          {setting.type === 'color' && (
            <button
              type="button"
              onClick={() => setOpenColorKey(openColorKey === setting.key ? null : setting.key)}
              className="aether-btn flex items-center gap-1.5 px-2 py-1 rounded-lg bg-[var(--bg-control)] border border-[var(--border-subtle)] cursor-pointer shrink-0"
            >
              <span className="w-3.5 h-3.5 rounded-sm border border-white/25" style={{ background: String(val) }} />
              <span className="font-mono-num text-[10.5px]">{String(val).slice(0, 7)}</span>
            </button>
          )}

          {setting.type === 'keybind' && (
            <button
              type="button"
              onClick={() => setBindingKey(bindingKey === setting.key ? null : setting.key)}
              className="aether-btn flex items-center gap-1 px-2.5 py-1 rounded-lg bg-[var(--bg-control)] border border-[var(--border-subtle)] font-mono-num text-[10.5px] cursor-pointer shrink-0"
            >
              <Keyboard className="w-3 h-3" />
              {bindingKey === setting.key ? tr('Нажмите клавишу…', 'Press key…') : String(val || 'NONE')}
            </button>
          )}
        </div>

        {setting.type === 'number' && (
          <input
            type="range"
            min={setting.min ?? 0}
            max={setting.max ?? 100}
            step={setting.step ?? 1}
            value={Number(val)}
            onChange={(e) => setSettingValue(mod.id, setting.key, Number(e.target.value))}
            className="aether-range mt-2"
          />
        )}

        {setting.type === 'mode' && setting.options && (
          <div className="mt-2 flex flex-wrap gap-1">
            {setting.options.map((opt) => {
              const active = String(val) === opt;
              return (
                <button
                  key={opt}
                  type="button"
                  onClick={() => setSettingValue(mod.id, setting.key, opt)}
                  className={`aether-btn px-2 py-1 rounded-md text-[10.5px] font-medium cursor-pointer border ${
                    active ? 'border-transparent' : 'bg-[var(--bg-control)] border-[var(--border-subtle)] text-[var(--fg-secondary)] hover:text-[var(--fg-primary)]'
                  }`}
                  style={active ? { background: accentHex, color: 'var(--aether-on-accent)' } : undefined}
                >
                  {settingDisplayOption(setting, opt, lang)}
                </button>
              );
            })}
          </div>
        )}

        {setting.type === 'color' && openColorKey === setting.key && (
          <ColorPickerPopover
            value={String(val)}
            onChange={(hex) => setSettingValue(mod.id, setting.key, hex)}
            onClose={() => setOpenColorKey(null)}
          />
        )}
      </div>
    );
  };

  return (
    <div
      className={`glass-gui flex flex-col overflow-hidden transition-[width,height] duration-200 ${
        guiExpanded ? 'w-full h-full max-w-[1160px] max-h-[612px]' : 'w-full max-w-[820px] h-[510px] sm:h-[536px]'
      }`}
      style={{ borderRadius: `var(--aether-radius)` }}
    >
      {/* Top Header */}
      <div className="flex items-center justify-between gap-2 px-3.5 py-2 border-b border-[var(--border-subtle)] shrink-0">
        <div className="flex items-center gap-2 min-w-0">
          <img src="./aether_logo.png" alt="" className="w-5 h-5 rounded-md object-cover shrink-0" />
          <span className="font-display text-[12.5px] font-semibold text-[var(--fg-primary)] truncate">
            AetherClient
          </span>
          <span className="font-mono-num text-[10px] px-1.5 py-0.5 rounded bg-[var(--bg-control)] text-[var(--fg-muted)]">
            v{CATALOG.meta.version}
          </span>
        </div>

        <div className="flex items-center gap-1">
          <button
            type="button"
            onClick={() => setCommandPaletteOpen(true)}
            className="aether-btn hidden sm:flex items-center gap-1 px-2 py-1 rounded-md bg-[var(--bg-control)] text-[10.5px] text-[var(--fg-secondary)] hover:text-[var(--fg-primary)] cursor-pointer"
          >
            <Command className="w-3 h-3" /> Ctrl+K
          </button>
          <button
            type="button"
            onClick={() => setGuiExpanded(!guiExpanded)}
            title={guiExpanded ? tr('Компактный размер', 'Compact size') : tr('Развернуть окно', 'Expand window')}
            className="aether-btn hidden sm:flex w-6.5 h-6.5 items-center justify-center rounded-md text-[var(--fg-secondary)] hover:bg-[var(--bg-control)] cursor-pointer"
          >
            {guiExpanded ? <Minimize2 className="w-3.5 h-3.5" /> : <Maximize2 className="w-3.5 h-3.5" />}
          </button>
          <button
            type="button"
            onClick={() => setGuiOpen(false)}
            aria-label={tr('Свернуть ClickGUI', 'Minimize ClickGUI')}
            className="aether-btn w-6.5 h-6.5 flex items-center justify-center rounded-md text-[var(--fg-secondary)] hover:bg-[var(--bg-control)] cursor-pointer"
          >
            <X className="w-3.5 h-3.5" />
          </button>
        </div>
      </div>

      {/* Main Split Body */}
      <div className="flex flex-1 min-h-0 overflow-hidden">
        {/* Left Navigation Rail */}
        <aside className="w-12 sm:w-32 shrink-0 border-r border-[var(--border-subtle)] p-1.5 flex flex-col gap-1 overflow-y-auto aether-scroll">
          {tabs.map((tab) => {
            const Icon = tab.icon;
            const active = activeGuiTab === tab.id;
            return (
              <button
                key={tab.id}
                type="button"
                onClick={() => {
                  setActiveGuiTab(tab.id);
                  if (tab.id !== 'modules') setOpenColorKey(null);
                }}
                className="aether-btn flex items-center justify-center sm:justify-start gap-2 px-2 py-2 rounded-lg text-[12px] font-medium cursor-pointer"
                style={{
                  background: active ? 'rgba(var(--aether-accent-rgb), 0.18)' : 'transparent',
                  color: active ? 'var(--fg-primary)' : 'var(--fg-secondary)',
                }}
                title={tab.label}
              >
                <Icon className="w-4 h-4 shrink-0" style={active ? { color: accentHex } : undefined} />
                <span className="hidden sm:inline truncate">{tab.label}</span>
              </button>
            );
          })}
        </aside>

        {/* Active Panel Content */}
        <main className="flex-1 min-w-0 flex flex-col overflow-hidden p-3">
          {/* MODULES TAB */}
          {activeGuiTab === 'modules' && !selectedModule && (
            <>
              <div className="flex flex-wrap items-center gap-1.5 mb-2 shrink-0">
                <div className="relative flex-1 min-w-[140px]">
                  <Search className="absolute left-2.5 top-1/2 -translate-y-1/2 w-3.5 h-3.5 text-[var(--fg-muted)]" />
                  <input
                    type="text"
                    value={search}
                    onChange={(e) => setSearch(e.target.value)}
                    placeholder={tr('Поиск среди 77 модулей...', 'Search 77 modules...')}
                    className="w-full pl-8 pr-3 py-1.5 rounded-lg bg-[var(--bg-control)] border border-[var(--border-subtle)] text-[12px] outline-none focus:border-[var(--aether-accent)]"
                  />
                </div>
                {(['ALL', 'ON', 'OFF', 'MOD'] as const).map((f) => (
                  <button
                    key={f}
                    type="button"
                    onClick={() => setStatusFilter(f)}
                    className={`aether-btn px-2 py-1 rounded-md text-[10.5px] font-semibold cursor-pointer ${
                      statusFilter === f ? 'text-white' : 'bg-[var(--bg-control)] text-[var(--fg-secondary)]'
                    }`}
                    style={statusFilter === f ? { background: accentHex, color: 'var(--aether-on-accent)' } : undefined}
                  >
                    {f === 'ALL' ? tr('Все', 'All') : f === 'ON' ? tr('Вкл', 'On') : f === 'OFF' ? tr('Выкл', 'Off') : tr('Изм.', 'Mod')}
                  </button>
                ))}
              </div>

              <div className="flex items-center gap-1 overflow-x-auto pb-2 mb-1.5 shrink-0 aether-scroll">
                {[
                  { id: 'ALL' as const, label: tr('Все', 'All') },
                  { id: 'FAVORITES' as const, label: tr('★ Избр.', '★ Fav') },
                  ...CATALOG.categories.map((c) => ({ id: c.id, label: lang === 'EN' ? c.nameEn : c.nameRu })),
                ].map((c) => {
                  const active = selectedCategory === c.id;
                  return (
                    <button
                      key={c.id}
                      type="button"
                      onClick={() => setSelectedCategory(c.id)}
                      className="aether-btn shrink-0 px-2.5 py-1 rounded-full text-[11px] font-medium cursor-pointer border"
                      style={
                        active
                          ? { background: 'rgba(var(--aether-accent-rgb), 0.18)', borderColor: 'rgba(var(--aether-accent-rgb), 0.45)', color: 'var(--fg-primary)' }
                          : { background: 'transparent', borderColor: 'var(--border-subtle)', color: 'var(--fg-secondary)' }
                      }
                    >
                      {c.label}
                    </button>
                  );
                })}
              </div>

              <div className="flex-1 overflow-y-auto aether-scroll pr-1 grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-2 gap-2 content-start">
                {filteredModules.map((mod) => {
                  const isOn = Boolean(enabledModules[mod.id]);
                  const isFav = Boolean(favoriteModules[mod.id]);
                  const modCount = countModifiedSettings(mod.id);
                  return (
                    <div
                      key={mod.id}
                      role="button"
                      tabIndex={0}
                      onClick={() => setSelectedModuleId(mod.id)}
                      onKeyDown={(e) => {
                        if (e.key === 'Enter' || e.key === ' ') {
                          e.preventDefault();
                          setSelectedModuleId(mod.id);
                        }
                      }}
                      className="relative rounded-xl p-2.5 border cursor-pointer transition-colors hover:bg-[var(--bg-card-hover)]"
                      style={{
                        background: isOn ? 'rgba(var(--aether-accent-rgb), 0.10)' : 'var(--bg-card)',
                        borderColor: isOn ? 'rgba(var(--aether-accent-rgb), 0.42)' : 'var(--border-subtle)',
                      }}
                    >
                      {isOn && (
                        <span
                          className="absolute top-2 left-2 w-1.5 h-1.5 rounded-full"
                          style={{ background: accentHex, boxShadow: `0 0 6px ${accentHex}` }}
                        />
                      )}
                      <div className="flex items-start justify-between gap-2 pl-2.5">
                        <div className="min-w-0">
                          <div className="text-[12.5px] font-semibold text-[var(--fg-primary)] truncate">
                            {lang === 'EN' ? mod.nameEn : mod.nameRu}
                          </div>
                          <p className="text-[10.5px] text-[var(--fg-secondary)] line-clamp-1 mt-0.5">
                            {lang === 'EN' ? mod.descEn : mod.descRu}
                          </p>
                        </div>

                        <button
                          type="button"
                          onClick={(e) => { e.stopPropagation(); toggleModule(mod.id); }}
                          role="switch"
                          aria-checked={isOn}
                          aria-label={tr(`Переключить ${mod.nameRu}`, `Toggle ${mod.nameEn}`)}
                          className="aether-btn w-8 h-4.5 rounded-full p-0.5 shrink-0 cursor-pointer"
                          style={{
                            background: isOn ? accentHex : 'var(--bg-control)',
                            border: isOn ? '1px solid transparent' : '1px solid var(--border-strong)',
                          }}
                        >
                          <span
                            className="block w-3 h-3 rounded-full bg-white transition-transform duration-150"
                            style={{ transform: isOn ? 'translateX(14px)' : 'translateX(0px)' }}
                          />
                        </button>
                      </div>

                      <div className="mt-2 pl-2.5 flex items-center justify-between text-[10px]">
                        <button
                          type="button"
                          onClick={(e) => { e.stopPropagation(); toggleFavorite(mod.id); }}
                          className="text-[var(--fg-muted)] hover:text-amber-400 cursor-pointer"
                          aria-label="Favorite"
                        >
                          <Star className={`w-3.5 h-3.5 ${isFav ? 'fill-amber-400 text-amber-400' : ''}`} />
                        </button>

                        <span className="inline-flex items-center gap-1 px-1.5 py-0.5 rounded-full bg-[var(--bg-control)] text-[var(--fg-secondary)] font-mono-num">
                          <Settings2 className="w-2.5 h-2.5" />
                          {mod.settings.length}
                          {modCount > 0 && <span className="w-1.5 h-1.5 rounded-full bg-amber-400" />}
                        </span>
                      </div>
                    </div>
                  );
                })}
              </div>
            </>
          )}

          {/* MODULE SETTINGS VIEW */}
          {activeGuiTab === 'modules' && selectedModule && (
            <div className="flex flex-col h-full min-h-0">
              <div className="flex items-center justify-between gap-2 pb-2.5 mb-2 border-b border-[var(--border-subtle)] shrink-0">
                <div className="flex items-center gap-2 min-w-0">
                  <button
                    type="button"
                    onClick={() => { setSelectedModuleId(null); setOpenColorKey(null); }}
                    className="aether-btn p-1.5 rounded-lg bg-[var(--bg-control)] hover:bg-[var(--bg-card-hover)] cursor-pointer shrink-0"
                    aria-label={tr('Назад', 'Back')}
                  >
                    <ArrowLeft className="w-3.5 h-3.5" />
                  </button>
                  <div className="min-w-0">
                    <div className="text-[13.5px] font-semibold text-[var(--fg-primary)] truncate">
                      {lang === 'EN' ? selectedModule.nameEn : selectedModule.nameRu}
                    </div>
                    <div className="text-[10.5px] text-[var(--fg-muted)] truncate">
                      {lang === 'EN' ? selectedModule.whereEn : selectedModule.whereRu}
                    </div>
                  </div>
                </div>

                <div className="flex items-center gap-1.5 shrink-0">
                  <button
                    type="button"
                    onClick={() => resetModule(selectedModule.id)}
                    className="aether-btn px-2 py-1 rounded-lg bg-[var(--bg-control)] text-[10.5px] flex items-center gap-1 cursor-pointer hover:bg-[var(--bg-card-hover)]"
                  >
                    <RotateCcw className="w-3 h-3" /> {tr('Сброс', 'Reset')}
                  </button>
                  <button
                    type="button"
                    onClick={() => toggleModule(selectedModule.id)}
                    role="switch"
                    aria-checked={Boolean(enabledModules[selectedModule.id])}
                    className="aether-btn w-9 h-5 rounded-full p-0.5 cursor-pointer"
                    style={{
                      background: enabledModules[selectedModule.id] ? accentHex : 'var(--bg-control)',
                    }}
                  >
                    <span
                      className="block w-3.5 h-3.5 rounded-full bg-white transition-transform duration-150"
                      style={{ transform: enabledModules[selectedModule.id] ? 'translateX(16px)' : 'translateX(0px)' }}
                    />
                  </button>
                </div>
              </div>

              <div className="flex-1 overflow-y-auto aether-scroll pr-1 space-y-2.5">
                <ModuleLivePreview modId={selectedModule.id} />

                <div className="rounded-xl p-2.5 bg-[var(--bg-card)] text-[11px] text-[var(--fg-secondary)]">
                  <strong className="text-[var(--fg-primary)]">{tr('Когда использовать:', 'When to use:')}</strong>{' '}
                  {lang === 'EN' ? selectedModule.whenEn : selectedModule.whenRu}
                </div>

                {(() => {
                  const groups = new Map<string, CatalogSetting[]>();
                  for (const s of selectedModule.settings) {
                    const g = lang === 'EN' ? s.groupEn : s.groupRu;
                    groups.set(g, [...(groups.get(g) || []), s]);
                  }
                  return Array.from(groups.entries()).map(([gTitle, list]) => {
                    const gKey = `${selectedModule.id}:${gTitle}`;
                    const collapsed = Boolean(collapsedGroups[gKey]);
                    return (
                      <div key={gKey} className="space-y-1.5">
                        <button
                          type="button"
                          onClick={() => setCollapsedGroups((prev) => ({ ...prev, [gKey]: !prev[gKey] }))}
                          className="w-full flex items-center justify-between px-1 py-1 text-[11px] font-semibold text-[var(--fg-muted)] hover:text-[var(--fg-primary)] cursor-pointer"
                        >
                          <span className="flex items-center gap-1">
                            {collapsed ? <ChevronRight className="w-3 h-3" /> : <ChevronDown className="w-3 h-3" />}
                            {gTitle}
                          </span>
                          <span className="font-mono-num">{list.length}</span>
                        </button>
                        {!collapsed && list.map((s) => renderSettingRow(selectedModule, s))}
                      </div>
                    );
                  });
                })()}
              </div>
            </div>
          )}

          {/* HUD TAB */}
          {activeGuiTab === 'hud' && (
            <div className="flex flex-col h-full min-h-0 gap-3">
              <div className="flex flex-wrap items-center justify-between gap-2 shrink-0">
                <div>
                  <div className="text-[13.5px] font-semibold">{tr('23 HUD-виджета', '23 HUD Widgets')}</div>
                  <div className="text-[11px] text-[var(--fg-muted)]">{tr('Перетаскивайте прямо поверх игрового превью', 'Drag directly on top of the live game stage')}</div>
                </div>
                <div className="flex gap-1.5">
                  <button
                    type="button"
                    onClick={resetHudLayout}
                    className="aether-btn px-2.5 py-1.5 rounded-lg bg-[var(--bg-control)] text-[11.5px] cursor-pointer"
                  >
                    {tr('Сбросить', 'Reset')}
                  </button>
                  <button
                    type="button"
                    onClick={() => { setGuiOpen(false); setHudEditMode(true); }}
                    className="aether-btn px-3 py-1.5 rounded-lg text-[11.5px] font-semibold cursor-pointer"
                    style={{ background: accentHex, color: 'var(--aether-on-accent)' }}
                  >
                    {tr('Открыть Drag & Drop', 'Open Drag & Drop')}
                  </button>
                </div>
              </div>
              <div className="flex-1 overflow-y-auto aether-scroll grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-2 content-start pr-1">
                {CATALOG.hudWidgets.map((w) => {
                  const isOn = Boolean(enabledModules.hud && (w.moduleToggle ? enabledModules[w.moduleToggle] : getSettingValue('hud', w.toggleField)));
                  return (
                    <div
                      key={w.id}
                      className="p-2.5 rounded-xl border flex items-center justify-between gap-2 text-[11.5px] transition-colors"
                      style={{
                        background: isOn ? 'rgba(var(--aether-accent-rgb), 0.10)' : 'var(--bg-card)',
                        borderColor: isOn ? 'rgba(var(--aether-accent-rgb), 0.36)' : 'var(--border-subtle)',
                      }}
                    >
                      <button
                        type="button"
                        onClick={() => {
                          setSelectedHudId(w.id);
                          setGuiOpen(false);
                          setHudEditMode(true);
                        }}
                        className="text-left min-w-0 flex-1 cursor-pointer"
                        title={tr('Перейти к виджету в HUD Editor', 'Edit widget in HUD Editor')}
                      >
                        <div className="font-semibold text-[var(--fg-primary)] truncate">{lang === 'EN' ? w.nameEn : w.nameRu}</div>
                        <div className="font-mono-num text-[10px] text-[var(--fg-muted)] mt-0.5">{w.w}×{w.h}</div>
                      </button>
                      <button
                        type="button"
                        role="switch"
                        aria-checked={isOn}
                        aria-label={tr(`Показать/скрыть ${w.nameRu}`, `Toggle ${w.nameEn}`)}
                        onClick={() => {
                          if (w.moduleToggle) {
                            toggleModule(w.moduleToggle);
                          } else {
                            setSettingValue('hud', w.toggleField, !Boolean(getSettingValue('hud', w.toggleField)));
                          }
                        }}
                        className="aether-btn w-8 h-4.5 rounded-full p-0.5 shrink-0 cursor-pointer"
                        style={{
                          background: isOn ? accentHex : 'var(--bg-control)',
                          border: isOn ? '1px solid transparent' : '1px solid var(--border-strong)',
                        }}
                      >
                        <span
                          className="block w-3 h-3 rounded-full bg-white transition-transform duration-150"
                          style={{ transform: isOn ? 'translateX(14px)' : 'translateX(0px)' }}
                        />
                      </button>
                    </div>
                  );
                })}
              </div>
            </div>
          )}

          {/* THEME TAB */}
          {activeGuiTab === 'theme' && (
            <div className="flex-1 overflow-y-auto aether-scroll space-y-4 pr-1">
              <div className="flex items-center justify-between">
                <div className="text-[13.5px] font-semibold">{tr('Галерея палитр (синхронизировано с сайтом)', 'Theme Gallery (synced with site)')}</div>
                <button
                  type="button"
                  onClick={() => setDarkMode(!darkMode)}
                  className="aether-btn px-2.5 py-1 rounded-lg bg-[var(--bg-control)] text-[11.5px] flex items-center gap-1.5 cursor-pointer"
                >
                  {darkMode ? <Sun className="w-3.5 h-3.5" /> : <Moon className="w-3.5 h-3.5" />}
                  {darkMode ? tr('Тёмная', 'Dark') : tr('Светлая', 'Light')}
                </button>
              </div>

              <div className="grid grid-cols-2 sm:grid-cols-3 gap-2">
                {CATALOG.themePresets.map((p) => {
                  const active = themePresetId === p.id;
                  return (
                    <button
                      key={p.id}
                      type="button"
                      onClick={() => applyThemePreset(p.id)}
                      className="aether-btn text-left p-2.5 rounded-xl border cursor-pointer"
                      style={{
                        background: active ? 'rgba(var(--aether-accent-rgb), 0.14)' : 'var(--bg-card)',
                        borderColor: active ? p.seedHex : 'var(--border-subtle)',
                      }}
                    >
                      <div className="flex gap-1.5 mb-2">
                        <span className="w-5 h-5 rounded-full" style={{ background: p.seedHex }} />
                        <span className="w-5 h-5 rounded-full" style={{ background: p.secondaryHex }} />
                      </div>
                      <div className="text-[12px] font-semibold text-[var(--fg-primary)]">{lang === 'EN' ? p.nameEn : p.nameRu}</div>
                      <div className="font-mono-num text-[10px] text-[var(--fg-muted)]">{p.seedHex}</div>
                    </button>
                  );
                })}
              </div>

              <div>
                <div className="text-[12px] font-semibold mb-2">{tr('Материал стекла', 'Glass Material')}</div>
                <div className="grid grid-cols-3 gap-2">
                  {CATALOG.glassMaterials.map((g) => (
                    <button
                      key={g.id}
                      type="button"
                      onClick={() => setGlassMaterialId(g.id)}
                      className="aether-btn p-2 rounded-xl border text-[11.5px] font-medium cursor-pointer"
                      style={{
                        background: glassMaterialId === g.id ? 'rgba(var(--aether-accent-rgb), 0.16)' : 'var(--bg-card)',
                        borderColor: glassMaterialId === g.id ? accentHex : 'var(--border-subtle)',
                      }}
                    >
                      {lang === 'EN' ? g.nameEn : g.nameRu}
                    </button>
                  ))}
                </div>
              </div>

              <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
                <label className="space-y-1 text-[11.5px]">
                  <span className="flex justify-between"><span>Blur</span><span className="font-mono-num">{blurRadius}px</span></span>
                  <input type="range" min={2} max={28} value={blurRadius} onChange={(e) => setBlurRadius(Number(e.target.value))} className="aether-range" />
                </label>
                <label className="space-y-1 text-[11.5px]">
                  <span className="flex justify-between"><span>{tr('Плотность', 'Opacity')}</span><span className="font-mono-num">{Math.round(glassOpacity * 100)}%</span></span>
                  <input type="range" min={0.45} max={0.96} step={0.02} value={glassOpacity} onChange={(e) => setGlassOpacity(Number(e.target.value))} className="aether-range" />
                </label>
                <label className="space-y-1 text-[11.5px]">
                  <span className="flex justify-between"><span>{tr('Скругление', 'Radius')}</span><span className="font-mono-num">{cornerRadius}px</span></span>
                  <input type="range" min={6} max={22} value={cornerRadius} onChange={(e) => setCornerRadius(Number(e.target.value))} className="aether-range" />
                </label>
              </div>

              <div className="flex items-center gap-2 text-[12px]">
                <span className="text-[var(--fg-secondary)]">{tr('Свой акцент HEX:', 'Custom accent HEX:')}</span>
                <input
                  type="text"
                  value={accentHex}
                  onChange={(e) => /^#[0-9a-fA-F]{0,6}$/.test(e.target.value) && setAccentHex(e.target.value.toUpperCase())}
                  className="w-24 px-2 py-1 rounded-lg bg-[var(--bg-control)] border border-[var(--border-subtle)] font-mono-num text-[11.5px]"
                />
              </div>
            </div>
          )}

          {/* CONFIGS TAB */}
          {activeGuiTab === 'configs' && (
            <div className="flex-1 overflow-y-auto aether-scroll space-y-3 pr-1">
              <div className="flex items-center justify-between gap-2">
                <div className="text-[13.5px] font-semibold">{tr('Готовые пресеты', 'Built-in Presets')}</div>
                <div className="flex gap-1.5">
                  {presetBackup && (
                    <button
                      type="button"
                      onClick={undoLastPreset}
                      className="aether-btn px-2.5 py-1 rounded-lg bg-[var(--bg-control)] text-[11px] flex items-center gap-1 cursor-pointer"
                    >
                      <Undo2 className="w-3 h-3" /> {tr('Откат', 'Undo')}
                    </button>
                  )}
                  <button
                    type="button"
                    onClick={() => {
                      const code = exportAetherCode();
                      setShareCode(code);
                      navigator.clipboard?.writeText(code).catch(() => {});
                      pushToast('aether://', tr('Код конфига скопирован', 'Config code copied'), accentHex);
                    }}
                    className="aether-btn px-2.5 py-1 rounded-lg text-[11px] font-semibold flex items-center gap-1 cursor-pointer"
                    style={{ background: accentHex, color: 'var(--aether-on-accent)' }}
                  >
                    <Copy className="w-3 h-3" /> {tr('Экспорт aether://', 'Export aether://')}
                  </button>
                </div>
              </div>

              <div className="grid grid-cols-1 sm:grid-cols-2 gap-2">
                {CATALOG.configPresets.map((p) => (
                  <button
                    key={p.id}
                    type="button"
                    onClick={() => applyConfigPreset(p.id)}
                    className="aether-btn text-left p-3 rounded-xl bg-[var(--bg-card)] border border-[var(--border-subtle)] hover:border-[var(--aether-accent)] cursor-pointer"
                  >
                    <div className="flex items-center justify-between">
                      <span className="text-[12.5px] font-semibold text-[var(--fg-primary)]">{lang === 'EN' ? p.nameEn : p.nameRu}</span>
                      <span className="font-mono-num text-[10px] px-1.5 py-0.5 rounded bg-[var(--bg-control)]">{p.enabledModuleIds.length} mods</span>
                    </div>
                    <p className="mt-1 text-[11px] text-[var(--fg-secondary)]">{lang === 'EN' ? p.descEn : p.descRu}</p>
                  </button>
                ))}
              </div>

              {shareCode && (
                <div className="p-2.5 rounded-xl bg-[var(--bg-control)] border border-[var(--border-subtle)] font-mono-num text-[10.5px] break-all text-[var(--fg-secondary)]">
                  {shareCode}
                </div>
              )}

              <form
                onSubmit={(e) => {
                  e.preventDefault();
                  if (importAetherCode(importDraft)) setImportDraft('');
                }}
                className="flex gap-2 pt-1"
              >
                <input
                  type="text"
                  value={importDraft}
                  onChange={(e) => setImportDraft(e.target.value)}
                  placeholder="aether://…"
                  spellCheck={false}
                  autoComplete="off"
                  aria-label={tr('Код конфига для импорта', 'Config code to import')}
                  className="flex-1 min-w-0 px-2.5 py-1.5 rounded-lg bg-[var(--bg-control)] border border-[var(--border-subtle)] font-mono-num text-[11px]"
                />
                <button
                  type="submit"
                  className="aether-btn px-3 py-1.5 rounded-lg bg-[var(--bg-control)] border border-[var(--border-strong)] text-[11px] font-semibold cursor-pointer hover:border-[var(--aether-accent)] shrink-0"
                >
                  {tr('Импорт', 'Import')}
                </button>
              </form>
            </div>
          )}

          {/* WAYPOINTS TAB */}
          {activeGuiTab === 'waypoints' && (
            <div className="flex-1 overflow-y-auto aether-scroll space-y-3 pr-1">
              <div className="text-[13.5px] font-semibold">{tr('3D Метки (отображаются на сцене)', '3D Waypoints (live on canvas)')}</div>
              <form
                onSubmit={(e) => {
                  e.preventDefault();
                  if (!wpName.trim()) return;
                  setWaypoints((prev) => [
                    ...prev,
                    { id: `wp-${Date.now()}`, name: wpName.trim(), x: Number(wpX) || 0, y: Number(wpY) || 64, z: Number(wpZ) || 0, color: accentHex, world: 'overworld' },
                  ]);
                  setWpName('');
                }}
                className="flex flex-wrap gap-1.5"
              >
                <input value={wpName} onChange={(e) => setWpName(e.target.value)} placeholder={tr('Название', 'Name')} className="flex-1 min-w-[110px] px-2.5 py-1.5 rounded-lg bg-[var(--bg-control)] border border-[var(--border-subtle)] text-[12px]" />
                <input value={wpX} onChange={(e) => setWpX(e.target.value)} placeholder="X" className="w-14 px-2 py-1.5 rounded-lg bg-[var(--bg-control)] border border-[var(--border-subtle)] font-mono-num text-[12px]" />
                <input value={wpY} onChange={(e) => setWpY(e.target.value)} placeholder="Y" className="w-14 px-2 py-1.5 rounded-lg bg-[var(--bg-control)] border border-[var(--border-subtle)] font-mono-num text-[12px]" />
                <input value={wpZ} onChange={(e) => setWpZ(e.target.value)} placeholder="Z" className="w-14 px-2 py-1.5 rounded-lg bg-[var(--bg-control)] border border-[var(--border-subtle)] font-mono-num text-[12px]" />
                <button type="submit" className="aether-btn px-3 py-1.5 rounded-lg text-[12px] font-semibold flex items-center gap-1 cursor-pointer" style={{ background: accentHex, color: 'var(--aether-on-accent)' }}>
                  <Plus className="w-3.5 h-3.5" /> {tr('Добавить', 'Add')}
                </button>
              </form>
              <div className="space-y-1.5">
                {waypoints.map((wp) => (
                  <div key={wp.id} className="flex items-center justify-between px-3 py-2 rounded-xl bg-[var(--bg-card)] border border-[var(--border-subtle)] text-[12px]">
                    <div className="flex items-center gap-2">
                      <span className="w-2.5 h-2.5 rounded-full" style={{ background: wp.color }} />
                      <span className="font-semibold">{wp.name}</span>
                      <span className="font-mono-num text-[10.5px] text-[var(--fg-muted)]">{wp.x}, {wp.y}, {wp.z}</span>
                    </div>
                    <button type="button" onClick={() => setWaypoints((p) => p.filter((x) => x.id !== wp.id))} className="text-[var(--fg-muted)] hover:text-rose-400 cursor-pointer">
                      <Trash2 className="w-3.5 h-3.5" />
                    </button>
                  </div>
                ))}
              </div>
            </div>
          )}

          {/* FRIENDS TAB */}
          {activeGuiTab === 'friends' && (
            <div className="flex-1 overflow-y-auto aether-scroll space-y-3 pr-1">
              <div className="text-[13.5px] font-semibold">{tr('Список друзей', 'Friends List')}</div>
              <form
                onSubmit={(e) => {
                  e.preventDefault();
                  const nick = friendInput.trim();
                  if (!nick || friends.includes(nick)) return;
                  setFriends((p) => [...p, nick]);
                  setFriendInput('');
                }}
                className="flex gap-2"
              >
                <input value={friendInput} onChange={(e) => setFriendInput(e.target.value)} placeholder={tr('Ник игрока...', 'Player nick...')} className="flex-1 px-2.5 py-1.5 rounded-lg bg-[var(--bg-control)] border border-[var(--border-subtle)] text-[12px]" />
                <button type="submit" className="aether-btn px-3 py-1.5 rounded-lg text-[12px] font-semibold cursor-pointer" style={{ background: accentHex, color: 'var(--aether-on-accent)' }}>
                  {tr('Добавить', 'Add')}
                </button>
              </form>
              <div className="grid grid-cols-2 sm:grid-cols-3 gap-2">
                {friends.map((nick) => (
                  <div key={nick} className="flex items-center justify-between px-3 py-2 rounded-xl bg-[var(--bg-card)] border border-[var(--border-subtle)] text-[12px]">
                    <span className="font-semibold truncate">{nick}</span>
                    <button type="button" onClick={() => setFriends((p) => p.filter((n) => n !== nick))} className="text-[var(--fg-muted)] hover:text-rose-400 cursor-pointer">
                      <X className="w-3.5 h-3.5" />
                    </button>
                  </div>
                ))}
              </div>
            </div>
          )}

          {/* INFO TAB */}
          {activeGuiTab === 'info' && (
            <div className="flex-1 overflow-y-auto aether-scroll space-y-3 pr-1">
              <div className="grid grid-cols-2 sm:grid-cols-4 gap-2 text-center">
                <div className="p-2.5 rounded-xl bg-[var(--bg-card)]"><div className="font-mono-num text-base font-semibold">{CATALOG.meta.moduleCount}</div><div className="text-[10.5px] text-[var(--fg-muted)]">{tr('Модулей', 'Modules')}</div></div>
                <div className="p-2.5 rounded-xl bg-[var(--bg-card)]"><div className="font-mono-num text-base font-semibold">{CATALOG.meta.settingCount}</div><div className="text-[10.5px] text-[var(--fg-muted)]">{tr('Настроек', 'Settings')}</div></div>
                <div className="p-2.5 rounded-xl bg-[var(--bg-card)]"><div className="font-mono-num text-base font-semibold">{CATALOG.meta.hudWidgetCount}</div><div className="text-[10.5px] text-[var(--fg-muted)]">HUD</div></div>
                <div className="p-2.5 rounded-xl bg-[var(--bg-card)]"><div className="font-mono-num text-base font-semibold">{CATALOG.meta.hookedClasses}</div><div className="text-[10.5px] text-[var(--fg-muted)]">{tr('Хуков', 'Hooks')}</div></div>
              </div>
              <div className="text-[12px] font-semibold">{tr('Интерактивная .chat консоль', 'Interactive .chat Console')}</div>
              <div className="rounded-xl bg-[#070910] border border-[var(--border-subtle)] p-2.5 space-y-2">
                <div className="font-mono-num text-[10.5px] text-slate-300 space-y-1 max-h-24 overflow-y-auto aether-scroll">
                  {cmdOutput.map((line, i) => (
                    <div key={i} className={line.startsWith('>') ? 'text-violet-300' : 'text-emerald-300/90'}>
                      {line}
                    </div>
                  ))}
                </div>
                <form
                  onSubmit={(e) => {
                    e.preventDefault();
                    runChatCommand(cmdInput);
                  }}
                  className="flex gap-1.5"
                >
                  <input
                    type="text"
                    value={cmdInput}
                    onChange={(e) => setCmdInput(e.target.value)}
                    placeholder=".toggle esp"
                    spellCheck={false}
                    autoComplete="off"
                    aria-label={tr('Выполнить команду .chat', 'Run .chat command')}
                    className="flex-1 min-w-0 px-2.5 py-1 rounded-lg bg-white/8 border border-white/12 font-mono-num text-[11px] text-white outline-none focus:border-[var(--aether-accent)]"
                  />
                  <button
                    type="submit"
                    className="aether-btn px-2.5 py-1 rounded-lg text-[11px] font-semibold cursor-pointer"
                    style={{ background: accentHex, color: 'var(--aether-on-accent)' }}
                  >
                    Run
                  </button>
                </form>
              </div>
              <div className="text-[12px] font-semibold">{tr('Справочник команд', 'Command Reference')}</div>
              <div className="space-y-1">
                {CATALOG.chatCommands.map((c) => (
                  <div key={c.cmd} className="flex items-center justify-between gap-3 px-2.5 py-1.5 rounded-lg bg-[var(--bg-card)] text-[11.5px]">
                    <code className="font-mono-num font-semibold" style={{ color: accentHex }}>{c.cmd}</code>
                    <span className="text-[var(--fg-secondary)] text-right truncate">{lang === 'EN' ? c.en : c.ru}</span>
                  </div>
                ))}
              </div>
            </div>
          )}
        </main>
      </div>

      {/* Sculpted Status Footer (mirrors ClickGuiController.renderStatusFooter) */}
      <footer className="h-[26px] px-3.5 border-t border-[var(--border-subtle)] bg-[var(--bg-canvas)]/40 flex items-center justify-between text-[10.5px] font-mono-num text-[var(--fg-muted)] shrink-0">
        <div className="flex items-center gap-2.5">
          <span className="flex items-center gap-1.5 text-[var(--fg-secondary)]">
            <span className="w-1.5 h-1.5 rounded-full" style={{ background: accentHex }} />
            {enabledCount}/{CATALOG.meta.moduleCount} active
          </span>
          <span className="hidden sm:inline opacity-40">·</span>
          <span className="hidden sm:inline">{lang === 'EN' ? activeMaterial.nameEn : activeMaterial.nameRu}</span>
        </div>
        <div className="flex items-center gap-3">
          <span className="hidden md:inline">RShift {tr('меню', 'menu')}</span>
          <span>Ctrl+K</span>
          <span className="hidden sm:inline">{tr('ПКМ сброс', 'RMB reset')}</span>
        </div>
      </footer>
    </div>
  );
}
