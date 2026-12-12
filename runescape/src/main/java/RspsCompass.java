import com.jagex.game.camera.CameraMode;

/**
 * The OSRS compass (RUNELITE-GELIJK-1212/03): "Look North / East / South / West" instead of the 2011 "Face North", from OSRS's own
 * scripts 7045 (the four options) and 1050 (the angles). OSRS keeps the camera's height; the 2011 script 2757 always set it to 150.
 */
final class RspsCompass {

    /** The compass click layer of both gameframes (script 2760 gives it "Face North"). */
    private static final int FIXED = (548 << 16) | 178;
    private static final int RESIZABLE = (746 << 16) | 174;

    /** Client-only menu action; v1 = the index in {@link #OPTIONS}. */
    static final int ACTION_LOOK = 1952;
    static final String[] OPTIONS = {"Look North", "Look East", "Look South", "Look West"};
    /** cam_forceangle's yaw per option (script 1050). */
    static final int[] YAW = {0, 1536, 1024, 512};

    private RspsCompass() {
    }

    /** InterfaceManager.addMiniMenuOptions, before the component's own options. */
    static void addOptions(Component component) {
        if (component == null || !isCompass(component)) {
            return;
        }
        for (int i = OPTIONS.length - 1; i >= 0; i--) { // the last added entry is the top one and the left click
            MiniMenu.addEntryInner(false, -1, i, component.id, component.slot, OPTIONS[i], ACTION_LOOK + 2000, true, -1, "", i, false);
        }
    }

    /** InterfaceManager.getOp: the compass button; its own "Face North" is not listed next to OSRS's four. */
    static boolean isCompass(Component component) {
        return (component.slot == FIXED || component.slot == RESIZABLE)
            && component.ops != null && component.ops.length > 0 && "Face North".equals(component.ops[0]);
    }

    static void look(int option) {
        if (option < 0 || option >= YAW.length || Camera.mode != CameraMode.MODE_DEFAULT) {
            return; // script 1050: not during a cutscene
        }
        SoundManager.playSynthSound(2266, 1, 0, 255, 256);
        Camera.forceAngle((int) Camera.playerCameraPitch >> 3, YAW[option], 0);
    }
}
