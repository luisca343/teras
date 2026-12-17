package es.boffmedia.teras.client.roads;

import es.boffmedia.teras.Teras;
import es.boffmedia.teras.karts.vehicle.RoadDrive;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import java.util.Locale;
import static es.boffmedia.teras.client.roads.RoadNavigator.*;

/**
 * The one native road HUD: a guide card top-left and a dashboard bottom-right. {@link #of} and {@link #sample}
 * are pure; {@link #render} only draws the model it is given and reads no state.
 */
@EventBusSubscriber(modid = Teras.MOD_ID, value = Dist.CLIENT)
public final class RoadHud {
    private RoadHud() {}

    /** Everything the HUD draws. guide false = no card; dashboard false = no panel. Gear: -1 R, 0 N, n Mn. */
    public record Model(boolean guide, State state, Maneuver maneuver, int exit, int distance, String road,
                        String destination, int remaining, boolean dashboard, int kmh, int gear, int limit, int travelled) {}

    private static final int CARD = 0xFFFFFEF7, VIOLET = 0xFF6134CF, NAVY = 0xFF191C39, CREAM = 0xFFFFF5DA;
    private static final int YELLOW = 0xFFFFDC49, CHIP = 0xFFBFE3FF, INK = 0xFF191C39, GREY = 0xFF6B6F86;
    private static final int WHITE = 0xFFFFFFFF, ORANGE = 0xFFFFAD55, RED = 0xFFD92B2B, SOFT = 0xFFD5E7F3;

    /** Pure: the model for the current guide (null when no route) and the car being driven (driving false on foot). */
    public static Model of(RoadNavigator.Guide guide, String destination, boolean driving, int kmh, int gear, int limit, int travelled) {
        return new Model(guide != null, guide == null ? null : guide.state(), guide == null ? null : guide.maneuver(),
                guide == null ? 0 : guide.exit(), guide == null ? -1 : guide.distance(),
                guide == null ? "" : guide.road(), destination == null ? "" : destination,
                guide == null ? -1 : guide.remaining(), driving, kmh, gear, limit, travelled);
    }

    /** Synthetic models for the acceptance scenarios. Null for an unknown name. */
    public static Model sample(String scenario) {
        return switch (scenario) {
            case "left" -> new Model(true, State.READY, Maneuver.LEFT, 0, 120, "W-34", "Villa", 1800, true, 38, 3, 40, 1234);
            case "roundabout" -> new Model(true, State.READY, Maneuver.ROUNDABOUT, 2, 27, "", "Villa", 900, true, 20, 1, 0, 300);
            case "arrive" -> new Model(true, State.ARRIVED, Maneuver.ARRIVE, 0, 0, "", "Villa", 0, true, 0, 1, 0, 0);
            case "noroute" -> new Model(true, State.NO_ROUTE, null, 0, -1, "", "Villa", -1, true, 0, 1, 0, 0);
            case "waiting" -> new Model(true, State.WAITING, null, 0, -1, "", "", -1, false, 0, 0, 0, 0);
            case "neutral" -> new Model(false, null, null, 0, -1, "", "", -1, true, 0, 0, 0, 0);
            case "reverse" -> new Model(false, null, null, 0, -1, "", "", -1, true, 5, -1, 0, 88);
            case "fast" -> new Model(true, State.READY, Maneuver.RIGHT, 0, 800, "", "Mirador", 2100, true, 214, 6, 70, 52000);
            case "walk" -> new Model(true, State.WALK, Maneuver.ARRIVE, 0, 80, "", "Villa", 80, false, 0, 0, 0, 0);
            default -> null;
        };
    }

    /** Metres as the HUD writes them: "120 m", "1,8 km". Negative means unknown. */
    public static String distanceText(int metres) {
        if (metres < 0) return "—";
        if (metres < 1000) return metres + " m";
        return String.format(Locale.ROOT, "%.1f", metres / 1000.0).replace('.', ',') + " km";
    }

    static String gearText(int gear) {
        return gear < 0 ? "R" : gear == 0 ? "N" : "M" + gear;
    }

    @SubscribeEvent
    public static void draw(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.screen != null || mc.player == null) return;
        RoadDrive car = RoadParking.current();
        Model model = of(RoadGps.active() ? RoadGps.guide() : null,
                RoadGps.active() ? RoadGps.goal().label() : "",
                car != null,
                car == null ? 0 : (int) Math.round(car.kmh()),
                car == null ? 0 : car.gear(),
                RoadParking.limit(),
                (int) Math.round(RoadParking.metres()));
        if (model.guide() || model.dashboard()) render(event.getGuiGraphics(), mc, model);
    }

    /** Draws the model only. */
    public static void render(GuiGraphics g, Minecraft mc, Model m) {
        if (m.guide()) guideCard(g, mc, m);
        if (m.dashboard()) dashboard(g, mc, m);
    }

    private static void guideCard(GuiGraphics g, Minecraft mc, Model m) {
        // Top centre: the top-left corner belongs to the Pixelmon party and its level box, the top-right to the
        // minimap, so the design's top-left placement would cover the party (seen in game, pass 83).
        String line = m.destination();
        if (m.remaining() >= 0) line = (line.isEmpty() ? "" : line + " · ") + distanceText(m.remaining());
        int chip = m.road().isBlank() ? 0 : mc.font.width(m.road()) + 4;
        // Grow with the text so the destination and its distance are never cut (seen in game, pass 83).
        boolean ready = m.state() == null || m.state() == State.READY;
        int body = Math.max(mc.font.width(ready ? maneuverText(m) : stateText(m.state())), (chip > 0 ? chip + 4 : 0) + mc.font.width(line));
        if (ready) body = Math.max(body, mc.font.width(distanceText(m.distance())) * 2);
        final int w = Math.min(Math.max(150, 38 + body + 6), g.guiWidth() - 8), h = 40, x = (g.guiWidth() - w) / 2, y = 4, tx = x + 38, room = w - 42;
        g.fill(x, y, x + w, y + h, CARD);
        g.fill(x + 4, y + 4, x + 32, y + 32, VIOLET);
        icon(g, mc, m, x + 4, y + 4);
        if (ready) {
            scaled(g, mc, distanceText(m.distance()), tx, y + 4, 2f, INK);
            text(g, mc, maneuverText(m), tx, y + 21, INK, room);
        } else {
            text(g, mc, stateText(m.state()), tx, y + 8, INK, room);
        }
        if (chip > 0) {
            g.fill(tx, y + 30, tx + chip, y + 38, CHIP);
            g.drawString(mc.font, m.road(), tx + 2, y + 31, INK, false);
        }
        int left = tx + (chip > 0 ? chip + 4 : 0);
        text(g, mc, line, left, y + 31, GREY, w - (left - x) - 4);
    }

    private static void dashboard(GuiGraphics g, Minecraft mc, Model m) {
        final int w = 110, h = 40, x = g.guiWidth() - w - 6, y = g.guiHeight() - h - 26;
        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, CREAM);
        g.fill(x, y, x + w, y + h, NAVY);
        int speedColor = m.limit() > 0 && m.kmh() > m.limit() ? ORANGE : WHITE;
        scaled(g, mc, Integer.toString(m.kmh()), x + 6, y + 4, 2f, speedColor);
        g.drawString(mc.font, "km/h", x + 6, y + 21, SOFT, false);
        g.fill(x + 52, y + 4, x + 76, y + 15, YELLOW);
        g.drawString(mc.font, gearText(m.gear()), x + 56, y + 6, INK, false);
        if (m.limit() > 0) {
            g.fill(x + 84, y + 3, x + 102, y + 21, RED);
            g.fill(x + 86, y + 5, x + 100, y + 19, WHITE);
            g.drawString(mc.font, Integer.toString(m.limit()), x + 93 - mc.font.width(Integer.toString(m.limit())) / 2, y + 9, INK, false);
        }
        g.drawString(mc.font, m.travelled() + " m", x + 52, y + 21, SOFT, false);
        // Fixed decorative separator: the same stripes at any speed, never a gauge.
        for (int i = 0; i < w; i += 8) g.fill(x + i, y + h - 4, x + i + 4, y + h - 2, YELLOW);
    }

    private static void icon(GuiGraphics g, Minecraft mc, Model m, int x, int y) {
        if (m.maneuver() == null) return;
        switch (m.maneuver()) {
            case STRAIGHT -> arrowUp(g, x, y);
            case LEFT -> arrowSide(g, x, y, false);
            case RIGHT -> arrowSide(g, x, y, true);
            case TURN_AROUND -> uTurn(g, x, y);
            case ROUNDABOUT -> ring(g, mc, x, y, m.exit());
            case ARRIVE -> flag(g, x, y);
        }
    }

    private static void arrowUp(GuiGraphics g, int x, int y) {
        for (int i = 0; i < 6; i++) g.fill(x + 13 - i, y + 4 + i, x + 15 + i, y + 5 + i, WHITE);
        g.fill(x + 12, y + 9, x + 16, y + 24, WHITE);
    }

    private static void arrowSide(GuiGraphics g, int x, int y, boolean right) {
        // Drawn for a left turn; a right turn mirrors it across the icon.
        side(g, x, y, right, 12, 12, 16, 24);
        side(g, x, y, right, 8, 11, 18, 15);
        for (int i = 0; i < 5; i++) side(g, x, y, right, 4 + i, 13 - i, 5 + i, 14 + i);
    }

    private static void side(GuiGraphics g, int x, int y, boolean mirror, int x1, int y1, int x2, int y2) {
        int a = mirror ? 28 - x2 : x1, b = mirror ? 28 - x1 : x2;
        g.fill(x + a, y + y1, x + b, y + y2, WHITE);
    }

    private static void uTurn(GuiGraphics g, int x, int y) {
        g.fill(x + 8, y + 10, x + 12, y + 24, WHITE);
        g.fill(x + 8, y + 8, x + 20, y + 12, WHITE);
        g.fill(x + 16, y + 10, x + 20, y + 20, WHITE);
        for (int i = 0; i < 5; i++) g.fill(x + 16 - i, y + 20 + i, x + 20 + i, y + 21 + i, WHITE);
    }

    private static void ring(GuiGraphics g, Minecraft mc, int x, int y, int exit) {
        g.fill(x + 5, y + 5, x + 23, y + 8, WHITE);
        g.fill(x + 5, y + 20, x + 23, y + 23, WHITE);
        g.fill(x + 5, y + 5, x + 8, y + 23, WHITE);
        g.fill(x + 20, y + 5, x + 23, y + 23, WHITE);
        String number = Integer.toString(exit);
        g.drawString(mc.font, number, x + 14 - mc.font.width(number) / 2, y + 12, WHITE, false);
    }

    private static void flag(GuiGraphics g, int x, int y) {
        g.fill(x + 7, y + 4, x + 10, y + 25, WHITE);
        g.fill(x + 10, y + 4, x + 22, y + 12, WHITE);
    }

    private static String maneuverText(Model m) {
        if (m.maneuver() == null) return "";
        return switch (m.maneuver()) {
            case STRAIGHT -> Component.translatable("teras.roads.hud.maneuver.straight").getString();
            case LEFT -> Component.translatable("teras.roads.hud.maneuver.left").getString();
            case RIGHT -> Component.translatable("teras.roads.hud.maneuver.right").getString();
            case TURN_AROUND -> Component.translatable("teras.roads.hud.maneuver.turnAround").getString();
            case ROUNDABOUT -> Component.translatable("teras.roads.hud.maneuver.roundabout", m.exit()).getString();
            case ARRIVE -> Component.translatable("teras.roads.hud.maneuver.arrive").getString();
        };
    }

    private static String stateText(State state) {
        return Component.translatable("teras.roads.hud.state." + state.wire).getString();
    }

    private static void scaled(GuiGraphics g, Minecraft mc, String s, int x, int y, float scale, int color) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(scale, scale, 1f);
        g.drawString(mc.font, s, 0, 0, color, false);
        g.pose().popPose();
    }

    private static void text(GuiGraphics g, Minecraft mc, String s, int x, int y, int color, int maxWidth) {
        if (s.isEmpty() || maxWidth <= 0) return;
        g.drawString(mc.font, mc.font.plainSubstrByWidth(s, maxWidth), x, y, color, false);
    }
}
