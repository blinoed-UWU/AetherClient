package dev.aetherclient.client.render;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL21;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL31;
import org.lwjgl.opengl.GL32;
import org.lwjgl.opengl.GL33;
import org.lwjgl.system.MemoryStack;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;

/**
 * Saves and restores OpenGL 3.3 Core state around Kawase Blur and NanoVG rendering
 * so Minecraft 1.21.11's Blaze3D state cache (including UBO slot 0, GL33 Sampler Objects,
 * stencil funcs/ops, blend equations, front-face winding, and pixel unpack parameters)
 * remains 100% isolated and consistent.
 */
public final class GlStateGuard {
    private static final int TRACKED_UNITS = 4;

    private boolean saved;
    private boolean framebufferSrgb;

    private int drawFbo;
    private int readFbo;
    private int program;
    private int vao;
    private int arrayBuffer;
    private int elementBuffer;
    private int pixelUnpackBuffer;
    private int uniformBufferBinding;
    private int uboSlot0Buffer;
    private long uboSlot0Start;
    private long uboSlot0Size;

    private int activeTexture;
    private int activeTexture2D;
    private final int[] unitTextures = new int[TRACKED_UNITS];
    private final int[] unitSamplers = new int[TRACKED_UNITS];
    private final int[] viewport = new int[4];

    private int unpackRowLength;
    private int unpackSkipRows;
    private int unpackSkipPixels;
    private int unpackAlignment;

    private boolean blend;
    private int blendSrcRgb;
    private int blendDstRgb;
    private int blendSrcAlpha;
    private int blendDstAlpha;
    private int blendEqRgb;
    private int blendEqAlpha;

    private boolean depthTest;
    private boolean cullFace;
    private int frontFace;
    private boolean scissorTest;
    private boolean stencilTest;
    private final int[] scissorBox = new int[4];
    private boolean depthMask;
    private int stencilMask;
    private int stencilFunc;
    private int stencilRef;
    private int stencilValueMask;
    private int stencilFail;
    private int stencilPassDepthFail;
    private int stencilPassDepthPass;
    private int stencilBackMask;
    private int stencilBackFunc;
    private int stencilBackRef;
    private int stencilBackValueMask;
    private int stencilBackFail;
    private int stencilBackPassDepthFail;
    private int stencilBackPassDepthPass;
    private final int[] polygonMode = new int[2];
    private final boolean[] colorMask = new boolean[4];

    public void save() {
        saved = true;
        framebufferSrgb = GL11.glIsEnabled(GL30.GL_FRAMEBUFFER_SRGB);
        drawFbo = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        readFbo = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        program = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        vao = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
        arrayBuffer = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
        elementBuffer = vao != 0 ? GL11.glGetInteger(GL15.GL_ELEMENT_ARRAY_BUFFER_BINDING) : 0;
        pixelUnpackBuffer = GL11.glGetInteger(GL21.GL_PIXEL_UNPACK_BUFFER_BINDING);

        // Save GL_UNIFORM_BUFFER and indexed slot 0 (NanoVGGL3 binds its frag UBO to slot 0)
        uniformBufferBinding = GL11.glGetInteger(GL31.GL_UNIFORM_BUFFER_BINDING);
        uboSlot0Buffer = GL30.glGetIntegeri(GL31.GL_UNIFORM_BUFFER_BINDING, 0);
        uboSlot0Start = GL32.glGetInteger64i(GL31.GL_UNIFORM_BUFFER_START, 0);
        uboSlot0Size = GL32.glGetInteger64i(GL31.GL_UNIFORM_BUFFER_SIZE, 0);

        activeTexture = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        activeTexture2D = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);

        for (int unit = 0; unit < TRACKED_UNITS; unit++) {
            GL13.glActiveTexture(GL13.GL_TEXTURE0 + unit);
            unitTextures[unit] = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
            unitSamplers[unit] = GL11.glGetInteger(GL33.GL_SAMPLER_BINDING);
        }
        GL13.glActiveTexture(activeTexture);

        unpackRowLength = GL11.glGetInteger(GL12.GL_UNPACK_ROW_LENGTH);
        unpackSkipRows = GL11.glGetInteger(GL12.GL_UNPACK_SKIP_ROWS);
        unpackSkipPixels = GL11.glGetInteger(GL12.GL_UNPACK_SKIP_PIXELS);
        unpackAlignment = GL11.glGetInteger(GL12.GL_UNPACK_ALIGNMENT);

        try (MemoryStack stack = MemoryStack.stackPush()) {
            IntBuffer vp = stack.mallocInt(4);
            GL11.glGetIntegerv(GL11.GL_VIEWPORT, vp);
            viewport[0] = vp.get(0);
            viewport[1] = vp.get(1);
            viewport[2] = vp.get(2);
            viewport[3] = vp.get(3);

            IntBuffer sb = stack.mallocInt(4);
            GL11.glGetIntegerv(GL11.GL_SCISSOR_BOX, sb);
            scissorBox[0] = sb.get(0);
            scissorBox[1] = sb.get(1);
            scissorBox[2] = sb.get(2);
            scissorBox[3] = sb.get(3);

            IntBuffer pm = stack.mallocInt(2);
            GL11.glGetIntegerv(GL11.GL_POLYGON_MODE, pm);
            polygonMode[0] = pm.get(0);
            polygonMode[1] = pm.get(1);

            ByteBuffer cm = stack.malloc(4);
            GL11.glGetBooleanv(GL11.GL_COLOR_WRITEMASK, cm);
            colorMask[0] = cm.get(0) != 0;
            colorMask[1] = cm.get(1) != 0;
            colorMask[2] = cm.get(2) != 0;
            colorMask[3] = cm.get(3) != 0;
        }

        blend = GL11.glIsEnabled(GL11.GL_BLEND);
        blendSrcRgb = GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB);
        blendDstRgb = GL11.glGetInteger(GL14.GL_BLEND_DST_RGB);
        blendSrcAlpha = GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA);
        blendDstAlpha = GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA);
        blendEqRgb = GL11.glGetInteger(GL20.GL_BLEND_EQUATION_RGB);
        blendEqAlpha = GL11.glGetInteger(GL20.GL_BLEND_EQUATION_ALPHA);

        depthTest = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        depthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        cullFace = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        frontFace = GL11.glGetInteger(GL11.GL_FRONT_FACE);
        scissorTest = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
        stencilTest = GL11.glIsEnabled(GL11.GL_STENCIL_TEST);
        stencilMask = GL11.glGetInteger(GL11.GL_STENCIL_WRITEMASK);
        stencilFunc = GL11.glGetInteger(GL11.GL_STENCIL_FUNC);
        stencilRef = GL11.glGetInteger(GL11.GL_STENCIL_REF);
        stencilValueMask = GL11.glGetInteger(GL11.GL_STENCIL_VALUE_MASK);
        stencilFail = GL11.glGetInteger(GL11.GL_STENCIL_FAIL);
        stencilPassDepthFail = GL11.glGetInteger(GL11.GL_STENCIL_PASS_DEPTH_FAIL);
        stencilPassDepthPass = GL11.glGetInteger(GL11.GL_STENCIL_PASS_DEPTH_PASS);
        stencilBackMask = GL11.glGetInteger(GL20.GL_STENCIL_BACK_WRITEMASK);
        stencilBackFunc = GL11.glGetInteger(GL20.GL_STENCIL_BACK_FUNC);
        stencilBackRef = GL11.glGetInteger(GL20.GL_STENCIL_BACK_REF);
        stencilBackValueMask = GL11.glGetInteger(GL20.GL_STENCIL_BACK_VALUE_MASK);
        stencilBackFail = GL11.glGetInteger(GL20.GL_STENCIL_BACK_FAIL);
        stencilBackPassDepthFail = GL11.glGetInteger(GL20.GL_STENCIL_BACK_PASS_DEPTH_FAIL);
        stencilBackPassDepthPass = GL11.glGetInteger(GL20.GL_STENCIL_BACK_PASS_DEPTH_PASS);
    }

    public int getSavedDrawFbo() {
        return drawFbo;
    }

    /**
     * Resets Blaze3D sampler objects and pixel unpack state that break
     * NanoVG glyph atlas / image texture uploads and sampling.
     */
    public void prepareForNanoVg() {
        for (int unit = 0; unit < TRACKED_UNITS; unit++) {
            GL33.glBindSampler(unit, 0);
        }
        GL13.glActiveTexture(GL13.GL_TEXTURE0);
        GL15.glBindBuffer(GL21.GL_PIXEL_UNPACK_BUFFER, 0);
        GL11.glPixelStorei(GL12.GL_UNPACK_ROW_LENGTH, 0);
        GL11.glPixelStorei(GL12.GL_UNPACK_SKIP_ROWS, 0);
        GL11.glPixelStorei(GL12.GL_UNPACK_SKIP_PIXELS, 0);
        GL11.glPixelStorei(GL12.GL_UNPACK_ALIGNMENT, 4);
        GL11.glDisable(GL30.GL_FRAMEBUFFER_SRGB);
        GL11.glDisable(GL11.GL_STENCIL_TEST);
        GL11.glPolygonMode(GL11.GL_FRONT_AND_BACK, GL11.GL_FILL);
        GL11.glColorMask(true, true, true, true);
        GL20.glBlendEquationSeparate(GL14.GL_FUNC_ADD, GL14.GL_FUNC_ADD);
    }

    public void restore() {
        if (!saved) {
            return;
        }
        saved = false;
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, drawFbo);
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, readFbo);
        GL20.glUseProgram(program);
        GL30.glBindVertexArray(vao);
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, arrayBuffer);
        if (vao != 0) {
            GL15.glBindBuffer(GL15.GL_ELEMENT_ARRAY_BUFFER, elementBuffer);
        }
        GL15.glBindBuffer(GL21.GL_PIXEL_UNPACK_BUFFER, pixelUnpackBuffer);

        if (uboSlot0Buffer != 0 && uboSlot0Size > 0L) {
            GL30.glBindBufferRange(GL31.GL_UNIFORM_BUFFER, 0, uboSlot0Buffer, uboSlot0Start, uboSlot0Size);
        } else {
            GL30.glBindBufferBase(GL31.GL_UNIFORM_BUFFER, 0, uboSlot0Buffer);
        }
        GL15.glBindBuffer(GL31.GL_UNIFORM_BUFFER, uniformBufferBinding);

        GL11.glPixelStorei(GL12.GL_UNPACK_ROW_LENGTH, unpackRowLength);
        GL11.glPixelStorei(GL12.GL_UNPACK_SKIP_ROWS, unpackSkipRows);
        GL11.glPixelStorei(GL12.GL_UNPACK_SKIP_PIXELS, unpackSkipPixels);
        GL11.glPixelStorei(GL12.GL_UNPACK_ALIGNMENT, unpackAlignment);

        for (int unit = 0; unit < TRACKED_UNITS; unit++) {
            GL13.glActiveTexture(GL13.GL_TEXTURE0 + unit);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, unitTextures[unit]);
            GL33.glBindSampler(unit, unitSamplers[unit]);
        }

        GL13.glActiveTexture(activeTexture);
        if (activeTexture < GL13.GL_TEXTURE0 || activeTexture >= GL13.GL_TEXTURE0 + TRACKED_UNITS) {
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, activeTexture2D);
        }
        GL11.glViewport(viewport[0], viewport[1], viewport[2], viewport[3]);
        GL11.glColorMask(colorMask[0], colorMask[1], colorMask[2], colorMask[3]);
        if (framebufferSrgb) {
            GL11.glEnable(GL30.GL_FRAMEBUFFER_SRGB);
        } else {
            GL11.glDisable(GL30.GL_FRAMEBUFFER_SRGB);
        }
        if (polygonMode[0] == GL11.GL_POINT || polygonMode[0] == GL11.GL_LINE || polygonMode[0] == GL11.GL_FILL) {
            GL11.glPolygonMode(GL11.GL_FRONT_AND_BACK, polygonMode[0]);
        }

        if (blend) {
            GL11.glEnable(GL11.GL_BLEND);
        } else {
            GL11.glDisable(GL11.GL_BLEND);
        }
        GL14.glBlendFuncSeparate(blendSrcRgb, blendDstRgb, blendSrcAlpha, blendDstAlpha);
        if (blendEqRgb != 0 && blendEqAlpha != 0) {
            GL20.glBlendEquationSeparate(blendEqRgb, blendEqAlpha);
        }

        if (depthTest) {
            GL11.glEnable(GL11.GL_DEPTH_TEST);
        } else {
            GL11.glDisable(GL11.GL_DEPTH_TEST);
        }
        GL11.glDepthMask(depthMask);
        if (cullFace) {
            GL11.glEnable(GL11.GL_CULL_FACE);
        } else {
            GL11.glDisable(GL11.GL_CULL_FACE);
        }
        if (frontFace != 0) {
            GL11.glFrontFace(frontFace);
        }
        if (scissorTest) {
            GL11.glEnable(GL11.GL_SCISSOR_TEST);
        } else {
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
        }
        GL11.glScissor(scissorBox[0], scissorBox[1], scissorBox[2], scissorBox[3]);
        if (stencilTest) {
            GL11.glEnable(GL11.GL_STENCIL_TEST);
        } else {
            GL11.glDisable(GL11.GL_STENCIL_TEST);
        }
        GL20.glStencilMaskSeparate(GL11.GL_FRONT, stencilMask);
        GL20.glStencilMaskSeparate(GL11.GL_BACK, stencilBackMask);
        if (stencilFunc != 0) {
            GL20.glStencilFuncSeparate(GL11.GL_FRONT, stencilFunc, stencilRef, stencilValueMask);
        }
        if (stencilBackFunc != 0) {
            GL20.glStencilFuncSeparate(GL11.GL_BACK, stencilBackFunc, stencilBackRef, stencilBackValueMask);
        }
        if (stencilFail != 0 && stencilPassDepthFail != 0 && stencilPassDepthPass != 0) {
            GL20.glStencilOpSeparate(GL11.GL_FRONT, stencilFail, stencilPassDepthFail, stencilPassDepthPass);
        }
        if (stencilBackFail != 0 && stencilBackPassDepthFail != 0 && stencilBackPassDepthPass != 0) {
            GL20.glStencilOpSeparate(GL11.GL_BACK, stencilBackFail, stencilBackPassDepthFail, stencilBackPassDepthPass);
        }
    }
}
