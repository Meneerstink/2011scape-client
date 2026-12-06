import com.jagex.game.runetek6.config.structtype.StructType;

/**
 * DOOD-HOUDEN-WENS/06 (owner 06-12 klikvraag: 'als je guardian sigil geattuned hebt je wel prot item kan selecteren in alle prayerbooks
 * dus normale prot itemicoon niet met die kruis erin'). The server says 'pitem|1' while the player's Sigil of the Guardian Angel is
 * attuned; StructType then gives the three Protect Item cells their original icons and effect line back (see
 * StructType.protectItemUsable).
 */
final class RspsProtectItem {

    private RspsProtectItem() {
    }

    static void handle(String rest) {
        StructType.protectItemUsable = "1".equals(rest.trim());
    }

    static void reset() {
        StructType.protectItemUsable = false;
    }
}
