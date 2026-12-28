package dev.aetherclient.client.render;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

/**
 * Dual-filter Kawase Blur implemented with OpenGL 3.3 core GLSL shaders.
 * Captures the active Minecraft framebuffer and produces a downsampled blurred texture
 * that NanoVG can sample inside rounded Liquid Glass panels.
 */
public final class KawaseBlur {
    private static final String VERT_SRC = """
            #version 330 core
            layout (location = 0) in vec2 aPos;
            layout (location = 1) in vec2 aUv;
            out vec2 vUv;
            void main() {
                vUv = aUv;
                gl_Position = vec4(aPos, 0.0, 1.0);
            }
            """;

    private static final String DOWN_FRAG_SRC = """
            #version 330 core
            in vec2 vUv;
            out vec4 FragColor;
            uniform sampler2D uTexture;
            uniform vec2 uHalfPixel;
            uniform float uOffset;
            void main() {
                vec2 off = uHalfPixel * uOffset;
                vec4 sum = texture(uTexture, vUv) * 4.0;
                sum += texture(uTexture, vUv - off);
                sum += texture(uTexture, vUv + off);
                sum += texture(uTexture, vUv + vec2(off.x, -off.y));
                sum += texture(uTexture, vUv - vec2(off.x, -off.y));
                FragColor = vec4(sum.rgb / 8.0, 1.0);
            }
            """;

    private static final String UP_FRAG_SRC = """
            #version 330 core
            in vec2 vUv;
            out vec4 FragColor;
            uniform sampler2D uTexture;
            uniform vec2 uHalfPixel;
            uniform float uOffset;
            void main() {
                vec2 off = uHalfPixel * uOffset;
                vec4 sum = texture(uTexture, vUv + vec2(-off.x * 2.0, 0.0));
                sum += texture(uTexture, vUv + vec2(-off.x, off.y)) * 2.0;
                sum += texture(uTexture, vUv + vec2(0.0, off.y * 2.0));
                sum += texture(uTexture, vUv + vec2(off.x, off.y)) * 2.0;
                sum += texture(uTexture, vUv + vec2(off.x * 2.0, 0.0));
                sum += texture(uTexture, vUv + vec2(off.x, -off.y)) * 2.0;
                sum += texture(uTexture, vUv + vec2(0.0, -off.y * 2.0));
                sum += texture(uTexture, vUv + vec2(-off.x, -off.y)) * 2.0;
                FragColor = vec4(sum.rgb / 12.0, 1.0);
            }
            """;

    private static final int LEVELS = 6;
    private static final float MIN_RADIUS = 0.1f;
    private static final float MAX_RADIUS = 24.0f;
    private static final float MAX_SAFE_OFFSET = 1.85f;
    private static final float MIN_OFFSET = 0.30f;

    private boolean initialized = false;
    private int downProgram;
    private int upProgram;
    private int downHalfPixelLoc;
    private int downOffsetLoc;
    private int upHalfPixelLoc;
    private int upOffsetLoc;

    private int quadVao;
    private int quadVbo;

    private int width = -1;
    private int height = -1;

    private final int[] fbos = new int[LEVELS];
    private final int[] textures = new int[LEVELS];
    private final int[] widths = new int[LEVELS];
    private final int[] heights = new int[LEVELS];

    private boolean resizePending = true;
    private int lastPassDepth = 0;
    private float lastOffset = 0f;

    public void init() {
        if (initialized) {
            return;
        }
        downProgram = compileProgram(VERT_SRC, DOWN_FRAG_SRC);
        upProgram = compileProgram(VERT_SRC, UP_FRAG_SRC);

        downHalfPixelLoc = GL20.glGetUniformLocation(downProgram, "uHalfPixel");
        downOffsetLoc = GL20.glGetUniformLocation(downProgram, "uOffset");
        upHalfPixelLoc = GL20.glGetUniformLocation(upProgram, "uHalfPixel");
        upOffsetLoc = GL20.glGetUniformLocation(upProgram, "uOffset");

        int downTexLoc = GL20.glGetUniformLocation(downProgram, "uTexture");
        if (downTexLoc >= 0) {
            GL20.glUseProgram(downProgram);
            GL20.glUniform1i(downTexLoc, 0);
        }
        int upTexLoc = GL20.glGetUniformLocation(upProgram, "uTexture");
        if (upTexLoc >= 0) {
            GL20.glUseProgram(upProgram);
            GL20.glUniform1i(upTexLoc, 0);
        }
        GL20.glUseProgram(0);

        float[] quad = {
                -1f, -1f, 0f, 0f,
                 1f, -1f, 1f, 0f,
                 1f,  1f, 1f, 1f,
                -1f, -1f, 0f, 0f,
                 1f,  1f, 1f, 1f,
                -1f,  1f, 0f, 1f
        };
        quadVao = GL30.glGenVertexArrays();
        quadVbo = GL15.glGenBuffers();
        GL30.glBindVertexArray(quadVao);
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, quadVbo);
        GL15.glBufferData(GL15.GL_ARRAY_BUFFER, quad, GL15.GL_STATIC_DRAW);
        GL20.glEnableVertexAttribArray(0);
        GL20.glVertexAttribPointer(0, 2, GL11.GL_FLOAT, false, 4 * Float.BYTES, 0L);
        GL20.glEnableVertexAttribArray(1);
        GL20.glVertexAttribPointer(1, 2, GL11.GL_FLOAT, false, 4 * Float.BYTES, 2L * Float.BYTES);
        GL30.glBindVertexArray(0);

        initialized = true;
    }

    public boolean renderBlur(int sourceFbo, int fbWidth, int fbHeight, float radius) {
        if (fbWidth <= 0 || fbHeight <= 0) {
            return false;
        }
        if (sourceFbo < 0) {
            return false;
        }
        init();
        resizePending = false;
        if (fbWidth != width || fbHeight != height || fbos[0] == 0) {
            allocateBuffers(fbWidth, fbHeight);
            if (fbos[0] == 0) {
                return false; // allocation failed
            }
            resizePending = true;
        }

        checkGLError("pre-blur");

        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
        GL11.glDisable(GL11.GL_STENCIL_TEST);
        GL11.glDisable(GL11.GL_BLEND);

        // Copy main framebuffer into level 0 (1/2 resolution)
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, sourceFbo);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, fbos[0]);
        GL30.glBlitFramebuffer(
                0, 0, fbWidth, fbHeight,
                0, 0, widths[0], heights[0],
                GL11.GL_COLOR_BUFFER_BIT, GL11.GL_LINEAR
        );
        checkGLError("blit");

        // Dynamically select pyramid depth (1..5) and continuous artifact-free offset across radius 0..18+
        int maxDepth = resolveMaxUsableDepth();
        float clampedRadius = Math.max(MIN_RADIUS, Math.min(MAX_RADIUS, radius));
        float targetSpread = 1.8f * (float) Math.pow(clampedRadius, 1.38);

        int depth = maxDepth;
        for (int d = 1; d <= maxDepth; d++) {
            float levelFactor = (float) ((1 << (d + 1)) - 2);
            if (targetSpread <= (MAX_SAFE_OFFSET + 0.5f) * levelFactor) {
                depth = d;
                break;
            }
        }
        float levelFactor = (float) ((1 << (depth + 1)) - 2);
        float offset = Math.max(MIN_OFFSET, Math.min(2.60f, targetSpread / levelFactor - 0.5f));
        lastPassDepth = depth;
        lastOffset = offset;

        GL30.glBindVertexArray(quadVao);
        GL13.glActiveTexture(GL13.GL_TEXTURE0);

        // Downsample 0 -> 1 -> ... -> depth
        GL20.glUseProgram(downProgram);
        GL20.glUniform1f(downOffsetLoc, offset);
        for (int i = 0; i < depth; i++) {
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, fbos[i + 1]);
            GL11.glViewport(0, 0, widths[i + 1], heights[i + 1]);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, textures[i]);
            GL20.glUniform2f(downHalfPixelLoc, 0.5f / widths[i], 0.5f / heights[i]);
            GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 6);
            checkGLError("downsample-" + i);
        }

        // Upsample depth -> depth - 1 -> ... -> 0 (outputs at crisp 1/2 resolution)
        GL20.glUseProgram(upProgram);
        GL20.glUniform1f(upOffsetLoc, offset);
        for (int i = depth; i >= 1; i--) {
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, fbos[i - 1]);
            GL11.glViewport(0, 0, widths[i - 1], heights[i - 1]);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, textures[i]);
            GL20.glUniform2f(upHalfPixelLoc, 0.5f / widths[i], 0.5f / heights[i]);
            GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 6);
            checkGLError("upsample-" + i);
        }

        GL30.glBindVertexArray(0);
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, sourceFbo);
        checkGLError("post-blur");
        return resizePending;
    }

    private int resolveMaxUsableDepth() {
        int maxDepth = 1;
        for (int d = 1; d < LEVELS; d++) {
            if (widths[d] >= 2 && heights[d] >= 2) {
                maxDepth = d;
            } else {
                break;
            }
        }
        return maxDepth;
    }

    /**
     * glGetError is a CPU/GPU sync point; keep it off the hot path unless
     * explicitly enabled while debugging the blur pipeline.
     */
    public static boolean DEBUG_ERROR_CHECKS = false;

    private static void checkGLError(String stage) {
        if (!DEBUG_ERROR_CHECKS) {
            return;
        }
        int err = GL11.glGetError();
        if (err != GL11.GL_NO_ERROR) {
            String msg = "OpenGL error at " + stage + ": 0x" + Integer.toHexString(err);
            System.err.println("[KawaseBlur] " + msg);
        }
    }

    public int getOutputTexture() {
        return textures[0];
    }

    public int getOutputWidth() {
        return widths[0];
    }

    public int getOutputHeight() {
        return heights[0];
    }

    public boolean hasAllocatedBuffers() {
        return fbos[0] != 0;
    }

    public int getLastPassDepth() {
        return lastPassDepth;
    }

    public float getLastOffset() {
        return lastOffset;
    }

    /**
     * Releases framebuffer and texture VRAM while keeping compiled shaders alive
     * so re-enabling blur later avoids a shader compilation hitch.
     */
    public void releaseBuffers() {
        deleteBuffers();
        width = -1;
        height = -1;
        lastPassDepth = 0;
        lastOffset = 0f;
    }

    private void allocateBuffers(int fbWidth, int fbHeight) {
        deleteBuffers();
        this.width = fbWidth;
        this.height = fbHeight;
        int w = Math.max(1, fbWidth / 2);
        int h = Math.max(1, fbHeight / 2);

        for (int i = 0; i < LEVELS; i++) {
            widths[i] = w;
            heights[i] = h;
            textures[i] = GL11.glGenTextures();
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, textures[i]);
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, w, h, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, 0L);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);

            fbos[i] = GL30.glGenFramebuffers();
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, fbos[i]);
            GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, textures[i], 0);
            int status = GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER);
            if (status != GL30.GL_FRAMEBUFFER_COMPLETE) {
                System.err.println("[KawaseBlur] FBO " + i + " incomplete: 0x" + Integer.toHexString(status));
                deleteBuffers();
                GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
                return;
            }

            w = Math.max(1, w / 2);
            h = Math.max(1, h / 2);
        }
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
    }

    private void deleteBuffers() {
        for (int i = 0; i < LEVELS; i++) {
            if (fbos[i] != 0) {
                GL30.glDeleteFramebuffers(fbos[i]);
                fbos[i] = 0;
            }
            if (textures[i] != 0) {
                GL11.glDeleteTextures(textures[i]);
                textures[i] = 0;
            }
            widths[i] = 0;
            heights[i] = 0;
        }
    }

    public void destroy() {
        releaseBuffers();
        if (quadVbo != 0) {
            GL15.glDeleteBuffers(quadVbo);
            quadVbo = 0;
        }
        if (quadVao != 0) {
            GL30.glDeleteVertexArrays(quadVao);
            quadVao = 0;
        }
        if (downProgram != 0) {
            GL20.glDeleteProgram(downProgram);
            downProgram = 0;
        }
        if (upProgram != 0) {
            GL20.glDeleteProgram(upProgram);
            upProgram = 0;
        }
        initialized = false;
    }

    private static int compileProgram(String vert, String frag) {
        int v = compileShader(GL20.GL_VERTEX_SHADER, vert);
        int f = compileShader(GL20.GL_FRAGMENT_SHADER, frag);
        int p = GL20.glCreateProgram();
        GL20.glAttachShader(p, v);
        GL20.glAttachShader(p, f);
        GL20.glLinkProgram(p);
        if (GL20.glGetProgrami(p, GL20.GL_LINK_STATUS) == GL11.GL_FALSE) {
            throw new IllegalStateException("Shader link failed: " + GL20.glGetProgramInfoLog(p));
        }
        GL20.glDeleteShader(v);
        GL20.glDeleteShader(f);
        return p;
    }

    private static int compileShader(int type, String src) {
        int s = GL20.glCreateShader(type);
        GL20.glShaderSource(s, src);
        GL20.glCompileShader(s);
        if (GL20.glGetShaderi(s, GL20.GL_COMPILE_STATUS) == GL11.GL_FALSE) {
            throw new IllegalStateException("Shader compile failed: " + GL20.glGetShaderInfoLog(s));
        }
        return s;
    }
}
