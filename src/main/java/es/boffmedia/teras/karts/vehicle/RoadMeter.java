package es.boffmedia.teras.karts.vehicle;

/** Horizontal speed in game time. One block is one metre, 20 ticks one second. */
public final class RoadMeter {
    private double x, z, metres, peak;
    private int lastTick;
    private boolean started;

    public double sample(double x, double z, int tick) {
        double distance = Math.hypot(x - this.x, z - this.z);
        int elapsed = tick - lastTick;
        this.x = x;
        this.z = z;
        lastTick = tick;
        if (!started || elapsed <= 0 || elapsed > 20 || distance > elapsed * 6.0) {
            started = true;
            return 0;
        }
        double speed = distance * 72 / elapsed;
        metres += distance;
        peak = Math.max(peak, speed);
        return speed;
    }

    /** Integrate IV horizontal motion once per physics tick, excluding position reconciliation. */
    public void motion(double kmh) {
        if (!Double.isFinite(kmh) || kmh < 0) return;
        metres += kmh / 72;
        peak = Math.max(peak, kmh);
    }

    public static double steering(double configured, double kmh) {
        // Preserve parking manoeuvres and the player's configured centring rate.
        double blend = Math.clamp((kmh - 10) / 25, 0, 1);
        return configured * (1 - .45 * blend);
    }

    public double metres() { return metres; }
    public double peak() { return peak; }
}
