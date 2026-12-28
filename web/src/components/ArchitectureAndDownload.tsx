import { useState } from 'react';
import {
  Check,
  Copy,
  Cpu,
  Download,
  ExternalLink,
  Layers,
  ShieldCheck,
  Sparkles,
  Terminal,
} from 'lucide-react';
import { CATALOG } from '../data/types';
import { useAetherStore } from '../state/useAetherStore';

const HOOKED_LAYERS = [
  {
    titleRu: 'Рендер и Kawase Blur',
    titleEn: 'Render & Kawase Blur',
    items: ['6-уровневый Dual Kawase', 'NanoVG Overlay Pass', 'CustomSky Shader Hook', 'World Tint / Lightmap'],
  },
  {
    titleRu: 'Сущности и PvP-визуалы',
    titleEn: 'Entities & PvP Visuals',
    items: ['TargetESP & ChinaHat', 'PearlPredict Trajectory', 'HitColor & KillEffects', 'Nametags & Armor Layer'],
  },
  {
    titleRu: 'HUD и Экраны',
    titleEn: 'HUD & Screen Hooks',
    items: ['23 перетаскиваемых виджета', 'CustomHotbar & Bossbar', 'ClickGUI RShift + Ctrl+K', 'Dynamic Island & MPRIS'],
  },
  {
    titleRu: 'Камера и Защита',
    titleEn: 'Camera & Safety',
    items: ['NoHurtCam & Smooth Zoom', 'StackMapTable Single-Method', 'Zero Fabric Mixin Conflicts', 'Strict Visual-Only Policy'],
  },
];

export function ArchitectureAndDownload() {
  const { lang, tr, accentHex, pushToast } = useAetherStore();
  const [copiedCmd, setCopiedCmd] = useState(false);
  const linuxCmd = 'chmod +x ~/Downloads/AetherLauncher.AppImage && ~/Downloads/AetherLauncher.AppImage';

  const copyCommand = async () => {
    try {
      await navigator.clipboard.writeText(linuxCmd);
    } catch {
      // Fallback ignored in restricted clipboard contexts
    }
    setCopiedCmd(true);
    pushToast(
      tr('Команда скопирована', 'Command copied'),
      'chmod +x AetherLauncher.AppImage',
      '#34D399'
    );
    window.setTimeout(() => setCopiedCmd(false), 1800);
  };

  return (
    <>
      {/* Architecture & Compatibility */}
      <section className="py-16 sm:py-24 px-4 sm:px-6 border-t border-[var(--border-subtle)]">
        <div className="mx-auto max-w-7xl">
          <div className="max-w-2xl mb-10">
            <h2 className="font-display text-2xl sm:text-4xl font-semibold tracking-[-0.025em] text-[var(--fg-primary)]">
              {tr('Архитектура без конфликтов модов', 'Zero-conflict ASM architecture')}
            </h2>
            <p className="mt-3 text-[15px] text-[var(--fg-secondary)]">
              {tr(
                `AetherClient не ломает Fabric Mixin-цепочки. ${CATALOG.meta.hookedClasses} точечных хука класса работают через безопасный Java-агент с проверкой StackMapTable и мгновенным откатом.`,
                `Instead of colliding with Fabric mixins, AetherClient applies ${CATALOG.meta.hookedClasses} surgical bytecode hooks via a StackMapTable-safe Java agent with full mod compatibility.`
              )}
            </p>
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4 mb-10">
            {HOOKED_LAYERS.map((layer, idx) => (
              <div
                key={layer.titleEn}
                className="p-5 rounded-2xl bg-[var(--bg-elevated)] border border-[var(--border-subtle)] space-y-3"
              >
                <div className="flex items-center justify-between">
                  <div
                    className="w-8 h-8 rounded-lg flex items-center justify-center"
                    style={{ background: 'rgba(var(--aether-accent-rgb), 0.14)' }}
                  >
                    {idx === 0 ? (
                      <Layers className="w-4 h-4 text-[var(--aether-accent)]" />
                    ) : idx === 1 ? (
                      <Sparkles className="w-4 h-4 text-[var(--aether-secondary)]" />
                    ) : idx === 2 ? (
                      <Cpu className="w-4 h-4 text-sky-400" />
                    ) : (
                      <ShieldCheck className="w-4 h-4 text-emerald-400" />
                    )}
                  </div>
                  <span className="font-mono-num text-[11px] text-[var(--fg-muted)]">0{idx + 1}</span>
                </div>
                <h3 className="text-[15px] font-semibold text-[var(--fg-primary)]">
                  {lang === 'EN' ? layer.titleEn : layer.titleRu}
                </h3>
                <ul className="space-y-1.5 text-[12.5px] text-[var(--fg-secondary)]">
                  {layer.items.map((item) => (
                    <li key={item} className="flex items-center gap-2">
                      <span className="w-1.5 h-1.5 rounded-full bg-[var(--aether-accent)] shrink-0" />
                      <span>{item}</span>
                    </li>
                  ))}
                </ul>
              </div>
            ))}
          </div>

          {/* Compatible Mods Ribbon */}
          <div className="rounded-2xl bg-[var(--bg-elevated)] border border-[var(--border-subtle)] p-5">
            <div className="flex flex-wrap items-center justify-between gap-2 mb-3">
              <span className="text-[13px] font-semibold text-[var(--fg-primary)]">
                {tr(`Совместимо с ${CATALOG.meta.compatibleMods} популярными Fabric-модами`, `Verified with ${CATALOG.meta.compatibleMods} popular Fabric mods`)}
              </span>
              <span className="text-[11.5px] font-mono-num text-emerald-400">
                1.21.11 · JDK 21 · Wayland / X11 / Win
              </span>
            </div>
            <div className="flex flex-wrap gap-2">
              {CATALOG.meta.compatibleModList.map((mod) => (
                <span
                  key={mod}
                  className="px-2.5 py-1 rounded-lg bg-[var(--bg-control)] text-[12px] text-[var(--fg-secondary)]"
                >
                  {mod}
                </span>
              ))}
            </div>
          </div>
        </div>
      </section>

      {/* Download Hub */}
      <section id="download" className="scroll-mt-24 py-16 sm:py-24 px-4 sm:px-6 border-t border-[var(--border-subtle)]">
        <div className="mx-auto max-w-7xl">
          <div className="flex flex-col md:flex-row md:items-end justify-between gap-6 mb-10">
            <div className="max-w-2xl">
              <h2 className="font-display text-2xl sm:text-4xl font-semibold tracking-[-0.025em] text-[var(--fg-primary)]">
                {tr(`Скачать AetherClient v${CATALOG.meta.version}`, `Download AetherClient v${CATALOG.meta.version}`)}
              </h2>
              <p className="mt-3 text-[15px] text-[var(--fg-secondary)]">
                {tr(
                  'Все сборки содержат встроенный java-агент и проверены для Linux AppImage, Windows EXE и кроссплатформенного JAR.',
                  'All packages ship with the bundled Java agent for Linux AppImage, Windows EXE, and universal JAR.'
                )}
              </p>
            </div>
            <a
              href="https://github.com/blinoed-UWU/AetherClient/releases"
              target="_blank"
              rel="noreferrer"
              className="aether-btn inline-flex items-center gap-2 px-4 py-2.5 rounded-xl bg-[var(--bg-elevated)] border border-[var(--border-strong)] text-[13px] font-semibold hover:border-[var(--aether-accent)] self-start"
            >
              GitHub Releases <ExternalLink className="w-3.5 h-3.5" />
            </a>
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-4 mb-6">
            {CATALOG.meta.downloads.map((dl, idx) => {
              const primary = idx === 0;
              return (
                <a
                  key={dl.id}
                  href={dl.url}
                  target="_blank"
                  rel="noreferrer"
                  className="aether-btn aether-card-hover p-5 rounded-2xl border flex flex-col justify-between gap-4"
                  style={
                    primary
                      ? {
                          background: 'linear-gradient(180deg, rgba(var(--aether-accent-rgb), 0.14), var(--bg-elevated))',
                          borderColor: 'rgba(var(--aether-accent-rgb), 0.45)',
                        }
                      : {
                          background: 'var(--bg-elevated)',
                          borderColor: 'var(--border-subtle)',
                        }
                  }
                >
                  <div>
                    <div className="flex items-center justify-between gap-2 mb-2">
                      <span className="font-mono-num text-[11px] px-2 py-0.5 rounded-full bg-[var(--bg-control)] text-[var(--fg-secondary)]">
                        {dl.platform}
                      </span>
                      <span className="font-mono-num text-[11.5px] text-[var(--fg-muted)]">{dl.size}</span>
                    </div>
                    <h3 className="text-[15.5px] font-semibold text-[var(--fg-primary)]">{dl.name}</h3>
                    <p className="mt-1 text-[12.5px] text-[var(--fg-secondary)]">
                      {lang === 'EN' ? dl.descEn : dl.descRu}
                    </p>
                  </div>

                  <div
                    className="inline-flex items-center gap-2 text-[13px] font-semibold"
                    style={{ color: primary ? accentHex : 'var(--fg-primary)' }}
                  >
                    <Download className="w-4 h-4" />
                    {tr('Скачать', 'Download')}
                  </div>
                </a>
              );
            })}
          </div>

          {/* Linux Quick Launch Snippet */}
          <div className="rounded-2xl bg-[var(--bg-elevated)] border border-[var(--border-subtle)] p-4 flex flex-col sm:flex-row sm:items-center justify-between gap-3">
            <div className="flex items-center gap-3 min-w-0">
              <Terminal className="w-4 h-4 text-[var(--aether-accent)] shrink-0" />
              <code className="font-mono-num text-[12px] text-[var(--fg-secondary)] truncate">
                {linuxCmd}
              </code>
            </div>
            <button
              type="button"
              onClick={copyCommand}
              className="aether-btn shrink-0 px-3 py-1.5 rounded-lg bg-[var(--bg-control)] hover:bg-[var(--bg-card-hover)] text-[12px] font-medium flex items-center gap-1.5 cursor-pointer"
            >
              {copiedCmd ? <Check className="w-3.5 h-3.5 text-emerald-400" /> : <Copy className="w-3.5 h-3.5" />}
              {copiedCmd ? tr('Скопировано', 'Copied') : tr('Копировать', 'Copy')}
            </button>
          </div>
        </div>
      </section>

      {/* Clean Minimal Footer */}
      <footer className="py-10 px-4 sm:px-6 border-t border-[var(--border-subtle)]">
        <div className="mx-auto max-w-7xl flex flex-col sm:flex-row items-center justify-between gap-4 text-[12.5px] text-[var(--fg-muted)]">
          <div className="flex items-center gap-2.5">
            <img src="./aether_logo.png" alt="AetherClient" width={24} height={24} className="w-6 h-6 rounded-md object-cover" />
            <span className="font-display text-[13px] font-semibold text-[var(--fg-primary)]" translate="no">AetherClient</span>
            <span className="font-mono-num">v{CATALOG.meta.version}</span>
          </div>
          <div className="flex items-center gap-5">
            <a href="#studio" className="hover:text-[var(--fg-primary)] transition-colors">ClickGUI</a>
            <a href="#explorer" className="hover:text-[var(--fg-primary)] transition-colors">{tr('Модули', 'Modules')}</a>
            <a href="#launcher" className="hover:text-[var(--fg-primary)] transition-colors">{tr('Лаунчер', 'Launcher')}</a>
            <a
              href="https://github.com/blinoed-UWU/AetherClient"
              target="_blank"
              rel="noreferrer"
              className="hover:text-[var(--fg-primary)] transition-colors"
            >
              GitHub
            </a>
          </div>
        </div>
      </footer>
    </>
  );
}
