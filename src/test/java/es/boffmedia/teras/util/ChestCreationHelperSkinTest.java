package es.boffmedia.teras.util;

import es.boffmedia.teras.model.world.ObjetoMC;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Which grants the chest packer refuses outright, so the Caja never confirms a delivery that would
 * reach the player truncated or as a blank carrier (Bidkea review W4, W5). A refusal gives nothing,
 * leaves the reservation unconfirmed, and the paid rows stay owed.
 */
class ChestCreationHelperSkinTest {

    /** ChestCreationHelper.MAX_TOTAL_ITEMS (ten chests); that class needs the game on the classpath. */
    private static final int CAP = 270;
    private static final ObjetoMC.SkinRef SOFA = new ObjetoMC.SkinRef("ws:/bidkea/sofa", "block_multi");

    /** One stack per plain item; a skin splits by a max stack size of 1 (the worst case). */
    private static final ToIntFunction<ObjetoMC> ONE_PER_UNIT =
            o -> o.skin() == null ? 1 : ObjetoMC.splitCounts(o.cantidad(), 1).size();

    private static ObjetoMC skin(int cantidad) {
        return new ObjetoMC("armourers_workshop:skin", cantidad, SOFA, null);
    }

    private static List<ObjetoMC> plain(int n) {
        List<ObjetoMC> list = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            list.add(new ObjetoMC("minecraft:diamond", 1));
        }
        return list;
    }

    @Test
    void aGrantThatFitsIsDelivered() {
        List<ObjetoMC> grant = plain(10);
        grant.add(skin(CAP - 10));
        assertNull(ObjetoMC.skinnedRefusal(grant, ONE_PER_UNIT, CAP));
    }

    @Test
    void skinnedStacksPastTheCapRefuseTheWholeGrant() {
        List<ObjetoMC> grant = plain(10);
        grant.add(skin(CAP - 9));
        String why = ObjetoMC.skinnedRefusal(grant, ONE_PER_UNIT, CAP);
        assertNotNull(why);
        assertEquals("skin 'ws:/bidkea/sofa' would fall past the " + CAP + "-stack cap", why);
    }

    @Test
    void aSkinRightAfterAFullGrantIsRefusedNotSkipped() {
        List<ObjetoMC> grant = plain(CAP);
        grant.add(skin(1));
        assertNotNull(ObjetoMC.skinnedRefusal(grant, ONE_PER_UNIT, CAP));
    }

    @Test
    void plainItemsPastTheCapKeepTheOldTruncation() {
        List<ObjetoMC> grant = new ArrayList<>();
        grant.add(skin(5));
        grant.addAll(plain(CAP + 20));
        assertNull(ObjetoMC.skinnedRefusal(grant, ONE_PER_UNIT, CAP));
    }

    @Test
    void anIncompleteSkinRefusesTheWholeGrant() {
        List<ObjetoMC> grant = plain(1);
        grant.add(new ObjetoMC("armourers_workshop:skin", 1, new ObjetoMC.SkinRef("ws:/x", ""), null));
        assertEquals("object 'armourers_workshop:skin' carries an incomplete skin",
                ObjetoMC.skinnedRefusal(grant, ONE_PER_UNIT, CAP));
        List<ObjetoMC> noId = List.of(new ObjetoMC("armourers_workshop:skin", 1, new ObjetoMC.SkinRef("", "block"), null));
        assertNotNull(ObjetoMC.skinnedRefusal(noId, ONE_PER_UNIT, CAP));
    }

    @Test
    void nullEntriesAreSkipped() {
        List<ObjetoMC> grant = new ArrayList<>();
        grant.add(null);
        grant.add(skin(1));
        assertNull(ObjetoMC.skinnedRefusal(grant, ONE_PER_UNIT, CAP));
    }
}
