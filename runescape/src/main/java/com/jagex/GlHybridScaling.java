package com.jagex;

import jaggl.OpenGL;

/** Samples the finished game frame using RuneLite's Hybrid UI scaling. */
final class GlHybridScaling {
    private static final String VERTEX =
        "#version 110\n"
            + "varying vec2 uv;\n"
            + "void main() { gl_Position = gl_Vertex; uv = gl_MultiTexCoord0.xy; }\n";

    // Sample mapping by Casey Zwicker, RuneLite 1.13.10 gpu/scale/hybrid.glsl (CC0 1.0).
    private static final String FRAGMENT =
        "#version 110\n"
            + "uniform sampler2D frame;\n"
            + "uniform vec2 sourceSize;\n"
            + "uniform vec2 scale;\n"
            + "varying vec2 uv;\n"
            + "void main() {\n"
            + "  vec2 texel = uv * sourceSize;\n"
            + "  vec2 f = fract(texel);\n"
            + "  vec2 shift = min(f * scale, 0.5) - min((1.0 - f) * scale, 0.5);\n"
            + "  gl_FragColor = texture2D(frame, (floor(texel) + 0.5 + shift) / sourceSize);\n"
            + "}\n";

    private static final int RGBA8 = 0x8058;
    private static final int CURRENT_PROGRAM = 0x8B8D;
    private static final int ACTIVE_TEXTURE = 0x84E0;
    private static final int SHADER_COMPILE_STATUS = 0x8B81;
    private static final int PROGRAM_LINK_STATUS = 0x8B82;
    private static final int TEXTURE_BIT = 0x00040000;
    // Current texture coordinates, enables, colour buffer, viewport, and polygon mode.
    private static final int PRESENT_STATE = 0x0001 | 0x2000 | 0x4000 | 0x0800 | 0x0008 | TEXTURE_BIT;

    private final int[] value = new int[1];
    private long program;
    private int texture;
    private int frameUniform;
    private int sourceSizeUniform;
    private int scaleUniform;
    private boolean failed;

    /** Replaces the colour attachment of the currently bound single-sample framebuffer. */
    boolean attach(int target, int attachment, int width, int height) {
        releaseTexture();
        if (failed) {
            return false;
        }
        try {
            OpenGL.glGetError(); // Discard an error left by the renderer before checking this pass.
            if (program == 0) {
                if (!supportsShaders()) {
                    failed = true;
                    return false;
                }
                createProgram();
            }
            OpenGL.glPushAttrib(TEXTURE_BIT);
            try {
                OpenGL.glGenTextures(1, value, 0);
                texture = value[0];
                if (texture == 0) {
                    throw new IllegalStateException("texture allocation");
                }
                OpenGL.glBindTexture(OpenGL.GL_TEXTURE_2D, texture);
                OpenGL.glTexImage2Dub(OpenGL.GL_TEXTURE_2D, 0, RGBA8, width, height, 0,
                    OpenGL.GL_RGBA, OpenGL.GL_UNSIGNED_BYTE, null, 0);
                OpenGL.glTexParameteri(OpenGL.GL_TEXTURE_2D, OpenGL.GL_TEXTURE_MIN_FILTER, OpenGL.GL_LINEAR);
                OpenGL.glTexParameteri(OpenGL.GL_TEXTURE_2D, OpenGL.GL_TEXTURE_MAG_FILTER, OpenGL.GL_LINEAR);
                OpenGL.glTexParameteri(OpenGL.GL_TEXTURE_2D, OpenGL.GL_TEXTURE_WRAP_S, OpenGL.GL_CLAMP_TO_EDGE);
                OpenGL.glTexParameteri(OpenGL.GL_TEXTURE_2D, OpenGL.GL_TEXTURE_WRAP_T, OpenGL.GL_CLAMP_TO_EDGE);
                OpenGL.glFramebufferTexture2DEXT(target, attachment, OpenGL.GL_TEXTURE_2D, texture, 0);
                if (OpenGL.glGetError() != 0) {
                    throw new IllegalStateException("texture attachment");
                }
            } finally {
                OpenGL.glPopAttrib();
            }
            return true;
        } catch (RuntimeException | LinkageError error) {
            fail(error);
            releaseTexture();
            return false;
        }
    }

    private static boolean supportsShaders() {
        String version = OpenGL.glGetString(0x1F02); // GL_VERSION
        if (version == null || Character.digit(version.charAt(0), 10) < 2) {
            return false;
        }
        // jaggl exposes the ARB entry points. Check them before asking the native library to call them.
        String extensions = " " + OpenGL.glGetString(0x1F03) + " "; // GL_EXTENSIONS
        return extensions.contains(" GL_ARB_shader_objects ")
            && extensions.contains(" GL_ARB_vertex_shader ")
            && extensions.contains(" GL_ARB_fragment_shader ");
    }

    boolean present(int sourceWidth, int sourceHeight, int x, int y, int width, int height) {
        if (failed || texture == 0) {
            return false;
        }
        try {
            OpenGL.glGetError();
            OpenGL.glGetIntegerv(CURRENT_PROGRAM, value, 0);
            long previousProgram = Integer.toUnsignedLong(value[0]);
            OpenGL.glGetIntegerv(ACTIVE_TEXTURE, value, 0);
            int previousTextureUnit = value[0];
            OpenGL.glPushAttrib(PRESENT_STATE);
            try {
                OpenGL.glViewport(x, y, width, height);
                OpenGL.glDisable(OpenGL.GL_DEPTH_TEST);
                OpenGL.glDisable(OpenGL.GL_CULL_FACE);
                OpenGL.glDisable(OpenGL.GL_ALPHA_TEST);
                OpenGL.glDisable(OpenGL.GL_BLEND);
                OpenGL.glColorMask(true, true, true, true);
                OpenGL.glPolygonMode(0x0408, OpenGL.GL_FILL); // GL_FRONT_AND_BACK
                OpenGL.glActiveTexture(OpenGL.GL_TEXTURE0);
                OpenGL.glBindTexture(OpenGL.GL_TEXTURE_2D, texture);
                OpenGL.glUseProgramObjectARB(program);
                OpenGL.glUniform1iARB(frameUniform, 0);
                OpenGL.glUniform2fARB(sourceSizeUniform, sourceWidth, sourceHeight);
                OpenGL.glUniform2fARB(scaleUniform, (float) width / sourceWidth, (float) height / sourceHeight);
                OpenGL.glBegin(OpenGL.GL_QUADS);
                vertex(-1, -1, 0, 0);
                vertex(1, -1, 1, 0);
                vertex(1, 1, 1, 1);
                vertex(-1, 1, 0, 1);
                OpenGL.glEnd();
                if (OpenGL.glGetError() != 0) {
                    throw new IllegalStateException("quad draw");
                }
                return true;
            } finally {
                OpenGL.glUseProgramObjectARB(previousProgram);
                OpenGL.glPopAttrib();
                OpenGL.glActiveTexture(previousTextureUnit);
            }
        } catch (RuntimeException | LinkageError error) {
            fail(error);
            return false;
        }
    }

    private static void vertex(float x, float y, float s, float t) {
        OpenGL.glTexCoord2f(s, t);
        OpenGL.glVertex2f(x, y);
    }

    private void createProgram() {
        long vertex = 0;
        long fragment = 0;
        long linked = 0;
        try {
            vertex = compile(0x8B31, VERTEX);
            fragment = compile(0x8B30, FRAGMENT);
            linked = OpenGL.glCreateProgramObjectARB();
            if (linked == 0) {
                throw new IllegalStateException("program allocation");
            }
            OpenGL.glAttachObjectARB(linked, vertex);
            OpenGL.glAttachObjectARB(linked, fragment);
            OpenGL.glLinkProgramARB(linked);
            checkStatus(linked, PROGRAM_LINK_STATUS);
            frameUniform = OpenGL.glGetUniformLocationARB(linked, "frame");
            sourceSizeUniform = OpenGL.glGetUniformLocationARB(linked, "sourceSize");
            scaleUniform = OpenGL.glGetUniformLocationARB(linked, "scale");
            program = linked;
        } finally {
            if (linked != 0 && linked != program) {
                OpenGL.glDeleteObjectARB(linked);
            }
            if (fragment != 0) {
                OpenGL.glDeleteObjectARB(fragment);
            }
            if (vertex != 0) {
                OpenGL.glDeleteObjectARB(vertex);
            }
        }
    }

    private long compile(int type, String source) {
        long shader = OpenGL.glCreateShaderObjectARB(type);
        if (shader == 0) {
            throw new IllegalStateException("shader allocation");
        }
        try {
            OpenGL.glShaderSourceARB(shader, source);
            OpenGL.glCompileShaderARB(shader);
            checkStatus(shader, SHADER_COMPILE_STATUS);
            return shader;
        } catch (RuntimeException | LinkageError error) {
            OpenGL.glDeleteObjectARB(shader);
            throw error;
        }
    }

    private void checkStatus(long object, int check) {
        OpenGL.glGetObjectParameterivARB(object, check, value, 0);
        if (value[0] == 0) {
            throw new IllegalStateException(check == SHADER_COMPILE_STATUS ? "shader compile" : "program link");
        }
    }

    private void fail(Throwable error) {
        failed = true;
        System.out.println("[78] stretch: OpenGL Hybrid fallback: " + error);
    }

    void releaseTexture() {
        if (texture != 0) {
            value[0] = texture;
            OpenGL.glDeleteTextures(1, value, 0);
            texture = 0;
        }
    }

    void contextLost() {
        program = 0;
        texture = 0;
        failed = false;
    }
}
