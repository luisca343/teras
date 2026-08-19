package es.boffmedia.teras.util.net;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpServer;
import es.boffmedia.teras.util.TerasConfig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * End-to-end cover for the two money writes — {@code POST /smartrotom/starbank/shop} and
 * {@code POST /smartrotom/starbank/trainerdefeat} — against a loopback server that applies the gates
 * the backend will apply <b>after</b> {@code ENFORCE_MONEY_AUTH} is turned on.
 *
 * <p>Both routes sit behind {@code GameServerTransitionalAuthGuard}, which today accepts either the
 * mod's Bearer <i>or</i> the legacy {@code body.server === MC_WORLD} tripwire. When the flag flips,
 * only the Bearer remains. The mod already sends both credentials, so nothing has to change — and
 * that "already" is exactly the kind of claim that rots silently, which is what this test exists to
 * stop. The stub therefore refuses the tripwire outright: a request that arrives with the right
 * {@code server} and no Bearer is a 401 here, as it will be in production.</p>
 *
 * <p>The {@code server} field is asserted too, and deliberately so. It is not the money credential
 * any more, but {@code MinecraftMiddleware} still 403s a non-GET without it before routing ever
 * happens, independently of the flag. Dropping it while "removing the legacy auth" would break both
 * routes just as thoroughly as dropping the header.</p>
 */
class MoneyRouteAuthEndToEndTest {

    /** Stands in for the backend's {@code MC_WORLD}; the mod sends it as {@code server}. */
    private static final String WORLD = "1ee7e5f6-8e50-4b49-9ee6-b26cc1b5f365";
    /** Stands in for the backend's {@code TERAS_API_TOKEN}. */
    private static final String TOKEN = "server-token-under-test";
    private static final String SHOP = "/smartrotom/starbank/shop";
    private static final String TRAINER_DEFEAT = "/smartrotom/starbank/trainerdefeat";
    private static final UUID PLAYER = UUID.fromString("11111111-1111-1111-1111-111111111111");

    private HttpServer server;
    private String baseUrl;

    private final AtomicReference<String> path = new AtomicReference<>();
    private final AtomicReference<String> method = new AtomicReference<>();
    private final AtomicReference<String> auth = new AtomicReference<>();
    private final AtomicReference<String> body = new AtomicReference<>();
    private final AtomicReference<Integer> status = new AtomicReference<>();
    private CountDownLatch handled;

    private String originalApiUrl;
    private String originalToken;
    private String originalId;

    @BeforeEach
    void startServer() throws IOException, ReflectiveOperationException {
        handled = new CountDownLatch(1);
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        // "/" rather than the two routes, so a mis-composed path still reaches the handler and is
        // answered 404 — the same reason DungeonRunEndToEndTest does it.
        server.createContext("/", exchange -> {
            path.set(exchange.getRequestURI().getPath());
            method.set(exchange.getRequestMethod());
            auth.set(exchange.getRequestHeaders().getFirst("Authorization"));
            try (InputStream in = exchange.getRequestBody()) {
                body.set(new String(in.readAllBytes(), StandardCharsets.UTF_8));
            }
            int code = statusFor(path.get(), auth.get(), body.get());
            status.set(code);
            exchange.sendResponseHeaders(code, -1);
            exchange.close();
            handled.countDown();
        });
        server.start();
        baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();

        originalApiUrl = TerasConfig.getApiUrl();
        originalToken = TerasConfig.getApiToken();
        originalId = TerasConfig.getId();
        configure(TOKEN);
    }

    @AfterEach
    void stopServer() throws ReflectiveOperationException {
        server.stop(0);
        set("apiUrl", originalApiUrl);
        set("apiToken", originalToken);
        set("id", originalId);
    }

    /** The backend's gates with {@code ENFORCE_MONEY_AUTH} on, in the order Nest applies them. */
    private static int statusFor(String requestPath, String authorization, String requestBody) {
        if (!SHOP.equals(requestPath) && !TRAINER_DEFEAT.equals(requestPath)) {
            return 404;
        }
        JsonObject json = JsonParser.parseString(requestBody).getAsJsonObject();
        // MinecraftMiddleware, which the flag does not touch: no top-level `server`, no route.
        if (!json.has("server") || !WORLD.equals(json.get("server").getAsString())) {
            return 403;
        }
        // GameServerTransitionalAuthGuard with the tripwire closed: the Bearer is the only credential.
        if (!("Bearer " + TOKEN).equals(authorization)) {
            return 401;
        }
        return 200;
    }

    /** Config is loaded from disk in production and has no setters; a test must reach in. */
    private static void set(String field, String value) throws ReflectiveOperationException {
        Field f = TerasConfig.class.getDeclaredField(field);
        f.setAccessible(true);
        f.set(null, value);
    }

    private void configure(String token) throws ReflectiveOperationException {
        set("apiUrl", baseUrl);
        set("apiToken", token);
        set("id", WORLD);
    }

    /** {@code defeatTrainer} posts on {@code Teras.EXECUTOR}, so the assertions must wait for it. */
    private void awaitRequest() throws InterruptedException {
        assertTrue(handled.await(10, TimeUnit.SECONDS), "no request reached the server");
    }

    private void buyOneItem() {
        SmartRotomService.shopTransaction(PLAYER, true, "Tendero", "Poke Ball", 200L, 3);
    }

    @Test
    void shopIsAcceptedOnTheBearerAloneOnceTheTripwireCloses() throws Exception {
        buyOneItem();
        awaitRequest();

        assertEquals("POST", method.get());
        assertEquals(SHOP, path.get(), "the composed path must not double the /smartrotom prefix");
        assertEquals("Bearer " + TOKEN, auth.get(), "the shop route must carry the mod's Bearer");
        assertEquals(200, status.get(), "the post-flip gates rejected the request");
    }

    @Test
    void trainerDefeatIsAcceptedOnTheBearerAloneOnceTheTripwireCloses() throws Exception {
        SmartRotomService.defeatTrainer(PLAYER, 750);
        awaitRequest();

        assertEquals("POST", method.get());
        assertEquals(TRAINER_DEFEAT, path.get());
        assertEquals("Bearer " + TOKEN, auth.get(),
                "fire-and-forget postJson still authenticates: it calls execute(..., authed=true)");
        assertEquals(200, status.get());
    }

    /**
     * The {@code server} field survives the migration. It stopped being the money credential; it did
     * not stop being what MinecraftMiddleware demands before routing.
     */
    @Test
    void bothRoutesStillSendTheServerField() throws Exception {
        buyOneItem();
        awaitRequest();
        assertEquals(WORLD, JsonParser.parseString(body.get()).getAsJsonObject()
                .get("server").getAsString(), "shop dropped the MinecraftMiddleware field");

        handled = new CountDownLatch(1);
        SmartRotomService.defeatTrainer(PLAYER, 750);
        awaitRequest();
        assertEquals(WORLD, JsonParser.parseString(body.get()).getAsJsonObject()
                .get("server").getAsString(), "trainerdefeat dropped the MinecraftMiddleware field");
    }

    /**
     * The failure this whole exercise is about: a blank {@code apiToken} sends no header at all, and
     * post-flip that is a 401 on money the player already spent in game. It must not read as success.
     */
    @Test
    void aBlankApiTokenIs401OnShop() throws Exception {
        configure("");

        buyOneItem();
        awaitRequest();

        assertNotNull(status.get());
        assertEquals(401, status.get(), "no token means no Authorization header, and the guard says no");
    }

    @Test
    void aBlankApiTokenIs401OnTrainerDefeat() throws Exception {
        configure("");

        SmartRotomService.defeatTrainer(PLAYER, 750);
        awaitRequest();

        assertEquals(401, status.get());
    }
}
