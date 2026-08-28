package es.boffmedia.teras.region.model;

/**
 * What a region <em>is</em>, as opposed to who owns it. Ownership lives in {@code teras_plot} and
 * exists only for regions someone actually bought; every region, owned or not, has a type.
 *
 * <p>This used to be derived from the region's name at each call site — {@code isTown()} and
 * {@code isRoad()} here, and a {@code split('__')} in the SmartRotom backend. Two codebases
 * re-deriving the same classification from a string convention is how they came to disagree: a
 * parcela is named {@code pueblo_mizu__parcela_1}, which <b>starts with {@code pueblo_}</b>, so the
 * old prefix test called every parcela a town. The name convention is still honoured — see
 * {@link #fromName} — but only as the seed for a stored value, never as the live answer.</p>
 */
public enum RegionType {
    /** A town as a whole. Draws a cartel, cannot be bought. */
    PUEBLO("pueblo"),
    /** A road segment. Routed over, cannot be bought. */
    CARRETERA("carretera"),
    /** A residential plot inside a town. The default purchasable unit. */
    PARCELA("parcela"),
    /** A player-owned shop. Purchasable like a parcela, different rules in game. */
    TIENDA("tienda"),
    /** A town's common ground: plaza, park, public building. Never enters {@code teras_plot}. */
    PUBLICO("publico"),
    /** Anything else — event arenas, admin builds, regions awaiting classification. */
    ESPECIAL("especial");

    /** Separates a town from the sub-region inside it: {@code pueblo_mizu__parcela_1}. */
    public static final String SUBREGION_SEPARATOR = "__";

    private final String key;

    RegionType(String key) {
        this.key = key;
    }

    /** The stored form. Mirrors the {@code CHECK} constraint on {@code teras_region.type}. */
    public String key() {
        return key;
    }

    public static RegionType fromKey(String key) {
        for (RegionType type : values()) {
            if (type.key.equals(key)) return type;
        }
        return null;
    }

    /** Whether this type can ever be owned, i.e. can appear in {@code teras_plot}. */
    public boolean isOwnable() {
        return this == PARCELA || this == TIENDA;
    }

    /**
     * Classifies by the legacy naming convention. This is the seed for the stored column — the v3
     * migration backfills every existing row through it, and a region created in game takes its
     * type from here unless one is set explicitly.
     *
     * <p>The sub-region test runs <b>first</b>, and that ordering is the point: everything inside a
     * town is also prefixed with the town's name, so testing {@code pueblo_} first would classify
     * {@code pueblo_mizu__parcela_1} as a town.</p>
     */
    public static RegionType fromName(String name) {
        if (name == null || name.isBlank()) return ESPECIAL;

        int separator = name.indexOf(SUBREGION_SEPARATOR);
        if (separator >= 0) {
            String tail = name.substring(separator + SUBREGION_SEPARATOR.length());
            for (RegionType type : values()) {
                if (tail.equals(type.key) || tail.startsWith(type.key + "_")) return type;
            }
            return ESPECIAL;
        }

        if (name.startsWith(PUEBLO.key + "_")) return PUEBLO;
        if (name.startsWith(CARRETERA.key + "_")) return CARRETERA;
        return ESPECIAL;
    }

    /** The {@code IN (...)} list for the CHECK constraint, in declaration order. */
    public static String sqlKeyList() {
        StringBuilder list = new StringBuilder();
        for (RegionType type : values()) {
            if (list.length() > 0) list.append(", ");
            list.append('\'').append(type.key).append('\'');
        }
        return list.toString();
    }
}
