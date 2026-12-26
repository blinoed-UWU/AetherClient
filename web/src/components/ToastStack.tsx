import { AnimatePresence, motion } from 'framer-motion';
import { useAetherStore } from '../state/useAetherStore';

export function ToastStack() {
  const { toasts } = useAetherStore();

  return (
    <div
      className="fixed bottom-5 right-5 z-50 flex flex-col gap-2 pointer-events-none max-w-[320px]"
      aria-live="polite"
      aria-atomic="false"
    >
      <AnimatePresence initial={false}>
        {toasts.map((toast) => (
          <motion.div
            key={toast.id}
            initial={{ opacity: 0, x: 24, scale: 0.96 }}
            animate={{ opacity: 1, x: 0, scale: 1 }}
            exit={{ opacity: 0, x: 20, scale: 0.96 }}
            transition={{ duration: 0.22, ease: [0.23, 1, 0.32, 1] }}
            className="glass-panel rounded-xl px-3.5 py-2.5 flex items-center gap-3 pointer-events-auto"
          >
            <span
              className="w-2.5 h-2.5 rounded-full shrink-0"
              style={{
                backgroundColor: toast.color,
                boxShadow: `0 0 10px ${toast.color}88`,
              }}
            />
            <div className="min-w-0">
              <div className="text-[12.5px] font-semibold text-[var(--fg-primary)] truncate">
                {toast.title}
              </div>
              <div className="text-[11px] text-[var(--fg-secondary)] truncate">
                {toast.body}
              </div>
            </div>
          </motion.div>
        ))}
      </AnimatePresence>
    </div>
  );
}
