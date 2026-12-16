package dev.aetherclient.client.audio;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import org.lwjgl.openal.AL10;
import org.lwjgl.openal.ALC10;
import org.lwjgl.system.MemoryUtil;

import java.nio.ShortBuffer;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Lightweight procedural studio UI & hit audio engine using Minecraft's active OpenAL context
 * (pre-baked warm acoustic PCM buffers, zero per-frame allocations) with a safe fallback
 * to vanilla UI SoundEvents when OpenAL is unavailable. Never touches OpenAL off the client thread.
 */
public final class SoundEngine {
    private static final int SAMPLE_RATE = 44100;
    private static final int SOURCE_POOL_SIZE = 6;
    private static volatile SoundEngine instance;

    public static SoundEngine get() {
        if (instance == null) {
            synchronized (SoundEngine.class) {
                if (instance == null) {
                    instance = new SoundEngine();
                }
            }
        }
        return instance;
    }

    public SoundEngine() {
        instance = this;
    }

    private boolean initialized = false;
    private boolean openAlAvailable = false;
    private long boundContext = 0L;

    private int bufOpen = 0;
    private int bufClose = 0;
    private int bufToggleOn = 0;
    private int bufToggleOff = 0;
    private int bufClick = 0;
    private int bufHover = 0;
    private int bufGlassTap = 0;
    private int bufMarimba = 0;
    private int bufSoftBell = 0;
    private int bufCrispTick = 0;
    private int bufChime = 0;
    private int bufSkeet = 0;
    private int bufNeverlose = 0;
    private int bufBubble = 0;
    private int bufPop = 0;
    private int bufHeartbeat = 0;
    private int bufJumpRipple = 0;

    private final int[] sources = new int[SOURCE_POOL_SIZE];
    private int nextSource = 0;

    private long lastHoverPlayMs = 0L;

    private static boolean isClientThread() {
        MinecraftClient mc = MinecraftClient.getInstance();
        return mc == null || mc.isOnThread();
    }

    public synchronized void ensureInit() {
        if (!isClientThread()) {
            return;
        }
        long currentCtx = 0L;
        try {
            currentCtx = ALC10.alcGetCurrentContext();
        } catch (Throwable ignored) {
            openAlAvailable = false;
            return;
        }
        if (currentCtx == 0L) {
            if (initialized) {
                resetHandlesOnly();
            }
            openAlAvailable = false;
            return;
        }
        if (initialized && currentCtx == boundContext) {
            return;
        }
        if (initialized) {
            // Context changed (e.g. audio device reload); never call alcMakeContextCurrent to steal it.
            resetHandlesOnly();
        }
        try {
            while (AL10.alGetError() != AL10.AL_NO_ERROR) {
                // Drain pre-existing AL errors before creating our buffers/sources
            }
            // Soft, low-fatigue UI acoustics
            bufOpen = createSweepBuffer(0.068f, 240f, 360f, 0.16f, true, 2.2f);
            bufClose = createSweepBuffer(0.062f, 320f, 185f, 0.15f, false, 2.4f);
            bufToggleOn = createSweepBuffer(0.036f, 310f, 470f, 0.17f, true, 2.5f);
            bufToggleOff = createSweepBuffer(0.034f, 380f, 235f, 0.15f, false, 2.5f);
            bufClick = createSweepBuffer(0.018f, 340f, 190f, 0.14f, false, 2.8f);
            bufHover = createSweepBuffer(0.008f, 260f, 290f, 0.035f, false, 3.0f);

            // Studio hit & feedback sounds
            bufGlassTap = createSweepBuffer(0.055f, 1280f, 920f, 0.30f, true, 3.2f);
            bufMarimba = createSweepBuffer(0.095f, 520f, 510f, 0.32f, true, 2.7f);
            bufSoftBell = createSweepBuffer(0.190f, 1046f, 1020f, 0.28f, true, 2.0f);
            bufCrispTick = createSweepBuffer(0.026f, 1650f, 880f, 0.30f, false, 3.4f);
            bufChime = createSweepBuffer(0.160f, 1318f, 1568f, 0.26f, true, 2.1f);
            bufBubble = createSweepBuffer(0.058f, 440f, 920f, 0.30f, false, 2.4f);
            bufPop = createSweepBuffer(0.034f, 680f, 240f, 0.28f, false, 2.8f);
            bufSkeet = createSweepBuffer(0.036f, 2100f, 1320f, 0.28f, false, 3.2f);
            bufNeverlose = createSweepBuffer(0.044f, 1650f, 2350f, 0.28f, true, 2.8f);

            // Organic sub-bass heartbeat & soft water jump ripple
            bufHeartbeat = createHeartbeatBuffer();
            bufJumpRipple = createSweepBuffer(0.085f, 280f, 520f, 0.18f, true, 2.6f);

            for (int i = 0; i < SOURCE_POOL_SIZE; i++) {
                sources[i] = AL10.alGenSources();
                if (sources[i] != 0) {
                    AL10.alSourcei(sources[i], AL10.AL_SOURCE_RELATIVE, AL10.AL_TRUE);
                    AL10.alSource3f(sources[i], AL10.AL_POSITION, 0f, 0f, 0f);
                }
            }
            if (AL10.alGetError() == AL10.AL_NO_ERROR && bufOpen != 0 && sources[0] != 0) {
                initialized = true;
                boundContext = currentCtx;
                openAlAvailable = true;
            } else {
                cleanupAlHandles();
            }
        } catch (Throwable ignored) {
            cleanupAlHandles();
        }
    }

    public synchronized void playOpen(MinecraftClient mc, boolean enabled, float volume) {
        if (!enabled || volume <= 0.01f) return;
        ensureInit();
        playInternal(mc, bufOpen, volume * 0.80f, 1.0f, 1.12f);
    }

    public synchronized void playClose(MinecraftClient mc, boolean enabled, float volume) {
        if (!enabled || volume <= 0.01f) return;
        ensureInit();
        playInternal(mc, bufClose, volume * 0.75f, 1.0f, 0.88f);
    }

    public synchronized void playToggle(MinecraftClient mc, boolean on, boolean enabled, float volume) {
        if (!enabled || volume <= 0.01f) return;
        ensureInit();
        playInternal(mc, on ? bufToggleOn : bufToggleOff, volume * 0.75f, 1.0f, on ? 1.25f : 0.92f);
    }

    public synchronized void playClick(MinecraftClient mc, boolean enabled, float volume) {
        if (!enabled || volume <= 0.01f) return;
        ensureInit();
        playInternal(mc, bufClick, volume * 0.60f, 1.0f, 1.08f);
    }

    public synchronized void playHover(boolean enabled, float volume) {
        if (!enabled || volume <= 0.01f || !isClientThread()) return;
        long now = System.currentTimeMillis();
        if (now - lastHoverPlayMs < 55L) return;
        lastHoverPlayMs = now;
        ensureInit();
        if (openAlAvailable && bufHover != 0 && ALC10.alcGetCurrentContext() == boundContext) {
            playAl(bufHover, clampGain(volume * 0.36f), 1.0f);
        }
    }

    public synchronized void playHeartbeat(MinecraftClient mc, float volume) {
        if (volume <= 0.01f) return;
        ensureInit();
        if (openAlAvailable && bufHeartbeat != 0 && isClientThread() && ALC10.alcGetCurrentContext() == boundContext) {
            playAl(bufHeartbeat, clampGain(volume * 0.85f), 1.0f);
        } else if (mc != null && mc.getSoundManager() != null) {
            float v = clampGain(volume * 0.45f);
            mc.execute(() -> mc.getSoundManager().play(
                    PositionedSoundInstance.ui(SoundEvents.BLOCK_NOTE_BLOCK_BASEDRUM.value(), 0.65f, v)
            ));
        }
    }

    public synchronized void playJumpRipple(MinecraftClient mc, float volume) {
        if (volume <= 0.01f) return;
        ensureInit();
        if (openAlAvailable && bufJumpRipple != 0 && isClientThread() && ALC10.alcGetCurrentContext() == boundContext) {
            playAl(bufJumpRipple, clampGain(volume * 0.65f), 0.96f + ThreadLocalRandom.current().nextFloat() * 0.08f);
        } else if (mc != null && mc.getSoundManager() != null) {
            float v = clampGain(volume * 0.40f);
            mc.execute(() -> mc.getSoundManager().play(
                    PositionedSoundInstance.ui(SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, 1.25f, v)
            ));
        }
    }

    public synchronized void playHitSound(MinecraftClient mc, String type, float volume, float userPitch) {
        playHitSound(mc, type, volume, userPitch, 0f, false, false);
    }

    public synchronized void playHitSound(
            MinecraftClient mc,
            String type,
            float volume,
            float userPitch,
            float pitchRandomness,
            boolean critBoost,
            boolean isCrit
    ) {
        if (volume <= 0.01f) return;
        ensureInit();

        float jitter = pitchRandomness > 0.001f
                ? (ThreadLocalRandom.current().nextFloat() * 2f - 1f) * pitchRandomness
                : 0f;
        float effectivePitch = Math.max(0.5f, Math.min(2.0f, userPitch + jitter + (critBoost && isCrit ? 0.14f : 0f)));
        float effectiveGain = clampGain(volume * (critBoost && isCrit ? 1.12f : 1.0f));

        int targetBuf = switch (type) {
            case "Glass Tap" -> bufGlassTap;
            case "Marimba" -> bufMarimba;
            case "Soft Bell", "Bell" -> bufSoftBell;
            case "Bubble" -> bufBubble;
            case "Crisp Tick", "Cod" -> bufCrispTick;
            case "Chime", "Metallic" -> bufChime;
            case "Pop" -> bufPop;
            case "Skeet" -> bufSkeet;
            case "Neverlose" -> bufNeverlose;
            default -> 0; // Minecraft
        };

        if (targetBuf != 0 && openAlAvailable && isClientThread() && ALC10.alcGetCurrentContext() == boundContext) {
            playAl(targetBuf, effectiveGain, effectivePitch);
        } else if (mc != null && mc.getSoundManager() != null) {
            mc.execute(() -> mc.getSoundManager().play(
                    PositionedSoundInstance.ui(SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, effectivePitch, effectiveGain)
            ));
        }
    }

    public void playKillSound(MinecraftClient mc, String soundType, float volume) {
        if (mc == null || mc.getSoundManager() == null || volume <= 0.01f || "Без звука".equals(soundType)) return;
        SoundEvent evt = switch (soundType) {
            case "Громовой раскат" -> SoundEvents.ENTITY_LIGHTNING_BOLT_THUNDER;
            case "Колокол" -> SoundEvents.BLOCK_BELL_USE;
            case "Колокольный перезвон" -> SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME;
            case "Взрыв" -> SoundEvents.ENTITY_GENERIC_EXPLODE.value();
            default -> SoundEvents.ENTITY_PLAYER_LEVELUP;
        };
        float vol = clampGain(volume);
        mc.execute(() -> mc.getSoundManager().play(PositionedSoundInstance.ui(evt, 1.0f, vol)));
    }

    private void playInternal(MinecraftClient mc, int buffer, float gain, float pitch, float fallbackPitch) {
        float clamped = clampGain(gain);
        if (openAlAvailable && buffer != 0 && isClientThread() && ALC10.alcGetCurrentContext() == boundContext) {
            playAl(buffer, clamped, pitch);
            return;
        }
        if (mc != null && mc.getSoundManager() != null) {
            mc.execute(() -> mc.getSoundManager().play(
                    PositionedSoundInstance.ui(SoundEvents.UI_BUTTON_CLICK.value(), fallbackPitch, Math.min(0.55f, clamped))
            ));
        }
    }

    private void playAl(int buffer, float gain, float pitch) {
        int src = pickFreeSource();
        if (src == 0) return;
        AL10.alSourceStop(src);
        AL10.alSourcei(src, AL10.AL_BUFFER, buffer);
        AL10.alSourcef(src, AL10.AL_GAIN, clampGain(gain));
        AL10.alSourcef(src, AL10.AL_PITCH, Math.max(0.5f, Math.min(2.0f, pitch)));
        AL10.alSourcePlay(src);
    }

    private static float clampGain(float gain) {
        return Math.max(0.02f, Math.min(1.0f, gain));
    }

    private int pickFreeSource() {
        for (int s : sources) {
            if (s != 0 && AL10.alGetSourcei(s, AL10.AL_SOURCE_STATE) != AL10.AL_PLAYING) {
                return s;
            }
        }
        int s = sources[nextSource];
        nextSource = (nextSource + 1) % SOURCE_POOL_SIZE;
        return s;
    }

    private static int createSweepBuffer(
            float durationSec,
            float fStart,
            float fEnd,
            float amplitude,
            boolean harmonicShimmer,
            float decayPow
    ) {
        int samples = Math.max(256, Math.round(SAMPLE_RATE * durationSec));
        ShortBuffer pcm = MemoryUtil.memAllocShort(samples);
        double phase = 0.0;
        double phase2 = 0.0;
        try {
            for (int i = 0; i < samples; i++) {
                float t = i / (float) (samples - 1);
                double freq = fStart * Math.pow(fEnd / (double) fStart, easeOutCubic(t));
                phase += (2.0 * Math.PI * freq) / SAMPLE_RATE;
                phase2 += (2.0 * Math.PI * freq * 2.0) / SAMPLE_RATE;

                float attack = (float) Math.sin(Math.min(1.0, t / 0.10) * Math.PI * 0.5);
                float decay = (float) Math.pow(1f - t, decayPow);
                float env = attack * decay;

                double wave = Math.sin(phase) * (harmonicShimmer ? 0.82 : 0.92)
                        + Math.sin(phase2) * (harmonicShimmer ? 0.18 : 0.06);
                short val = (short) Math.max(-32767, Math.min(32767, Math.round(wave * env * amplitude * 32767.0)));
                pcm.put(i, val);
            }
            int buf = AL10.alGenBuffers();
            AL10.alBufferData(buf, AL10.AL_FORMAT_MONO16, pcm, SAMPLE_RATE);
            return buf;
        } finally {
            MemoryUtil.memFree(pcm);
        }
    }

    private static int createHeartbeatBuffer() {
        float durationSec = 0.28f;
        int samples = Math.round(SAMPLE_RATE * durationSec);
        ShortBuffer pcm = MemoryUtil.memAllocShort(samples);
        double phase = 0.0;
        try {
            for (int i = 0; i < samples; i++) {
                float t = i / (float) (samples - 1);
                // Soft double-thump ("lub-dub") around 68Hz -> 48Hz
                float beat1 = (float) Math.exp(-Math.pow((t - 0.14f) / 0.075f, 2.0));
                float beat2 = 0.65f * (float) Math.exp(-Math.pow((t - 0.54f) / 0.090f, 2.0));
                float env = Math.min(1f, beat1 + beat2) * (1f - t * 0.25f);
                double freq = 66.0 - t * 18.0;
                phase += (2.0 * Math.PI * freq) / SAMPLE_RATE;
                double wave = Math.sin(phase) * 0.88 + Math.sin(phase * 2.0) * 0.12;
                short val = (short) Math.max(-32767, Math.min(32767, Math.round(wave * env * 0.36 * 32767.0)));
                pcm.put(i, val);
            }
            int buf = AL10.alGenBuffers();
            AL10.alBufferData(buf, AL10.AL_FORMAT_MONO16, pcm, SAMPLE_RATE);
            return buf;
        } finally {
            MemoryUtil.memFree(pcm);
        }
    }

    private static float easeOutCubic(float t) {
        float inv = 1f - t;
        return 1f - inv * inv * inv;
    }

    public synchronized void destroy() {
        if (!initialized && !openAlAvailable) return;
        try {
            if (isClientThread() && boundContext != 0L && ALC10.alcGetCurrentContext() == boundContext) {
                cleanupAlHandles();
            } else {
                resetHandlesOnly();
            }
        } catch (Throwable ignored) {
            resetHandlesOnly();
        }
    }

    private void cleanupAlHandles() {
        try {
            for (int i = 0; i < sources.length; i++) {
                if (sources[i] != 0) {
                    AL10.alSourceStop(sources[i]);
                    AL10.alSourcei(sources[i], AL10.AL_BUFFER, 0);
                    AL10.alDeleteSources(sources[i]);
                }
            }
            deleteBuffer(bufOpen);
            deleteBuffer(bufClose);
            deleteBuffer(bufToggleOn);
            deleteBuffer(bufToggleOff);
            deleteBuffer(bufClick);
            deleteBuffer(bufHover);
            deleteBuffer(bufGlassTap);
            deleteBuffer(bufMarimba);
            deleteBuffer(bufSoftBell);
            deleteBuffer(bufCrispTick);
            deleteBuffer(bufChime);
            deleteBuffer(bufSkeet);
            deleteBuffer(bufNeverlose);
            deleteBuffer(bufBubble);
            deleteBuffer(bufPop);
            deleteBuffer(bufHeartbeat);
            deleteBuffer(bufJumpRipple);
        } catch (Throwable ignored) {
        } finally {
            resetHandlesOnly();
        }
    }

    private void resetHandlesOnly() {
        for (int i = 0; i < sources.length; i++) {
            sources[i] = 0;
        }
        bufOpen = 0;
        bufClose = 0;
        bufToggleOn = 0;
        bufToggleOff = 0;
        bufClick = 0;
        bufHover = 0;
        bufGlassTap = 0;
        bufMarimba = 0;
        bufSoftBell = 0;
        bufCrispTick = 0;
        bufChime = 0;
        bufSkeet = 0;
        bufNeverlose = 0;
        bufBubble = 0;
        bufPop = 0;
        bufHeartbeat = 0;
        bufJumpRipple = 0;
        initialized = false;
        openAlAvailable = false;
        boundContext = 0L;
    }

    private static void deleteBuffer(int buf) {
        if (buf != 0) {
            AL10.alDeleteBuffers(buf);
        }
    }
}
