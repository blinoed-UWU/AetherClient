import { useEffect, useRef } from 'react';
import { useAetherStore } from '../state/useAetherStore';

const SCENES = {
  aurora: {
    skyTop: '#050814',
    skyMid: '#0d1930',
    skyLow: '#1b2b4a',
    horizon: '#284569',
    groundFar: '#0c1524',
    groundMid: '#08101c',
    groundNear: '#050a12',
    sunColor: '#c4e4ff',
  },
  dusk: {
    skyTop: '#0f0b1e',
    skyMid: '#281838',
    skyLow: '#5c2a4d',
    horizon: '#a34a54',
    groundFar: '#1d1226',
    groundMid: '#130c1a',
    groundNear: '#0b0710',
    sunColor: '#ffb57c',
  },
  pvp: {
    skyTop: '#090d16',
    skyMid: '#161c2e',
    skyLow: '#2b2438',
    horizon: '#473654',
    groundFar: '#161922',
    groundMid: '#11131a',
    groundNear: '#0a0b10',
    sunColor: '#e2d7ff',
  },
  end: {
    skyTop: '#06030d',
    skyMid: '#0e071a',
    skyLow: '#1a0d2e',
    horizon: '#2d1447',
    groundFar: '#17131f',
    groundMid: '#120f17',
    groundNear: '#0b080e',
    sunColor: '#d9b2ff',
  },
} as const;

export function GameSceneCanvas() {
  const canvasRef = useRef<HTMLCanvasElement | null>(null);
  const storeRef = useRef(useAetherStore());
  const store = useAetherStore();
  storeRef.current = store;

  useEffect(() => {
    const canvas = canvasRef.current;
    if (!canvas) return;
    const ctx = canvas.getContext('2d');
    if (!ctx) return;

    let rafId = 0;
    let startTime = performance.now();
    const reduceMotion = window.matchMedia('(prefers-reduced-motion: reduce)').matches;

    const stars = Array.from({ length: 78 }, (_, i) => ({
      x: ((i * 73.13) % 100) / 100,
      y: ((i * 41.77) % 58) / 100,
      r: (i % 3 === 0 ? 1.5 : 0.9),
      phase: i * 1.13,
    }));

    const particles = Array.from({ length: 24 }, (_, i) => ({
      x: ((i * 53.7) % 100) / 100,
      y: ((i * 31.9) % 100) / 100,
      vx: ((i % 2 === 0 ? 1 : -1) * (0.008 + (i % 5) * 0.003)),
      vy: -(0.012 + (i % 4) * 0.005),
      size: 2 + (i % 3),
    }));

    const resize = () => {
      const rect = canvas.getBoundingClientRect();
      const dpr = Math.min(window.devicePixelRatio || 1, 2);
      canvas.width = Math.max(1, Math.floor(rect.width * dpr));
      canvas.height = Math.max(1, Math.floor(rect.height * dpr));
      ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
    };

    resize();
    const ro = new ResizeObserver(resize);
    ro.observe(canvas);

    const draw = (now: number) => {
      const st = storeRef.current;
      const rect = canvas.getBoundingClientRect();
      const w = rect.width;
      const h = rect.height;
      const isPaused = reduceMotion || st.canvasPaused;
      const t = isPaused ? 0 : (now - startTime) * 0.001;
      const palette = SCENES[st.sceneMode];

      const customSkyOn = st.enabledModules.custom_sky;
      const accent = st.accentHex;
      const secondary = st.secondaryHex;

      // Sky gradient
      const sky = ctx.createLinearGradient(0, 0, 0, h * 0.72);
      if (customSkyOn) {
        sky.addColorStop(0, palette.skyTop);
        sky.addColorStop(0.5, palette.skyMid);
        sky.addColorStop(1, palette.horizon);
      } else {
        sky.addColorStop(0, '#0f1629');
        sky.addColorStop(0.6, '#1f2c47');
        sky.addColorStop(1, '#324461');
      }
      ctx.fillStyle = sky;
      ctx.fillRect(0, 0, w, h);

      // Zoom subtle magnification around center
      ctx.save();
      if (st.simZooming) {
        ctx.translate(w / 2, h / 2);
        ctx.scale(1.42, 1.42);
        ctx.translate(-w / 2, -h / 2);
      }

      // Celestial sun/moon
      const moonX = w * 0.74;
      const moonY = h * 0.22;
      const sunScale = customSkyOn ? Number(st.getSettingValue('custom_sky', 'sun_moon_scale') || 1) : 1;
      const moonGlow = ctx.createRadialGradient(moonX, moonY, 6, moonX, moonY, 90 * sunScale);
      moonGlow.addColorStop(0, palette.sunColor + '66');
      moonGlow.addColorStop(0.4, accent + '26');
      moonGlow.addColorStop(1, 'transparent');
      ctx.fillStyle = moonGlow;
      ctx.beginPath();
      ctx.arc(moonX, moonY, 90 * sunScale, 0, Math.PI * 2);
      ctx.fill();
      ctx.fillStyle = palette.sunColor;
      ctx.beginPath();
      ctx.roundRect(moonX - 16 * sunScale, moonY - 16 * sunScale, 32 * sunScale, 32 * sunScale, 4);
      ctx.fill();

      // Twinkling stars (exact key twinkle_spd & stars toggle)
      const starsOn = !customSkyOn || Boolean(st.getSettingValue('custom_sky', 'stars') ?? true);
      const twinkle = customSkyOn ? Number(st.getSettingValue('custom_sky', 'twinkle_spd') || 1.2) : 0.6;
      if (starsOn) {
        for (const s of stars) {
          const a = 0.25 + 0.65 * (0.5 + 0.5 * Math.sin(t * twinkle + s.phase));
          ctx.fillStyle = `rgba(255,255,255,${a.toFixed(2)})`;
          ctx.fillRect(s.x * w, s.y * h, s.r, s.r);
        }
      }

      // Animated Aurora ribbons when CustomSky is active (exact keys: aurora, aurora_spd)
      if (customSkyOn && (Boolean(st.getSettingValue('custom_sky', 'aurora')) || st.sceneMode === 'aurora' || st.sceneMode === 'end')) {
        const auroraSpd = Number(st.getSettingValue('custom_sky', 'aurora_spd') || 1);
        for (let band = 0; band < 3; band++) {
          ctx.beginPath();
          const baseY = h * (0.20 + band * 0.085);
          ctx.moveTo(0, baseY);
          for (let px = 0; px <= w; px += 28) {
            const wave = Math.sin(px * 0.0055 + t * 0.45 * auroraSpd + band * 1.9) * 26
              + Math.cos(px * 0.011 - t * 0.3 * auroraSpd + band) * 12;
            ctx.lineTo(px, baseY + wave);
          }
          ctx.lineTo(w, baseY + 110);
          ctx.lineTo(0, baseY + 110);
          ctx.closePath();
          const grad = ctx.createLinearGradient(0, baseY - 20, 0, baseY + 95);
          const col = band % 2 === 0 ? accent : secondary;
          grad.addColorStop(0, 'transparent');
          grad.addColorStop(0.32, col + '36');
          grad.addColorStop(0.65, '#34d39922');
          grad.addColorStop(1, 'transparent');
          ctx.fillStyle = grad;
          ctx.fill();
        }
      }

      // Voxel horizon mountain silhouettes
      const drawVoxelRidge = (yBase: number, color: string, stepW: number, seed: number, amp: number) => {
        ctx.fillStyle = color;
        ctx.beginPath();
        ctx.moveTo(0, h);
        for (let x = 0; x <= w + stepW; x += stepW) {
          const idx = Math.floor(x / stepW);
          const heightStep = Math.floor((Math.sin(idx * 0.48 + seed) * 0.5 + Math.cos(idx * 0.21 + seed * 2) * 0.5) * amp);
          const y = Math.round((yBase - heightStep) / 8) * 8;
          ctx.lineTo(x, y);
          ctx.lineTo(x + stepW, y);
        }
        ctx.lineTo(w, h);
        ctx.closePath();
        ctx.fill();
      };

      drawVoxelRidge(h * 0.62, palette.groundFar, 28, 1.3, 46);
      drawVoxelRidge(h * 0.69, palette.groundMid, 22, 4.1, 32);

      // Perspective voxel ground plane
      const groundY = h * 0.72;
      const gGrad = ctx.createLinearGradient(0, groundY, 0, h);
      gGrad.addColorStop(0, palette.groundNear);
      gGrad.addColorStop(1, '#04060b');
      ctx.fillStyle = gGrad;
      ctx.fillRect(0, groundY, w, h - groundY);

      // Subtle perspective grid (always crisp voxel depth; highlights when ChunkBorders enabled)
      const chunkOn = st.enabledModules.chunk_borders;
      ctx.strokeStyle = chunkOn ? accent + '66' : 'rgba(255,255,255,0.045)';
      ctx.lineWidth = chunkOn ? 1.2 : 0.7;
      for (let i = -8; i <= 8; i++) {
        ctx.beginPath();
        ctx.moveTo(w * 0.5 + i * 32, groundY);
        ctx.lineTo(w * 0.5 + i * 165, h);
        ctx.stroke();
      }
      for (let row = 0; row < 7; row++) {
        const p = Math.pow(row / 6, 1.65);
        const y = groundY + p * (h - groundY);
        ctx.beginPath();
        ctx.moveTo(0, y);
        ctx.lineTo(w, y);
        ctx.stroke();
      }

      // Chunk corner vertical pillars if ChunkBorders enabled
      if (chunkOn) {
        ctx.strokeStyle = '#fbbf2466';
        ctx.lineWidth = 1.4;
        for (const cx of [w * 0.24, w * 0.76]) {
          ctx.beginPath();
          ctx.moveTo(cx, groundY - 120);
          ctx.lineTo(cx, groundY + 45);
          ctx.stroke();
        }
      }

      // PearlPredict ballistic arc
      if (st.enabledModules.pearl_predict) {
        const sx = w * 0.28;
        const sy = h * 0.70;
        const ex = w * 0.67;
        const ey = h * 0.77;
        const pGrad = ctx.createLinearGradient(sx, sy, ex, ey);
        pGrad.addColorStop(0, accent + 'cc');
        pGrad.addColorStop(1, secondary + 'ee');
        ctx.strokeStyle = pGrad;
        ctx.lineWidth = 2.2;
        ctx.setLineDash([6, 5]);
        ctx.beginPath();
        ctx.moveTo(sx, sy);
        ctx.quadraticCurveTo(w * 0.47, h * 0.30, ex, ey);
        ctx.stroke();
        ctx.setLineDash([]);

        const pulse = 1 + Math.sin(t * 4) * 0.14;
        ctx.strokeStyle = secondary + 'cc';
        ctx.lineWidth = 1.6;
        ctx.beginPath();
        ctx.ellipse(ex, ey, 22 * pulse, 7 * pulse, 0, 0, Math.PI * 2);
        ctx.stroke();
      }

      // JumpCircles expanding ripples
      if (st.enabledModules.jump_circles) {
        for (let c = 0; c < 2; c++) {
          const p = (t * 0.45 + c * 0.5) % 1;
          const r = 14 + p * 68;
          ctx.strokeStyle = accent + Math.round((1 - p) * 145).toString(16).padStart(2, '0');
          ctx.lineWidth = 2 * (1 - p * 0.6);
          ctx.beginPath();
          ctx.ellipse(w * 0.33, h * 0.80, r, r * 0.28, 0, 0, Math.PI * 2);
          ctx.stroke();
        }
      }

      // ChinaHat 3D-projected floating cone + TargetESP orbiting ring
      const tx = w * 0.33;
      const ty = h * 0.56;
      if (st.enabledModules.china_hat) {
        const bob = Math.sin(t * 2.8) * 3.5;
        const rimY = ty - 34 + bob;
        const tipY = rimY - 22;
        const rx = 30;
        const ry = 8.5;
        ctx.fillStyle = accent + '55';
        ctx.beginPath();
        ctx.moveTo(tx, tipY);
        ctx.ellipse(tx, rimY, rx, ry, 0, 0, Math.PI);
        ctx.closePath();
        ctx.fill();
        ctx.strokeStyle = secondary + 'cc';
        ctx.lineWidth = 1.8;
        ctx.beginPath();
        ctx.ellipse(tx, rimY, rx, ry, 0, 0, Math.PI * 2);
        ctx.stroke();
      }

      // Entity ESP stylized box around simulated player
      if (st.enabledModules.esp) {
        const bx = tx - 22;
        const by = ty - 28;
        const bw = 44;
        const bh = 96;
        ctx.strokeStyle = accent + 'bb';
        ctx.lineWidth = 1.4;
        const corner = 11;
        ctx.beginPath();
        ctx.moveTo(bx, by + corner); ctx.lineTo(bx, by); ctx.lineTo(bx + corner, by);
        ctx.moveTo(bx + bw - corner, by); ctx.lineTo(bx + bw, by); ctx.lineTo(bx + bw, by + corner);
        ctx.moveTo(bx, by + bh - corner); ctx.lineTo(bx, by + bh); ctx.lineTo(bx + corner, by + bh);
        ctx.moveTo(bx + bw - corner, by + bh); ctx.lineTo(bx + bw, by + bh); ctx.lineTo(bx + bw, by + bh - corner);
        ctx.stroke();
        // Health bar
        const hpRatio = Math.max(0.05, Math.min(1, st.simTargetHp / 20));
        ctx.fillStyle = 'rgba(0,0,0,0.45)';
        ctx.fillRect(bx - 7, by, 3.5, bh);
        ctx.fillStyle = hpRatio > 0.5 ? '#34d399' : hpRatio > 0.25 ? '#fbbf24' : '#fb7185';
        ctx.fillRect(bx - 7, by + bh * (1 - hpRatio), 3.5, bh * hpRatio);
      }

      // Ambient world / hit particles
      if (st.enabledModules.world_particles || st.enabledModules.hit_particles) {
        for (let i = 0; i < particles.length; i++) {
          const pt = particles[i];
          const px = ((pt.x + pt.vx * t + 10) % 1) * w;
          const py = ((pt.y + pt.vy * t + 10) % 1) * h;
          ctx.fillStyle = i % 2 === 0 ? accent + '99' : secondary + '88';
          ctx.beginPath();
          ctx.arc(px, py, pt.size * 0.75, 0, Math.PI * 2);
          ctx.fill();
        }
      }

      // 3D Waypoints markers (render ALL waypoints, not just first 3)
      if (st.enabledModules.waypoints) {
        st.waypoints.forEach((wp, idx) => {
          const col = idx % 4;
          const row = Math.floor(idx / 4);
          const wx = w * (0.16 + col * 0.225);
          const wy = h * (0.48 - (col % 2) * 0.08 + row * 0.075);
          ctx.fillStyle = 'rgba(10,12,20,0.72)';
          ctx.strokeStyle = wp.color + 'cc';
          ctx.lineWidth = 1;
          ctx.beginPath();
          ctx.roundRect(wx - 48, wy - 12, 96, 22, 6);
          ctx.fill();
          ctx.stroke();
          ctx.fillStyle = '#f3f5fc';
          ctx.font = '600 10px Manrope, sans-serif';
          ctx.textAlign = 'center';
          ctx.textBaseline = 'middle';
          ctx.fillText(`${wp.name.slice(0, 12)} · ${84 + idx * 42}m`, wx, wy - 1);
        });
      }

      ctx.restore();

      // Custom Crosshair at center (only when GUI closed or HUD editing)
      if (st.enabledModules.crosshair && !st.guiOpen) {
        const cx = w * 0.5;
        const cy = h * 0.5;
        const len = Number(st.getSettingValue('crosshair', 'size') || 7);
        const gap = Number(st.getSettingValue('crosshair', 'gap') || 4);
        const thick = Math.max(1.2, Number(st.getSettingValue('crosshair', 'thickness') || 1.8));
        const dotOn = Boolean(st.getSettingValue('crosshair', 'center_dot'));
        ctx.strokeStyle = String(st.getSettingValue('crosshair', 'color') || accent);
        ctx.lineWidth = thick;
        ctx.beginPath();
        ctx.moveTo(cx - gap - len, cy); ctx.lineTo(cx - gap, cy);
        ctx.moveTo(cx + gap, cy); ctx.lineTo(cx + gap + len, cy);
        ctx.moveTo(cx, cy - gap - len); ctx.lineTo(cx, cy - gap);
        ctx.moveTo(cx, cy + gap); ctx.lineTo(cx, cy + gap + len);
        ctx.stroke();
        if (dotOn) {
          ctx.fillStyle = '#ffffff';
          ctx.beginPath();
          ctx.arc(cx, cy, Math.max(1.2, Number(st.getSettingValue('crosshair', 'dot_radius') || 1.6)), 0, Math.PI * 2);
          ctx.fill();
        }
      }

      // Low HP / Totem flash vignette (respects module toggles)
      const totemFlash = st.simTotemFlash > 0 && st.enabledModules.totem_effects !== false;
      const dmgVig = st.simHp <= 9 && st.enabledModules.damage_vignette !== false;
      if (dmgVig || totemFlash) {
        const vigCol = totemFlash ? 'rgba(251, 191, 36, 0.34)' : 'rgba(251, 113, 133, 0.36)';
        const vGrad = ctx.createRadialGradient(w / 2, h / 2, Math.min(w, h) * 0.25, w / 2, h / 2, Math.max(w, h) * 0.65);
        vGrad.addColorStop(0, 'transparent');
        vGrad.addColorStop(1, vigCol);
        ctx.fillStyle = vGrad;
        ctx.fillRect(0, 0, w, h);
      }

      rafId = requestAnimationFrame(draw);
    };

    rafId = requestAnimationFrame(draw);
    return () => {
      cancelAnimationFrame(rafId);
      ro.disconnect();
    };
  }, []);

  return (
    <canvas
      ref={canvasRef}
      className="absolute inset-0 h-full w-full block"
      aria-label="Interactive Minecraft 1.21.11 visual preview canvas"
    />
  );
}
