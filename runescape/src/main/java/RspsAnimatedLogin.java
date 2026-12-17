import com.jagex.TestHookAccess;

import static com.jagex.core.constants.ClientScriptOpCode.*;

/**
 * Owner 2026-12-04 (LOGINSCHERM-PRE-EOC 01): "animated background standaard aan voor elke speler".
 * <p>
 * The login screen (interface 744) runs cache script 2708 on load, which calls 2710. 2710 (read 04-12) first lets Jagex's CPU
 * benchmark fill varc 994 (and sets 986 = 1 when 994 is 1), then ALWAYS sets varc 986 = 1 and, because 986 is 1, shows the
 * painting and returns; the 3D-world branch behind it (cam_moveto/cam_lookat over the 1239 camera path) is never reached on a
 * start. The Options button (script 2713) toggles: 986 = 1 means the painting is shown, 0 the animated 3D world.
 * <p>
 * {@link #patch} keeps 986 as saved: the benchmark block is skipped and the forced {@code 986 = 1} becomes {@code 986 = 986}.
 * A new player (986 unset = 0) then starts on the 3D world; a player who switches to the painting (2713 sets 986 = 1, a permanent
 * varc) keeps the painting. {@link #migrateOnce} puts every existing player, who always had 986 = 1 saved, once on the 3D world.
 */
public final class RspsAnimatedLogin {

    static final int SCRIPT = 2710;
    static final int VARC_BENCHMARK = 994;
    static final int VARC_SHOWS_PAINTING = 986;
    /** 2710 sets the button's onop hook to 2713 right after the benchmark block: the jump target. */
    static final int SCRIPT_TOGGLE = 2713;

    private RspsAnimatedLogin() {
    }

    /** Patches the cache's 2710 in place (ClientScriptList.list); leaves it untouched and logs when the shape is not the expected one. */
    static void patch(ClientScript script) {
        int[] ops = script.opcodes;
        int[] args = script.intOperands;
        if (ops == null || args == null) {
            return;
        }
        int benchmark = -1;
        int afterBenchmark = -1;
        int forced = -1;
        for (int i = 0; i < ops.length; i++) {
            if (benchmark < 0 && ops[i] == PUSH_VARC && args[i] == VARC_BENCHMARK) {
                benchmark = i;
            } else if (benchmark >= 0 && afterBenchmark < 0 && ops[i] == PUSH_CONSTANT_INT && args[i] == SCRIPT_TOGGLE) {
                afterBenchmark = i;
            } else if (afterBenchmark >= 0 && forced < 0 && i + 3 < ops.length
                    && ops[i] == PUSH_CONSTANT_INT && args[i] == 1
                    && ops[i + 1] == POP_VARC && args[i + 1] == VARC_SHOWS_PAINTING
                    && ops[i + 2] == PUSH_VARC && args[i + 2] == VARC_SHOWS_PAINTING
                    && ops[i + 3] == BRANCH_IF_TRUE) {
                forced = i;
            }
        }
        if (benchmark < 0 || afterBenchmark < 0 || forced < 0) {
            System.out.println("[78] login screen: script " + SCRIPT + " not in the expected shape (" + benchmark + "/" + afterBenchmark + "/"
                + forced + "), animated background left to the cache");
            return;
        }
        // The interpreter adds the operand and then steps past the branch: target = index + operand + 1.
        ops[benchmark] = BRANCH;
        args[benchmark] = afterBenchmark - benchmark - 1;
        ops[forced] = PUSH_VARC;
        args[forced] = VARC_SHOWS_PAINTING;
        System.out.println("[78] login screen: script " + SCRIPT + " keeps the saved background choice (varc " + VARC_SHOWS_PAINTING + ")");
    }

    /**
     * Once per player (flag in the local options trailer v4): the login screen shows the animated 3D world. Runs after the varcs
     * are read and before the login screen opens (Loading).
     */
    static void migrateOnce() {
        int[] varcs = Static511.varcs;
        ClientOptions options = ClientOptions.instance;
        if (varcs == null || varcs.length <= VARC_SHOWS_PAINTING || options == null) {
            return;
        }
        if (TestHookAccess.startLow()) {
            varcs[VARC_SHOWS_PAINTING] = 1;
            return;
        }
        if (options.animatedLoginApplied) {
            return;
        }
        varcs[VARC_SHOWS_PAINTING] = 0;
        options.animatedLoginApplied = true;
        Static624.varcSaveRecommended = true;
        ClientOptions.save();
        System.out.println("[78] login screen: animated background switched on (once per player)");
    }
}
