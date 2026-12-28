import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const repoRoot = path.resolve(__dirname, '../..');
const modDir = path.join(repoRoot, 'client/src/main/java/dev/aetherclient/client/module/impl');
const paletteFile = path.join(repoRoot, 'client/src/main/java/dev/aetherclient/client/theme/AetherPalette.java');
const configFile = path.join(repoRoot, 'client/src/main/java/dev/aetherclient/client/config/ConfigManager.java');
const hudDir = path.join(repoRoot, 'client/src/main/java/dev/aetherclient/client/hud/impl');
const outFile = path.join(__dirname, '../src/data/aetherCatalog.json');

function readJava(filePath) {
  return fs.readFileSync(filePath, 'utf8');
}

function unescapeJavaStr(s) {
  return s
    .replace(/\\"/g, '"')
    .replace(/\\n/g, '\n')
    .replace(/\\t/g, '\t')
    .replace(/\\\\/g, '\\');
}

function extractStringArgs(expr) {
  const results = [];
  const re = /"((?:\\.|[^"\\])*)"/g;
  let m;
  while ((m = re.exec(expr)) !== null) {
    results.push(unescapeJavaStr(m[1]));
  }
  return results;
}

function splitTopLevelArgs(argStr) {
  const args = [];
  let cur = '';
  let depth = 0;
  let inStr = false;
  let escaped = false;
  for (let i = 0; i < argStr.length; i++) {
    const ch = argStr[i];
    if (inStr) {
      cur += ch;
      if (escaped) {
        escaped = false;
      } else if (ch === '\\') {
        escaped = true;
      } else if (ch === '"') {
        inStr = false;
      }
      continue;
    }
    if (ch === '"') {
      inStr = true;
      cur += ch;
    } else if (ch === '(' || ch === '{' || ch === '[') {
      depth++;
      cur += ch;
    } else if (ch === ')' || ch === '}' || ch === ']') {
      depth--;
      cur += ch;
    } else if (ch === ',' && depth === 0) {
      args.push(cur.trim());
      cur = '';
    } else {
      cur += ch;
    }
  }
  if (cur.trim()) args.push(cur.trim());
  return args;
}

function findMatchingParen(src, openIdx) {
  let depth = 0;
  let inStr = false;
  let escaped = false;
  for (let i = openIdx; i < src.length; i++) {
    const ch = src[i];
    if (inStr) {
      if (escaped) escaped = false;
      else if (ch === '\\') escaped = true;
      else if (ch === '"') inStr = false;
      continue;
    }
    if (ch === '"') inStr = true;
    else if (ch === '(') depth++;
    else if (ch === ')') {
      depth--;
      if (depth === 0) return i;
    }
  }
  return -1;
}

function argbIntToHex(raw) {
  const m = raw.match(/0x([0-9a-fA-F]{6,8})/);
  if (!m) return { hex: '#7C5CFF', alpha: 1 };
  const val = m[1].padStart(8, 'F').toUpperCase();
  const a = parseInt(val.slice(0, 2), 16) / 255;
  const rgb = '#' + val.slice(2, 8);
  return { hex: rgb, alpha: Math.round(a * 100) / 100 };
}

function glfwKeyLabel(raw) {
  if (!raw) return 'NONE';
  if (raw.includes('UNKNOWN') || raw === '0') return 'NONE';
  const m = raw.match(/GLFW_KEY_([A-Z0-9_]+)/);
  if (m) {
    return m[1]
      .replace('RIGHT_SHIFT', 'RShift')
      .replace('LEFT_SHIFT', 'LShift')
      .replace('RIGHT_CONTROL', 'RCtrl')
      .replace('LEFT_CONTROL', 'LCtrl')
      .replace('MIDDLE', 'MMB');
  }
  return raw;
}

const WHERE_MAP = {
  VISUAL: {
    ru: '3D-мир и модели сущностей (через WorldToScreen / NanoVG)',
    en: '3D world & entity projections (WorldToScreen / NanoVG)',
  },
  WORLD: {
    ru: 'Небо, освещение, блоки, камера и атмосфера мира',
    en: 'Sky, lighting, blocks, camera & world atmosphere',
  },
  PLAYER: {
    ru: 'Модель игрока, руки от 1-го лица, броня и PvP-помощники',
    en: 'Player model, first-person hands, armor & PvP helpers',
  },
  HUD: {
    ru: 'Экранный оверлей поверх игры (настраивается в HUD Editor)',
    en: 'On-screen overlay (repositioned in HUD Editor)',
  },
  UTILITY: {
    ru: 'Чат, контейнеры, скриншоты, вейпоинты и управление',
    en: 'Chat, containers, screenshots, waypoints & input QoL',
  },
  CLIENT: {
    ru: 'Интерфейс ClickGUI, уведомления, темы, FPS и Discord RPC',
    en: 'ClickGUI interface, toasts, themes, FPS & Discord RPC',
  },
};

const WHEN_BY_ID = {
  clickgui: { ru: 'При нажатии RShift (или назначенного бинда)', en: 'When pressing RShift (or bound key)' },
  hud: { ru: 'Всегда в игре при активных виджетах HUD', en: 'Always in-game when HUD widgets are enabled' },
  targethud: { ru: 'При ударе или наведении на игрока/моба в бою', en: 'When hitting or targeting a player/mob in combat' },
  damage_vignette: { ru: 'При получении урона или низком здоровье', en: 'When taking damage or at low health' },
  hp_focus: { ru: 'Когда HP падает ниже выбранного порога', en: 'When HP drops below the configured threshold' },
  totem_effects: { ru: 'В момент срабатывания Тотема бессмертия', en: 'When a Totem of Undying pops' },
  durability_alert: { ru: 'Когда прочность брони/элитр/щита ниже порога', en: 'When armor/elytra/shield durability drops below threshold' },
  shulker_preview: { ru: 'При наведении курсора на шалкер в инвентаре', en: 'When hovering a shulker box in any container' },
  zoom: { ru: 'При удержании клавиши зума (колёсико меняет кратность)', en: 'While holding the zoom key (wheel adjusts zoom)' },
  free_look: { ru: 'При удержании клавиши свободного обзора', en: 'While holding the free-look key' },
  freecam: { ru: 'При включении камеры наблюдателя по бинду', en: 'When toggled on via keybind' },
  item_scroller: { ru: 'В открытом сундуке/инвентаре с Shift+Ctrl или колесом', en: 'Inside containers using Shift+Ctrl or mouse wheel' },
  chest_stealer: { ru: 'При открытии сундука или контейнера', en: 'When opening a chest or container screen' },
  click_pearl: { ru: 'По нажатию бинда (автоматически возвращает слот)', en: 'On hotkey press (restores previous slot automatically)' },
  fast_swap: { ru: 'По нажатию бинда (Тотем ↔ Сфера/Талисман)', en: 'On hotkey press (Totem ↔ Sphere/Talisman)' },
  mace_helper: { ru: 'Во время падения с булавой в руке', en: 'While falling with a mace equipped' },
  fps_reducer: { ru: 'Когда окно игры теряет фокус или сворачивается', en: 'When Minecraft loses focus or is minimized' },
  custom_bossbar: { ru: 'Когда активен любой босс или рейд-бар', en: 'Whenever any boss bar or raid bar is active' },
  scoreboard: { ru: 'Когда сервер отображает боковой скорборд', en: 'Whenever the server sends a sidebar scoreboard' },
  tablist: { ru: 'При удержании Tab в мультиплеере', en: 'While holding Tab in multiplayer' },
  pearl_predict: { ru: 'С эндер-жемчугом в руке или во время его полёта', en: 'When holding or tracking an airborne ender pearl' },
  tnt_timer: { ru: 'Когда рядом активирован динамит (TNT)', en: 'Whenever primed TNT is nearby' },
  screenshot_pro: { ru: 'При нажатии F2 (создание скриншота)', en: 'When pressing F2 to take a screenshot' },
  auto_text: { ru: 'При завершении матча (AutoGG) или хоткеях макросов', en: 'On match end (AutoGG) or macro hotkey press' },
  chat_enhancements: { ru: 'При получении сообщений или упоминании ника в чате', en: 'On incoming chat messages or player mentions' },
};

const DEFAULT_ENABLED_IDS = new Set([
  'clickgui',
  'hud',
  'targethud',
  'notifications',
  'crosshair',
  'custom_sky',
  'swing_anim',
  'viewmodel',
  'esp',
  'pearl_predict',
  'china_hat',
  'jump_circles',
  'custom_bossbar',
  'waypoints',
  'shulker_preview',
  'auto_sprint',
  'scoreboard',
  'hit_particles',
  'damage_vignette',
]);

function parseModuleFile(filePath) {
  const src = readJava(filePath);
  const className = path.basename(filePath, '.java');

  const superMatch = src.match(/super\s*\(\s*"([^"]+)"\s*,\s*"([^"]+)"\s*,\s*"([^"]+)"\s*,\s*Category\.([A-Z_]+)/);
  if (!superMatch) return null;

  const id = superMatch[1];
  const nameRu = unescapeJavaStr(superMatch[2]);
  const descRu = unescapeJavaStr(superMatch[3]);
  const category = superMatch[4];

  const enMatch = src.match(/setEn\s*\(\s*"((?:\\.|[^"\\])*)"\s*,\s*"((?:\\.|[^"\\])*)"\s*\)/);
  const nameEn = enMatch ? unescapeJavaStr(enMatch[1]) : nameRu;
  const descEn = enMatch ? unescapeJavaStr(enMatch[2]) : descRu;

  const settings = [];
  const fieldRe = /public\s+final\s+(BooleanSetting|NumberSetting|ModeSetting|ColorSetting|KeybindSetting)\s+(\w+)\s*=\s*addSetting\s*\(/g;
  let fm;
  while ((fm = fieldRe.exec(src)) !== null) {
    const javaType = fm[1];
    const fieldName = fm[2];
    const callOpenIdx = fm.index + fm[0].length - 1;
    const callCloseIdx = findMatchingParen(src, callOpenIdx);
    if (callCloseIdx === -1) continue;
    const chain = src.slice(callOpenIdx + 1, callCloseIdx);

    const ctorRe = new RegExp(`new\\s+${javaType}\\s*\\(`);
    const cm = ctorRe.exec(chain);
    if (!cm) continue;
    const ctorOpenIdx = cm.index + cm[0].length - 1;
    const ctorCloseIdx = findMatchingParen(chain, ctorOpenIdx);
    if (ctorCloseIdx === -1) continue;
    const ctorArgs = splitTopLevelArgs(chain.slice(ctorOpenIdx + 1, ctorCloseIdx));

    const key = extractStringArgs(ctorArgs[0] || '')[0] || fieldName;
    const sNameRu = extractStringArgs(ctorArgs[1] || '')[0] || fieldName;

    const withEnMatch = chain.match(/withEn\s*\(\s*"((?:\\.|[^"\\])*)"\s*\)/);
    const sNameEn = withEnMatch ? unescapeJavaStr(withEnMatch[1]) : sNameRu;

    const withGroupMatch = chain.match(/withGroup\s*\(\s*"((?:\\.|[^"\\])*)"\s*,\s*"((?:\\.|[^"\\])*)"\s*\)/);
    const groupRu = withGroupMatch ? unescapeJavaStr(withGroupMatch[1]) : 'Общие';
    const groupEn = withGroupMatch ? unescapeJavaStr(withGroupMatch[2]) : 'General';

    const withDescMatch = chain.match(/withDesc\s*\(\s*"((?:\\.|[^"\\])*)"\s*,\s*"((?:\\.|[^"\\])*)"\s*\)/);
    const sDescRu = withDescMatch ? unescapeJavaStr(withDescMatch[1]) : '';
    const sDescEn = withDescMatch ? unescapeJavaStr(withDescMatch[2]) : '';

  const visibleIf = (() => {
    const visIdx = chain.search(/visibleIf\s*\(/);
    if (visIdx === -1) return null;
    const openIdx = chain.indexOf('(', visIdx);
    const closeIdx = findMatchingParen(chain, openIdx);
    if (closeIdx === -1) return null;
    return chain.slice(openIdx + 1, closeIdx).trim();
  })();

    const base = {
      fieldName,
      key,
      nameRu: sNameRu,
      nameEn: sNameEn,
      groupRu,
      groupEn,
      descRu: sDescRu,
      descEn: sDescEn,
      visibleIf,
    };

    if (javaType === 'BooleanSetting') {
      const def = (ctorArgs[2] || 'false').includes('true');
      settings.push({ ...base, type: 'boolean', defaultValue: def });
    } else if (javaType === 'NumberSetting') {
      const def = parseFloat(ctorArgs[2] || '0');
      const min = parseFloat(ctorArgs[3] || '0');
      const max = parseFloat(ctorArgs[4] || '1');
      const step = parseFloat(ctorArgs[5] || '0.1');
      settings.push({
        ...base,
        type: 'number',
        defaultValue: Number.isFinite(def) ? def : 0,
        min: Number.isFinite(min) ? min : 0,
        max: Number.isFinite(max) ? max : 1,
        step: Number.isFinite(step) ? step : 0.1,
      });
    } else if (javaType === 'ModeSetting') {
      const def = extractStringArgs(ctorArgs[2] || '')[0] || '';
      const optsRu = ctorArgs.slice(3).flatMap(extractStringArgs);
      const enOptMatch = chain.match(/withEnOptions\s*\(([\s\S]*?)\)/);
      const optsEn = enOptMatch ? extractStringArgs(enOptMatch[1]) : optsRu;
      const ruOptMatch = chain.match(/withRuOptions\s*\(([\s\S]*?)\)/);
      const finalRu = ruOptMatch ? extractStringArgs(ruOptMatch[1]) : optsRu;
      settings.push({
        ...base,
        type: 'mode',
        defaultValue: def,
        options: optsRu,
        optionsRu: finalRu.length === optsRu.length ? finalRu : optsRu,
        optionsEn: optsEn.length === optsRu.length ? optsEn : optsRu,
      });
    } else if (javaType === 'ColorSetting') {
      const col = argbIntToHex(ctorArgs[2] || '0xFF7C5CFF');
      settings.push({
        ...base,
        type: 'color',
        defaultValue: col.hex,
        defaultAlpha: col.alpha,
      });
    } else if (javaType === 'KeybindSetting') {
      settings.push({
        ...base,
        type: 'keybind',
        defaultValue: glfwKeyLabel(ctorArgs[2] || ''),
      });
    }
  }

  const where = WHERE_MAP[category] || WHERE_MAP.VISUAL;
  const when = WHEN_BY_ID[id] || {
    ru: 'Активен сразу после включения переключателя (или по бинду)',
    en: 'Active immediately when toggled on (or via keybind)',
  };

  return {
    id,
    className,
    nameRu,
    nameEn,
    descRu,
    descEn,
    category,
    defaultEnabled: DEFAULT_ENABLED_IDS.has(id),
    whereRu: where.ru,
    whereEn: where.en,
    whenRu: when.ru,
    whenEn: when.en,
    settings,
  };
}

function parseThemePresets() {
  const src = readJava(paletteFile);
  const presets = [];
  const re = /([A-Z_]+)\s*\(\s*"([^"]+)"\s*,\s*"([^"]+)"\s*,\s*"([^"]+)"\s*,\s*(0x[0-9A-Fa-f]+)\s*,\s*(0x[0-9A-Fa-f]+)\s*,\s*(true|false)\s*\)/g;
  let m;
  while ((m = re.exec(src)) !== null) {
    presets.push({
      enumName: m[1],
      id: m[2],
      nameEn: m[3],
      nameRu: m[4],
      seedHex: argbIntToHex(m[5]).hex,
      secondaryHex: argbIntToHex(m[6]).hex,
      defaultDarkMode: m[7] === 'true',
    });
  }
  const materials = [];
  const matRe = /(LIQUID_GLASS|FROSTED_MATTE|OLED_DARK)\s*\(\s*"([^"]+)"\s*,\s*"([^"]+)"\s*,\s*"([^"]+)"\s*,\s*([0-9.]+)f\s*,\s*([0-9.]+)f\s*\)/g;
  while ((m = matRe.exec(src)) !== null) {
    materials.push({
      enumName: m[1],
      id: m[2],
      nameEn: m[3],
      nameRu: m[4],
      opacityBias: parseFloat(m[5]),
      blurWeight: parseFloat(m[6]),
    });
  }
  return { presets, materials };
}

function parseConfigPresets() {
  const src = readJava(configFile);
  const presets = [];
  const re = /([A-Z_]+)\s*\(\s*"([^"]+)"\s*,\s*"([^"]+)"\s*,\s*"([^"]+)"\s*,\s*"([^"]+)"\s*,\s*"([^"]+)"\s*,\s*(\d+)\s*\)/g;
  let m;
  while ((m = re.exec(src)) !== null) {
    presets.push({
      enumName: m[1],
      id: m[2],
      nameRu: m[3],
      nameEn: m[4],
      descRu: m[5],
      descEn: m[6],
      moduleCountHint: parseInt(m[7], 10),
    });
  }
  const enabledSets = {
    vanilla_clean: ['hud', 'zoom', 'auto_sprint', 'dynamic_fov', 'fullbright', 'chat_enhancements', 'notifications', 'screenshot_pro', 'toggle_sneak'],
    pvp_121: ['hud', 'targethud', 'custom_bossbar', 'crosshair', 'durability_alert', 'hit_sound', 'hit_particles', 'hit_color', 'damage_vignette', 'hp_focus', 'totem_effects', 'swing_anim', 'viewmodel', 'no_render', 'click_pearl', 'fast_swap', 'mace_helper', 'auto_sprint'],
    smp_crystal: ['hud', 'waypoints', 'chunk_borders', 'shulker_preview', 'pearl_predict', 'hole_esp', 'tnt_timer', 'item_esp', 'chest_stealer', 'item_scroller', 'inv_arranger', 'auto_tool', 'auto_tp_accept', 'auto_text', 'scoreboard', 'tablist', 'notifications'],
    cinematic: ['hud', 'custom_sky', 'ambience', 'time_changer', 'weather', 'world_particles', 'trails', 'jump_circles', 'breadcrumbs', 'china_hat', 'cosmetics', 'camera_tweaks', 'free_look', 'freecam', 'color_filter', 'motion_blur'],
    fps_boost: ['hud', 'fps_reducer', 'no_render', 'antiblind', 'fullbright', 'notifications'],
  };
  return presets.map((p) => ({
    ...p,
    enabledModuleIds: enabledSets[p.id] || ['hud'],
  }));
}

const HUD_WIDGETS = [
  { id: 'watermark', nameRu: 'Водяной знак', nameEn: 'Watermark', toggleField: 'watermark', scaleField: 'scaleWatermark', x: 14, y: 14, w: 224, h: 30, descRu: 'Бренд Aether, FPS, пинг, IP сервера и часы', descEn: 'Aether brand, FPS, ping, server IP & clock', category: 'Info' },
  { id: 'dynamic_island', nameRu: 'Dynamic Island', nameEn: 'Dynamic Island', toggleField: 'dynamic_island', scaleField: 'scaleIsland', x: 410, y: 12, w: 196, h: 30, descRu: 'Умная капсула с морфингом Idle / Media / Combat / Alerts', descEn: 'Spring-morphing pill: Idle / Media / Combat / Alerts', category: 'Status' },
  { id: 'compass', nameRu: 'Компас', nameEn: 'Compass', toggleField: 'compass', scaleField: 'scaleCompass', x: 372, y: 48, w: 270, h: 28, descRu: 'Лента сторон света N/E/S/W с биомом и градусами', descEn: 'N/E/S/W bearing ribbon with biome & degrees', category: 'World' },
  { id: 'arraylist', nameRu: 'Список модулей', nameEn: 'Module List', toggleField: 'arraylist', scaleField: 'scaleArrayList', x: 868, y: 14, w: 138, h: 170, descRu: 'Активные модули с плавными анимациями и суффиксами', descEn: 'Active modules with smooth toggle animations & suffixes', category: 'Info' },
  { id: 'coords', nameRu: 'Координаты', nameEn: 'Coordinates', toggleField: 'coords', scaleField: 'scaleCoords', x: 14, y: 52, w: 178, h: 46, descRu: 'X/Y/Z, биом, чанк и направление взгляда', descEn: 'X/Y/Z, biome, chunk coords & facing axis', category: 'World' },
  { id: 'keystrokes', nameRu: 'Keystrokes и CPS', nameEn: 'Keystrokes & CPS', toggleField: 'keystrokes', scaleField: 'scaleKeystrokes', x: 14, y: 108, w: 132, h: 118, descRu: 'Реальные бинды MC, CPS спарклайн, Space и трекпад мыши', descEn: 'Live MC binds, CPS sparkline, Space & mouse pad', category: 'PvP' },
  { id: 'radar', nameRu: 'Мини-радар', nameEn: 'Mini Radar', toggleField: 'radar', scaleField: 'scaleRadar', x: 14, y: 238, w: 108, h: 108, descRu: 'Круговой радар с прижатием дальних целей к ободу', descEn: 'Circular radar with radial rim clamping & FOV cone', category: 'World' },
  { id: 'target_hud', nameRu: 'Target HUD', nameEn: 'Target HUD', toggleField: 'targethud', moduleToggle: 'targethud', scaleField: 'scaleTarget', x: 422, y: 318, w: 184, h: 52, descRu: 'Карточка цели с головой, 5 стилями HP и бронёй', descEn: 'Target card with skin head, 5 HP bar styles & armor', category: 'PvP' },
  { id: 'armor', nameRu: 'Броня и руки', nameEn: 'Armor & Hands', toggleField: 'armor', scaleField: 'scaleArmor', x: 356, y: 472, w: 196, h: 36, descRu: 'Прочность брони, сокращения чар (P4 U3 M) и пульс <20%', descEn: 'Armor durability, enchant tags (P4 U3 M) & low pulse', category: 'PvP' },
  { id: 'armor_pro', nameRu: 'Броня Pro', nameEn: 'Armor Pro', toggleField: 'armor_pro', scaleField: 'scaleArmorPro', x: 14, y: 358, w: 138, h: 92, descRu: 'Вертикальный Pro-список всех слотов брони', descEn: 'Vertical detailed Pro list for all armor slots', category: 'PvP' },
  { id: 'potions', nameRu: 'Эффекты зелий', nameEn: 'Potions', toggleField: 'potions', scaleField: 'scalePotions', x: 856, y: 210, w: 150, h: 78, descRu: 'Таймеры эффектов с миганием <10с и компактной полосой', descEn: 'Effect timers with <10s blink & compact strip mode', category: 'Status' },
  { id: 'cooldowns', nameRu: 'Кулдауны', nameEn: 'Cooldowns', toggleField: 'cooldowns', scaleField: 'scaleCooldowns', x: 856, y: 298, w: 150, h: 68, descRu: 'Предметы 1.21 (Wind Charge, Mace, Pearl) с кольцами', descEn: '1.21 items (Wind Charge, Mace, Pearl) with radial rings', category: 'PvP' },
  { id: 'combo_counter', nameRu: 'Комбо и дистанция', nameEn: 'Combo & Reach', toggleField: 'combo_counter', scaleField: 'scaleCombo', x: 642, y: 322, w: 120, h: 42, descRu: 'Счётчик ударов без накрутки и реальная дистанция AABB', descEn: 'Hit-gated combo counter & eye-to-AABB reach', category: 'PvP' },
  { id: 'media_player', nameRu: 'Медиа-плеер', nameEn: 'Media Player', toggleField: 'show_media_player', scaleField: 'scaleMediaPlayer', x: 790, y: 492, w: 216, h: 48, descRu: 'Now Playing (MPRIS/SMTC) с эквалайзером и прогрессом', descEn: 'Now Playing (MPRIS/SMTC) with equalizer & progress', category: 'Media' },
  { id: 'item_counter', nameRu: 'Счётчик ресурсов', nameEn: 'PvP Item Counter', toggleField: 'show_item_counter', scaleField: 'scaleItemCounter', x: 162, y: 482, w: 184, h: 36, descRu: 'Тотемы, чарки, пёрлы, заряды ветра и кристаллы', descEn: 'Totems, gapples, pearls, wind charges & crystals', category: 'PvP' },
  { id: 'clock_memory', nameRu: 'Часы / ОЗУ / TPS', nameEn: 'Clock & RAM/TPS', toggleField: 'show_clock_memory', scaleField: 'scaleClockMemory', x: 822, y: 376, w: 184, h: 44, descRu: 'Время, день MC, память JVM и расчётный TPS сервера', descEn: 'Clock, MC day, JVM RAM bar & estimated server TPS', category: 'Info' },
  { id: 'stopwatch', nameRu: 'Секундомер', nameEn: 'Stopwatch', toggleField: 'show_stopwatch', scaleField: 'scaleStopwatch', x: 164, y: 112, w: 124, h: 36, descRu: 'Таймер на хоткеях со сплит-кругами и миллисекундами', descEn: 'Hotkey stopwatch with split laps & centiseconds', category: 'Utility' },
  { id: 'session_stats', nameRu: 'Статистика сессии', nameEn: 'Session Stats', toggleField: 'session_stats', scaleField: 'scaleSessionStats', x: 834, y: 430, w: 172, h: 52, descRu: 'Время, дистанция, K/D, тотемы и средний FPS', descEn: 'Playtime, distance, K/D, totems & average FPS', category: 'Info' },
  { id: 'hotkeys', nameRu: 'Активные бинды', nameEn: 'Keybinds List', toggleField: 'hotkeys', scaleField: 'scaleHotkeys', x: 164, y: 158, w: 126, h: 66, descRu: 'Компактный список всех забинженных модулей', descEn: 'Compact list of active keybound modules', category: 'Info' },
  { id: 'fps_ping', nameRu: 'График FPS/пинг', nameEn: 'FPS & Ping Graph', toggleField: 'fps_ping', scaleField: 'scaleFpsPing', x: 164, y: 236, w: 152, h: 56, descRu: 'Живой график кадров и сетевой задержки', descEn: 'Live frame rate and network latency sparkline', category: 'Info' },
  { id: 'speedometer', nameRu: 'Спидометр', nameEn: 'Speedometer', toggleField: 'speedometer', scaleField: 'scaleSpeedometer', x: 164, y: 302, w: 116, h: 42, descRu: 'Текущая скорость перемещения в блоках/сек', descEn: 'Current movement speed in blocks per second', category: 'World' },
  { id: 'inventory', nameRu: 'Инвентарь (3×9)', nameEn: 'Inventory (3×9)', toggleField: 'inventory', scaleField: 'scaleInventory', x: 356, y: 388, w: 204, h: 74, descRu: 'Прозрачное превью слотов инвентаря в бою', descEn: 'Frosted 3×9 inventory preview during gameplay', category: 'Utility' },
  { id: 'stats', nameRu: 'Скорость и статус', nameEn: 'Speed & Status', toggleField: 'stats', scaleField: 'scaleStats', x: 14, y: 462, w: 136, h: 40, descRu: 'Компактный блок скорости BPS и координат', descEn: 'Compact BPS speed and player status strip', category: 'Info' },
];

const CHAT_COMMANDS = [
  { cmd: '.help', ru: 'Показать все команды клиента', en: 'List all available client commands' },
  { cmd: '.toggle <module>', ru: 'Включить или выключить модуль из чата', en: 'Toggle any module directly from chat' },
  { cmd: '.bind <module> <key>', ru: 'Назначить или сбросить бинд модуля (0-9, F1-F12, M3...)', en: 'Bind or clear a module hotkey (0-9, F1-F12, M3...)' },
  { cmd: '.config <save|load|list|delete>', ru: 'Управление профилями конфигурации', en: 'Manage saved configuration profiles' },
  { cmd: '.preset <id|undo>', ru: 'Применить один из 5 пресетов или откатить', en: 'Apply one of the 5 presets or undo last preset' },
  { cmd: '.wp <add|remove|list>', ru: 'Создать, удалить или просмотреть 3D-метки', en: 'Create, remove, or list 3D waypoints' },
  { cmd: '.friend <add|remove|list>', ru: 'Управление белым списком друзей', en: 'Manage the friends whitelist' },
  { cmd: '.macro set <1-4> <text>', ru: 'Настроить чат-макросы для AutoText', en: 'Configure AutoText chat macros 1-4' },
  { cmd: '.nick <alias>', ru: 'Задать кастомный ник для NameProtect', en: 'Set custom alias for NameProtect' },
  { cmd: '.invsave', ru: 'Сохранить текущую раскладку для InventoryArranger', en: 'Save current inventory layout for InventoryArranger' },
];

const modFiles = fs.readdirSync(modDir).filter((f) => f.endsWith('.java')).sort();
const modules = modFiles.map((f) => parseModuleFile(path.join(modDir, f))).filter(Boolean);
const { presets: themePresets, materials: glassMaterials } = parseThemePresets();
const configPresets = parseConfigPresets();
const hudFilesCount = fs.readdirSync(hudDir).filter((f) => f.endsWith('.java')).length;

const totalSettings = modules.reduce((sum, m) => sum + m.settings.length, 0);

const catalog = {
  meta: {
    version: '1.3.1',
    minecraft: '1.21.11',
    loader: 'Fabric',
    moduleCount: modules.length,
    settingCount: totalSettings,
    hudWidgetCount: hudFilesCount,
    hookedClasses: 22,
    compatibleMods: '48+',
    generatedAt: new Date().toISOString(),
    downloads: [
      { id: 'appimage', name: 'AetherLauncher.AppImage', platform: 'Linux x64', descRu: 'Портативный образ со встроенным JRE + jdk.attach', descEn: 'Portable bundle with embedded JRE + jdk.attach', size: '113 MB', url: 'https://github.com/blinoed-UWU/AetherClient/releases/latest/download/AetherLauncher.AppImage' },
      { id: 'exe', name: 'AetherLauncher.exe', platform: 'Windows x64', descRu: 'Нативный исполняемый файл со встроенным агентом', descEn: 'Native Windows executable with embedded agent', size: '90 MB', url: 'https://github.com/blinoed-UWU/AetherClient/releases/latest/download/AetherLauncher.exe' },
      { id: 'jar', name: 'AetherLauncher.jar', platform: 'Java 21+', descRu: 'Кроссплатформенный Uber JAR для любой ОС', descEn: 'Cross-platform Uber JAR for any OS', size: '86 MB', url: 'https://github.com/blinoed-UWU/AetherClient/releases/latest/download/AetherLauncher.jar' },
      { id: 'agent', name: 'aether-agent.jar', platform: 'Fabric Agent', descRu: 'Автономный Java-агент для -javaagent и attach', descEn: 'Standalone Java agent for -javaagent & dynamic attach', size: '3.8 MB', url: 'https://github.com/blinoed-UWU/AetherClient/releases/latest/download/aether-agent.jar' },
      { id: 'zip', name: 'AetherLauncher.zip', platform: 'Full Bundle', descRu: 'Общий архив со всеми дистрибутивами', descEn: 'All-in-one archive with every build artifact', size: '285 MB', url: 'https://github.com/blinoed-UWU/AetherClient/releases/latest/download/AetherLauncher.zip' },
    ],
    compatibleModList: ['Sodium', 'Lithium', 'Iris', 'Flashback', 'ImmediatelyFast', 'Zoomify', 'ShulkerBoxTooltip', 'Xaero Minimap', 'ModMenu', 'EntityCulling', 'FerriteCore', 'MoreCulling', 'VoiceChat', 'EMF / ETF', 'LambDynamicLights', 'ModernFix'],
  },
  categories: [
    { id: 'VISUAL', nameRu: 'Визуалы', nameEn: 'Visual' },
    { id: 'WORLD', nameRu: 'Мир', nameEn: 'World' },
    { id: 'PLAYER', nameRu: 'Игрок', nameEn: 'Player' },
    { id: 'HUD', nameRu: 'HUD', nameEn: 'HUD' },
    { id: 'UTILITY', nameRu: 'Утилиты', nameEn: 'Utility' },
    { id: 'CLIENT', nameRu: 'Клиент', nameEn: 'Client' },
  ],
  themePresets,
  glassMaterials,
  configPresets,
  hudWidgets: HUD_WIDGETS,
  chatCommands: CHAT_COMMANDS,
  modules,
};

fs.mkdirSync(path.dirname(outFile), { recursive: true });
fs.writeFileSync(outFile, JSON.stringify(catalog) + '\n', 'utf8');
console.log(`Extracted ${modules.length} modules, ${totalSettings} settings, ${hudFilesCount} HUD widgets, ${themePresets.length} themes, ${configPresets.length} presets -> ${outFile}`);
