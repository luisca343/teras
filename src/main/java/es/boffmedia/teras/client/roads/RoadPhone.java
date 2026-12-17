package es.boffmedia.teras.client.roads;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import java.util.ArrayList;
import java.util.List;

/** Local SmartRotom companion. Selecting a car only moves an existing stack. */
public final class RoadPhone extends Screen {
    private final Screen phone;
    private final boolean gps;
    private int revision, page, x, w, rows;
    private boolean requested, parking;
    private String notice = "";
    private RoadNavigator.MapData shown;

    public RoadPhone(Screen phone, boolean gps) {
        super(Component.literal(gps ? "JourneyMap · GPS" : "SmartRotom · Garaje"));
        this.gps = gps;
        this.phone = phone;
    }

    private void button(String text, int left, int y, int width, Runnable action) {
        addRenderableWidget(Button.builder(Component.literal(font.plainSubstrByWidth(text, width - 9)),
            ignored -> action.run()).bounds(left, y, width, 19).build());
    }

    private static boolean car(ItemStack stack) {
        var key = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (!key.getNamespace().equals("mts")) return false;
        String id = key.getPath();
        return id.startsWith("oamp.camaro_") || id.startsWith("oamp.vwbus_") || id.startsWith("oamp.escargot_");
    }

    private void equip(int slot, ItemStack expected) {
        var player = minecraft.player;
        if (player == null || minecraft.gameMode == null || player.containerMenu != player.inventoryMenu
                || !player.containerMenu.getCarried().isEmpty()) return;
        var inv = player.getInventory();
        if (!ItemStack.matches(inv.getItem(slot), expected)) {
            notice = "Inventario actualizado. Vuelve a elegir.";
            rebuildWidgets();
            return;
        }
        int target = slot;
        if (slot >= 9) {
            target = 0;
            while (target < 9 && !inv.getItem(target).isEmpty()) target++;
            if (target == 9) {
                notice = "Deja un hueco libre en la barra rápida.";
                return;
            }
            minecraft.gameMode.handleInventoryMouseClick(player.inventoryMenu.containerId, slot, target, ClickType.SWAP, player);
        }
        inv.selected = target;
        minecraft.setScreen(null);
    }

    @Override protected void init() {
        w = Math.min(350, width - 32);
        x = (width - w) / 2;
        rows = Math.max(1, (height - 101) / 22);
        if (gps && !requested && minecraft.level != null && minecraft.level.dimension() == Level.OVERWORLD) {
            requested = true;
            RoadGps.refresh();
        }
        button("Volver", x, height - 27, 62, this::onClose);
        if (gps && RoadGps.active()) button("Detener GPS", x + w - 98, height - 27, 98, () -> {
            RoadGps.stop();
            rebuildWidgets();
        });
        if (!gps) button(parking ? "Inventario" : "Aparcados",x+w-87,height-27,87,()->{
            parking=!parking; page=0; notice=""; rebuildWidgets();
        });
        if (minecraft.player == null) return;
        shown = RoadGps.network;
        revision = RoadParking.revision;
        var cars = RoadParking.list();
        List<Integer> ids = new ArrayList<>();
        if (gps) {
            if (minecraft.level.dimension() != Level.OVERWORLD) notice = "GPS disponible en el mundo principal.";
            else if (shown != null) {
                for (int i = 0; i < shown.nodes().size(); i++) if (!shown.nodes().get(i).label().isBlank()) ids.add(i);
            }
        } else {
            if (parking) {
                for (int i=0;i<cars.size();i++) ids.add(i);
                if (ids.isEmpty()) notice="Sin ubicaciones guardadas";
                else if (notice.equals("Sin ubicaciones guardadas")) notice="";
            } else for (int slot = 0; slot < 36; slot++) if (car(minecraft.player.getInventory().getItem(slot))) ids.add(slot);
            if (!parking && ids.isEmpty()) notice = "No hay coches de prueba en tu inventario.";
        }
        int pages = Math.max(1, (ids.size() + rows - 1) / rows);
        page = Math.min(page, pages - 1);
        for (int i = page * rows; i < Math.min(ids.size(), (page+1)*rows); i++) {
            int id = ids.get(i), y = 51 + (i % rows)*22;
            if (gps) {
                var node = shown.nodes().get(id);
                var route = new RoadNavigator(shown, node.cell()).guide(minecraft.player.getX(), minecraft.player.getZ());
                String distance = route.remaining() < 0 ? route.instruction() : route.remaining() + " m";
                button(node.label() + "  " + node.code() + "   ·   " + distance, x, y, w, () -> {
                    if (shown == null || RoadGps.network != shown) { rebuildWidgets(); return; }
                    RoadGps.start(RoadGps.Target.node(node.label(), node.cell()), minecraft.player.getX(), minecraft.player.getZ());
                    minecraft.setScreen(null);
                });
            } else {
                if (parking) {
                    var car=cars.get(id);
                    boolean owned=RoadParking.owned(car.id());
                    String source=owned ? (RoadParking.live(car.id())?"En vivo":"Última") : "Local";
                    String label=source+" · "+car.model()+" · "+car.fuel()+" mB · "+(car.damage()>0?"Daño "+Math.ceil(car.damage()):"OK")
                        +" · "+Math.round(car.x())+", "+Math.round(car.z());
                    button(label,x,y,owned?w:w-52,()->{ notice=RoadParking.pin(car) ? "Marcado en JourneyMap · "+car.model() : "Mapa no disponible · "+Math.round(car.x())+", "+Math.round(car.z()); });
                    if (!owned) button("Quitar",x+w-50,y,50,()->{ RoadParking.forget(car); notice=""; rebuildWidgets(); });
                    continue;
                }
                var item = minecraft.player.getInventory().getItem(id).copy();
                var custom = item.get(DataComponents.CUSTOM_DATA);
                String info = "";
                if (custom != null) {
                    var tag = custom.copyTag();
                    info = "  ·  " + tag.getString("textLicense Plate") + "  ·  "
                        + Math.round(tag.getCompound("fuelTank").getDouble("fluidLevel")) + " mB";
                }
                button((id < 9 ? "[" + (id+1) + "]  " : "") + item.getHoverName().getString() + info, x, y, w, () -> equip(id, item));
            }
        }
        if (pages > 1) {
            int mid = x + w / 2 - 15;
            if (page > 0) button("<", mid - 24, height - 27, 22, () -> { page--; rebuildWidgets(); });
            if (page < pages - 1) button(">", mid + 2, height - 27, 22, () -> { page++; rebuildWidgets(); });
        }
    }

    @Override public void tick() {
        if ((gps && shown != RoadGps.network) || (parking && revision != RoadParking.revision)) rebuildWidgets();
    }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void onClose() { minecraft.setScreen(phone); }
    @Override public void render(GuiGraphics g, int mx, int my, float partialTick) {
        super.render(g, mx, my, partialTick);
        g.drawString(font, gps ? "JOURNEYMAP    /    GPS" : "SMARTROTOM    /    GARAJE", x, 20, 0xff75ffda);
        g.fill(x, 31, x+w, 32, 0xff75ffda);
        String hint = gps ? "Elige un destino para seguirlo en el minimapa" : parking ? (RoadParking.synced()?"Con llave IV · Local = historial de conducción":"Historial local · Pulsa para marcar en el mapa") : "Elige un coche para llevarlo a la barra rápida";
        g.drawString(font, font.plainSubstrByWidth(hint,w), x, 36, 0xffffffff);
        g.drawString(font, font.plainSubstrByWidth(gps && notice.isEmpty() ? RoadGps.status : notice, w),
            x, height - 41, 0xffffce72);
    }
}
