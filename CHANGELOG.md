# Changelog

All notable changes to AetherClient, AetherLauncher, and the Interactive Web Studio are documented in this file.

## [1.3.1] — 2026-12-28

### Fixed
- **Agent & Bridge**: Converted `FireOverlayAdapter` and `ItemPhysicsAdapter` to real ASM `try/finally` exception handlers so callee exceptions never leak `MatrixStack.push()`. Added `SESSION_GENERATION` guard to stop stale `Aether-UnloadGC` from tearing down freshly re-injected clients. Halted infinite bootstrap retries on fatal error, reverted partial transforms on failure, closed superseded `URLClassLoader`s in `AetherAgentLoader`, tightened `method_1736` descriptor, and ran `unloadHandler` outside the `AetherBridge` monitor.
- **Client**: Fixed `HitColor` `"Пульсация"` mode mismatch, wired `secondaryColor` in `"Градиент"` mode, and moved timing to a `START_NANOS` baseline to eliminate long-uptime float jitter. Fixed HUD Editor Inspector `1.0x` reset vs slider hitbox overlap, disappearing gear badge hover bug, and widened Cyrillic `"Сетка"` chip. Preserved `ctx.hitsEnabled` across `ModulesView` / tabs when Command Palette is open, guarded `panicKey` against screens/inputs, dispatched mouse binds cleanly, fixed `Freecam` dummy invisibility & rotational stutter, fixed `ZoomModule` smooth scroll-release FOV decay, fixed `McTextureBridge` pack icon handle leak, disabled `GL_STENCIL_TEST` in `KawaseBlur`/`GlStateGuard`, fixed `FriendsTab` early loop break, scissored `InfoTab` telemetry card, fixed `CommandPaletteOverlay` clear button hitbox, anchored group collapse on stable `getGroupKey()`, and guarded `ToastManager` trim.
- **Launcher**: Eliminated all Kotlin compiler warnings (AutoMirrored icons, removed unnecessary cast & unused imports/declarations/fonts). Fixed debounced `updateSettings` dirty-flag loss, `Main.kt` resize `collectLatest` & conditional Escape handling, auto-clean `-javaagent` race against pre-existing MC PIDs, conflicting `-Xmx` stripping in `applyRamAndGcToCfg`, 3 phantom module IDs in templates, friend `+` validation hint, `customInstancesDir` validation, disabled `Apply` on invalid HEX, `RAM / GC` gating for non-direct-launch instances, download cancellation `ensureActive()`, and clearer OTA save path message.
- **Web Studio**: Eliminated 10 FPS whole-app re-render storm from `simStopwatchSec`, wired real `HudModule` snake_case widget visibility toggling (plus `target_hud` module toggle), fixed 4 invalid preset IDs, fixed 24 truncated `visibleIf` lambda expressions, wired live `--aether-opacity`, fixed misspelled `GameSceneCanvas` setting keys (`twinkle_spd`, `aurora`, `aurora_spd`), fixed `ModuleLivePreview` keys (`hud`/`scoreboard`), fixed `reduced-motion` redraw & pause control, synced `ColorPickerPopover` on reset, fixed `RShift` hotkey and `CommandPalette` HUD Editor mode switch, fixed `CKM` → `СКМ`, and upgraded WCAG AA contrast (`--fg-muted` & gamma-decoded `contrastOnAccent`).

### Added
- Interactive `.chat` command console inside the Web Studio ClickGUI `Info` tab.
- Full `aether://` config import alongside UTF-8 export in the Web Studio.
- Interactive per-widget toggles in the Web Studio ClickGUI `HUD` tab.
- Keyboard accessibility (`Role.Switch` semantics in Launcher, focus trap/ARIA/scroll lock in Web `CommandPalette`, skip link, valid `<dl>`, `tabIndex` HUD nudging).
- Bundle splitting (`manualChunks` + `React.lazy`, dropped unused `framer-motion`) and full SEO/OpenGraph/JSON-LD metadata in `web/index.html`.
- GitHub Actions CI & Pages deployment workflows, Issue/PR templates, `SECURITY.md`, and `CHANGELOG.md`.

## [1.3.0] — 2026-12-26
- Expanded to 77 modules (854 settings) and 23 HUD widgets with sculpted Liquid Glass ClickGUI (`720×468`), 8 live NanoVG previews, status footer, `Ctrl+K` Spotlight, launcher Mini-ClickGUI preview, and Interactive Web Studio.

## [1.2.0] — 2026-12-16
- Redesign to 69 modules, 19 HUD widgets, minimalist launcher with bundled `jdk.attach`, and Mixin-safe selective ASM agent (22 MC 1.21.11 classes).
