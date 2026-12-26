import { MotionConfig } from 'framer-motion';
import { ArchitectureAndDownload } from './components/ArchitectureAndDownload';
import { CommandPalette } from './components/CommandPalette';
import { HeroShowcase } from './components/HeroShowcase';
import { LauncherShowcase } from './components/LauncherShowcase';
import { ModuleExplorer } from './components/ModuleExplorer';
import { Navbar } from './components/Navbar';
import { ToastStack } from './components/ToastStack';
import { AetherStoreProvider } from './state/useAetherStore';

export function App() {
  return (
    <MotionConfig reducedMotion="user">
      <AetherStoreProvider>
        <div className="min-h-screen flex flex-col">
          <Navbar />
          <main className="flex-1">
            <HeroShowcase />
            <ModuleExplorer />
            <LauncherShowcase />
            <ArchitectureAndDownload />
          </main>
          <CommandPalette />
          <ToastStack />
        </div>
      </AetherStoreProvider>
    </MotionConfig>
  );
}
export default App;
