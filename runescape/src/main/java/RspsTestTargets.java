import com.jagex.Entity;
import com.jagex.PickableEntity;
import com.jagex.core.constants.MiniMenuAction;
import com.jagex.core.datastruct.key.Node;
import com.jagex.game.Location;
import com.jagex.game.runetek6.config.loctype.LocType;
import com.jagex.game.runetek6.config.loctype.LocTypeList;
import com.jagex.game.runetek6.config.npctype.NPCType;
import com.jagex.game.runetek6.config.vartype.TimedVarDomain;
import com.jagex.graphics.PickingCylinder;

import java.util.HashSet;
import java.util.Set;
import java.util.StringJoiner;

/** Targets from the scene's native picking list and the corresponding real menu rows. */
final class RspsTestTargets {
    private RspsTestTargets() {
    }

    static void scene(StringJoiner rows, String selector, int x, int y, int width, int height,
                      int originX, int originY) {
        String[] parts = selector.split(" ", 2);
        if (parts.length != 2 || PlayerEntity.self == null) {
            return;
        }
        Set<Long> seen = new HashSet<>();
        collect(rows, parts[0], parts[1], Static514.aClass213_2, seen,
                x, y, width, height, originX, originY);
        if (OrthoMode.toolkitActive) {
            collect(rows, parts[0], parts[1], OrthoMode.aClass213_1, seen,
                    x, y, width, height, originX, originY);
        }
    }

    private static void collect(StringJoiner rows, String kind, String query, Class213 picks,
                                Set<Long> seen, int x, int y, int width, int height,
                                int originX, int originY) {
        for (PickableEntity pick = (PickableEntity) picks.entities.first(); pick != null;
                pick = (PickableEntity) picks.entities.next()) {
            Entity entity = pick.aEntity_18;
            if (entity.level != PlayerEntity.self.level || pick.pickingCylinders == null) {
                continue;
            }
            String name;
            int id;
            int tileX = entity instanceof PositionEntity ? ((PositionEntity) entity).x1 : entity.x >> 9;
            int tileZ = entity instanceof PositionEntity ? ((PositionEntity) entity).z1 : entity.z >> 9;
            long key;
            if (kind.equals("npc") && entity instanceof NPCEntity) {
                NPCEntity npc = (NPCEntity) entity;
                NPCType type = RspsNpcIndicators.type(npc);
                if (type == null || RspsNpcIndicators.isDead(npc)) {
                    continue;
                }
                name = RspsNpcIndicators.name(npc);
                id = RspsNpcIndicators.npcId(npc);
                key = npc.slot;
            } else if (kind.equals("object") && entity instanceof Location) {
                Location loc = (Location) entity;
                id = loc.getId();
                LocType type = LocTypeList.instance.list(id);
                if (type.multiloc != null) {
                    type = type.getMultiLoc(TimedVarDomain.instance);
                }
                if (type == null) {
                    continue;
                }
                name = type.name;
                key = Static277.method4042(loc, tileZ, tileX);
            } else {
                continue;
            }
            if ((!clean(name).equalsIgnoreCase(query) && !Integer.toString(id).equals(query))
                    || seen.contains(key)) {
                continue;
            }
            StringJoiner points = new StringJoiner(",", "[", "]");
            for (PickingCylinder cylinder : pick.pickingCylinders) {
                if (cylinder == null || !cylinder.aBoolean352) {
                    continue;
                }
                point(points, (cylinder.anInt4501 + cylinder.anInt4504) / 2,
                        (cylinder.anInt4503 + cylinder.anInt4505) / 2, x, y, width, height, originX, originY);
                point(points, cylinder.anInt4504, cylinder.anInt4505, x, y, width, height, originX, originY);
                point(points, cylinder.anInt4501, cylinder.anInt4503, x, y, width, height, originX, originY);
            }
            if (points.length() > 2) {
                seen.add(key);
                rows.add("{\"kind\":\"" + kind + "\",\"key\":\"" + key + "\",\"name\":"
                        + RspsTestWidgets.quote(new StringBuilder(), name) + ",\"points\":" + points
                        + ",\"tile\":[" + (WorldMap.areaBaseX + tileX) + "," + (WorldMap.areaBaseZ + tileZ)
                        + "," + entity.level + "]}");
            }
        }
    }

    private static void point(StringJoiner points, int px, int py, int x, int y, int width, int height,
                              int originX, int originY) {
        if (px >= x && px < x + width && py >= y && py < y + height) {
            points.add("[" + (px - originX) + "," + (py - originY) + "]");
        }
    }

    static String menu(String selector) {
        String[] parts = selector.split(" ", 3);
        if (parts.length < 2) {
            return "err testmenu <widget|npc|object> <key> [optie]";
        }
        if (!MiniMenu.open) {
            return "err menu nog dicht";
        }
        if (MiniMenu.collapsed) {
            return "err menu gegroepeerd";
        }
        long key = Long.parseLong(parts[1]);
        String option = parts.length == 3 ? parts[2] : "";
        final Node sentinel = MiniMenu.innerEntryQueue.sentinel;
        String found = null;
        int index = 0;
        for (Node node = sentinel.prev; node != sentinel; node = node.prev, index++) {
            MiniMenuEntryInner entry = (MiniMenuEntryInner) node;
            int action = entry.action >= 2000 ? entry.action - 2000 : entry.action;
            boolean exact;
            switch (parts[0]) {
                case "widget":
                    exact = MiniMenuAction.isButtonOp(action)
                            && entry.v3 == (int) (key >> 32) && entry.v2 == (int) key;
                    break;
                case "npc":
                    exact = MiniMenuAction.isNpcOp(action) && entry.v1 == key;
                    break;
                case "object":
                    exact = MiniMenuAction.isLocOp(action) && entry.v1 == key;
                    break;
                default:
                    return "err onbekend menudoel";
            }
            if (!exact || !option.isEmpty() && !clean(entry.op).equalsIgnoreCase(option)) {
                continue;
            }
            int menuX = MiniMenu.x + Math.min(20, MiniMenu.width / 2);
            int menuY = MiniMenu.y + 31 + index * 16 - 5;
            String row = "ok testmenu " + menuX + " " + menuY + " " + clean(entry.op);
            if (option.isEmpty()) {
                return row;
            }
            if (found != null) {
                return "err optie dubbel in menu";
            }
            found = row;
        }
        return found == null ? "err doel of optie ontbreekt in het menu" : found;
    }

    private static String clean(String value) {
        return value == null ? "" : value.replaceAll("<[^>]*>", "").trim();
    }
}
