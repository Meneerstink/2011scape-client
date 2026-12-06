package com.jagex.game.runetek6.config.structtype;

import com.jagex.core.datastruct.key.Node2;
import com.jagex.core.datastruct.key.Node;
import com.jagex.core.datastruct.key.IterableHashTable;
import com.jagex.core.datastruct.key.IntNode;
import com.jagex.core.datastruct.key.StringNode;
import com.jagex.core.io.Packet;
import com.jagex.math.IntMath;
import org.openrs2.deob.annotation.OriginalArg;
import org.openrs2.deob.annotation.OriginalClass;
import org.openrs2.deob.annotation.OriginalMember;
import org.openrs2.deob.annotation.Pc;

@OriginalClass("client!ab")
public final class StructType extends Node2 {

    @OriginalMember(owner = "client!ab", name = "A", descriptor = "Lclient!av;")
    public IterableHashTable params;

    /** The struct's own id (StructTypeList.list sets it). */
    public int rspsId = -1;

    /**
     * DOOD-HOUDEN-WENS/06 (owner 06-12): while the player's Sigil of the Guardian Angel is attuned (server 'pitem|1', RspsProtectItem)
     * the three Protect Item cells (struct 668 normal book, 888 curses, 2766 Ruinous Powers) get their original icon and effect line
     * back instead of the cache's red-ring icon and 'Does not work in Deadman Mode.' (ProtectItemDeadmanIconCacheTool.CELLS,
     * ProtectItemHighRiskCacheTool.STRUCTS).
     */
    public static volatile boolean protectItemUsable;

    private static final String DISABLED_LINE = "Does not work in Deadman Mode.";

    private int protectItemIcon(int id, int value) {
        if (!protectItemUsable || (id != 735 && id != 736)) {
            return value;
        }
        boolean grey = id == 736;
        switch (this.rspsId) {
            case 668:
                return grey ? 143 : 123;
            case 888:
                return grey ? 2355 : 2329;
            case 2766:
                // SPELER-20261206-5: 8763 is Drop Viewer art since 20-11 (N645); the OSRS colour icon 4865 is sprite 9291
                // (RuinousPowersCacheTool.PROTECT_ITEM_COLOUR_SPRITE, mode pitem-colour).
                return grey ? 8787 : 9291;
            default:
                return value;
        }
    }

    private String protectItemLine(int id, String value) {
        if (!protectItemUsable || id != 734 || value == null || !value.contains(DISABLED_LINE)) {
            return value;
        }
        String line = this.rspsId == 2766 ? "Protect one additional item on death." : this.rspsId == 668 || this.rspsId == 888 ? "Keep 1 extra item if you die" : null;
        return line == null ? value : value.replace(DISABLED_LINE, line);
    }

    @OriginalMember(owner = "client!ab", name = "a", descriptor = "(ILclient!ge;I)V")
    public void decode(@OriginalArg(0) int code, @OriginalArg(1) Packet packet) {
        if (code == 249) {
            @Pc(6) int count = packet.g1();

            if (this.params == null) {
                @Pc(13) int bucketCount = IntMath.nextPow2(count);
                this.params = new IterableHashTable(bucketCount);
            }

            for (@Pc(13) int i = 0; i < count; i++) {
                @Pc(32) boolean string = packet.g1() == 1;
                @Pc(36) int id = packet.g3();

                @Pc(45) Node param;
                if (string) {
                    param = new StringNode(packet.gjstr());
                } else {
                    param = new IntNode(packet.g4());
                }

                this.params.put(id, param);
            }
        }
    }

    @OriginalMember(owner = "client!ab", name = "a", descriptor = "(III)I")
    public int param(@OriginalArg(0) int dflt, @OriginalArg(2) int id) {
        if (this.params == null) {
            return dflt;
        } else {
            @Pc(17) IntNode param = (IntNode) this.params.get(id);
            return this.protectItemIcon(id, param != null ? param.value : dflt);
        }
    }

    @OriginalMember(owner = "client!ab", name = "a", descriptor = "(BLclient!ge;)V")
    public void decode(@OriginalArg(1) Packet packet) {
        while (true) {
            @Pc(7) int code = packet.g1();
            if (code == 0) {
                return;
            }

            this.decode(code, packet);
        }
    }

    @OriginalMember(owner = "client!ab", name = "a", descriptor = "(ILjava/lang/String;I)Ljava/lang/String;")
    public String param(@OriginalArg(0) int id, @OriginalArg(1) String dflt) {
        if (this.params == null) {
            return dflt;
        } else {
            @Pc(23) StringNode param = (StringNode) this.params.get(id);
            return this.protectItemLine(id, param != null ? param.value : dflt);
        }
    }
}
