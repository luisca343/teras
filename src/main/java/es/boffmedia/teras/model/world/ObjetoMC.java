package es.boffmedia.teras.model.world;

import java.util.ArrayList;
import java.util.List;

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

    /** An Armourer's Workshop skin: its library id ({@code ws:/...} or {@code db:...}) and bare type name ({@code block}, {@code head}). */
    public record SkinRef(String id, String type) {}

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
}
