import com.jagex.game.runetek6.config.spotanimationtype.SpotAnimationType;
import com.jagex.game.runetek6.config.spotanimationtype.SpotAnimationTypeList;
import com.jagex.graphics.Mesh;

import java.awt.Color;

/*
 * Copyright (c) 2021, Trevor <https://github.com/Trevor159>
 * Copyright (c) 2026, Michael Cousins <https://github.com/miccou>
 * All rights reserved.
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions are met:
 *
 * 1. Redistributions of source code must retain the above copyright notice, this
 *    list of conditions and the following disclaimer.
 * 2. Redistributions in binary form must reproduce the above copyright notice,
 *    this list of conditions and the following disclaimer in the documentation
 *    and/or other materials provided with the distribution.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" AND
 * ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE IMPLIED
 * WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
 * DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT OWNER OR CONTRIBUTORS BE LIABLE FOR
 * ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES
 * (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES;
 * LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND
 * ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT
 * (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE OF THIS
 * SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
 */

/**
 * SPELER-20261212-5: one loot beam effect = a cache model + animation and how the player's two colours go on it. Port of Loot Beams
 * Deluxe (BeamRecipe, BeamStyle, FanfareStyle, DeluxeBeam.buildModel at e381141a) and of RuneLite's own Ground Items Lootbeam. The
 * tables keep the OSRS ids; {@link #spot} turns them into the local ones (OsrsFxImportTool batch "lootbeams").
 */
final class RspsBeamRecipe {

    /** OSRS model ids in the order of the import batch; the local spotanims follow each other from {@link #FIRST_SPOT}. */
    private static final int[] IMPORTED = {
        5809, 43330, 2267, 34180, 4086, 28443, 29475, 57324, 411, 5212, 5219, 5209, 5216, 19086, 28078, 2318, 14924, 50026,
        40177, 46216, 42720, 39815, 28163, 14813, 16990, 17000, 46950,
    };
    static final int FIRST_SPOT = 3533;

    /** RuneLite ModelData.DEFAULT_AMBIENT / DEFAULT_CONTRAST. */
    static final int DEFAULT_AMBIENT = 64;
    static final int DEFAULT_CONTRAST = 768;

    static final RspsBeamRecipe[] STYLES = {
        // Light
        new RspsBeamRecipe().modelId(5809).animId(3101).primaryFinds(6371),
        // Modern
        new RspsBeamRecipe().modelId(43330).animId(9260).primaryFinds(26432).secondaryFinds(26584).secondarySaturationAdd(2).ambientAdd(75).contrastAdd(1875),
        // Fire
        new RspsBeamRecipe().modelId(2267).animId(901).primaryFinds(8128, 7104).primarySaturationAdd(2).secondaryFinds(5056, 4019, 2987).secondarySaturationAdd(2).translateX(32).transparency(130).ambientAdd(75).contrastAdd(75).halfCycleOverlay(true),
        // Electric
        new RspsBeamRecipe().modelId(34180).animId(7755).primaryFinds(3005, 6077, 8128).secondaryFinds(960).scaleX(64).scaleZ(64).startPercent(40).snapFrames(15, 18, 20, 22, 23, 27, 28, 30, 31, 34, 36, 38, 39, 43, 44, 46, 47, 50, 52, 54, 55, 59, 60, 62, 63, 66, 68, 70, 71, 75, 76, 78),
        // Cloud
        new RspsBeamRecipe().modelId(4086).animId(10407).primaryFinds(10543).ambientAdd(30).contrastAdd(30).startPercent(30),
        // Smoke
        new RspsBeamRecipe().modelId(28443).animId(3857).primaryFinds(9562).secondaryFinds(11491).ambientAdd(30).contrastAdd(30).halfCycleOverlay(true).snapFrames(0),
        // Miasma
        new RspsBeamRecipe().modelId(29475).animId(7115).primaryFinds(-5354, -5224, -6623, -6739).secondaryFinds(15254, 15134, 15143, 19404).ambientAdd(30).contrastAdd(30).halfCycleOverlay(true).startPercent(10),
        // Mokhaiotl glow
        new RspsBeamRecipe().modelId(57324).animId(2755).primaryFinds(8134, 8123, 8101).secondaryFinds(8152, 8148).hideFinds(9098, 8846, 8722, 898, 7700, 7952, 7289, 22470, 16960).translateY(18).translateZ(-70).ambientAdd(64).startPercent(30),
        // Level up fireworks
        new RspsBeamRecipe().modelId(411).animId(913).primaryFinds(3030, 11222).secondaryFinds(-25485, 23006),
        // Dancing shade
        new RspsBeamRecipe().modelId(5212).extraModelIds(5219, 5209, 5216).animId(2128).primaryFinds(17467).transparencyAdd(70).ambientAdd(35).contrastAdd(35),
        // Quest cape
        new RspsBeamRecipe().modelId(19086).animId(4946).primaryFinds(127, -31635, -25373).secondaryFinds(-23744, -23604, -24100).ambientAdd(60).startPercent(15).loopPercent(15).loopOverlapMs(600).snapFrames(17, 23, 24, 26, 31, 37, 40, 47, 51, 55, 59, 63, 66, 72, 77, 78),
        // Kree'arra tornado
        new RspsBeamRecipe().modelId(28078).animId(6974).primaryFinds(70, 78).secondaryFinds(99, 123),
        // Sun keris spec
        new RspsBeamRecipe().modelId(2318).animId(1055).primaryFinds(11218).ambientAdd(60).contrastAdd(60).loopOverlapMs(600),
        // Yama shadow
        new RspsBeamRecipe().modelId(14924).animId(12096).primaryFinds(0).secondaryFinds(-22380, -22374, -22370, -22363, -22233, -22050, -21950).ambientAdd(30).contrastAdd(100).loopOverlapMs(300).skipFromPercent(34).skipToPercent(52).snapFrames(8, 11, 14, 15, 30, 32, 34, 35, 39),
        // Elemental fragment
        new RspsBeamRecipe().modelId(50026).animId(10635).primaryFinds(5072, 6096, 7128, 8152).secondaryFinds(6094, 9164, 10200).transparencyAdd(77).ambientAdd(15).contrastAdd(100).loopOverlapMs(420).snapFrames(3, 4, 10, 11, 12),
    };
    static final RspsBeamRecipe[] FANFARES = {
        // Lightning strike
        new RspsBeamRecipe().modelId(40177).animId(8680).primaryFinds(-32663, -32649, -32533, -32543, -32572, -32560).ambientAdd(60).contrastAdd(60).loop(false).warning(),
        // Rising column
        new RspsBeamRecipe().modelId(46216).animId(9559).primaryFinds(20405).ambientAdd(50).contrastAdd(50).loop(false).snapFrames(6),
        // Trophy teleport
        new RspsBeamRecipe().modelId(42720).animId(9135).primaryFinds(-31817, -31813, -31808, -31796, -31784).secondaryFinds(912, 926).ambientAdd(30).contrastAdd(12).loop(false).snapFrames(5),
        // Drakan incinerate
        new RspsBeamRecipe().modelId(39815).animId(8746).primaryFinds(937, 1984, 1977, 945).secondaryFinds(3014).ambientAdd(40).contrastAdd(40).loop(false),
        // Revenant heal
        new RspsBeamRecipe().modelId(28163).animId(7075).primaryFinds(-31784).ambientAdd(20).contrastAdd(20).loop(false).snapFrames(0, 2, 4, 8, 10, 13, 14, 17),
        // Yama meteor
        new RspsBeamRecipe().modelId(14813).animId(12114).primaryFinds(1556, 1816, 2977).secondaryFinds(2892, 4940, 6998, 6096, 7128).resize(51).ambientAdd(30).contrastAdd(100).loop(false).endPercent(90).speedPercent(150),
        // Yama flame
        new RspsBeamRecipe().modelId(16990).animId(12099).primaryFinds(5070, 6096, 7128, 8152).secondaryFinds(9160, 9164, 1816, 2977, 3022).ambientAdd(30).contrastAdd(100).loop(false).endPercent(89).snapFrames(22, 35, 38),
        // Yama shadow stomp
        new RspsBeamRecipe().modelId(17000).animId(12110).primaryFinds(-21950, -22374).secondaryFinds(-22050).hideFinds(0).translateX(-85).translateY(-13).translateZ(80).ambientAdd(10).contrastAdd(100).loop(false).startPercent(48).endPercent(94),
        // Blood torva
        new RspsBeamRecipe().modelId(46950).animId(6307).primaryFinds(-22502, -22498).secondaryFinds(-22493, -22489).loop(false).endPercent(92).snapFrames(14, 20, 24, 25, 26, 30, 32, 40, 42),
    };

    /** RuneLite 1.13.10 Ground Items "Lootbeam style": LIGHT is the same beam as above, MODERN derives its lattice from the one colour. */
    static final RspsBeamRecipe GROUND_LIGHT = STYLES[0];
    static final RspsBeamRecipe GROUND_MODERN =
        new RspsBeamRecipe().modelId(43330).animId(9260).primaryFinds(26432).secondaryFinds(26584).ambientAdd(75).contrastAdd(1875).oneColour();

    int modelId;
    int animId;
    int[] extraModelIds = {};
    int[] primaryFinds = {};
    int primarySaturationAdd;
    int[] secondaryFinds = {};
    int secondarySaturationAdd;
    int[] hideFinds = {};
    int transparency = -1;
    int transparencyAdd;
    int ambientAdd;
    int contrastAdd;
    int scaleX = 128;
    int scaleZ = 128;
    int translateX;
    int translateY;
    int translateZ;
    boolean loop = true;
    int startPercent;
    int loopPercent;
    int loopOverlapMs;
    int endPercent = 100;
    int skipFromPercent;
    int skipToPercent;
    int speedPercent = 100;
    int[] snapFrames = {};
    boolean halfCycleOverlay;
    int resize = 128;
    /** This fanfare plays a first pass as a flash in the lightened secondary colour. */
    boolean warning;
    private boolean oneColour;

    private RspsBeamRecipe modelId(int v) { this.modelId = v; return this; }
    private RspsBeamRecipe animId(int v) { this.animId = v; return this; }
    private RspsBeamRecipe extraModelIds(int... v) { this.extraModelIds = v; return this; }
    private RspsBeamRecipe primaryFinds(int... v) { this.primaryFinds = v; return this; }
    private RspsBeamRecipe primarySaturationAdd(int v) { this.primarySaturationAdd = v; return this; }
    private RspsBeamRecipe secondaryFinds(int... v) { this.secondaryFinds = v; return this; }
    private RspsBeamRecipe secondarySaturationAdd(int v) { this.secondarySaturationAdd = v; return this; }
    private RspsBeamRecipe hideFinds(int... v) { this.hideFinds = v; return this; }
    private RspsBeamRecipe transparency(int v) { this.transparency = v; return this; }
    private RspsBeamRecipe transparencyAdd(int v) { this.transparencyAdd = v; return this; }
    private RspsBeamRecipe ambientAdd(int v) { this.ambientAdd = v; return this; }
    private RspsBeamRecipe contrastAdd(int v) { this.contrastAdd = v; return this; }
    private RspsBeamRecipe scaleX(int v) { this.scaleX = v; return this; }
    private RspsBeamRecipe scaleZ(int v) { this.scaleZ = v; return this; }
    private RspsBeamRecipe translateX(int v) { this.translateX = v; return this; }
    private RspsBeamRecipe translateY(int v) { this.translateY = v; return this; }
    private RspsBeamRecipe translateZ(int v) { this.translateZ = v; return this; }
    private RspsBeamRecipe loop(boolean v) { this.loop = v; return this; }
    private RspsBeamRecipe startPercent(int v) { this.startPercent = v; return this; }
    private RspsBeamRecipe loopPercent(int v) { this.loopPercent = v; return this; }
    private RspsBeamRecipe loopOverlapMs(int v) { this.loopOverlapMs = v; return this; }
    private RspsBeamRecipe endPercent(int v) { this.endPercent = v; return this; }
    private RspsBeamRecipe skipFromPercent(int v) { this.skipFromPercent = v; return this; }
    private RspsBeamRecipe skipToPercent(int v) { this.skipToPercent = v; return this; }
    private RspsBeamRecipe speedPercent(int v) { this.speedPercent = v; return this; }
    private RspsBeamRecipe snapFrames(int... v) { this.snapFrames = v; return this; }
    private RspsBeamRecipe halfCycleOverlay(boolean v) { this.halfCycleOverlay = v; return this; }
    private RspsBeamRecipe resize(int v) { this.resize = v; return this; }
    private RspsBeamRecipe warning() { this.warning = true; return this; }
    private RspsBeamRecipe oneColour() { this.oneColour = true; return this; }

    /** The local spotanim that carries an OSRS model of the import batch, -1 = not imported. */
    static int spot(int osrsModel) {
        for (int i = 0; i < IMPORTED.length; i++) {
            if (IMPORTED[i] == osrsModel) {
                return FIRST_SPOT + i;
            }
        }
        return -1;
    }

    /** The local sequence of this effect, -1 = none (a cache without the import). */
    int sequence() {
        SpotAnimationType type = SpotAnimationTypeList.instance.list(spot(this.modelId));
        return type == null ? -1 : type.seq;
    }

    boolean isSnapFrame(int frame) {
        for (int snap : this.snapFrames) {
            if (snap == frame) {
                return true;
            }
        }
        return false;
    }

    // ---- colours (RuneLite JagexColor) ------------------------------------------------------------------------------------

    static short packHSL(int hue, int saturation, int luminance) {
        return (short) ((hue & 63) << 10 | (saturation & 7) << 7 | (luminance & 127));
    }

    static short rgbToHSL(int rgb) {
        // brightness 1.0: the pow() steps of the original leave the channels as they are.
        float[] hsv = Color.RGBtoHSB(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255, null);
        double luminance = hsv[2] - ((hsv[2] * hsv[1]) / 2.F);
        double span = Math.min(luminance, 1 - luminance);
        // Black and white: the original divides 0 by 0, which Java casts to 0.
        double saturation = span <= 0 ? 0 : (hsv[2] - luminance) / span;
        return packHSL((int) (Math.ceil(hsv[0] * 64.D) % 63.D), (int) Math.ceil(saturation * 7.D), (int) Math.ceil(luminance * 127.D));
    }

    private static short saturate(short hsl, int add) {
        if (add == 0) {
            return hsl;
        }
        return packHSL(hsl >> 10 & 63, Math.max(0, Math.min(7, (hsl >> 7 & 7) + add)), hsl & 127);
    }

    short primary(int rgb) {
        short hsl = rgbToHSL(rgb);
        if (this.oneColour) {
            int saturation = hsl >> 7 & 7;
            return packHSL(hsl >> 10 & 63, saturation - (saturation > 2 ? 1 : 0), hsl & 127);
        }
        return saturate(hsl, this.primarySaturationAdd);
    }

    short secondary(int primaryRgb, int secondaryRgb) {
        if (this.oneColour) {
            short hsl = rgbToHSL(primaryRgb);
            return packHSL(hsl >> 10 & 63, hsl >> 7 & 7, Math.min((hsl & 127) + 24, 127));
        }
        return saturate(rgbToHSL(secondaryRgb), this.secondarySaturationAdd);
    }

    // ---- mesh (DeluxeBeam.buildModel) -------------------------------------------------------------------------------------

    private static Mesh load(int osrsModel) {
        SpotAnimationType type = SpotAnimationTypeList.instance.list(spot(osrsModel));
        return type == null || type.model <= 0 ? null : Mesh.load(type.model, SpotAnimationTypeList.instance.models);
    }

    /** This effect's mesh in the player's colours, at the client's scale; null while a model is still being loaded. */
    Mesh mesh(int primaryRgb, int secondaryRgb) {
        Mesh mesh = load(this.modelId);
        if (mesh == null) {
            return null;
        }
        if (this.extraModelIds.length > 0) {
            Mesh[] parts = new Mesh[this.extraModelIds.length + 1];
            parts[0] = mesh;
            for (int i = 0; i < this.extraModelIds.length; i++) {
                parts[i + 1] = load(this.extraModelIds[i]);
                if (parts[i + 1] == null) {
                    return null;
                }
            }
            int version = mesh.version;
            mesh = new Mesh(parts, parts.length);
            mesh.version = version;
        }
        this.paint(mesh, primaryRgb, secondaryRgb);
        return mesh;
    }

    void paint(Mesh mesh, int primaryRgb, int secondaryRgb) {
        // Which faces to hide, before the recolours overwrite the face colours.
        boolean[] hidden = new boolean[mesh.faceCount];
        for (int f = 0; f < mesh.faceCount; f++) {
            for (int hide : this.hideFinds) {
                hidden[f] |= mesh.faceColour[f] == (short) hide;
            }
        }
        short first = this.primary(primaryRgb);
        for (int find : this.primaryFinds) {
            mesh.recolour((short) find, first);
        }
        short second = this.secondary(primaryRgb, secondaryRgb);
        for (int find : this.secondaryFinds) {
            mesh.recolour((short) find, second);
        }
        if (this.transparency >= 0 || this.transparencyAdd > 0) {
            if (mesh.faceAlpha == null) {
                mesh.faceAlpha = new byte[mesh.faceCount];
            }
            for (int f = 0; f < mesh.faceCount; f++) {
                int alpha = this.transparency >= 0 ? this.transparency : mesh.faceAlpha[f] & 0xFF;
                mesh.faceAlpha[f] = (byte) Math.min(254, alpha + this.transparencyAdd);
            }
        }
        for (int f = 0; f < mesh.faceCount; f++) {
            if (hidden[f]) {
                // A face without a surface is never drawn; its vertices stay, the animation's labels count on them.
                mesh.faceB[f] = mesh.faceA[f];
                mesh.faceC[f] = mesh.faceA[f];
            }
        }
        // OSRS model units; a 667 mesh from version 13 on is already at the client's four times larger scale.
        int unit = mesh.version < 13 ? 1 : 4;
        for (int v = 0; v < mesh.vertexCount; v++) {
            mesh.vertexX[v] = mesh.vertexX[v] * this.scaleX / 128 + this.translateX * unit;
            mesh.vertexY[v] += this.translateY * unit;
            mesh.vertexZ[v] = mesh.vertexZ[v] * this.scaleZ / 128 + this.translateZ * unit;
        }
        if (mesh.version < 13) {
            mesh.upscale();
        }
    }
}
