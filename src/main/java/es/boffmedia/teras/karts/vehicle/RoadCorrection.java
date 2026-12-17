package es.boffmedia.teras.karts.vehicle;

/** Scale only the horizontal reconciliation vector. The unapplied error remains in IV. */
public final class RoadCorrection {
    private RoadCorrection() {}

    // About 45% of a 29 km/h tick. Small corrections remain bit-for-bit unchanged.
    public static final double MAX_STEP = .18;

    public static double scale(double x, double z) {
        double length = Math.hypot(x, z);
        return length > MAX_STEP ? MAX_STEP / length : 1;
    }
}
