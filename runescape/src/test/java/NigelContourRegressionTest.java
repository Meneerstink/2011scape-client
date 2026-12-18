import com.jagex.game.runetek6.config.npctype.NPCType;

/**
 * NIGEL-FACE-SCHOENEN-1812 (owner 18-12 'de schoenen van nigel eindigen in de grond'): Nigel's feet follow the slope of the
 * Lumbridge graveyard like a player's and a pet's (RspsGroundContour); other npcs are left alone (NPC-VOETEN-HELLING).
 */
public final class NigelContourRegressionTest {
    public static void main(String[] args) {
        NPCType nigel = new NPCType();
        nigel.id = 15316;
        nigel.op = new String[] {"Talk-to", null, null, "Trade", null};
        check(RspsGroundContour.contoured(nigel), "Nigel (15316) follows the slope");
        NPCType guard = new NPCType();
        guard.id = 15317;
        guard.op = new String[] {"Talk-to", null, null, null, null};
        check(!RspsGroundContour.contoured(guard), "another npc is not contoured");
        NPCType pet = new NPCType();
        pet.id = 1;
        pet.op = new String[] {"Pick-up", null, null, null, null};
        check(RspsGroundContour.contoured(pet), "a pet still follows the slope");
        check(!RspsGroundContour.contoured(null), "no type, no contour");
        System.out.println("NigelContourRegressionTest: PASS");
    }

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new AssertionError(what);
        }
    }
}
