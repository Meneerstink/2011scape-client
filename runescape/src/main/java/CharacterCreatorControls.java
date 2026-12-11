/** Pointer input for the model and controls in interface 1244. */
final class CharacterCreatorControls {
    static final int INTERFACE = 1244;
    private static final int DOLL = INTERFACE << 16 | 32;
    private static final int YAW_MASK = 2047;
    private static final int YAW_PER_PIXEL = 8;

    private static Component highlighted;
    private static boolean dragging;
    private static int lastX;
    private static int dragYaw;

    private CharacterCreatorControls() {
    }

    static boolean owns(Component component) {
        return component.slot >>> 16 == INTERFACE;
    }

    static boolean isDoll(Component component) {
        return component.slot == DOLL;
    }

    static boolean isHighlighted(Component component) {
        return component == highlighted;
    }

    static int yaw(Component component) {
        return isDoll(component) ? (component.yan2d + dragYaw) & YAW_MASK : component.yan2d;
    }

    static void update(Component component, boolean hovered, boolean clicked, boolean held, int mouseX, boolean hasAction) {
        if (hasAction && hovered && highlighted != component) {
            Component previous = highlighted;
            highlighted = component;
            if (previous != null) {
                InterfaceManager.redraw(previous);
            }
            InterfaceManager.redraw(component);
        } else if ((!hovered || !hasAction) && highlighted == component) {
            highlighted = null;
            InterfaceManager.redraw(component);
        }

        if (!isDoll(component)) {
            return;
        }
        if (!held) {
            dragging = false;
        } else if (!dragging && clicked) {
            dragging = true;
            lastX = mouseX;
        } else if (dragging && mouseX != lastX) {
            dragYaw = (dragYaw + (mouseX - lastX) * YAW_PER_PIXEL) & YAW_MASK;
            lastX = mouseX;
            InterfaceManager.redraw(component);
        }
    }

    static void reset() {
        highlighted = null;
        dragging = false;
        dragYaw = 0;
    }
}
