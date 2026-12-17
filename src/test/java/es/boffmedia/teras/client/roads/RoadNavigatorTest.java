package es.boffmedia.teras.client.roads;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static es.boffmedia.teras.client.roads.RoadNavigator.*;

class RoadNavigatorTest {
    private final Cell a = new Cell(0,0), b = new Cell(100,0), c = new Cell(100,50);
    private MapData map(boolean closed) {
        return new MapData("v1",List.of(new Node(a,"A","",""),new Node(b,"B","",""),new Node(c,"C","","")),
            List.of(new Link(0,1,100,false,false,new int[]{0,0,50,0,100,0}),
                    new Link(1,2,50,closed,false,new int[]{100,0,100,50}),
                    new Link(1,2,150,false,false,new int[]{100,0,150,0,150,50,100,50})));
    }
    @Test void announcesCircleOnEitherApproach() {
        var network = new MapData("v2", List.of(new Node(a,"A","",""), new Node(b,"B","","circle"),
            new Node(c,"C","","")), map(false).links());
        assertEquals("Rotonda · 1ª salida en 62 m", new RoadNavigator(network,c).guide(25,2).instruction());
        assertEquals("Rotonda · 2ª salida en 27 m", new RoadNavigator(network,a).guide(100,40).instruction());
    }
    @Test void turnsWithTheRoadAndReverses() {
        Guide forward = new RoadNavigator(map(false),c).guide(25,2);
        assertEquals(125,forward.remaining());
        assertEquals("Derecha en 75 m",forward.instruction());
        Guide reverse = new RoadNavigator(map(false),a).guide(100,40);
        assertEquals(140,reverse.remaining());
        assertEquals("Izquierda en 40 m",reverse.instruction());
    }
    @Test void detoursAndSnapsToParallelRoad() {
        var route = new RoadNavigator(map(true),c);
        assertEquals(225,route.guide(25,2).remaining());
        assertEquals(75,route.guide(150,25).remaining());
        assertEquals("Tramo cerrado",route.guide(100,25).instruction());
        assertEquals(0,route.guide(100,50).remaining());
        assertEquals(-1,route.guide(800,800).remaining());
        assertThrows(IllegalArgumentException.class, () -> new RoadNavigator(map(false),new Cell(1,3)));
    }
}
