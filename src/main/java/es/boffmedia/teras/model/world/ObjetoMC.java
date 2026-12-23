package es.boffmedia.teras.model.world;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

/**
 * One entry in a darCaja grant. Port of the 1.16.5 {@code model.world.ObjetoMC}.
 *
 * <p>The component names are the JSON keys SmartRotom sends, and Gson binds them by name — renaming
 * either one breaks deserialization silently rather than at compile time.</p>
 *
 * <p>{@code skin} and {@code name} are optional and absent (null) for every plain item. A non-null
 * {@code skin} means {@code id} is only the carrier item (Armourer's Workshop's skin item) and the
 * stack must be stamped with that skin; {@code name} is a display name for the stack. Any skin type
 * rides here (furniture, wardrobe), nothing in this record is source specific.</p>
 */
public record ObjetoMC(String id, int cantidad, SkinRef skin, String name) {

    /**
     * An Armourer's Workshop skin: its library id ({@code ws:/...} or {@code db:...}) and bare type name
     * ({@code block}, {@code head}). A skin the payload named but left incomplete is kept with blank
     * fields, so the object fails as a whole instead of travelling as a blank carrier.
     */
    public record SkinRef(String id, String type) {
        /** Both the id and the type are present: the only skin that may be delivered. */
        public boolean complete() {
            return id != null && !id.isBlank() && type != null && !type.isBlank();
        }
    }

    /** A plain item with no skin and no name; the shape every pre-skin caller and source uses. */
    public ObjetoMC(String id, int cantidad) {
        this(id, cantidad, null, null);
    }

    /**
     * Splits {@code count} (at least one) into stacks no larger than {@code maxStack}: 130 at 64 gives
     * 64, 64, 2. A non-positive {@code maxStack} is read as 1.
     */
    public static List<Integer> splitCounts(int count, int maxStack) {
        int max = Math.max(1, maxStack);
        int left = Math.max(1, count);
        List<Integer> parts = new ArrayList<>();
        while (left > 0) {
            int n = Math.min(left, max);
            parts.add(n);
            left -= n;
        }
        return parts;
    }

    /**
     * Why a grant must not be delivered at all, or null when it may: a skin object with an incomplete
     * skin (it would arrive as a blank carrier), or a skin object whose stacks would land past
     * {@code cap} and be truncated (a partial delivery the Caja would then confirm). Plain items past
     * the cap keep the old truncation. {@code stacksOf} is how many stacks an object becomes.
     */
    public static String skinnedRefusal(List<ObjetoMC> objetos, ToIntFunction<ObjetoMC> stacksOf, int cap) {
        int total = 0;
        for (ObjetoMC objeto : objetos) {
            if (objeto == null) {
                continue;
            }
            if (objeto.skin() != null && !objeto.skin().complete()) {
                return "object '" + objeto.id() + "' carries an incomplete skin";
            }
            total += stacksOf.applyAsInt(objeto);
            if (objeto.skin() != null && total > cap) {
                return "skin '" + objeto.skin().id() + "' would fall past the " + cap + "-stack cap";
            }
        }
        return null;
    }
}
