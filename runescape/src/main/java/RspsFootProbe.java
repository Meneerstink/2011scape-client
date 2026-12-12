import com.jagex.graphics.Matrix;
import com.jagex.graphics.Model;
import java.util.HashMap;
import java.util.Map;

/**
 * Test client only (-Drsps.footProbe=true): prints how deep the drawn model is in the ground, per tile and animation.
 * deepest > 0 = that many units (512 = one tile) below the ground.
 */
final class RspsFootProbe {
    static final boolean ENABLED = Boolean.getBoolean("rsps.footProbe");
    private static final int SAMPLES = 8;
    private static final Map<String, Integer> samples = new HashMap<>();

    private RspsFootProbe() {
    }

    static void reset() {
        samples.clear();
    }

    static void sample(PathingEntity entity, int npcId, Matrix matrix, Model model) {
        int[] vx;
        int[] vy;
        int[] vz;
        int vertices;
        if (model instanceof JavaModel) {
            JavaModel mesh = (JavaModel) model;
            vx = mesh.vertexX;
            vy = mesh.vertexY;
            vz = mesh.vertexZ;
            vertices = mesh.maxVertex;
        } else if (model instanceof Model_Sub1) {
            Model_Sub1 mesh = (Model_Sub1) model;
            vx = mesh.anIntArray240;
            vy = mesh.anIntArray242;
            vz = mesh.anIntArray244;
            vertices = mesh.anInt2773;
        } else if (model instanceof Model_Sub2) {
            Model_Sub2 mesh = (Model_Sub2) model;
            vx = mesh.anIntArray410;
            vy = mesh.anIntArray409;
            vz = mesh.anIntArray412;
            vertices = mesh.anInt5543;
        } else {
            return;
        }
        int tx = entity.x >> 9;
        int tz = entity.z >> 9;
        String key = npcId + " tile=" + (WorldMap.areaBaseX + tx) + "," + (WorldMap.areaBaseZ + tz)
            + " action=" + entity.actionAnimator.getAnimationId() + " movement=" + entity.animator.getAnimationId();
        int count = samples.merge(key, 1, Integer::sum);
        if (count > SAMPLES) {
            return;
        }
        int deepest = Integer.MIN_VALUE;
        int below = 0;
        int[] world = new int[3];
        for (int i = 0; i < vertices; i++) {
            matrix.project(vx[i], vy[i], vz[i], world);
            int delta = world[1] - Static323.method4626(world[2], entity.level, tx, tz, world[0]);
            deepest = Math.max(deepest, delta);
            below += delta > 0 ? 1 : 0;
        }
        System.out.printf("[foot-probe] %s %s slope=%b deepest=%d below=%d/%d%n",
            model.getClass().getSimpleName(), key, RspsGroundContour.needed(entity), deepest, below, vertices);
    }
}
