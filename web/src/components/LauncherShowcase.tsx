import { useState } from 'react';
import {
  Activity,
  FolderOpen,
  Play,
  RefreshCw,
  Settings,
  ShieldCheck,
  Sparkles,
  Terminal,
  Trash2,
  UserPlus,
  Zap,
} from 'lucide-react';
import { CATALOG } from '../data/types';
import { useAetherStore } from '../state/useAetherStore';

type LauncherTab = 'play' | 'profiles' | 'diagnostics' | 'settings';

const SAMPLE_LOGS = [
  '[23:14:02] [INFO] AetherLauncher v1.3.0 ready (Embedded JRE 21 + jdk.attach)',
  '[23:14:03] [INFO] Detected Minecraft 1.21.11 Fabric (PID 189659)',
  '[23:14:04] [INFO] Verified payload SHA-256: aether-agent.jar (3.8 MB)',
  '[23:14:05] [OK]   Attached safely — 22 class hooks applied (0 Mixin conflicts)',
  '[23:14:06] [OK]   NanoVG Kawase blur initialized (14px · Liquid Glass)',
];

const LAUNCHER_MODS = [
  { id: 'sodium', name: 'Sodium 0.6', on: true },
  { id: 'lithium', name: 'Lithium', on: true },
  { id: 'iris', name: 'Iris Shaders', on: true },
  { id: 'modmenu', name: 'ModMenu', on: true },
  { id: 'immediately', name: 'ImmediatelyFast', on: false },
];

export function LauncherShowcase() {
  const {
    lang,
    tr,
    darkMode,
    setDarkMode,
    accentHex,
    secondaryHex,
    themePresetId,
    applyThemePreset,
    applyConfigPreset,
    friends,
    setFriends,
    pushToast,
  } = useAetherStore();

  const [tab, setTab] = useState<LauncherTab>('play');
  const [ramGb, setRamGb] = useState(6);
  const [autoInject, setAutoInject] = useState(true);
  const [mods, setMods] = useState(LAUNCHER_MODS);
  const [injectState, setInjectState] = useState<'idle' | 'attaching' | 'ready'>('ready');
  const [newFriend, setNewFriend] = useState('');
  const [activeProfile, setActiveProfile] = useState('pvp_121');

  const runInject = () => {
    setInjectState('attaching');
    window.setTimeout(() => {
      setInjectState('ready');
      pushToast('AetherLauncher', tr('Агент успешно подключён к PID 189659', 'Agent attached cleanly to PID 189659'), '#34D399');
    }, 900);
  };

  return (
    <section id="launcher" className="scroll-mt-24 py-16 sm:py-24 px-4 sm:px-6 border-t border-[var(--border-subtle)]">
      <div className="mx-auto max-w-7xl">
        <div className="max-w-2xl mb-10">
          <h2 className="font-display text-2xl sm:text-4xl font-semibold tracking-[-0.025em] text-[var(--fg-primary)]">
            {tr('Интерактивный AetherLauncher v1.3.0', 'Interactive AetherLauncher v1.3.0')}
          </h2>
          <p className="mt-3 text-[15px] text-[var(--fg-secondary)]">
            {tr(
              'Настоящая копия десктопного Compose-лаунчера: переключайте вкладки, меняйте тему (синхронно с ClickGUI), тестируйте инжект и управление профилями.',
              'Interactive replica of the desktop Compose launcher: switch tabs, sync theme live with ClickGUI, test inject flow, and inspect profiles.'
            )}
          </p>
        </div>

        {/* Window Shell */}
        <div className="glass-panel rounded-[22px] overflow-hidden border border-[var(--border-strong)] flex flex-col md:flex-row min-h-[480px]">
          {/* Sidebar */}
          <aside className="md:w-56 shrink-0 border-b md:border-b-0 md:border-r border-[var(--border-subtle)] p-4 flex flex-col justify-between gap-4 bg-[var(--bg-canvas)]/35">
            <div>
              <div className="flex items-center gap-2.5 mb-5">
                <img src="./aether_logo.png" alt="AetherLauncher" width={32} height={32} className="w-8 h-8 rounded-lg object-cover border border-[var(--border-strong)]" />
                <div className="leading-tight">
                  <div className="font-display text-[13.5px] font-semibold">Aether</div>
                  <div className="font-mono-num text-[10.5px] text-[var(--fg-muted)]">v{CATALOG.meta.version}</div>
                </div>
              </div>

              <nav className="flex md:flex-col gap-1 overflow-x-auto md:overflow-visible">
                {[
                  { id: 'play' as const, label: tr('Играть', 'Play'), icon: Play },
                  { id: 'profiles' as const, label: tr('Профили', 'Profiles'), icon: FolderOpen },
                  { id: 'diagnostics' as const, label: tr('Диагностика', 'Diagnostics'), icon: Activity },
                  { id: 'settings' as const, label: tr('Настройки', 'Settings'), icon: Settings },
                ].map((item) => {
                  const Icon = item.icon;
                  const active = tab === item.id;
                  return (
                    <button
                      key={item.id}
                      type="button"
                      onClick={() => setTab(item.id)}
                      className="aether-btn shrink-0 flex items-center gap-2.5 px-3 py-2 rounded-xl text-[13px] font-medium cursor-pointer"
                      style={{
                        background: active ? 'rgba(var(--aether-accent-rgb), 0.18)' : 'transparent',
                        color: active ? 'var(--fg-primary)' : 'var(--fg-secondary)',
                      }}
                    >
                      <Icon className="w-4 h-4" style={active ? { color: accentHex } : undefined} />
                      <span>{item.label}</span>
                    </button>
                  );
                })}
              </nav>
            </div>

            {/* Sidebar Footer (active profile + agent ready — matches updated Main.kt) */}
            <div className="hidden md:block p-3 rounded-xl bg-[var(--bg-card)] border border-[var(--border-subtle)] space-y-2 text-[11.5px]">
              <div className="flex items-center justify-between text-[var(--fg-muted)]">
                <span>{tr('Профиль', 'Profile')}</span>
                <span className="font-mono-num text-[var(--fg-primary)] font-semibold">{activeProfile}</span>
              </div>
              <div className="h-px bg-[var(--border-subtle)]" />
              <div className="flex items-center gap-2 text-emerald-400 font-medium">
                <span className="w-2 h-2 rounded-full bg-emerald-400" />
                {tr('Агент готов', 'Agent ready')}
              </div>
            </div>
          </aside>

          {/* Main Tab Area */}
          <div className="flex-1 p-5 sm:p-6 flex flex-col justify-between gap-4">
            {tab === 'play' && (
              <div className="grid grid-cols-1 lg:grid-cols-5 gap-4 h-full">
                <div className="lg:col-span-3 flex flex-col justify-between gap-4 p-4 rounded-2xl bg-[var(--bg-card)] border border-[var(--border-subtle)]">
                  <div className="space-y-3">
                    <div className="flex items-center justify-between">
                      <div className="flex items-center gap-2 text-[13px] font-semibold">
                        <span className={`w-2 h-2 rounded-full ${injectState === 'ready' ? 'bg-emerald-400' : 'bg-amber-400'}`} />
                        {injectState === 'attaching'
                          ? tr('Подключение агента…', 'Attaching agent…')
                          : tr('Процесс Minecraft обнаружен', 'Minecraft process detected')}
                      </div>
                      <button
                        type="button"
                        onClick={() => pushToast(tr('Сканирование', 'Scan'), 'PID 189659 · Fabric 1.21.11', accentHex)}
                        className="aether-btn p-1.5 rounded-lg bg-[var(--bg-control)] cursor-pointer"
                        aria-label="Refresh"
                      >
                        <RefreshCw className="w-3.5 h-3.5" />
                      </button>
                    </div>

                    <div className="p-3.5 rounded-xl bg-[var(--bg-elevated)] border border-[var(--border-subtle)]">
                      <div className="font-semibold text-[15px]">Minecraft · Fabric 1.21.11</div>
                      <div className="font-mono-num text-[11.5px] text-[var(--fg-muted)] mt-0.5">
                        PID 189659 · {ramGb} GB RAM · G1GC optimized
                      </div>
                    </div>

                    <label className="block space-y-1 text-[12px]">
                      <span className="flex justify-between text-[var(--fg-secondary)]">
                        <span>{tr('Выделено памяти (RAM)', 'Memory allocation')}</span>
                        <span className="font-mono-num font-semibold text-[var(--fg-primary)]">{ramGb} GB</span>
                      </span>
                      <input type="range" min={2} max={12} value={ramGb} onChange={(e) => setRamGb(Number(e.target.value))} className="aether-range" />
                    </label>

                    <div className="flex flex-wrap gap-1.5">
                      {mods.map((m) => (
                        <button
                          key={m.id}
                          type="button"
                          onClick={() => setMods((prev) => prev.map((x) => (x.id === m.id ? { ...x, on: !x.on } : x)))}
                          className={`aether-btn px-2.5 py-1 rounded-lg text-[11px] font-medium border cursor-pointer ${
                            m.on ? 'border-transparent text-white' : 'bg-[var(--bg-control)] border-[var(--border-subtle)] text-[var(--fg-muted)]'
                          }`}
                          style={m.on ? { background: 'rgba(var(--aether-accent-rgb), 0.25)', borderColor: 'rgba(var(--aether-accent-rgb), 0.45)', color: 'var(--fg-primary)' } : undefined}
                        >
                          {m.name}
                        </button>
                      ))}
                    </div>
                  </div>

                  <button
                    type="button"
                    onClick={runInject}
                    className="aether-btn w-full py-3 rounded-xl font-semibold text-[14px] flex items-center justify-center gap-2 cursor-pointer shadow-lg"
                    style={{
                      background: `linear-gradient(180deg, ${accentHex}, ${accentHex}dd)`,
                      color: 'var(--aether-on-accent)',
                    }}
                  >
                    <Zap className="w-4 h-4" />
                    {injectState === 'attaching' ? tr('Инжект...', 'Injecting...') : tr('Инжектить Aether', 'Inject Aether')}
                  </button>
                </div>

                <div className="lg:col-span-2 space-y-3">
                  <div className="p-4 rounded-2xl bg-[var(--bg-card)] border border-[var(--border-subtle)] flex items-center justify-between text-[13px]">
                    <span className="font-medium">{tr('Авто-инжект', 'Auto-inject')}</span>
                    <button
                      type="button"
                      onClick={() => setAutoInject(!autoInject)}
                      role="switch"
                      aria-checked={autoInject}
                      className="aether-btn w-10 h-5.5 rounded-full p-0.5 cursor-pointer"
                      style={{ background: autoInject ? accentHex : 'var(--bg-control)' }}
                    >
                      <span className="block w-4 h-4 rounded-full bg-white transition-transform" style={{ transform: autoInject ? 'translateX(18px)' : 'translateX(0)' }} />
                    </button>
                  </div>

                  <div className="p-4 rounded-2xl bg-[var(--bg-card)] border border-[var(--border-subtle)] space-y-2 text-[12px]">
                    <div className="font-semibold text-[var(--fg-primary)] mb-1">{tr('Управление в игре', 'In-Game Controls')}</div>
                    {[
                      ['RShift', tr('Открыть меню', 'Toggle ClickGUI')],
                      ['Ctrl+K', tr('Поиск и команды', 'Spotlight search')],
                      ['.help', tr('Чат-команды', 'Chat commands')],
                      [tr('СКМ', 'MMB'), tr('Добавить друга', 'Add friend')],
                    ].map(([k, desc]) => (
                      <div key={k} className="flex items-center justify-between">
                        <kbd className="font-mono-num text-[10.5px] px-2 py-0.5 rounded bg-[var(--bg-control)] border border-[var(--border-subtle)]">{k}</kbd>
                        <span className="text-[var(--fg-secondary)]">{desc}</span>
                      </div>
                    ))}
                  </div>
                </div>
              </div>
            )}

            {tab === 'profiles' && (
              <div className="grid grid-cols-1 lg:grid-cols-2 gap-4">
                <div className="space-y-2.5">
                  <div className="text-[13.5px] font-semibold">{tr('Профили и пресеты', 'Profiles & Presets')}</div>
                  {CATALOG.configPresets.map((p) => {
                    const active = activeProfile === p.id;
                    return (
                      <button
                        key={p.id}
                        type="button"
                        onClick={() => {
                          setActiveProfile(p.id);
                          applyConfigPreset(p.id);
                        }}
                        className="w-full text-left p-3 rounded-xl border flex items-center justify-between cursor-pointer transition-colors"
                        style={{
                          background: active ? 'rgba(var(--aether-accent-rgb), 0.14)' : 'var(--bg-card)',
                          borderColor: active ? accentHex : 'var(--border-subtle)',
                        }}
                      >
                        <div>
                          <div className="text-[13px] font-semibold">{lang === 'EN' ? p.nameEn : p.nameRu}</div>
                          <div className="text-[11px] text-[var(--fg-muted)]">{p.enabledModuleIds.length} mods</div>
                        </div>
                        <span className="font-mono-num text-[10.5px] px-2 py-0.5 rounded-full bg-[var(--bg-control)]">
                          {active ? tr('Активен', 'Active') : tr('Выбрать', 'Select')}
                        </span>
                      </button>
                    );
                  })}
                </div>

                <div className="space-y-2.5">
                  <div className="text-[13.5px] font-semibold">{tr('Друзья', 'Friends')} ({friends.length})</div>
                  <form
                    onSubmit={(e) => {
                      e.preventDefault();
                      if (!newFriend.trim()) return;
                      setFriends((p) => (p.includes(newFriend.trim()) ? p : [...p, newFriend.trim()]));
                      setNewFriend('');
                    }}
                    className="flex gap-2"
                  >
                    <input
                      value={newFriend}
                      onChange={(e) => setNewFriend(e.target.value)}
                      placeholder={tr('Ник игрока...', 'Player nick...')}
                      className="flex-1 px-3 py-2 rounded-xl bg-[var(--bg-control)] border border-[var(--border-subtle)] text-[12.5px]"
                    />
                    <button type="submit" aria-label={tr('Добавить друга', 'Add friend')} className="aether-btn px-3 py-2 rounded-xl cursor-pointer" style={{ background: accentHex, color: 'var(--aether-on-accent)' }}>
                      <UserPlus className="w-4 h-4" />
                    </button>
                  </form>
                  <div className="space-y-1.5">
                    {friends.map((nick) => (
                      <div key={nick} className="px-3 py-2 rounded-xl bg-[var(--bg-card)] border border-[var(--border-subtle)] flex items-center justify-between text-[12.5px]">
                        <span>{nick}</span>
                        <button type="button" aria-label={tr(`Удалить ${nick}`, `Remove ${nick}`)} onClick={() => setFriends((p) => p.filter((x) => x !== nick))} className="text-[var(--fg-muted)] hover:text-rose-400 cursor-pointer">
                          <Trash2 className="w-3.5 h-3.5" />
                        </button>
                      </div>
                    ))}
                  </div>
                </div>
              </div>
            )}

            {tab === 'diagnostics' && (
              <div className="space-y-3 h-full flex flex-col">
                <div className="grid grid-cols-3 gap-2 text-[12px]">
                  <div className="p-3 rounded-xl bg-[var(--bg-card)] border border-[var(--border-subtle)]">
                    <div className="text-[var(--fg-muted)] text-[11px]">jdk.attach</div>
                    <div className="font-semibold text-emerald-400 flex items-center gap-1 mt-0.5"><ShieldCheck className="w-3.5 h-3.5" /> Ready</div>
                  </div>
                  <div className="p-3 rounded-xl bg-[var(--bg-card)] border border-[var(--border-subtle)]">
                    <div className="text-[var(--fg-muted)] text-[11px]">Agent JAR</div>
                    <div className="font-mono-num font-semibold mt-0.5">3.8 MB</div>
                  </div>
                  <div className="p-3 rounded-xl bg-[var(--bg-card)] border border-[var(--border-subtle)]">
                    <div className="text-[var(--fg-muted)] text-[11px]">Conflicts</div>
                    <div className="font-mono-num font-semibold text-emerald-400 mt-0.5">0 Mixin</div>
                  </div>
                </div>

                <div className="flex-1 p-4 rounded-2xl bg-[#070910] border border-[var(--border-subtle)] font-mono-num text-[11.5px] space-y-1.5 overflow-auto text-slate-300">
                  <div className="flex items-center gap-2 text-slate-400 mb-2">
                    <Terminal className="w-3.5 h-3.5" /> live-agent.log
                  </div>
                  {SAMPLE_LOGS.map((line) => (
                    <div key={line} className={line.includes('[OK]') ? 'text-emerald-400' : ''}>{line}</div>
                  ))}
                </div>
              </div>
            )}

            {tab === 'settings' && (
              <div className="grid grid-cols-1 lg:grid-cols-2 gap-4">
                <div className="p-4 rounded-2xl bg-[var(--bg-card)] border border-[var(--border-subtle)] space-y-3">
                  <div className="flex items-center justify-between">
                    <span className="font-semibold text-[13.5px]">{tr('Оформление', 'Appearance')}</span>
                    <button
                      type="button"
                      onClick={() => setDarkMode(!darkMode)}
                      className="aether-btn px-2.5 py-1 rounded-lg bg-[var(--bg-control)] text-[11.5px] cursor-pointer"
                    >
                      {darkMode ? 'Dark' : 'Light'}
                    </button>
                  </div>
                  <div className="flex flex-wrap gap-2">
                    {CATALOG.themePresets.map((p) => (
                      <button
                        key={p.id}
                        type="button"
                        aria-label={lang === 'EN' ? p.nameEn : p.nameRu}
                        onClick={() => applyThemePreset(p.id)}
                        className="aether-btn w-8 h-8 rounded-full border-2 cursor-pointer"
                        style={{
                          background: `linear-gradient(135deg, ${p.seedHex}, ${p.secondaryHex})`,
                          borderColor: themePresetId === p.id ? 'var(--fg-primary)' : 'transparent',
                        }}
                        title={lang === 'EN' ? p.nameEn : p.nameRu}
                      />
                    ))}
                  </div>

                  {/* Mini-ClickGUI Theme Preview (matches SettingsScreen.kt update!) */}
                  <div className="p-3 rounded-xl bg-[var(--bg-canvas)] border border-[var(--border-subtle)] space-y-2">
                    <div className="flex items-center justify-between text-[10.5px] font-mono-num text-[var(--fg-muted)]">
                      <span>{tr('Превью ClickGUI', 'ClickGUI Preview')}</span>
                      <span>{accentHex}</span>
                    </div>
                    <div className="grid grid-cols-2 gap-2">
                      <div className="p-2 rounded-lg border" style={{ borderColor: accentHex, background: `${accentHex}1f` }}>
                        <div className="text-[11px] font-semibold">ESP</div>
                        <div className="h-1 rounded-full mt-1" style={{ background: accentHex }} />
                      </div>
                      <div className="p-2 rounded-lg border" style={{ borderColor: secondaryHex, background: `${secondaryHex}1a` }}>
                        <div className="text-[11px] font-semibold">HUD</div>
                        <div className="h-1 rounded-full mt-1 w-2/3" style={{ background: secondaryHex }} />
                      </div>
                    </div>
                  </div>
                </div>

                <div className="p-4 rounded-2xl bg-[var(--bg-card)] border border-[var(--border-subtle)] flex flex-col justify-between">
                  <div className="space-y-2">
                    <div className="font-semibold text-[13.5px] flex items-center gap-2">
                      <Sparkles className="w-4 h-4 text-[var(--aether-accent)]" />
                      {tr('Версия лаунчера', 'Launcher Build')}
                    </div>
                    <div className="font-mono-num text-2xl font-semibold">v{CATALOG.meta.version}</div>
                    <p className="text-[12.5px] text-[var(--fg-secondary)]">
                      {tr('Актуальная сборка без лишних бейджей. Изменения темы сразу применяются к сайту и ClickGUI.', 'Up to date. Theme changes apply instantaneously across the entire studio.')}
                    </p>
                  </div>
                  <div className="mt-4 pt-3 border-t border-[var(--border-subtle)] flex items-center justify-between text-[11.5px] text-[var(--fg-muted)]">
                    <span>Compose Multiplatform</span>
                    <span className="font-mono-num">1.21.11</span>
                  </div>
                </div>
              </div>
            )}
          </div>
        </div>
      </div>
    </section>
  );
}
