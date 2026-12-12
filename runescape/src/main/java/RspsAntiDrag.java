import rs2.client.event.keyboard.KeyboardMonitor;

/**
 * RUNELITE-PLUGINS-12/05: RuneLite's Anti Drag (net.runelite.client.plugins.antidrag, enabledByDefault = false): "Prevent dragging
 * an item for a specified delay". RuneLite sets the inventory drag delay (and that of the bank, rune pouch, CoX storage, seed vault)
 * to "Drag delay" client ticks (20 ms; default one game tick = 30) while the plugin is active - with "On shift only" (default on)
 * only while Shift is held, never while Ctrl is held when "Disable on control pressed" is on; otherwise the game's own delay (5).
 * <p>
 * Here the drag loop (Static603) asks {@link #deadTime} instead of reading the component's dragDeadTime: item slots of the
 * inventory, the bank and the bank's inventory get the plugin's delay, everything else keeps its own.
 */
public final class RspsAntiDrag {

    static final String PLUGIN = "antidrag";

    /** 667 interfaces whose item slots RuneLite's plugin covers: inventory tab, bank, bank inventory. */
    private static final int INVENTORY = 679;
    private static final int BANK = 762;
    private static final int BANK_INVENTORY = 763;

    private static final int KEY_SHIFT = 81;
    private static final int KEY_CTRL = 82;

    private RspsAntiDrag() {
    }

    /** The drag dead time (client ticks) for [component]. */
    static int deadTime(Component component) {
        int own = component.dragDeadTime;
        if (!active() || !covered(component)) {
            return own;
        }
        return RspsHudConfig.integer(PLUGIN + ".dragDelay");
    }

    static boolean covered(Component component) {
        int group = component.slot >>> 16; // slot = interface << 16 | component; id = the script-made item slot in it
        return group == INVENTORY || group == BANK || group == BANK_INVENTORY;
    }

    /** RuneLite AntiDragPlugin.isOverride: (!onShiftOnly || shift held) && !(disableOnCtrl && ctrl held). */
    static boolean active() {
        if (!RspsHudConfig.enabled(PLUGIN)) {
            return false;
        }
        KeyboardMonitor keys = KeyboardMonitor.instance;
        boolean shift = keys != null && keys.isPressed(KEY_SHIFT);
        boolean ctrl = keys != null && keys.isPressed(KEY_CTRL);
        if (RspsHudConfig.bool(PLUGIN + ".disableOnCtrl") && ctrl) {
            return false;
        }
        return !RspsHudConfig.bool(PLUGIN + ".onShiftOnly") || shift;
    }
}
