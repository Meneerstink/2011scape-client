package jagdx;

import com.sun.jna.Function;
import com.sun.jna.Memory;
import com.sun.jna.Native;
import com.sun.jna.NativeLibrary;
import com.sun.jna.Pointer;
import com.sun.jna.ptr.PointerByReference;

import java.nio.charset.StandardCharsets;

/** Direct3D 9 presentation of the completed game frame. All calls run on the render thread. */
public final class D3DHybridScaling {
    // Sample mapping by Casey Zwicker, RuneLite 1.13.10 gpu/scale/hybrid.glsl (CC0 1.0).
    private static final String SHADER =
        "sampler2D frame : register(s0);\n"
            + "float4 sourceAndScale : register(c0);\n"
            + "float4 main(float2 uv : TEXCOORD0) : COLOR0 {\n"
            + "  float2 texel = uv * sourceAndScale.xy;\n"
            + "  float2 f = frac(texel);\n"
            + "  float2 shift = min(f * sourceAndScale.zw, 0.5) - min((1.0 - f) * sourceAndScale.zw, 0.5);\n"
            + "  return tex2D(frame, (texel - f + 0.5 + shift) / sourceAndScale.xy);\n"
            + "}\n";

    // Slots from the COM interfaces in d3d9.h and d3dcommon.h, including IUnknown.
    private static final int RELEASE = 2;
    private static final int BLOB_BUFFER = 3;
    private static final int BLOB_SIZE = 4;
    private static final int STATE_CAPTURE = 4;
    private static final int STATE_APPLY = 5;
    private static final int GET_SURFACE_LEVEL = 18;
    private static final int CREATE_STATE_BLOCK = 59;
    private static final int DRAW_PRIMITIVE_UP = 83;

    private static final int VERTEX_BYTES = 6 * Float.BYTES;
    private static final int POSITIONT_TEX1 = 0x104; // D3DFVF_XYZRHW | D3DFVF_TEX1
    private static final int[] DISABLED_STATES = {7, 14, 15, 27, 28, 52, 152, 194};
    private final float[] sourceAndScale = new float[4];
    private Memory quad;
    private IDirect3DTexture texture;
    private IDirect3DSurface textureLevel;
    private IDirect3DPixelShader shader;
    private Pointer stateBlock;
    private int sourceWidth;
    private int sourceHeight;
    private boolean failed;
    private boolean reported;

    public boolean present(IDirect3DDevice device, int format, IDirect3DSurface source, int sw, int sh,
                           int x, int y, int width, int height) {
        if (failed) {
            return false;
        }
        try {
            Pointer nativeDevice = new Pointer(device.nativeAddress());
            if (shader == null) {
                shader = device.a(compileShader());
                quad = new Memory(4L * VERTEX_BYTES);
                PointerByReference result = new PointerByReference();
                check(call(nativeDevice, CREATE_STATE_BLOCK).invokeInt(new Object[] {nativeDevice, 1, result}), "CreateStateBlock");
                stateBlock = result.getValue();
            }
            if (texture == null || sourceWidth != sw || sourceHeight != sh) {
                releaseTexture();
                createTexture(device, format, sw, sh);
            }
            check(device.StretchRect(source, 0, 0, sw, sh, textureLevel, 0, 0, sw, sh, 0), "copy to texture");

            check(call(stateBlock, STATE_CAPTURE).invokeInt(new Object[] {stateBlock}), "Capture");
            try {
                draw(device, nativeDevice, x, y, width, height);
            } finally {
                check(call(stateBlock, STATE_APPLY).invokeInt(new Object[] {stateBlock}), "Apply");
            }
            if (!reported) {
                reported = true;
                System.out.println("[78] stretch: Direct3D Hybrid active");
            }
            return true;
        } catch (RuntimeException | LinkageError error) {
            release();
            failed = true;
            System.out.println("[78] stretch: Direct3D Hybrid fallback: " + error);
            return false;
        }
    }

    private void createTexture(IDirect3DDevice device, int format, int width, int height) {
        texture = device.a(width, height, 1, 1, format, 0); // D3DUSAGE_RENDERTARGET, D3DPOOL_DEFAULT
        textureLevel = new IDirect3DSurface(device.b);
        Pointer nativeTexture = new Pointer(texture.nativeAddress());
        PointerByReference result = new PointerByReference();
        check(call(nativeTexture, GET_SURFACE_LEVEL).invokeInt(new Object[] {nativeTexture, 0, result}), "GetSurfaceLevel");
        textureLevel.takeReference(Pointer.nativeValue(result.getValue()));
        sourceWidth = width;
        sourceHeight = height;
    }

    private void draw(IDirect3DDevice device, Pointer nativeDevice, int x, int y, int width, int height) {
        check(device.BeginScene(), "BeginScene");
        try {
            // Depth test/write, alpha test/blend, fog, stencil, user clip planes, and sRGB writes.
            for (int state : DISABLED_STATES) {
                check(device.SetRenderState(state, 0), "disable render state " + state);
            }
            check(device.SetRenderState(8, 3), "solid fill");
            check(device.SetRenderState(22, 1), "disable culling");
            check(device.SetRenderState(168, 15), "enable colour writes");
            check(device.SetVertexShader(null), "unbind vertex shader");
            check(device.SetFVF(POSITIONT_TEX1), "SetFVF");
            check(device.SetPixelShader(shader), "SetPixelShader");
            check(device.SetTexture(0, texture), "SetTexture");
            check(device.SetSamplerState(0, 1, 3), "clamp U");
            check(device.SetSamplerState(0, 2, 3), "clamp V");
            check(device.SetSamplerState(0, 5, 2), "linear magnification");
            check(device.SetSamplerState(0, 6, 2), "linear minification");
            check(device.SetSamplerState(0, 7, 0), "disable mip filtering");
            check(device.SetSamplerState(0, 11, 0), "disable sRGB sampling");
            sourceAndScale[0] = sourceWidth;
            sourceAndScale[1] = sourceHeight;
            sourceAndScale[2] = (float) width / sourceWidth;
            sourceAndScale[3] = (float) height / sourceHeight;
            check(device.SetPixelShaderConstantF(0, sourceAndScale, 1), "set Hybrid uniforms");

            // Direct3D 9 transformed vertices put the pixel centre at the integer coordinate.
            vertex(0, x - 0.5f, y - 0.5f, 0, 0);
            vertex(1, x + width - 0.5f, y - 0.5f, 1, 0);
            vertex(2, x - 0.5f, y + height - 0.5f, 0, 1);
            vertex(3, x + width - 0.5f, y + height - 0.5f, 1, 1);
            check(call(nativeDevice, DRAW_PRIMITIVE_UP).invokeInt(new Object[] {
                nativeDevice, 5, 2, quad, VERTEX_BYTES // D3DPT_TRIANGLESTRIP, two triangles
            }), "DrawPrimitiveUP");
        } finally {
            check(device.EndScene(), "EndScene");
        }
    }

    private void vertex(int index, float x, float y, float u, float v) {
        long offset = (long) index * VERTEX_BYTES;
        quad.setFloat(offset, x);
        quad.setFloat(offset + 4, y);
        quad.setFloat(offset + 8, 0);
        quad.setFloat(offset + 12, 1);
        quad.setFloat(offset + 16, u);
        quad.setFloat(offset + 20, v);
    }

    private static byte[] compileShader() {
        byte[] source = SHADER.getBytes(StandardCharsets.US_ASCII);
        PointerByReference shader = new PointerByReference();
        PointerByReference errors = new PointerByReference();
        Function compile = NativeLibrary.getInstance("d3dcompiler_47").getFunction("D3DCompile", Function.ALT_CONVENTION);
        try {
            // SIZE_T follows the process pointer size.
            Object size = Native.POINTER_SIZE == Long.BYTES ? (Object) (long) source.length : source.length;
            int hr = compile.invokeInt(new Object[] {source, size, null, null, null, "main", "ps_2_0", 0, 0, shader, errors});
            check(hr, "D3DCompile");
            Pointer code = shader.getValue();
            int length = Native.POINTER_SIZE == Long.BYTES
                ? Math.toIntExact(call(code, BLOB_SIZE).invokeLong(new Object[] {code}))
                : call(code, BLOB_SIZE).invokeInt(new Object[] {code});
            return call(code, BLOB_BUFFER).invokePointer(new Object[] {code}).getByteArray(0, length);
        } finally {
            releaseCom(shader.getValue());
            releaseCom(errors.getValue());
        }
    }

    private static Function call(Pointer object, int slot) {
        Pointer method = object.getPointer(0).getPointer((long) slot * Native.POINTER_SIZE);
        return Function.getFunction(method, Function.ALT_CONVENTION);
    }

    private static void check(int result, String operation) {
        if (result < 0) {
            throw new IllegalStateException(operation + " failed: 0x" + Integer.toHexString(result));
        }
    }

    private static void releaseCom(Pointer object) {
        if (object != null) {
            call(object, RELEASE).invokeInt(new Object[] {object});
        }
    }

    private void releaseTexture() {
        if (textureLevel != null) {
            textureLevel.a(0);
            textureLevel = null;
        }
        if (texture != null) {
            texture.a(0);
            texture = null;
        }
    }

    public void release() {
        releaseCom(stateBlock);
        stateBlock = null;
        releaseTexture();
        if (shader != null) {
            shader.a(0);
            shader = null;
        }
        if (quad != null) {
            quad.close();
            quad = null;
        }
        failed = false;
        reported = false;
    }
}
