package es.boffmedia.teras.economy;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpServer;
import es.boffmedia.teras.util.TerasConfig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import es.boffmedia.teras.util.net.SmartRotomService;

import static org.junit.jupiter.api.Assertions.*;

/** The real FIFO writer and HTTP client, pointed only at a per-test loopback ledger. */
class ShopSyncTest {
    private final UUID player = UUID.randomUUID();
    private final List<String> requests = new CopyOnWriteArrayList<>();
    private final List<Runnable> restore = new ArrayList<>();
    private HttpServer server;
    private volatile int shopStatus = 200;
    private final UUID key = UUID.randomUUID();
    private volatile String response = "";

    private void configure(String fieldName, String value) throws ReflectiveOperationException {
        Field field = TerasConfig.class.getDeclaredField(fieldName);
        field.setAccessible(true);
        Object previous = field.get(null);
        field.set(null, value);
        restore.add(() -> {
            try {
                field.set(null, previous);
            } catch (IllegalAccessException e) {
                throw new AssertionError(e);
            }
        });
    }

    @BeforeEach
    void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/smartrotom/starbank/", exchange -> {
            try (exchange) {
                String path = exchange.getRequestURI().getPath();
                JsonObject json = JsonParser.parseString(new String(exchange.getRequestBody().readAllBytes(),
                        StandardCharsets.UTF_8)).getAsJsonObject();
                if (!player.toString().equals(json.get("uuid").getAsString())) {
                    requests.add("wrong player");
                    exchange.sendResponseHeaders(400, -1);
                } else if (path.endsWith("/shop/settle")) {
                    requests.add(json.get("operationId").getAsString() + " " + json.get("operation").getAsString()
                            + " " + json.get("unitPrice").getAsLong() + "x" + json.get("count").getAsInt());
                    byte[] data = response.getBytes(StandardCharsets.UTF_8);
                    exchange.sendResponseHeaders(shopStatus, data.length);
                    exchange.getResponseBody().write(data);
                } else if (path.endsWith("/set-balance")) {
                    requests.add("SET " + json.get("balance").getAsLong());
                    exchange.sendResponseHeaders(200, -1);
                } else {
                    requests.add("unexpected path");
                    exchange.sendResponseHeaders(404, -1);
                }
            }
        });
        server.start();
        configure("apiUrl", "http://127.0.0.1:" + server.getAddress().getPort());
        configure("apiToken", "shop-test");
        configure("id", UUID.randomUUID().toString());
        EconomyStore.accept(player, new BigDecimal("10000"));
    }

    private void drain() throws InterruptedException {
        var done = new CountDownLatch(1);
        EconomyStore.runOrdered(done::countDown);
        assertTrue(done.await(10, TimeUnit.SECONDS));
    }

    @AfterEach
    void stop() throws Exception {
        try {
            drain();
        } finally {
            EconomyStore.unload(player);
            server.stop(0);
            restore.forEach(Runnable::run);
        }
    }

    private SmartRotomService.ShopReceipt send() {
        return SmartRotomService.settleShop(key, player, true, "Tienda", "Ultra Ball", 1200, 2);
    }

    private String accepted() {
        return "{\"operationId\":\"" + key + "\",\"decision\":\"accepted\",\"transactionId\":7,\"balance\":7600}";
    }

    @Test
    void retriesUseSameIdentityAndEnvelopeMustMatch() {
        shopStatus = 503;
        assertNull(send());
        shopStatus = 200;
        response = "{\"success\":true,\"data\":" + accepted() + "}";
        assertEquals(new SmartRotomService.ShopReceipt(true, BigDecimal.valueOf(7600)), send());
        assertEquals(List.of(key + " COMPRA 1200x2", key + " COMPRA 1200x2"), requests);
    }

    @Test
    void onlyExplicitRefusalReleasesEscrow() {
        response = "{\"operationId\":\"" + key + "\",\"decision\":\"rejected\",\"transactionId\":null,\"balance\":10000}";
        assertEquals(new SmartRotomService.ShopReceipt(false, BigDecimal.valueOf(10000)), send());
    }

    @Test
    void invalidOrForeignReceiptsNeverReleaseAnItem() {
        for (String invalid : List.of("", "{}", "7600", "error", accepted().replace(key.toString(), "other"),
                accepted().replace("accepted", "pending"), accepted().replace(":7,", ":null,"),
                accepted().replace("7600", "-1"), accepted().replace("7600", "7.5"),
                "{\"success\":false,\"data\":" + accepted() + "}")) {
            response = invalid;
            assertNull(send(), invalid);
        }
    }

    @Test
    void accountCannotSpendOrOverwriteDuringAnOrder() {
        assertTrue(EconomyStore.lockShop(player, key, false));
        assertFalse(EconomyStore.has(player, BigDecimal.ONE));
        assertFalse(EconomyStore.withdraw(player, BigDecimal.ONE));
        assertFalse(EconomyStore.deposit(player, BigDecimal.ONE));
        assertFalse(EconomyStore.mirrorDeposit(player, BigDecimal.ONE));
        assertFalse(EconomyStore.set(player, BigDecimal.ONE));
        EconomyStore.requestSync(player, "blocked");
        assertTrue(requests.isEmpty());
    }

    @Test
    void onlyCurrentReceiptUnlocks() {
        assertTrue(EconomyStore.lockShop(player, key, false));
        assertFalse(EconomyStore.lockShop(player, key, false));
        assertFalse(EconomyStore.lockShop(player, UUID.randomUUID(), true));
        assertFalse(EconomyStore.finishShop(player, new EconomyStore.ShopAttempt(UUID.randomUUID()), BigDecimal.ZERO));
        var attempt = EconomyStore.shopAttempt(player);
        assertFalse(EconomyStore.finishShop(player, attempt, null));
        assertTrue(EconomyStore.finishShop(player, attempt, BigDecimal.valueOf(7600)));
        assertFalse(EconomyStore.finishShop(player, attempt, BigDecimal.ZERO));
        assertEquals(BigDecimal.valueOf(7600), EconomyStore.get(player));
    }

    @Test
    void recoverBeforeLoadingAndIgnoreStaleReceiptAfterLogout() {
        EconomyStore.unload(player);
        assertFalse(EconomyStore.lockShop(player, key, false));
        assertTrue(EconomyStore.lockShop(player, key, true));
        var attempt = EconomyStore.shopAttempt(player);
        EconomyStore.unload(player);
        assertFalse(EconomyStore.finishShop(player, attempt, BigDecimal.TEN));
        assertFalse(EconomyStore.isLoaded(player));
    }

    @Test
    void aPushDoesNotReleaseTheLock() {
        assertTrue(EconomyStore.lockShop(player, key, false));
        var stale = EconomyStore.shopAttempt(player);
        EconomyStore.accept(player, BigDecimal.ONE);
        assertFalse(EconomyStore.finishShop(player, stale, BigDecimal.TEN));
        assertEquals(BigDecimal.ONE, EconomyStore.get(player));
        assertFalse(EconomyStore.isLoaded(player));
        assertFalse(EconomyStore.withdraw(player, BigDecimal.ONE));
    }

    @Test
    void queuedBalanceSetDoesNotIncludeTheNextDebitTwice() throws Exception {
        var gate = new CountDownLatch(1);
        EconomyStore.runOrdered(() -> {
            try { gate.await(3, TimeUnit.SECONDS); }
            catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); }
        });
        try {
            assertTrue(EconomyStore.deposit(player, BigDecimal.TEN));
            assertTrue(EconomyStore.lockShop(player, key, false));
            EconomyStore.accept(player, BigDecimal.valueOf(7610));
        } finally {
            gate.countDown();
        }
        drain();
        assertEquals(List.of("SET 10010"), requests);
    }
}
