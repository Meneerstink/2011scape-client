/**
 * SETTINGS-OSRS-ALLSETTINGS (owner 2026-12-11 'precies osrs'): the client side of the OSRS Settings side panel (OSRS 116
 * settings_side) for what the 667 client did not have:
 *  - Audio: the Master slider (%option_master_volume 0..100). The 667 client has Music / Sound Effects / Area Sounds (ClientOptions);
 *    the master volume is one gain on the final PCM output (PcmPlayer_Sub1), so it scales everything at once like OSRS;
 *  - Display: the Zoom slider (0..100 over the camera's zoom range, CameraZoomController) and the mouse-wheel zoom switch next to it.
 * Kept by the client in sidepanel.properties next to the plugin files (rsps.preferencesDir or ~/.rsps78), never sent to the server.
 *
 * Clientscript opcodes for the panel's scripts (ControlsSettingsInterfaceImportTool): SET pops a value, GET pushes it.
 */
final class RspsMasterVolume {
    static final int OP_SET = 7950;
    static final int OP_GET = 7951;
    static final int OP_ZOOM_SET = 7952;
    static final int OP_ZOOM_GET = 7953;
    static final int OP_WHEEL_SET = 7954;
    static final int OP_WHEEL_GET = 7955;
    /** Mute memory: the volume before Mute, per slider kind (0 master .. 3 area), so Unmute restores it (OSRS). In memory only. */
    static final int OP_MEMORY_SET = 7956;
    static final int OP_MEMORY_GET = 7957;
    static final int MAX = 100;

    private static final java.util.Properties values = new java.util.Properties();
    private static boolean loaded;

    private RspsMasterVolume() {
    }

    static boolean handles(int opcode) {
        return opcode >= OP_SET && opcode <= OP_MEMORY_GET;
    }

    /** One clientscript opcode of [handles]: [pop] takes the SET value, the return value is pushed for a GET. */
    static int run(int opcode, int value) {
        switch (opcode) {
            case OP_SET:
                set(value);
                return 0;
            case OP_GET:
                return get();
            case OP_ZOOM_SET:
                CameraZoomController.setZoomPercent(value);
                return 0;
            case OP_ZOOM_GET:
                return CameraZoomController.zoomPercent();
            case OP_WHEEL_SET:
                setInt("wheelZoom", value == 0 ? 0 : 1);
                return 0;
            default:
                return wheelZoom() ? 1 : 0;
        }
    }

    static boolean isSet(int opcode) {
        return opcode == OP_SET || opcode == OP_ZOOM_SET || opcode == OP_WHEEL_SET;
    }

    static java.io.File file() {
        String preferences = System.getProperty("rsps.preferencesDir");
        java.io.File dir = preferences != null ? new java.io.File(preferences) : new java.io.File(System.getProperty("user.home"), ".rsps78");
        return new java.io.File(dir, "sidepanel.properties");
    }

    private static synchronized int getInt(String key, int def) {
        if (!loaded) {
            loaded = true;
            java.io.File f = file();
            if (f.isFile()) {
                try (java.io.InputStream in = new java.io.FileInputStream(f)) {
                    values.load(in);
                } catch (java.io.IOException broken) {
                    // a broken file = the defaults
                }
            }
        }
        try {
            return Integer.parseInt(values.getProperty(key, Integer.toString(def)).trim());
        } catch (NumberFormatException broken) {
            return def;
        }
    }

    private static synchronized void setInt(String key, int value) {
        getInt(key, 0);
        if (Integer.toString(value).equals(values.getProperty(key))) {
            return;
        }
        values.setProperty(key, Integer.toString(value));
        java.io.File f = file();
        f.getParentFile().mkdirs();
        try (java.io.OutputStream out = new java.io.FileOutputStream(f)) {
            values.store(out, "78 Settings side panel (OSRS Audio master volume, Display mouse-wheel zoom)");
        } catch (java.io.IOException notWritable) {
            System.out.println("[78] side panel settings: cannot save " + f + ": " + notWritable.getMessage());
        }
    }

    private static final int[] memory = new int[8];

    static void remember(int kind, int value) {
        if (kind >= 0 && kind < memory.length) {
            memory[kind] = value;
        }
    }

    static int remembered(int kind) {
        return kind >= 0 && kind < memory.length ? memory[kind] : 0;
    }

    private static int masterCache = -1;

    static int get() {
        int v = masterCache;
        if (v < 0) {
            v = masterCache = clamp(getInt("master", MAX));
        }
        return v;
    }

    static void set(int value) {
        masterCache = clamp(value);
        setInt("master", masterCache);
    }

    /** OSRS 'Scroll wheel can change zoom distance' (the Display tab's mouse icon); on by default. */
    static boolean wheelZoom() {
        return getInt("wheelZoom", 1) != 0;
    }

    /** One output sample scaled by the master volume (100 = unchanged). */
    static int apply(int sample, int master) {
        return master >= MAX ? sample : (int) ((long) sample * master / MAX);
    }

    static int clamp(int v) {
        return v < 0 ? 0 : Math.min(v, MAX);
    }

    /** Tests: forget the stored values (no file is read or written for the master value after this). */
    static synchronized void resetForTest(int master) {
        values.clear();
        loaded = true;
        masterCache = clamp(master);
    }
}
