package es.boffmedia.teras.karts.vehicle;

import java.util.Map;

/** Stock builds for road tests. Model keys are stable, not localized display names. */
public final class RoadFleet {
    private RoadFleet() {}

    private static final KartSpec WHEEL = new KartSpec("oamp", "wheelsport", "_twist_golden");
    private static final KartSpec VINTAGE = new KartSpec("oamp", "vintageseat", "_beige");
    private static final KartSpec SPORT = new KartSpec("oamp", "sportseat", "_red");

    public static final Map<String, KartLoadout> PRESETS = Map.of(
            "escargot", build("escargot", "_lightyellow", "engineescargoti6", VINTAGE, 4),
            "hippo", build("vwbus", "_blue", "enginevwbus", VINTAGE, 6),
            "camaro", build("camaro", "_red", "enginecamarov8", SPORT, 4));

    private static KartLoadout build(String model, String color, String motor, KartSpec seat, int seats) {
        KartLoadout result = KartLoadout.of(new KartSpec("oamp", model, color))
                .withPart(4, KartSpec.of("oamp", motor));
        for (int i = 0; i < 4; i++) result = result.withPart(i, WHEEL);
        for (int i = 0; i < seats; i++) result = result.withPart(5 + i, seat);
        return result;
    }

    /** Other slots may be filled automatically by the installed content pack. */
    public static boolean matches(KartLoadout preset, KartLoadout actual) {
        return preset.model().equals(actual.model())
                && actual.parts().entrySet().containsAll(preset.parts().entrySet());
    }
}
