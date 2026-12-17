package es.boffmedia.teras.client.roads;

import es.boffmedia.teras.Teras;
import java.util.function.BiConsumer;

/** Single optional Wingull Roads transport for the GPS and MCEF. Call on the game thread. */
public final class RoadNetwork {
    private RoadNetwork() {}

    public interface Failure { void accept(int status, String message); }

    public static void request(String edit, java.util.function.Consumer<String> success, Failure failureHandler) {
        BiConsumer<String,String> callback = (raw,error) -> {
            if (error == null) success.accept(raw);
            else failureHandler.accept(409,error);
        };
        try {
            Class.forName("es.boffmedia.wingullroads.RoadBridge")
                    .getMethod("request", String.class, BiConsumer.class)
                    .invoke(null, edit, callback);
        } catch (ClassNotFoundException | NoSuchMethodException absent) {
            failureHandler.accept(503, "Se necesita Wingull Roads compatible");
        } catch (ReflectiveOperationException | LinkageError failure) {
            Teras.LOGGER.warn("Road map unavailable", failure);
            failureHandler.accept(500, "Red de carreteras no disponible");
        }
    }
}
