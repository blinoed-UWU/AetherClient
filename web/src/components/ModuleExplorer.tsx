import { useMemo, useState } from 'react';
import {
  ChevronDown,
  ChevronRight,
  Clock,
  MapPin,
  MousePointerClick,
  Search,
  Sliders,
  Sparkles,
  X,
} from 'lucide-react';
import { CATALOG, type CategoryId, type CatalogModule } from '../data/types';
import { useAetherStore } from '../state/useAetherStore';

export function ModuleExplorer() {
  const {
    lang,
    tr,
    accentHex,
    enabledModules,
    toggleModule,
    openModuleInStudio,
    getSettingValue,
  } = useAetherStore();

  const [query, setQuery] = useState('');
  const [activeCat, setActiveCat] = useState<'ALL' | CategoryId>('ALL');
  const [expandedId, setExpandedId] = useState<string | null>(CATALOG.modules[0]?.id ?? null);

  const filtered = useMemo(() => {
    const q = query.trim().toLowerCase();
    return CATALOG.modules.filter((m) => {
      if (activeCat !== 'ALL' && m.category !== activeCat) return false;
      if (!q) return true;
      const hay = [
        m.id,
        m.nameRu,
        m.nameEn,
        m.descRu,
        m.descEn,
        m.whereRu,
        m.whenRu,
        ...m.settings.map((s) => `${s.nameRu} ${s.nameEn} ${s.key} ${s.groupRu} ${s.groupEn}`),
      ]
        .join(' ')
        .toLowerCase();
      return hay.includes(q);
    });
  }, [activeCat, query]);

  const countByCat = useMemo(() => {
    const map: Record<string, number> = { ALL: CATALOG.modules.length };
    for (const m of CATALOG.modules) {
      map[m.category] = (map[m.category] || 0) + 1;
    }
    return map;
  }, []);

  const groupSettings = (mod: CatalogModule) => {
    const groups = new Map<string, typeof mod.settings>();
    for (const s of mod.settings) {
      const label = lang === 'EN' ? s.groupEn : s.groupRu;
      const list = groups.get(label) || [];
      list.push(s);
      groups.set(label, list);
    }
    return Array.from(groups.entries());
  };

  return (
    <section id="explorer" className="scroll-mt-24 py-16 sm:py-24 px-4 sm:px-6">
      <div className="mx-auto max-w-7xl">
        <div className="flex flex-col md:flex-row md:items-end justify-between gap-6 mb-8">
          <div className="max-w-2xl">
            <h2 className="font-display text-2xl sm:text-4xl font-semibold tracking-[-0.025em] text-[var(--fg-primary)]">
              {tr('Справочник всех модулей и настроек', 'Every module & setting, documented live')}
            </h2>
            <p className="mt-3 text-[15px] text-[var(--fg-secondary)]">
              {tr(
                `Точно по коду v${CATALOG.meta.version}: ${CATALOG.meta.moduleCount} модулей, ${CATALOG.meta.settingCount} параметров с типами, диапазонами, условиями видимости и мгновенным переходом в ClickGUI.`,
                `Extracted directly from v${CATALOG.meta.version} sources: ${CATALOG.meta.moduleCount} modules and ${CATALOG.meta.settingCount} typed settings with ranges, visibility rules, and 1-click jump into ClickGUI.`
              )}
            </p>
          </div>

          <div className="relative w-full md:w-80 shrink-0">
            <Search className="absolute left-3 top-1/2 -translate-y-1/2 w-4 h-4 text-[var(--fg-muted)]" />
            <input
              type="text"
              value={query}
              onChange={(e) => setQuery(e.target.value)}
              placeholder={tr('Название, параметр, эффект…', 'Module, setting key, effect…')}
              spellCheck={false}
              autoComplete="off"
              aria-label={tr('Поиск модулей и настроек', 'Search modules and settings')}
              className="w-full pl-9 pr-9 py-2.5 rounded-xl bg-[var(--bg-elevated)] border border-[var(--border-strong)] text-[13.5px] text-[var(--fg-primary)] placeholder:text-[var(--fg-muted)] outline-none focus:border-[var(--aether-accent)]"
            />
            {query && (
              <button
                type="button"
                onClick={() => setQuery('')}
                className="absolute right-2.5 top-1/2 -translate-y-1/2 p-1 rounded text-[var(--fg-muted)] hover:text-[var(--fg-primary)] cursor-pointer"
                aria-label={tr('Очистить поиск', 'Clear search')}
              >
                <X className="w-3.5 h-3.5" />
              </button>
            )}
          </div>
        </div>

        {/* Category Filter Tabs */}
        <div className="flex items-center gap-2 overflow-x-auto pb-3 mb-5 aether-scroll">
          <button
            type="button"
            onClick={() => setActiveCat('ALL')}
            className={`aether-btn shrink-0 px-3.5 py-1.5 rounded-full text-[12.5px] font-semibold cursor-pointer border ${
              activeCat === 'ALL'
                ? 'border-transparent'
                : 'bg-[var(--bg-elevated)] border-[var(--border-subtle)] text-[var(--fg-secondary)] hover:text-[var(--fg-primary)]'
            }`}
            style={
              activeCat === 'ALL'
                ? { background: accentHex, color: 'var(--aether-on-accent)' }
                : undefined
            }
          >
            {tr('Все', 'All')} <span className="font-mono-num opacity-80 ml-1">{countByCat.ALL}</span>
          </button>

          {CATALOG.categories.map((cat) => {
            const active = activeCat === cat.id;
            return (
              <button
                key={cat.id}
                type="button"
                onClick={() => setActiveCat(cat.id)}
                className={`aether-btn shrink-0 px-3.5 py-1.5 rounded-full text-[12.5px] font-semibold cursor-pointer border ${
                  active
                    ? 'border-transparent'
                    : 'bg-[var(--bg-elevated)] border-[var(--border-subtle)] text-[var(--fg-secondary)] hover:text-[var(--fg-primary)]'
                }`}
                style={
                  active
                    ? { background: accentHex, color: 'var(--aether-on-accent)' }
                    : undefined
                }
              >
                {lang === 'EN' ? cat.nameEn : cat.nameRu}{' '}
                <span className="font-mono-num opacity-80 ml-1">{countByCat[cat.id] || 0}</span>
              </button>
            );
          })}
        </div>

        {/* Results Count */}
        <div className="mb-4 text-[12px] text-[var(--fg-muted)] font-mono-num">
          {tr(`Показано ${filtered.length} из ${CATALOG.meta.moduleCount} модулей`, `Showing ${filtered.length} of ${CATALOG.meta.moduleCount} modules`)}
        </div>

        {/* Accordion Directory */}
        <div className="space-y-2.5">
          {filtered.length === 0 ? (
            <div className="glass-sub rounded-2xl py-16 text-center text-[var(--fg-muted)]">
              {tr('Модули по запросу не найдены. Попробуйте сбросить фильтр.', 'No modules match this filter.')}
            </div>
          ) : (
            filtered.map((mod) => {
              const isOpen = expandedId === mod.id;
              const isOn = Boolean(enabledModules[mod.id]);
              const catDef = CATALOG.categories.find((c) => c.id === mod.category);

              return (
                <article
                  key={mod.id}
                  className="cv-auto rounded-2xl border border-[var(--border-subtle)] bg-[var(--bg-elevated)] overflow-hidden transition-colors"
                  style={isOpen ? { borderColor: 'rgba(var(--aether-accent-rgb), 0.36)' } : undefined}
                >
                  <div
                    role="button"
                    tabIndex={0}
                    onClick={() => setExpandedId(isOpen ? null : mod.id)}
                    onKeyDown={(e) => {
                      if (e.key === 'Enter' || e.key === ' ') {
                        e.preventDefault();
                        setExpandedId(isOpen ? null : mod.id);
                      }
                    }}
                    className="w-full px-4 sm:px-5 py-3.5 flex items-center gap-3 sm:gap-4 cursor-pointer text-left hover:bg-[var(--bg-card-hover)] transition-colors"
                  >
                    <span className="text-[var(--fg-muted)] shrink-0">
                      {isOpen ? <ChevronDown className="w-4 h-4" /> : <ChevronRight className="w-4 h-4" />}
                    </span>

                    <div className="min-w-0 flex-1">
                      <div className="flex flex-wrap items-center gap-2">
                        <h3 className="text-[14.5px] font-semibold text-[var(--fg-primary)]">
                          {lang === 'EN' ? mod.nameEn : mod.nameRu}
                        </h3>
                        <span className="text-[10.5px] font-mono-num px-2 py-0.5 rounded-full bg-[var(--bg-control)] text-[var(--fg-secondary)]">
                          {lang === 'EN' ? catDef?.nameEn : catDef?.nameRu}
                        </span>
                        <span className="text-[10.5px] font-mono-num text-[var(--fg-muted)]">
                          {mod.settings.length} {tr('настр.', 'opts')}
                        </span>
                      </div>
                      <p className="text-[12.5px] text-[var(--fg-secondary)] truncate mt-0.5">
                        {lang === 'EN' ? mod.descEn : mod.descRu}
                      </p>
                    </div>

                    <div className="flex items-center gap-2 shrink-0" onClick={(e) => e.stopPropagation()}>
                      <button
                        type="button"
                        onClick={() => openModuleInStudio(mod.id)}
                        className="aether-btn hidden sm:inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-[var(--bg-control)] hover:bg-[rgba(var(--aether-accent-rgb),0.18)] text-[11.5px] font-medium text-[var(--fg-primary)] cursor-pointer"
                      >
                        <MousePointerClick className="w-3.5 h-3.5 text-[var(--aether-accent)]" />
                        {tr('В ClickGUI', 'Open GUI')}
                      </button>

                      <button
                        type="button"
                        onClick={() => toggleModule(mod.id)}
                        role="switch"
                        aria-checked={isOn}
                        aria-label={tr(`Переключить ${mod.nameRu}`, `Toggle ${mod.nameEn}`)}
                        className="aether-btn w-10 h-5.5 rounded-full p-0.5 relative cursor-pointer transition-colors"
                        style={{
                          background: isOn ? accentHex : 'var(--bg-control)',
                          border: isOn ? '1px solid transparent' : '1px solid var(--border-strong)',
                        }}
                      >
                        <span
                          className="block w-4 h-4 rounded-full bg-white shadow-sm transition-transform duration-150"
                          style={{ transform: isOn ? 'translateX(18px)' : 'translateX(0px)' }}
                        />
                      </button>
                    </div>
                  </div>

                  {isOpen && (
                    <div className="px-5 pb-5 pt-2 border-t border-[var(--border-subtle)] bg-[var(--bg-canvas)]/45 space-y-4">
                      {/* What / Where / When Triad */}
                      <div className="grid grid-cols-1 md:grid-cols-3 gap-3 text-[12.5px]">
                        <div className="p-3 rounded-xl bg-[var(--bg-card)]">
                          <div className="flex items-center gap-1.5 font-semibold text-[var(--fg-primary)] mb-1">
                            <Sparkles className="w-3.5 h-3.5 text-[var(--aether-accent)]" />
                            {tr('Что делает', 'What it does')}
                          </div>
                          <p className="text-[var(--fg-secondary)] leading-snug">
                            {lang === 'EN' ? mod.descEn : mod.descRu}
                          </p>
                        </div>
                        <div className="p-3 rounded-xl bg-[var(--bg-card)]">
                          <div className="flex items-center gap-1.5 font-semibold text-[var(--fg-primary)] mb-1">
                            <MapPin className="w-3.5 h-3.5 text-[var(--aether-secondary)]" />
                            {tr('Где отображается', 'Where it applies')}
                          </div>
                          <p className="text-[var(--fg-secondary)] leading-snug">
                            {lang === 'EN' ? mod.whereEn : mod.whereRu}
                          </p>
                        </div>
                        <div className="p-3 rounded-xl bg-[var(--bg-card)]">
                          <div className="flex items-center gap-1.5 font-semibold text-[var(--fg-primary)] mb-1">
                            <Clock className="w-3.5 h-3.5 text-emerald-400" />
                            {tr('Когда полезно', 'When to use')}
                          </div>
                          <p className="text-[var(--fg-secondary)] leading-snug">
                            {lang === 'EN' ? mod.whenEn : mod.whenRu}
                          </p>
                        </div>
                      </div>

                      {/* Settings Table Grouped */}
                      <div className="space-y-3">
                        {groupSettings(mod).map(([groupTitle, list]) => (
                          <div key={groupTitle}>
                            <div className="flex items-center gap-1.5 text-[11.5px] font-semibold text-[var(--fg-muted)] mb-2 px-1">
                              <Sliders className="w-3 h-3" />
                              {groupTitle} ({list.length})
                            </div>
                            <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-2">
                              {list.map((s) => {
                                const liveVal = getSettingValue(mod.id, s.key);
                                return (
                                  <button
                                    key={s.key}
                                    type="button"
                                    onClick={() => openModuleInStudio(mod.id, s.key)}
                                    className="text-left p-2.5 rounded-xl bg-[var(--bg-elevated)] hover:bg-[var(--bg-card-hover)] border border-[var(--border-subtle)] hover:border-[var(--aether-accent)] transition-colors cursor-pointer"
                                  >
                                    <div className="flex items-center justify-between gap-2">
                                      <span className="text-[12.5px] font-semibold text-[var(--fg-primary)] truncate">
                                        {lang === 'EN' ? s.nameEn : s.nameRu}
                                      </span>
                                      <span className="font-mono-num text-[10px] px-1.5 py-0.5 rounded bg-[var(--bg-control)] text-[var(--fg-secondary)] shrink-0">
                                        {s.type}
                                      </span>
                                    </div>
                                    <div className="mt-1 text-[11px] font-mono-num text-[var(--fg-muted)] truncate">
                                      {s.type === 'number' && s.min !== undefined && s.max !== undefined
                                        ? `${s.min} – ${s.max} · now ${String(liveVal)}`
                                        : s.type === 'mode' && s.options
                                          ? `${s.options.length} ${tr('реж.', 'modes')} · ${String(liveVal)}`
                                          : s.type === 'boolean'
                                            ? liveVal ? tr('включено', 'on') : tr('выключено', 'off')
                                            : String(liveVal)}
                                    </div>
                                    {(lang === 'EN' ? s.descEn : s.descRu) && (
                                      <p className="mt-1 text-[11px] text-[var(--fg-secondary)] line-clamp-2">
                                        {lang === 'EN' ? s.descEn : s.descRu}
                                      </p>
                                    )}
                                  </button>
                                );
                              })}
                            </div>
                          </div>
                        ))}
                      </div>
                    </div>
                  )}
                </article>
              );
            })
          )}
        </div>
      </div>
    </section>
  );
}
