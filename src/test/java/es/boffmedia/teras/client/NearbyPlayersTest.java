package es.boffmedia.teras.client;

import es.boffmedia.teras.client.NearbyPlayers.Entry;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class NearbyPlayersTest {
    @Test
    void sortsNearestFirstAndDropsOutOfRadius() {
        List<Entry> out = NearbyPlayers.select(List.of(new Entry("far", 40), new Entry("b", 20), new Entry("a", 3.4)));
        assertEquals(List.of("a", "b"), out.stream().map(Entry::name).toList());
    }

    @Test
    void capsAtEight() {
        List<Entry> many = new ArrayList<>();
        for (int i = 0; i < 12; i++) many.add(new Entry("p" + i, 30 - i));
        List<Entry> out = NearbyPlayers.select(many);
        assertEquals(8, out.size());
        assertEquals("p11", out.get(0).name());
    }

    @Test
    void jsonRoundsDistanceAndHasOnlyNameAndDistance() {
        assertEquals("[{\"name\":\"Ana\",\"distance\":6}]", NearbyPlayers.toJson(List.of(new Entry("Ana", 5.6))));
    }
}
