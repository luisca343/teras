package es.boffmedia.teras.util.net;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpServer;
import es.boffmedia.teras.battle.model.TeamMember;
import es.boffmedia.teras.dex.DexStatus;
import es.boffmedia.teras.dex.api.DexScan;
import es.boffmedia.teras.util.TerasConfig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * End-to-end cover for every route the mod calls whose credential changes when the backend turns
 * {@code ENFORCE_MONEY_AUTH} on, driven through the real {@code SmartRotomService} and a real socket.
 *
 * <p>The flag closes the legacy {@code body.server === MC_WORLD} tripwire in two guards at once —
 * {@code GameServerTransitionalAuthGuard} (starbank {@code shop}, {@code trainerdefeat}) and
 * {@code GameOrUserAuthGuard} (which gates ~50 routes, of which the mod calls
 * {@code pokemon/register} and {@code achievement/battle-achievement}). Those four are the mod's
 * exposure; its other six calls — {@code dungeons/run}, {@code karts/carrera}, {@code caja/reserve},
 * {@code caja/confirm}, {@code starbank/set-balance} and the {@code starbank/balance/:uuid} GET —
 * never had a tripwire to lose. Grepping for the guard would have missed half of this: the flag is
 * what to grep for.</p>
 *
 * <p>So the stub applies the <b>post-flip</b> gates, in the order Nest does: unknown path 404,
 * {@code MinecraftMiddleware} 403 unless the body carries {@code server === MC_WORLD}, then 401
 * unless the Bearer matches {@code TERAS_API_TOKEN}. The tripwire is refused outright — a request
 * with the right {@code server} and no Bearer is a 401 here, as it will be in production.</p>
 *
 * <p>The {@code server} field is asserted alongside the header, deliberately. It stopped being the
 * money credential; it did not stop being what MinecraftMiddleware demands before routing happens,
 * flag or no flag. Dropping it while "removing the legacy auth" would break these routes just as
 * thoroughly as dropping the header.</p>
 */
class EnforceMoneyAuthRoutesEndToEndTest {

    /** Stands in for the backend's {@code MC_WORLD}; the mod sends it as {@code server}. */
    private static final String WORLD = "1ee7e5f6-8e50-4b49-9ee6-b26cc1b5f365";
    /** Stands in for the backend's {@code TERAS_API_TOKEN}. */
    private static final String TOKEN = "server-token-under-test";
    private static final UUID PLAYER = UUID.fromString("11111111-1111-1111-1111-111111111111");

    private static final String SHOP = "/smartrotom/starbank/shop/settle";
    private static final String TRAINER_DEFEAT = "/smartrotom/starbank/trainerdefeat";
    private static final String POKEDEX = "/smartrotom/pokemon/register";
    private static final String BATTLE_ACHIEVEMENT = "/smartrotom/achievement/battle-achievement";

    /** The four calls, each paired with the path it must land on. */
    private static Stream<Arguments> flagSensitiveRoutes() {
        return Stream.of(
                Arguments.of(SHOP, (Runnable) () -> SmartRotomService.settleShop(UUID.randomUUID(),
                        PLAYER, true, "Tendero", "Poke Ball", 200L, 3)),
                Arguments.of(TRAINER_DEFEAT, (Runnable) () -> SmartRotomService.defeatTrainer(PLAYER, 750)),
                Arguments.of(POKEDEX, (Runnable) () -> SmartRotomService.registerPokedex(
                        PLAYER, DexScan.of(25, "Pikachu", null, null), DexStatus.CAUGHT)),
                Arguments.of(BATTLE_ACHIEVEMENT, (Runnable) () -> SmartRotomService.saveBattle(battleReport())));
    }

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
        // "/" rather than the four routes, so a mis-composed path still reaches the handler and is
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
        if (!List.of(SHOP, TRAINER_DEFEAT, POKEDEX, BATTLE_ACHIEVEMENT).contains(requestPath)) {
            return 404;
        }
        JsonObject json = JsonParser.parseString(requestBody).getAsJsonObject();
        // MinecraftMiddleware, which the flag does not touch: no top-level `server`, no route.
        if (!json.has("server") || !WORLD.equals(json.get("server").getAsString())) {
            return 403;
        }
        // The tripwire is closed: the mod's Bearer is the only credential left on these routes.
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

    /** Three of the four post on {@code Teras.EXECUTOR}, so the assertions must wait for them. */
    private void awaitRequest() throws InterruptedException {
        assertTrue(handled.await(10, TimeUnit.SECONDS), "no request reached the server");
    }

    private static SmartRotomService.BattleReport battleReport() {
        TeamMember pikachu = new TeamMember(25, "Jolly", "Pikachu", "none", "none", "Chispa", 50,
                "Light Ball", "Static", List.of("Thunderbolt"), List.of(31, 31, 31, 31, 31, 31),
                List.of(0, 252, 0, 4, 0, 252), List.of(110, 120, 70, 100, 80, 160));
        return new SmartRotomService.BattleReport(PLAYER.toString(), "primera-victoria", true,
                "Ana", "Beto", List.of(pikachu), List.of(pikachu), "replay-1");
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("flagSensitiveRoutes")
    void isAcceptedOnTheBearerAloneOnceTheTripwireCloses(String route, Runnable call) throws Exception {
        call.run();
        awaitRequest();

        assertEquals("POST", method.get());
        assertEquals(route, path.get(), "the composed path must not double the /smartrotom prefix");
        assertEquals("Bearer " + TOKEN, auth.get(), route + " must carry the mod's Bearer");
        assertEquals(WORLD, JsonParser.parseString(body.get()).getAsJsonObject().get("server").getAsString(),
                route + " dropped the field MinecraftMiddleware demands");
        assertEquals(200, status.get(), "the post-flip gates rejected the request");
    }

    /**
     * The failure this whole exercise is about: a blank {@code apiToken} sends no header at all, so
     * post-flip these are 401s on rewards the player has already earned in game. Today the tripwire
     * hides it, which is why the mod now says so in the log rather than waiting to be told.
     */
    @ParameterizedTest(name = "{0}")
    @MethodSource("flagSensitiveRoutes")
    void aBlankApiTokenIsRejected(String route, Runnable call) throws Exception {
        configure("");

        call.run();
        awaitRequest();

        assertEquals(route, path.get());
        assertEquals(401, status.get(), "no token means no Authorization header, and the guard says no");
    }
}
