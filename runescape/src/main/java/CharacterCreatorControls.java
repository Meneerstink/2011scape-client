/** Pointer input for the model and controls in interface 1244. */
final class CharacterCreatorControls {
    static final int INTERFACE = 1244;
    private static final int ROOT = INTERFACE << 16;
    private static final int DOLL = ROOT | 32;
    private static final int SKIN_SELECTION = ROOT | 203;
    private static final int LIST_COLOUR = ROOT | 1193;
    private static final int FIRST_SKIN_SWATCH = ROOT | 1403;
    private static final int FIRST_CLOTHING_SWATCH = ROOT | 1433;
    private static final int SWATCHES_PER_PALETTE = 16;
    private static final int[] COLOUR_PALETTES = {1194, 1227, 1260};
    private static final String COLOUR_LABEL = "<col=0b4fb0>";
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

    static boolean hasHighlightedControl() {
        return highlighted != null;
    }

    static int yaw(Component component) {
        return isDoll(component) ? (component.yan2d + dragYaw) & YAW_MASK : component.yan2d;
    }

    static String colourText(Component component, String text) {
        int hoverSlot = highlighted == null ? -1 : highlighted.slot;
        if (component.slot == SKIN_SELECTION && hoverSlot >= FIRST_SKIN_SWATCH && hoverSlot < FIRST_CLOTHING_SWATCH) {
            String name = swatchName(highlighted);
            return name == null ? text : COLOUR_LABEL + name + "</col>";
        }
        if (component.slot != LIST_COLOUR) {
            return text;
        }
        for (int i = 0; i < COLOUR_PALETTES.length; i++) {
            int paletteId = COLOUR_PALETTES[i];
            Component palette = InterfaceList.getComponent(ROOT | paletteId, -1);
            if (palette == null || palette.hidden) {
                continue;
            }
            int firstSwatch = FIRST_CLOTHING_SWATCH + i * SWATCHES_PER_PALETTE;
            String name = hoverSlot >= firstSwatch && hoverSlot < firstSwatch + SWATCHES_PER_PALETTE
                ? swatchName(highlighted) : selectedColour(paletteId, firstSwatch);
            return name == null ? text : text + "  -  " + COLOUR_LABEL + name + "</col>";
        }
        return text;
    }

    private static String selectedColour(int paletteId, int firstSwatch) {
        for (int i = 0; i < SWATCHES_PER_PALETTE; i++) {
            Component border = InterfaceList.getComponent(ROOT | (paletteId + 1 + i * 2), -1);
            if (border != null && !border.hidden) {
                return swatchName(InterfaceList.getComponent(firstSwatch + i, -1));
            }
        }
        return null;
    }

    private static String swatchName(Component component) {
        if (component == null || component.ops == null || component.ops.length == 0) {
            return null;
        }
        String option = component.ops[0];
        if (option == null || option.equals("Select colour") || option.equals("Try on")) {
            return null;
        }
        return option.substring(option.startsWith("Select ") ? 7 : option.startsWith("Try on ") ? 7 : 0);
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
