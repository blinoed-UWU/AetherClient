import { useEffect, useRef, useState, type PointerEvent as ReactPointerEvent } from 'react';
import {
  Compass as CompassIcon,
  Crosshair,
  Disc3,
  Eye,
  EyeOff,
  Flame,
  Grid3x3,
  Move,
  RotateCcw,
  Shield,
  Sword,
  Timer,
  Wifi,
  X,
} from 'lucide-react';
import { CATALOG, type HudWidgetDef } from '../data/types';
import { useAetherStore } from '../state/useAetherStore';

const VIRTUAL_W = 1280;
const VIRTUAL_H = 720;

function StopwatchDisplay({ running }: { running: boolean }) {
  const [sec, setSec] = useState(47.3);
  useEffect(() => {
    if (!running) return;
    const t = window.setInterval(() => setSec((s) => s + 0.1), 100);
    return () => window.clearInterval(t);
  }, [running]);
  return <span>{sec.toFixed(1)}s</span>;
}

function isHudWidgetActive(
  widget: HudWidgetDef,
  enabledModules: Record<string, boolean>,
  getSettingValue: (modId: string, key: string) => boolean | number | string
): boolean {
  if (!enabledModules.hud) return false;
  if (widget.moduleToggle) return Boolean(enabledModules[widget.moduleToggle]);
  return Boolean(getSettingValue('hud', widget.toggleField));
}

function renderWidgetBody(
  widget: HudWidgetDef,
  ctx: ReturnType<typeof useAetherStore>
) {
  const {
    accentHex,
    secondaryHex,
    simHp,
    simTargetHp,
    simCombo,
    simReach,
    simMediaPlaying,
    enabledModules,
    enabledCount,
    tr,
  } = ctx;

  switch (widget.id) {
    case 'watermark':
      return (
        <div className="flex items-center gap-2 px-2.5 py-1">
          <span
            className="w-2 h-2 rounded-full"
            style={{ background: accentHex, boxShadow: `0 0 8px ${accentHex}` }}
          />
          <span className="font-display text-[11px] font-semibold tracking-tight text-white">
            Aether
          </span>
          <span className="text-[10px] text-white/55 font-mono-num">v{CATALOG.meta.version}</span>
          <span className="h-3 w-px bg-white/15" />
          <span className="text-[10px] text-emerald-400 font-mono-num">244 fps</span>
          <span className="text-[10px] text-white/65 font-mono-num">24 ms</span>
        </div>
      );

    case 'dynamic_island':
      return (
        <div className="flex items-center gap-2 px-2.5 py-1 rounded-full">
          <div className="flex items-end gap-[2px] h-3">
            {[0, 1, 2].map((b) => (
              <span
                key={b}
                className={simMediaPlaying ? 'w-[2px] h-3 rounded-full animate-eq' : 'w-[2px] h-1.5 rounded-full'}
                style={{
                  background: b === 1 ? secondaryHex : accentHex,
                  animationDelay: `${b * 180}ms`,
                }}
              />
            ))}
          </div>
          <span className="text-[10.5px] font-semibold text-white whitespace-nowrap">
            {tr('Aether · В бою', 'Aether · Combat')}
          </span>
          <span className="font-mono-num text-[10px] px-1.5 py-0.5 rounded-full bg-white/10 text-white/85">
            {simCombo}×
          </span>
        </div>
      );

    case 'compass':
      return (
        <div className="w-[196px] px-2.5 py-1 flex items-center justify-between text-[10px] font-mono-num text-white/75">
          <span>SW</span>
          <span>W</span>
          <span className="flex items-center gap-1 text-white font-semibold" style={{ color: accentHex }}>
            <CompassIcon className="w-3 h-3" /> NW 312°
          </span>
          <span>N</span>
          <span>NE</span>
        </div>
      );

    case 'arraylist': {
      const topMods = CATALOG.modules
        .filter((m) => enabledModules[m.id] && m.id !== 'clickgui')
        .slice(0, 6);
      return (
        <div className="flex flex-col items-end gap-[2px] py-0.5">
          {topMods.map((m, i) => (
            <div
              key={m.id}
              className="px-2 py-[2px] rounded-md text-[10px] font-semibold text-white/90 bg-black/45 border border-white/10 flex items-center gap-1.5"
            >
              <span>{ctx.lang === 'EN' ? m.nameEn : m.nameRu}</span>
              <span
                className="w-1 h-1 rounded-full"
                style={{ background: i % 2 === 0 ? accentHex : secondaryHex }}
              />
            </div>
          ))}
          {enabledCount > 7 && (
            <span className="text-[9.5px] font-mono-num text-white/50 pr-1">
              +{enabledCount - 7}
            </span>
          )}
        </div>
      );
    }

    case 'coords':
      return (
        <div className="px-2.5 py-1.5 flex items-center gap-2.5 text-[10.5px] font-mono-num text-white/90">
          <span>X <strong className="text-white">128</strong></span>
          <span>Y <strong className="text-white">68</strong></span>
          <span>Z <strong className="text-white">-240</strong></span>
          <span className="text-white/45">|</span>
          <span className="text-[10px]" style={{ color: secondaryHex }}>16, -30</span>
        </div>
      );

    case 'fps_ping':
      return (
        <div className="px-2.5 py-1 flex items-center gap-2 text-[10.5px] font-mono-num">
          <span className="text-emerald-400 font-semibold">244 FPS</span>
          <Wifi className="w-3 h-3 text-sky-400" />
          <span className="text-white/85">24 ms</span>
        </div>
      );

    case 'speedometer':
      return (
        <div className="px-2.5 py-1 flex items-center gap-1.5 text-[10.5px] font-mono-num">
          <Flame className="w-3 h-3" style={{ color: accentHex }} />
          <span className="text-white font-semibold">7.42</span>
          <span className="text-white/55 text-[9.5px]">b/s</span>
        </div>
      );

    case 'target_hud': {
      const pct = Math.max(4, Math.min(100, (simTargetHp / 20) * 100));
      return (
        <div className="w-[204px] p-2.5 flex items-center gap-2.5">
          <div
            className="w-9 h-9 rounded-lg shrink-0 flex items-center justify-center font-display text-xs font-bold text-white border border-white/15"
            style={{
              background: `linear-gradient(135deg, ${accentHex}cc, ${secondaryHex}88)`,
            }}
          >
            KM
          </div>
          <div className="min-w-0 flex-1">
            <div className="flex items-center justify-between text-[11px] font-semibold text-white">
              <span className="truncate">KairoMC</span>
              <span className="font-mono-num text-[10px] text-white/80">
                {simTargetHp.toFixed(1)} HP
              </span>
            </div>
            <div className="mt-1 h-1.5 w-full rounded-full bg-white/12 overflow-hidden">
              <div
                className="h-full rounded-full transition-[width] duration-200"
                style={{
                  width: `${pct}%`,
                  background: `linear-gradient(90deg, ${accentHex}, ${secondaryHex})`,
                }}
              />
            </div>
            <div className="mt-1 flex items-center justify-between text-[9.5px] font-mono-num text-white/55">
              <span>{tr('Дист.', 'Reach')} {simReach.toFixed(2)}m</span>
              <span className="text-emerald-400">WIN</span>
            </div>
          </div>
        </div>
      );
    }

    case 'keystrokes':
      return (
        <div className="p-2 flex flex-col items-center gap-1 text-[10px] font-mono-num text-white/90">
          <div className="w-7 h-7 rounded-md bg-white/10 border border-white/15 flex items-center justify-center font-semibold">
            W
          </div>
          <div className="flex gap-1">
            {['A', 'S', 'D'].map((k) => (
              <div
                key={k}
                className="w-7 h-7 rounded-md flex items-center justify-center font-semibold border border-white/15"
                style={{
                  background: k === 'D' ? `${accentHex}55` : 'rgba(255,255,255,0.08)',
                }}
              >
                {k}
              </div>
            ))}
          </div>
          <div className="flex gap-1 w-full">
            <div className="flex-1 h-5 rounded-md bg-white/10 border border-white/10 flex items-center justify-center text-[9px]">
              LMB 11
            </div>
            <div className="flex-1 h-5 rounded-md bg-white/10 border border-white/10 flex items-center justify-center text-[9px]">
              RMB 6
            </div>
          </div>
        </div>
      );

    case 'media_player':
      return (
        <div className="w-[186px] px-2.5 py-2 flex items-center gap-2.5">
          <div
            className="w-8 h-8 rounded-lg flex items-center justify-center shrink-0 border border-white/15"
            style={{ background: `${accentHex}33` }}
          >
            <Disc3 className={`w-4 h-4 text-white ${simMediaPlaying ? 'animate-spin' : ''}`} style={{ animationDuration: '4s' }} />
          </div>
          <div className="min-w-0 flex-1">
            <div className="overflow-hidden text-[10.5px] font-semibold text-white whitespace-nowrap">
              <span>Synthwave Horizon</span>
            </div>
            <div className="text-[9.5px] text-white/55 truncate">Aether Radio · MPRIS</div>
            <div className="mt-1 h-1 rounded-full bg-white/15 overflow-hidden">
              <div className="h-full w-3/5 rounded-full" style={{ background: accentHex }} />
            </div>
          </div>
        </div>
      );

    case 'armor':
    case 'armor_pro':
      return (
        <div className="px-2.5 py-1.5 flex items-center gap-2 text-[9.5px] font-mono-num text-white/90">
          {[
            { icon: 'H', pct: 88, col: '#34d399' },
            { icon: 'C', pct: widget.id === 'armor_pro' ? 14 : 74, col: widget.id === 'armor_pro' ? '#fb7185' : '#34d399' },
            { icon: 'L', pct: 91, col: '#34d399' },
            { icon: 'B', pct: 62, col: '#fbbf24' },
          ].map((item) => (
            <div key={item.icon} className="flex flex-col items-center gap-0.5">
              <Shield className="w-3.5 h-3.5" style={{ color: item.col }} />
              <span style={{ color: item.col }}>{item.pct}%</span>
            </div>
          ))}
        </div>
      );

    case 'potions':
      return (
        <div className="px-2.5 py-1.5 flex flex-col gap-1 text-[10px] font-mono-num text-white/90">
          <div className="flex items-center justify-between gap-3">
            <span className="text-rose-300">{tr('Сила II', 'Strength II')}</span>
            <span className="text-white/65">0:42</span>
          </div>
          <div className="flex items-center justify-between gap-3">
            <span className="text-sky-300">{tr('Скорость II', 'Speed II')}</span>
            <span className="text-white/65">1:18</span>
          </div>
        </div>
      );

    case 'cooldowns':
      return (
        <div className="px-2.5 py-1.5 flex items-center gap-2.5 text-[10px] font-mono-num text-white/90">
          <span className="text-violet-300">Pearl 4.2s</span>
          <span className="text-amber-300">Gap 1.4s</span>
        </div>
      );

    case 'combo_counter':
      return (
        <div className="px-2.5 py-1 flex items-center gap-1.5 text-[11px] font-mono-num">
          <Sword className="w-3 h-3" style={{ color: accentHex }} />
          <span className="font-bold text-white">{simCombo}</span>
          <span className="text-white/55 text-[9.5px]">combo</span>
        </div>
      );

    case 'stopwatch':
      return (
        <div className="px-2.5 py-1 flex items-center gap-1.5 text-[11px] font-mono-num text-white">
          <Timer className="w-3 h-3" style={{ color: secondaryHex }} />
          <StopwatchDisplay running={ctx.simStopwatchRunning} />
        </div>
      );

    case 'radar':
      return (
        <div className="w-[82px] h-[82px] rounded-full relative flex items-center justify-center">
          <div className="absolute inset-2 rounded-full border border-white/12" />
          <div className="absolute inset-5 rounded-full border border-white/10" />
          <span className="w-2 h-2 rounded-full bg-white" />
          <span className="absolute top-3 right-5 w-1.5 h-1.5 rounded-full bg-rose-400" />
          <span className="absolute bottom-4 left-4 w-1.5 h-1.5 rounded-full bg-emerald-400" />
        </div>
      );

    case 'item_counter':
      return (
        <div className="px-2.5 py-1 flex items-center gap-2 text-[10px] font-mono-num text-white/90">
          <span>Totem ×3</span>
          <span>Pearl ×12</span>
        </div>
      );

    case 'clock_memory':
      return (
        <div className="px-2.5 py-1 text-[10px] font-mono-num text-white/85">
          23:18 · RAM 42%
        </div>
      );

    case 'session_stats':
      return (
        <div className="px-2.5 py-1.5 text-[10px] font-mono-num text-white/85 flex gap-2.5">
          <span className="text-emerald-400">W 7</span>
          <span className="text-rose-400">L 2</span>
          <span>K/D 3.5</span>
        </div>
      );

    case 'hotkeys':
      return (
        <div className="px-2.5 py-1.5 text-[10px] font-mono-num text-white/85 flex flex-col gap-0.5">
          <div className="flex justify-between gap-4"><span>Zoom</span><span className="text-white/60">C</span></div>
          <div className="flex justify-between gap-4"><span>HUD Edit</span><span className="text-white/60">H</span></div>
        </div>
      );

    case 'inventory':
      return (
        <div className="p-1.5 grid grid-cols-5 gap-1">
          {Array.from({ length: 10 }, (_, idx) => (
            <div
              key={idx}
              className="w-5 h-5 rounded bg-white/8 border border-white/10"
              style={idx === 0 || idx === 4 ? { background: `${accentHex}44` } : undefined}
            />
          ))}
        </div>
      );

    case 'stats':
    default:
      return (
        <div className="px-2.5 py-1 flex items-center gap-2 text-[10px] font-mono-num text-white/85">
          <Crosshair className="w-3 h-3" style={{ color: accentHex }} />
          <span>HP {simHp.toFixed(0)}/20 · 20 TPS</span>
        </div>
      );
  }
}

export function LiveHudOverlay() {
  const store = useAetherStore();
  const {
    hudEditMode,
    setHudEditMode,
    guiOpen,
    hudGridEnabled,
    setHudGridEnabled,
    hudLayout,
    updateHudWidget,
    resetHudLayout,
    selectedHudId,
    setSelectedHudId,
    accentHex,
    tr,
    lang,
    simHp,
    setSettingValue,
    getSettingValue,
    enabledModules,
  } = store;

  const containerRef = useRef<HTMLDivElement | null>(null);
  const [draggingId, setDraggingId] = useState<string | null>(null);
  const [snapLine, setSnapLine] = useState<{ x: number | null; y: number | null }>({ x: null, y: null });
  const dragStartRef = useRef<{ id: string; startX: number; startY: number; origX: number; origY: number } | null>(null);

  // Keyboard nudge while editing HUD
  useEffect(() => {
    if (!hudEditMode || !selectedHudId) return;
    const onKey = (e: KeyboardEvent) => {
      const step = e.shiftKey ? 8 : 1;
      const cur = hudLayout[selectedHudId];
      if (!cur) return;
      if (e.key === 'ArrowLeft') { e.preventDefault(); updateHudWidget(selectedHudId, { x: Math.max(0, cur.x - step) }); }
      if (e.key === 'ArrowRight') { e.preventDefault(); updateHudWidget(selectedHudId, { x: Math.min(VIRTUAL_W - 60, cur.x + step) }); }
      if (e.key === 'ArrowUp') { e.preventDefault(); updateHudWidget(selectedHudId, { y: Math.max(0, cur.y - step) }); }
      if (e.key === 'ArrowDown') { e.preventDefault(); updateHudWidget(selectedHudId, { y: Math.min(VIRTUAL_H - 30, cur.y + step) }); }
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [hudEditMode, hudLayout, selectedHudId, updateHudWidget]);

  const startDrag = (e: ReactPointerEvent<HTMLDivElement>, widgetId: string) => {
    if (!hudEditMode) return;
    e.stopPropagation();
    const cur = hudLayout[widgetId] || { x: 24, y: 24, scale: 1 };
    dragStartRef.current = {
      id: widgetId,
      startX: e.clientX,
      startY: e.clientY,
      origX: cur.x,
      origY: cur.y,
    };
    setDraggingId(widgetId);
    setSelectedHudId(widgetId);
    e.currentTarget.setPointerCapture(e.pointerId);
  };

  const onMove = (e: ReactPointerEvent<HTMLDivElement>) => {
    const drag = dragStartRef.current;
    const container = containerRef.current;
    if (!drag || !container) return;
    const rect = container.getBoundingClientRect();
    const dx = ((e.clientX - drag.startX) / Math.max(1, rect.width)) * VIRTUAL_W;
    const dy = ((e.clientY - drag.startY) / Math.max(1, rect.height)) * VIRTUAL_H;

    let nx = Math.round(Math.max(8, Math.min(VIRTUAL_W - 96, drag.origX + dx)));
    let ny = Math.round(Math.max(8, Math.min(VIRTUAL_H - 36, drag.origY + dy)));

    // Snap guides (center / thirds)
    const snapXTargets = [VIRTUAL_W / 2, VIRTUAL_W / 3, (VIRTUAL_W * 2) / 3];
    const snapYTargets = [VIRTUAL_H / 2, VIRTUAL_H / 3, (VIRTUAL_H * 2) / 3];
    let hitX: number | null = null;
    let hitY: number | null = null;

    for (const tx of snapXTargets) {
      if (Math.abs(nx - tx) < 18) { nx = Math.round(tx); hitX = (tx / VIRTUAL_W) * 100; break; }
    }
    for (const ty of snapYTargets) {
      if (Math.abs(ny - ty) < 16) { ny = Math.round(ty); hitY = (ty / VIRTUAL_H) * 100; break; }
    }

    setSnapLine({ x: hitX, y: hitY });
    updateHudWidget(drag.id, { x: nx, y: ny });
  };

  const endDrag = () => {
    dragStartRef.current = null;
    setDraggingId(null);
    setSnapLine({ x: null, y: null });
  };

  const isWidgetVisible = (w: HudWidgetDef) => {
    if (!enabledModules.hud) return false;
    if (hudEditMode) return true;
    return isHudWidgetActive(w, enabledModules, getSettingValue);
  };

  const selectedWidget = selectedHudId ? CATALOG.hudWidgets.find((w) => w.id === selectedHudId) : null;
  const selectedPlacement = selectedHudId ? hudLayout[selectedHudId] : null;

  return (
    <div
      ref={containerRef}
      onClick={() => hudEditMode && setSelectedHudId(null)}
      className="absolute inset-0 overflow-hidden pointer-events-none select-none"
    >
      {/* Wrapper dimmed cleanly when ClickGUI is open so background HUD never bleeds behind controls */}
      <div
        className={`absolute inset-0 transition-opacity duration-200 ${
          guiOpen && !hudEditMode ? 'opacity-28' : 'opacity-100'
        }`}
      >
      {/* HUD Editor Rule-of-Thirds grid + snap guides */}
      {hudEditMode && hudGridEnabled && (
        <div className="absolute inset-0 pointer-events-none">
          <div className="absolute inset-y-0 left-1/3 w-px bg-white/15" />
          <div className="absolute inset-y-0 left-2/3 w-px bg-white/15" />
          <div className="absolute inset-y-0 left-1/2 w-px border-l border-dashed border-white/25" />
          <div className="absolute inset-x-0 top-1/3 h-px bg-white/15" />
          <div className="absolute inset-x-0 top-2/3 h-px bg-white/15" />
          <div className="absolute inset-x-0 top-1/2 h-px border-t border-dashed border-white/25" />
        </div>
      )}

      {snapLine.x !== null && (
        <div
          className="absolute inset-y-0 w-[1.5px] pointer-events-none"
          style={{ left: `${snapLine.x}%`, backgroundColor: accentHex, boxShadow: `0 0 8px ${accentHex}` }}
        />
      )}
      {snapLine.y !== null && (
        <div
          className="absolute inset-x-0 h-[1.5px] pointer-events-none"
          style={{ top: `${snapLine.y}%`, backgroundColor: accentHex, boxShadow: `0 0 8px ${accentHex}` }}
        />
      )}

      {/* Custom Bossbar (positioned below Dynamic Island; hidden in HUD edit mode to keep widgets clear) */}
      {enabledModules.custom_bossbar && !hudEditMode && (
        <div className="absolute top-[52px] left-1/2 -translate-x-1/2 w-[260px] sm:w-[320px] rounded-xl px-3 py-1.5 bg-black/52 backdrop-blur-md border border-white/12">
          <div className="flex items-center justify-between text-[10px] font-semibold text-white/90 mb-1">
            <span>{tr('Хранитель Края', 'Ender Guardian')}</span>
            <span className="font-mono-num text-white/60">72%</span>
          </div>
          <div className="h-1.5 rounded-full bg-white/15 overflow-hidden">
            <div
              className="h-full w-[72%] rounded-full"
              style={{ background: `linear-gradient(90deg, ${accentHex}, ${store.secondaryHex})` }}
            />
          </div>
        </div>
      )}

      {/* All 23 draggable HUD widgets */}
      {CATALOG.hudWidgets.map((widget) => {
        if (!isWidgetVisible(widget)) return null;
        const pos = hudLayout[widget.id] || { x: widget.x, y: widget.y, scale: 1 };
        const leftPct = Math.max(1, Math.min(92, (pos.x / VIRTUAL_W) * 100));
        const topPct = Math.max(2, Math.min(88, (pos.y / VIRTUAL_H) * 100));
        const isSelected = hudEditMode && selectedHudId === widget.id;
        const isDrag = draggingId === widget.id;
        const widgetActive = isHudWidgetActive(widget, enabledModules, getSettingValue);

        return (
          <div
            key={widget.id}
            tabIndex={hudEditMode ? 0 : undefined}
            role={hudEditMode ? 'button' : undefined}
            aria-label={hudEditMode ? `${lang === 'EN' ? widget.nameEn : widget.nameRu}${widgetActive ? '' : tr(' (скрыт)', ' (hidden)')}` : undefined}
            onPointerDown={(e) => startDrag(e, widget.id)}
            onPointerMove={onMove}
            onPointerUp={endDrag}
            onPointerCancel={endDrag}
            onWheel={(e) => {
              if (!hudEditMode) return;
              e.preventDefault();
              e.stopPropagation();
              const delta = e.deltaY < 0 ? 0.08 : -0.08;
              const nextScale = Math.max(0.65, Math.min(1.65, Math.round((pos.scale + delta) * 100) / 100));
              updateHudWidget(widget.id, { scale: nextScale });
            }}
            onClick={(e) => {
              if (hudEditMode) {
                e.stopPropagation();
                setSelectedHudId(widget.id);
              }
            }}
            onKeyDown={(e) => {
              if (hudEditMode && (e.key === 'Enter' || e.key === ' ')) {
                e.preventDefault();
                setSelectedHudId(widget.id);
              }
            }}
            className={`absolute rounded-xl bg-black/52 backdrop-blur-md border transition-[border-color,box-shadow,opacity] duration-150 ${
              hudEditMode ? 'pointer-events-auto cursor-grab active:cursor-grabbing focus-visible:outline-2 focus-visible:outline-[var(--aether-accent)]' : 'pointer-events-none'
            } ${isDrag ? 'z-30' : 'z-10'}`}
            style={{
              left: `${leftPct}%`,
              top: `${topPct}%`,
              transform: `scale(${pos.scale * (widget.id === 'arraylist' ? 0.92 : 0.95)})`,
              transformOrigin: 'top left',
              borderColor: isSelected ? accentHex : hudEditMode ? (widgetActive ? 'rgba(255,255,255,0.34)' : 'rgba(255,255,255,0.16)') : 'rgba(255,255,255,0.12)',
              boxShadow: isSelected ? `0 0 0 2px ${accentHex}55, 0 12px 28px rgba(0,0,0,0.45)` : '0 8px 20px rgba(0,0,0,0.32)',
              opacity: widgetActive ? 1 : 0.35,
            }}
            title={hudEditMode ? `${lang === 'EN' ? widget.nameEn : widget.nameRu} — Drag / Wheel scale / Arrows` : undefined}
          >
            {renderWidgetBody(widget, store)}
          </div>
        );
      })}

      {/* Custom Hotbar at bottom center (hidden in HUD edit mode so bottom toolbar has clean room) */}
      {enabledModules.custom_hotbar && !hudEditMode && (
        <div className="absolute bottom-3 left-1/2 -translate-x-1/2 flex flex-col items-center gap-1.5">
          <div className="flex items-center gap-3 text-[10px] font-mono-num text-white/90">
            <span className="text-rose-400">♥ {simHp.toFixed(0)}/20</span>
            <span className="text-amber-300">✦ 18/20</span>
          </div>
          <div className="flex items-center gap-1 p-1 rounded-xl bg-black/58 backdrop-blur-md border border-white/12">
            {Array.from({ length: 9 }, (_, i) => (
              <div
                key={i}
                className="w-7 h-7 sm:w-8 sm:h-8 rounded-lg flex items-center justify-center text-[10px] font-mono-num border"
                style={{
                  borderColor: i === 0 ? accentHex : 'rgba(255,255,255,0.08)',
                  background: i === 0 ? `${accentHex}38` : 'rgba(255,255,255,0.05)',
                  color: i === 0 ? '#fff' : 'rgba(255,255,255,0.4)',
                }}
              >
                {i + 1}
              </div>
            ))}
          </div>
        </div>
      )}

      </div>

      {/* HUD Editor Bottom Floating Toolbar */}
      {hudEditMode && (
        <div
          className="absolute bottom-4 left-1/2 -translate-x-1/2 z-40 pointer-events-auto glass-panel rounded-xl px-3 py-1.5 flex items-center gap-2 text-[12px]"
          onClick={(e) => e.stopPropagation()}
        >
          <span className="flex items-center gap-1.5 font-semibold text-[var(--fg-primary)]">
            <Move className="w-3.5 h-3.5 text-[var(--aether-accent)]" />
            {tr('HUD Редактор (23 виджета)', 'HUD Editor (23 widgets)')}
          </span>
          <span className="h-3.5 w-px bg-[var(--border-subtle)]" />
          <button
            type="button"
            onClick={() => setHudGridEnabled(!hudGridEnabled)}
            className={`aether-btn px-2 py-1 rounded-lg flex items-center gap-1 text-[11px] cursor-pointer ${
              hudGridEnabled ? 'bg-[rgba(var(--aether-accent-rgb),0.22)] text-[var(--fg-primary)]' : 'text-[var(--fg-secondary)] hover:bg-[var(--bg-control)]'
            }`}
          >
            <Grid3x3 className="w-3 h-3" /> {tr('Сетка', 'Grid')}
          </button>
          <button
            type="button"
            onClick={resetHudLayout}
            className="aether-btn px-2 py-1 rounded-lg flex items-center gap-1 text-[11px] text-[var(--fg-secondary)] hover:text-[var(--fg-primary)] hover:bg-[var(--bg-control)] cursor-pointer"
          >
            <RotateCcw className="w-3 h-3" /> {tr('Сброс', 'Reset')}
          </button>
          <button
            type="button"
            onClick={() => { setHudEditMode(false); setSelectedHudId(null); }}
            className="aether-btn px-2.5 py-1 rounded-lg text-[11px] font-semibold cursor-pointer"
            style={{ background: accentHex, color: 'var(--aether-on-accent)' }}
          >
            {tr('Готово', 'Done')}
          </button>
        </div>
      )}

      {/* Selected Widget Inspector Popover */}
      {hudEditMode && selectedWidget && selectedPlacement && (
        <div
          className="absolute bottom-14 right-4 z-30 w-[236px] pointer-events-auto glass-panel rounded-xl p-3 text-[12px] space-y-2.5"
          onClick={(e) => e.stopPropagation()}
        >
          <div className="flex items-start justify-between gap-2">
            <div>
              <div className="font-semibold text-[var(--fg-primary)]">
                {lang === 'EN' ? selectedWidget.nameEn : selectedWidget.nameRu}
              </div>
              <div className="text-[10.5px] font-mono-num text-[var(--fg-muted)]">
                x:{selectedPlacement.x} · y:{selectedPlacement.y} · {Math.round(selectedPlacement.scale * 100)}%
              </div>
            </div>
            <button
              type="button"
              onClick={() => setSelectedHudId(null)}
              className="p-1 rounded-md text-[var(--fg-muted)] hover:text-[var(--fg-primary)] cursor-pointer"
              aria-label={tr('Закрыть инспектор', 'Close inspector')}
            >
              <X className="w-3.5 h-3.5" />
            </button>
          </div>
          <label className="block space-y-1">
            <span className="text-[11px] text-[var(--fg-secondary)] flex justify-between">
              <span>{tr('Масштаб', 'Scale')}</span>
              <span className="font-mono-num">{selectedPlacement.scale.toFixed(2)}×</span>
            </span>
            <input
              type="range"
              min={0.65}
              max={1.65}
              step={0.05}
              value={selectedPlacement.scale}
              onChange={(e) => updateHudWidget(selectedWidget.id, { scale: Number(e.target.value) })}
              className="aether-range"
            />
          </label>
          <div className="flex gap-1.5">
            <button
              type="button"
              onClick={() => updateHudWidget(selectedWidget.id, { x: selectedWidget.x, y: selectedWidget.y, scale: 1 })}
              className="aether-btn flex-1 py-1.5 rounded-lg bg-[var(--bg-control)] text-[11px] font-medium cursor-pointer hover:bg-[var(--bg-card-hover)]"
            >
              {tr('Сбросить', 'Reset')}
            </button>
            {(() => {
              const isOn = isHudWidgetActive(selectedWidget, enabledModules, getSettingValue);
              return (
                <button
                  type="button"
                  onClick={() => {
                    if (selectedWidget.moduleToggle) {
                      store.toggleModule(selectedWidget.moduleToggle);
                    } else {
                      setSettingValue('hud', selectedWidget.toggleField, !isOn);
                    }
                  }}
                  className="aether-btn flex-1 py-1.5 rounded-lg bg-[var(--bg-control)] text-[11px] font-medium flex items-center justify-center gap-1 cursor-pointer hover:bg-[var(--bg-card-hover)]"
                >
                  {isOn ? <EyeOff className="w-3 h-3" /> : <Eye className="w-3 h-3" />}
                  {isOn ? tr('Скрыть', 'Hide') : tr('Показать', 'Show')}
                </button>
              );
            })()}
          </div>
        </div>
      )}
    </div>
  );
}
