import {
  ArrowDown,
  Flame,
  HeartPulse,
  LayoutGrid,
  MousePointerClick,
  Music2,
  Pause,
  Play,
  ShieldAlert,
  Sparkles,
  Swords,
  ZoomIn,
} from 'lucide-react';
import { CATALOG, type SceneMode } from '../data/types';
import { useAetherStore } from '../state/useAetherStore';
import { GameSceneCanvas } from './GameSceneCanvas';
import { InteractiveClickGui } from './InteractiveClickGui';
import { LiveHudOverlay } from './LiveHudOverlay';

const SCENE_OPTIONS: { id: SceneMode; ru: string; en: string }[] = [
  { id: 'aurora', ru: 'Аврора', en: 'Aurora' },
  { id: 'dusk', ru: 'Сумерки', en: 'Dusk' },
  { id: 'pvp', ru: 'PvP Арена', en: 'PvP Arena' },
  { id: 'end', ru: 'Энд', en: 'The End' },
];

export function HeroShowcase() {
  const {
    tr,
    accentHex,
    guiOpen,
    setGuiOpen,
    hudEditMode,
    setHudEditMode,
    sceneMode,
    setSceneMode,
    simMediaPlaying,
    setSimMediaPlaying,
    simZooming,
    setSimZooming,
    canvasPaused,
    setCanvasPaused,
    triggerHit,
    triggerTotem,
    triggerDamage,
    enabledCount,
  } = useAetherStore();

  return (
    <section id="top" className="relative pt-20 sm:pt-24 pb-14 sm:pb-20 px-4 sm:px-6 overflow-hidden">
      {/* Ambient subtle backdrop tied to active palette */}
      <div
        className="pointer-events-none fixed inset-0 -z-10"
        aria-hidden="true"
        style={{
          background:
            'radial-gradient(ellipse 62% 46% at 50% 6%, rgba(var(--aether-accent-rgb), 0.16), transparent 68%), radial-gradient(ellipse 46% 36% at 88% 36%, rgba(var(--aether-secondary-rgb), 0.10), transparent 70%)',
        }}
      />

      <div className="mx-auto max-w-7xl">
        {/* Crisp Editorial Hero (no kicker above H1, no gradient text) */}
        <div className="max-w-4xl mx-auto text-center mb-7 sm:mb-9">
          <h1 className="font-display text-[1.85rem] sm:text-[2.55rem] lg:text-[2.95rem] font-semibold tracking-[-0.03em] leading-[1.09] text-[var(--fg-primary)]">
            {tr('AetherClient. Попробуй каждый модуль до скачивания.', 'AetherClient. Try every module before you download.')}
          </h1>
          <p className="mt-3 text-[14.5px] sm:text-[16px] text-[var(--fg-secondary)] max-w-2xl mx-auto leading-relaxed">
            {tr(
              `Живая веб-студия Fabric 1.21.11 с настоящим ClickGUI, ${CATALOG.meta.moduleCount} модулями, ${CATALOG.meta.settingCount} настройками и редактором всех ${CATALOG.meta.hudWidgetCount} HUD-виджетов. Настраивай, перетаскивай и тестируй прямо в браузере.`,
              `Live Fabric 1.21.11 studio with the real ClickGUI, ${CATALOG.meta.moduleCount} modules, ${CATALOG.meta.settingCount} settings, and a drag-and-drop editor for all ${CATALOG.meta.hudWidgetCount} HUD widgets.`
            )}
          </p>

          <div className="mt-5 flex flex-wrap items-center justify-center gap-3">
            <a
              href="#studio"
              className="aether-btn inline-flex items-center gap-2 px-5 py-2.5 rounded-xl text-[14px] font-semibold shadow-lg"
              style={{
                background: accentHex,
                color: 'var(--aether-on-accent)',
                boxShadow: '0 10px 28px rgba(var(--aether-accent-rgb), 0.34)',
              }}
            >
              <MousePointerClick className="w-4 h-4" />
              {tr('Потыкать ClickGUI', 'Launch ClickGUI')}
            </a>
            <a
              href="#explorer"
              className="aether-btn inline-flex items-center gap-2 px-5 py-2.5 rounded-xl text-[14px] font-semibold glass-sub text-[var(--fg-primary)] hover:border-[var(--aether-accent)]"
            >
              <Sparkles className="w-4 h-4 text-[var(--aether-accent)]" />
              {tr(`Все ${CATALOG.meta.moduleCount} модулей`, `All ${CATALOG.meta.moduleCount} Modules`)}
            </a>
            <a
              href="#download"
              className="aether-btn inline-flex items-center gap-2 px-4 py-2.5 rounded-xl text-[14px] font-medium text-[var(--fg-secondary)] hover:text-[var(--fg-primary)] hover:bg-[var(--bg-control)]"
            >
              <ArrowDown className="w-4 h-4" />
              {tr('Скачать v1.3.1', 'Download v1.3.1')}
            </a>
          </div>

          {/* Grounded metrics strip (valid semantic dl with dt/dd pairs) */}
          <dl className="mt-5 inline-flex flex-wrap items-center justify-center gap-x-6 gap-y-2 text-[12.5px] text-[var(--fg-secondary)]">
            <div className="flex items-center gap-1.5">
              <dd className="font-mono-num font-semibold text-[var(--fg-primary)]">{CATALOG.meta.moduleCount}</dd>
              <dt>{tr('модулей', 'modules')}</dt>
            </div>
            <span className="h-3 w-px bg-[var(--border-strong)]" aria-hidden="true" />
            <div className="flex items-center gap-1.5">
              <dd className="font-mono-num font-semibold text-[var(--fg-primary)]">{CATALOG.meta.settingCount}</dd>
              <dt>{tr('настроек', 'settings')}</dt>
            </div>
            <span className="h-3 w-px bg-[var(--border-strong)]" aria-hidden="true" />
            <div className="flex items-center gap-1.5">
              <dd className="font-mono-num font-semibold text-[var(--fg-primary)]">{CATALOG.meta.hudWidgetCount}</dd>
              <dt>{tr('HUD-виджетов', 'HUD widgets')}</dt>
            </div>
            <span className="h-3 w-px bg-[var(--border-strong)]" aria-hidden="true" />
            <div className="flex items-center gap-1.5">
              <dd className="font-mono-num font-semibold text-[var(--fg-primary)]">{CATALOG.meta.compatibleMods}</dd>
              <dt>{tr('совместимых модов', 'compatible mods')}</dt>
            </div>
          </dl>
        </div>

        {/* Interactive Studio Stage */}
        <div
          id="studio"
          className="scroll-mt-24 rounded-[22px] overflow-hidden border border-[var(--border-strong)] shadow-2xl bg-[#070910]"
          style={{ boxShadow: '0 28px 80px rgba(0, 0, 0, 0.56)' }}
        >
          {/* Studio Top Control Bar */}
          <div className="relative z-20 flex flex-wrap items-center justify-between gap-2 px-3.5 py-2.5 bg-[var(--bg-surface-strong)] backdrop-blur-md border-b border-[var(--border-subtle)] text-[12px]">
            <div className="flex items-center gap-1.5 flex-wrap">
              <button
                type="button"
                onClick={() => { setHudEditMode(false); setGuiOpen(!guiOpen); }}
                className={`aether-btn px-2.5 py-1.5 rounded-lg flex items-center gap-1.5 font-semibold cursor-pointer ${
                  guiOpen && !hudEditMode
                    ? 'text-white'
                    : 'bg-[var(--bg-control)] text-[var(--fg-secondary)] hover:text-[var(--fg-primary)]'
                }`}
                style={guiOpen && !hudEditMode ? { background: accentHex, color: 'var(--aether-on-accent)' } : undefined}
              >
                <MousePointerClick className="w-3.5 h-3.5" />
                <span>ClickGUI</span>
                <span className="font-mono-num text-[10px] opacity-80">{enabledCount}/{CATALOG.meta.moduleCount}</span>
              </button>

              <button
                type="button"
                onClick={() => { setGuiOpen(false); setHudEditMode(!hudEditMode); }}
                className={`aether-btn px-2.5 py-1.5 rounded-lg flex items-center gap-1.5 font-semibold cursor-pointer ${
                  hudEditMode
                    ? 'text-white'
                    : 'bg-[var(--bg-control)] text-[var(--fg-secondary)] hover:text-[var(--fg-primary)]'
                }`}
                style={hudEditMode ? { background: accentHex, color: 'var(--aether-on-accent)' } : undefined}
              >
                <LayoutGrid className="w-3.5 h-3.5" />
                <span>{tr('HUD Редактор', 'HUD Editor')}</span>
              </button>

              <span className="hidden md:inline-block h-4 w-px bg-[var(--border-subtle)] mx-1" />

              {/* Live Scenario Simulation Buttons */}
              <div className="flex items-center gap-1 flex-wrap">
                <button
                  type="button"
                  onClick={triggerHit}
                  className="aether-btn px-2 py-1 rounded-lg bg-[var(--bg-control)] hover:bg-[var(--bg-card-hover)] text-[var(--fg-primary)] flex items-center gap-1 text-[11px] font-medium cursor-pointer"
                  title={tr('Симулировать удар и обновить комбо / TargetHUD', 'Simulate hit and update combo / TargetHUD')}
                >
                  <Swords className="w-3 h-3 text-[var(--aether-accent)]" /> {tr('Удар', 'Hit')}
                </button>
                <button
                  type="button"
                  onClick={triggerTotem}
                  className="aether-btn px-2 py-1 rounded-lg bg-[var(--bg-control)] hover:bg-[var(--bg-card-hover)] text-[var(--fg-primary)] flex items-center gap-1 text-[11px] font-medium cursor-pointer"
                  title={tr('Симулировать срабатывание тотема', 'Simulate totem pop')}
                >
                  <ShieldAlert className="w-3 h-3 text-amber-400" /> {tr('Тотем', 'Totem')}
                </button>
                <button
                  type="button"
                  onClick={triggerDamage}
                  className="aether-btn px-2 py-1 rounded-lg bg-[var(--bg-control)] hover:bg-[var(--bg-card-hover)] text-[var(--fg-primary)] flex items-center gap-1 text-[11px] font-medium cursor-pointer"
                  title={tr('Симулировать получение урона', 'Simulate incoming damage')}
                >
                  <HeartPulse className="w-3 h-3 text-rose-400" /> {tr('Урон', 'Dmg')}
                </button>
                <button
                  type="button"
                  onClick={() => setSimMediaPlaying(!simMediaPlaying)}
                  className={`aether-btn px-2 py-1 rounded-lg flex items-center gap-1 text-[11px] font-medium cursor-pointer ${
                    simMediaPlaying ? 'bg-[rgba(var(--aether-accent-rgb),0.18)] text-[var(--fg-primary)]' : 'bg-[var(--bg-control)] text-[var(--fg-secondary)]'
                  }`}
                >
                  <Music2 className="w-3 h-3" /> {tr('Музыка', 'Media')}
                </button>
                <button
                  type="button"
                  onClick={() => setSimZooming(!simZooming)}
                  className={`aether-btn px-2 py-1 rounded-lg flex items-center gap-1 text-[11px] font-medium cursor-pointer ${
                    simZooming ? 'bg-[rgba(var(--aether-accent-rgb),0.18)] text-[var(--fg-primary)]' : 'bg-[var(--bg-control)] text-[var(--fg-secondary)]'
                  }`}
                >
                  <ZoomIn className="w-3 h-3" /> {tr('Зум', 'Zoom')}
                </button>
                <button
                  type="button"
                  onClick={() => setCanvasPaused(!canvasPaused)}
                  aria-label={canvasPaused ? tr('Возобновить анимацию сцены', 'Resume scene animation') : tr('Пауза анимации сцены', 'Pause scene animation')}
                  title={canvasPaused ? tr('Возобновить анимацию', 'Resume animation') : tr('Пауза анимации', 'Pause animation')}
                  className="aether-btn px-2 py-1 rounded-lg bg-[var(--bg-control)] text-[var(--fg-secondary)] hover:text-[var(--fg-primary)] flex items-center text-[11px] cursor-pointer"
                >
                  {canvasPaused ? <Play className="w-3 h-3" /> : <Pause className="w-3 h-3" />}
                </button>
              </div>
            </div>

            {/* Scene Preset Switcher */}
            <div className="flex items-center gap-1 bg-[var(--bg-control)] p-0.5 rounded-lg">
              {SCENE_OPTIONS.map((sc) => (
                <button
                  key={sc.id}
                  type="button"
                  onClick={() => setSceneMode(sc.id)}
                  className={`aether-btn px-2 py-1 rounded-md text-[11px] font-medium cursor-pointer ${
                    sceneMode === sc.id
                      ? 'bg-[var(--bg-elevated)] text-[var(--fg-primary)] shadow-sm'
                      : 'text-[var(--fg-secondary)] hover:text-[var(--fg-primary)]'
                  }`}
                >
                  {sc.id === 'aurora' && <Flame className="w-3 h-3 inline mr-1 opacity-70" />}
                  {tr(sc.ru, sc.en)}
                </button>
              ))}
            </div>
          </div>

          {/* Viewport Stage: Animated MC Canvas + Live HUD + Floating ClickGUI */}
          <div className="relative h-[580px] sm:h-[630px] lg:h-[660px] w-full overflow-hidden">
            <GameSceneCanvas />
            <LiveHudOverlay />

            {guiOpen && !hudEditMode && (
              <div className="relative z-20 h-full w-full flex items-center justify-center p-2.5 sm:p-5 bg-black/22">
                <InteractiveClickGui />
              </div>
            )}

            {!guiOpen && !hudEditMode && (
              <div className="absolute bottom-16 left-1/2 -translate-x-1/2 z-20">
                <button
                  type="button"
                  onClick={() => setGuiOpen(true)}
                  className="aether-btn glass-panel px-4 py-2 rounded-xl text-[12.5px] font-semibold text-white flex items-center gap-2 cursor-pointer"
                >
                  <MousePointerClick className="w-4 h-4 text-[var(--aether-accent)]" />
                  {tr('Открыть ClickGUI (RShift)', 'Open ClickGUI (RShift)')}
                </button>
              </div>
            )}
          </div>
        </div>
      </div>
    </section>
  );
}
