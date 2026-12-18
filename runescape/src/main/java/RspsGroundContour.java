import com.jagex.game.runetek6.config.npctype.NPCType;
import com.jagex.graphics.Ground;
import com.jagex.graphics.Model;

/**
 * SPELER-20261211-8 / SPELER-20261210-16: the client places a character at the ground height under its centre, so on a slope the
 * foot on the high side sinks into the ground (and the legs while resting). The lower part of the model now follows the ground
 * with the same contour the client uses for locs on a slope (hill type 2: full at the feet, fading out upwards).
 * Flat ground: the model is not touched. Characters whose BAS tilts them on a slope (hillWidth/hillHeight) keep that.
 */
final class RspsGroundContour {
    /** Function mask needed to rotate (0x5) and to change the height of vertices (0x2). */
    static final int FUNCTION_MASK = 0x7;
    /** Height above the feet (512 = one tile) where the contour has faded out. */
    private static final int FADE_HEIGHT = 320;
    /** Distance from the centre where the ground is sampled: inside the character's own tile. */
    private static final int SAMPLE = 200;
    /** Larger differences are ledges, not slopes: leave the model alone there. */
    private static final int MAX_DIFFERENCE = 256;

    /** Only the test client switches this off (RspsTestDetail contouroff). */
    static boolean enabled = true;

    private RspsGroundContour() {
    }

    /** NIGEL-FACE-SCHOENEN-1812 (owner 18-12 'de schoenen van nigel eindigen in de grond'): Nigel (15316) stands on the slope of the
     * Lumbridge graveyard, where every new player lands next to him. The other npcs stay as they are (NPC-VOETEN-HELLING). */
    static final int NIGEL = 15316;

    /** Npcs whose feet follow a slope: pets and Nigel. */
    static boolean contoured(NPCType type) {
        return isPet(type) || (type != null && type.id == NIGEL);
    }

    /** A pet = an npc with a "Pick-up" option (667 has no follower flag, see RspsNpcIndicators). */
    static boolean isPet(NPCType type) {
        if (type == null || type.op == null) {
            return false;
        }
        for (String op : type.op) {
            if (op != null && op.equalsIgnoreCase("Pick-up")) {
                return true;
            }
        }
        return false;
    }

    /** True when the ground under the entity is a slope that the model has to follow. */
    static boolean needed(PathingEntity entity) {
        if (!enabled || Static246.ground == null || entity.level < 0 || entity.level > 3) {
            return false;
        }
        int tileX = entity.x >> 9;
        int tileZ = entity.z >> 9;
        if (tileX < 1 || tileZ < 1 || tileX >= Static720.mapWidth - 1 || tileZ >= Static501.mapLength - 1) {
            return false;
        }
        boolean bridge = bridge(entity.level, tileX, tileZ);
        Ground ground = Static246.ground[bridge ? entity.level + 1 : entity.level];
        if (ground == null) {
            return false;
        }
        int centre = ground.averageHeight(entity.x, entity.z);
        boolean slope = false;
        for (int dx = -SAMPLE; dx <= SAMPLE; dx += SAMPLE) {
            for (int dz = -SAMPLE; dz <= SAMPLE; dz += SAMPLE) {
                int x = entity.x + dx;
                int z = entity.z + dz;
                // The end of a bridge: the two sides are drawn on different ground levels.
                if (bridge(entity.level, x >> 9, z >> 9) != bridge) {
                    return false;
                }
                int difference = Math.abs(ground.averageHeight(x, z) - centre);
                if (difference > MAX_DIFFERENCE) {
                    return false;
                }
                slope |= difference > 1;
            }
        }
        return slope;
    }

    /** Only after {@link #needed} and on a model that was requested with {@link #FUNCTION_MASK}. */
    static void apply(PathingEntity entity, Model model, int yaw) {
        int height = -model.fa();
        if (height <= 0) {
            return;
        }
        boolean bridge = bridge(entity.level, entity.x >> 9, entity.z >> 9);
        Ground ground = Static246.ground[bridge ? entity.level + 1 : entity.level];
        int centre = ground.averageHeight(entity.x, entity.z);
        int fade = (int) (((long) FADE_HEIGHT << 16) / height);
        // The contour works in map directions, the model still faces its own way: turn it there and back.
        if (yaw != 0) {
            model.a(yaw);
        }
        model.p(2, fade, ground, null, entity.x, centre, entity.z);
        if (yaw != 0) {
            model.a(-yaw & 0x3FFF);
        }
    }

    /** Same rule as Static323.method4626: on a bridge tile the walked surface is the ground one level up. */
    private static boolean bridge(int level, int tileX, int tileZ) {
        return level < 3 && (Static280.tileFlags[1][tileX][tileZ] & 0x2) != 0;
    }
}
