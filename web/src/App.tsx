import { lazy, Suspense } from 'react';
import { HeroShowcase } from './components/HeroShowcase';
import { Navbar } from './components/Navbar';
import { ToastStack } from './components/ToastStack';
import { AetherStoreProvider } from './state/useAetherStore';

const ModuleExplorer = lazy(() =>
  import('./components/ModuleExplorer').then((m) => ({ default: m.ModuleExplorer }))
);
const LauncherShowcase = lazy(() =>
  import('./components/LauncherShowcase').then((m) => ({ default: m.LauncherShowcase }))
);
const ArchitectureAndDownload = lazy(() =>
  import('./components/ArchitectureAndDownload').then((m) => ({ default: m.ArchitectureAndDownload }))
);
const CommandPalette = lazy(() =>
  import('./components/CommandPalette').then((m) => ({ default: m.CommandPalette }))
);

export function App() {
  return (
    <AetherStoreProvider>
      <div className="min-h-screen flex flex-col">
        <a
          href="#studio"
          className="sr-only focus:not-sr-only focus:fixed focus:top-3 focus:left-3 focus:z-50 focus:px-4 focus:py-2 focus:rounded-lg focus:bg-[var(--aether-accent)] focus:text-[var(--aether-on-accent)] focus:font-semibold"
        >
          Перейти к студии / Skip to Studio
        </a>
        <Navbar />
        <main className="flex-1">
          <HeroShowcase />
          <Suspense fallback={<div className="py-16 text-center text-sm text-[var(--fg-muted)]">Загрузка…</div>}>
            <ModuleExplorer />
            <LauncherShowcase />
            <ArchitectureAndDownload />
          </Suspense>
        </main>
        <Suspense fallback={null}>
          <CommandPalette />
        </Suspense>
        <ToastStack />
      </div>
    </AetherStoreProvider>
  );
}
export default App;
