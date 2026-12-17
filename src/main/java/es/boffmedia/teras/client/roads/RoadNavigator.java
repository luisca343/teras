package es.boffmedia.teras.client.roads;

import java.util.*;

/** Read-only Wingull Roads snapshot. Distances are authoritative link lengths, not chords. */
public final class RoadNavigator {
    public record Cell(int x, int z) {}
    /** junctionType comes from Wingull Roads; null when the server predates it. */
    public record Node(Cell cell, String label, String code, String group, String junctionType) {
        public Node(Cell cell, String label, String code, String group) { this(cell, label, code, group, null); }
    }
    /**
     * causes is the published list (Wingull Roads, RoadCauses.Shown) that holds the link's own cuts and the cuts on
     * its two ends. Null when the server predates causes: then closed alone stands for both directions.
     */
    public record Link(int a, int b, int length, boolean closed, boolean broken, int[] path, List<Cause> causes) {
        public Link(int a, int b, int length, boolean closed, boolean broken, int[] path) {
            this(a, b, length, closed, broken, path, null);
        }
    }
    /**
     * One closure. A key without '>' is an access (port) and closes the link both ways. direction is both, AB or
     * BA, where AB is travel from the link's a end to its b end, as Wingull Roads defines it.
     */
    public record Cause(String key, String id, String kind, String direction, String reason) {}
    public record MapData(String version, List<Node> nodes, List<Link> links) {}

    /** Wire names are the ones CONTRATO.md fixes for the web. */
    public enum State {
        READY("ready"), ARRIVED("arrived"), WAITING("waiting"), OFF_ROAD("offRoad"),
        CLOSED("closed"), NO_ROUTE("noRoute"), WALK("walk");
        public final String wire;
        State(String wire) { this.wire = wire; }
    }

    public enum Maneuver {
        STRAIGHT("straight"), LEFT("left"), RIGHT("right"), TURN_AROUND("turnAround"), ROUNDABOUT("roundabout"), ARRIVE("arrive");
        public final String wire;
        Maneuver(String wire) { this.wire = wire; }
    }

    /**
     * instruction, remaining and detail keep the Spanish strings that RoadPhone and the older tests read.
     * The HUD and the web read only the typed fields. exit 0 = none; distance and remaining -1 = unknown.
     */
    public record Guide(String instruction, int remaining, String detail, State state, Maneuver maneuver,
                        int exit, int distance, String road, String toward) {
        static Guide of(String instruction, int remaining, String detail, State state) {
            return new Guide(instruction, remaining, detail, state, null, 0, -1, "", "");
        }
    }

    /** Nearest point of a link. fraction is the share of the link length before that point. */
    public record Snap(int link, int segment, double px, double pz, double distance, double fraction) {}

    private record Visit(int id, int distance) {}
    private record Turn(String text, Maneuver maneuver, int exit) {}

    private final MapData map;
    private final int target;
    private final boolean point;
    private final int[] cost;
    private final Link[] next;

    public RoadNavigator(MapData base, Cell goal) {
        this(base, indexOf(base, goal), false);
    }

    private static int indexOf(MapData map, Cell goal) {
        for (int i = 0; i < map.nodes.size(); i++) if (map.nodes.get(i).cell.equals(goal)) return i;
        throw new IllegalArgumentException("Destino eliminado");
    }

    /**
     * A destination on a road rather than at a node: the nearest open, unbroken link is split at (x, z) so
     * the route ends on that point. Throws IllegalArgumentException when no open road is within two blocks.
     */
    public static RoadNavigator atPoint(MapData base, double x, double z) {
        Snap s = snap(base, x, z, true);
        if (s == null || s.distance() > 2) throw new IllegalArgumentException("Destino eliminado");
        return new RoadNavigator(split(base, s), base.nodes.size(), true);
    }

    /**
     * Whether travel along the link is refused. ab = from the a end to the b end. An access cause (no '>' in its key)
     * refuses both ways, a segment cause refuses its own direction. A link without causes is refused both ways while
     * closed. A cause without a key is taken as an access, the conservative reading.
     */
    static boolean blocked(Link e, boolean ab) {
        if (e.causes() == null) return e.closed();
        for (Cause c : e.causes()) {
            if (c.key() == null || !c.key().contains(">")) return true;
            String direction = c.direction() == null ? "both" : c.direction();
            if (direction.equals("both") || direction.equals(ab ? "AB" : "BA")) return true;
        }
        return false;
    }

    /** Refused in both directions. */
    static boolean shut(Link e) { return blocked(e, true) && blocked(e, false); }

    private RoadNavigator(MapData map, int target, boolean point) {
        this.map = map;
        this.target = target;
        this.point = point;
        int n = map.nodes.size();
        var adjacent = new ArrayList<List<Link>>();
        for (int i = 0; i < n; i++) adjacent.add(new ArrayList<>());
        for (Link e : map.links) {
            if (e.broken || e.length <= 0) continue;
            adjacent.get(e.a).add(e);
            adjacent.get(e.b).add(e);
        }
        cost = new int[n];
        Arrays.fill(cost, Integer.MAX_VALUE);
        cost[target] = 0;
        next = new Link[n];
        var queue = new PriorityQueue<>(Comparator.comparingInt(Visit::distance));
        queue.add(new Visit(target, 0));
        while (!queue.isEmpty()) {
            Visit visit = queue.remove();
            if (cost[visit.id] != visit.distance) continue;
            for (Link e : adjacent.get(visit.id)) {
                int other = e.a == visit.id ? e.b : e.a;
                // The route runs from other to visit: a to b when other is the a end.
                if (blocked(e, e.a == other)) continue;
                if ((long) visit.distance + e.length >= cost[other]) continue;
                cost[other] = visit.distance + e.length;
                next[other] = e;
                queue.add(new Visit(other, cost[other]));
            }
        }
    }

    /**
     * The open or closed link nearest to (x, z). With {@code open} only links that are neither closed nor
     * broken count. Null when the map has no road at all.
     */
    public static Snap snap(MapData map, double x, double z, boolean open) {
        Snap best = null;
        for (int li = 0; li < map.links.size(); li++) {
            Link e = map.links.get(li);
            int[] p = e.path;
            if (e.broken || (open && shut(e)) || e.length <= 0 || p == null || p.length < 4 || p.length % 2 != 0) continue;
            double total = 0, along = 0, bestDistance = Double.POSITIVE_INFINITY, bx = 0, bz = 0, bestAlong = 0;
            int segment = 0;
            for (int i = 2; i < p.length; i += 2) {
                double ax = p[i-2], az = p[i-1], dx = p[i]-ax, dz = p[i+1]-az;
                double len = Math.hypot(dx, dz);
                if (len == 0) continue;
                double f = Math.clamp(((x-ax)*dx+(z-az)*dz)/(len*len), 0, 1);
                double qx = ax + f*dx, qz = az + f*dz;
                double d = Math.hypot(x-qx, z-qz);
                if (d < bestDistance) {
                    bestDistance = d; bx = qx; bz = qz; segment = i; bestAlong = total + f*len;
                }
                total += len;
            }
            if (segment == 0 || total == 0) continue;
            if (best == null || bestDistance < best.distance()) {
                best = new Snap(li, segment, bx, bz, bestDistance, bestAlong / total);
            }
        }
        return best;
    }

    /** The map with the snapped link cut in two at the point, and that point as a new last node. */
    private static MapData split(MapData base, Snap s) {
        Link e = base.links.get(s.link());
        int[] p = e.path;
        int x = (int) Math.round(s.px()), z = (int) Math.round(s.pz());
        int a = (int) Math.round(e.length * s.fraction()), b = e.length - a;
        int[] toPoint = Arrays.copyOf(p, s.segment());
        toPoint = Arrays.copyOf(toPoint, toPoint.length + 2);
        toPoint[toPoint.length - 2] = x;
        toPoint[toPoint.length - 1] = z;
        int[] fromPoint = new int[2 + p.length - s.segment()];
        fromPoint[0] = x;
        fromPoint[1] = z;
        System.arraycopy(p, s.segment(), fromPoint, 2, p.length - s.segment());
        var nodes = new ArrayList<>(base.nodes);
        int virtual = nodes.size();
        nodes.add(new Node(new Cell(x, z), "", "", "", null));
        var links = new ArrayList<Link>();
        for (int i = 0; i < base.links.size(); i++) if (i != s.link()) links.add(base.links.get(i));
        links.add(new Link(e.a, virtual, a, false, false, toPoint, halfCauses(base, e, e.a)));
        links.add(new Link(virtual, e.b, b, false, false, fromPoint, halfCauses(base, e, e.b)));
        return new MapData(base.version, nodes, links);
    }

    /**
     * The causes that still govern one half of a split link. Segment causes keep their direction, which the halves
     * inherit unchanged (both halves keep the a-to-b orientation). An access keeps only the half on its own end.
     */
    private static List<Cause> halfCauses(MapData base, Link e, int end) {
        if (e.causes() == null) return null;
        Cell c = base.nodes.get(end).cell();
        String prefix = c.x() + "," + c.z() + "/";
        return e.causes().stream()
                .filter(k -> k.key() == null || k.key().contains(">") || k.key().startsWith(prefix))
                .toList();
    }

    private static double bearing(Link edge, int node) {
        int[] p = edge.path;
        int step = edge.a == node ? 2 : -2;
        int root = step > 0 ? 0 : p.length - 2;
        double dx = 0, dz = 0;
        for (int k = root + step; k >= 0 && k + 1 < p.length; k += step) {
            dx = p[k] - p[root];
            dz = p[k+1] - p[root+1];
            if (Math.hypot(dx, dz) >= 10) break;
        }
        return Math.atan2(dz, dx);
    }

    private static double positive(double a) { return (a + Math.PI * 2) % (Math.PI * 2); }

    private Turn turn(Link in, int node) {
        if (node == target) return new Turn("Destino", Maneuver.ARRIVE, 0);
        if (roundabout(map.nodes.get(node))) {
            double entry = bearing(in,node);
            double sweep = positive(entry - bearing(next[node],node));
            var arms = new ArrayList<Double>();
            for (var link : map.links) {
                if (link == in || (link.a != node && link.b != node)
                        || link.path == null || link.path.length < 4) continue;
                double turn = positive(entry - bearing(link,node));
                // Count physical exits, even closed ones or ones cut away from the junction. Merge coincident approaches.
                if (turn > .18 && turn < sweep - .18 && arms.stream().noneMatch(a -> Math.abs(a-turn)<.18))
                    arms.add(turn);
            }
            int exit = arms.size() + 1;
            return new Turn("Rotonda · " + exit + "ª salida", Maneuver.ROUNDABOUT, exit);
        }
        double angle = Math.IEEEremainder(bearing(next[node], node) - bearing(in, node) - Math.PI, 2 * Math.PI);
        if (Math.abs(angle) < Math.PI / 6) return new Turn("Recto", Maneuver.STRAIGHT, 0);
        if (Math.abs(angle) > 5 * Math.PI / 6) return new Turn("Cambia de sentido", Maneuver.TURN_AROUND, 0);
        return angle > 0 ? new Turn("Derecha", Maneuver.RIGHT, 0) : new Turn("Izquierda", Maneuver.LEFT, 0);
    }

    // Without junctionType an older server only told roundabouts apart by the operator's "circle" group.
    // Without either, give the direction and the destination, never an invented exit number.
    static boolean roundabout(Node n) {
        return n.junctionType == null ? "circle".equals(n.group) : "roundabout".equals(n.junctionType);
    }

    public Guide guide(double x, double z) { return guide(x,z,null); }

    public List<Cell> trace(double x, double z) {
        List<Cell> points = new ArrayList<>();
        guide(x,z,points);
        return points;
    }

    private static void append(List<Cell> points, int[] p, int i, int step) {
        for (; i >= 0 && i+1 < p.length; i+=step) {
            var c = new Cell(p[i],p[i+1]);
            if (!points.getLast().equals(c)) points.add(c);
        }
    }

    private Guide guide(double x, double z, List<Cell> points) {
        int segment = 0;
        Link best = null;
        double nearest = Double.POSITIVE_INFINITY, fraction = 0, px = 0, pz = 0;
        for (Link e : map.links) {
            int[] p = e.path;
            if (e.broken || e.length <= 0 || p == null || p.length < 4 || p.length % 2 != 0) continue;
            double total = 0, along = 0;
            for (int i = 2; i < p.length; i += 2) {
                double ax = p[i-2], az = p[i-1], dx = p[i]-ax, dz = p[i+1]-az;
                double len = Math.hypot(dx,dz);
                if (len == 0) continue;
                double f = Math.clamp(((x-ax)*dx+(z-az)*dz)/(len*len),0,1);
                double distance = Math.hypot(x-ax-f*dx,z-az-f*dz);
                if (distance < nearest || (distance == nearest && best != null && shut(best) && !shut(e))) {
                    nearest = distance;
                    px = ax + f*dx;
                    pz = az + f*dz;
                    best = e; segment = i;
                    along = total + f*len;
                }
                total += len;
            }
            if (best == e && total > 0) fraction = along / total;
        }
        if (best == null) return Guide.of("Sin carretera", -1, "", State.OFF_ROAD);
        if (nearest > 12) return Guide.of("Acércate a la vía", -1, "X " + Math.round(px) + "   Z " + Math.round(pz), State.OFF_ROAD);
        if (shut(best)) return Guide.of("Tramo cerrado", -1, "Vuelve a una vía abierta", State.CLOSED);
        int a = (int)Math.round(best.length * fraction), b = best.length - a;
        // Reaching the a end means travel b to a (BA); reaching the b end means travel a to b (AB). One-way causes
        // may refuse only one of them, so each end is costed only when its travel is open.
        long viaA = cheapest(best.a, a, !blocked(best, false));
        long viaB = cheapest(best.b, b, !blocked(best, true));
        if (viaA == Long.MAX_VALUE && viaB == Long.MAX_VALUE) return Guide.of("Sin ruta disponible", -1, "", State.NO_ROUTE);
        int via = viaA <= viaB ? best.a : best.b;
        // On a node both ends can tie. Never route back over the occupied link: that reads as a U-turn.
        if (next[via] == best) {
            long other = via == best.a ? viaB : viaA;
            if (other != Long.MAX_VALUE) via = via == best.a ? best.b : best.a;
        }
        if (cost[via] == Integer.MAX_VALUE) return Guide.of("Sin ruta disponible", -1, "", State.NO_ROUTE);
        int metres = via == best.a ? a : b;
        int remaining = metres + cost[via];
        if (remaining <= 4 && nearest <= 5) {
            // A point target ends on the road: the rest of the trip is on foot, not an arrival yet.
            if (point) return new Guide("Continúa a pie", 0, "", State.WALK, Maneuver.ARRIVE, 0, 0, "", "");
            return new Guide("Has llegado", 0, map.nodes.get(target).label, State.ARRIVED, Maneuver.ARRIVE, 0, 0, "", "");
        }
        if (points != null) {
            points.add(new Cell((int)Math.round(px),(int)Math.round(pz)));
            append(points,best.path,via == best.a ? segment-2 : segment,via == best.a ? -2 : 2);
            for (int id=via; id != target;) {
                Link e=next[id];
                boolean forward=e.a == id;
                append(points,e.path,forward ? 0 : e.path.length-2,forward ? 2 : -2);
                id=forward ? e.b : e.a;
            }
        }
        Turn turn = turn(best,via);
        int toward = via;
        if (turn.maneuver() == Maneuver.ROUNDABOUT) {
            toward = next[via].a == via ? next[via].b : next[via].a;
            metres = Math.max(0,metres-13);
        }
        String text = turn.text() + (metres == 0 ? " ahora" : " en " + metres + " m");
        return new Guide(text, remaining, "Hacia " + named(toward), State.READY, turn.maneuver(), turn.exit(),
                metres, roadCode(best, via), named(toward));
    }

    /** Metres to reach node plus its route cost, or MAX_VALUE when that travel is refused or the node has no route. */
    private long cheapest(int node, int metres, boolean allowed) {
        return allowed && cost[node] != Integer.MAX_VALUE ? (long) cost[node] + metres : Long.MAX_VALUE;
    }

    private String roadCode(Link best, int via) {
        for (int id : new int[]{via, best.a, best.b}) {
            String code = map.nodes.get(id).code();
            if (code != null && !code.isBlank()) return code;
        }
        return "";
    }

    // Hidden junctions reach players without a name. Name the next visible place on the route instead.
    private String named(int id) {
        for (int hops = 0; id != target && map.nodes.get(id).label.isBlank() && next[id] != null
                && hops < map.nodes.size(); hops++)
            id = next[id].a == id ? next[id].b : next[id].a;
        return map.nodes.get(id).label;
    }
}
