package es.boffmedia.teras.http;

import com.google.gson.JsonObject;
import com.sun.net.httpserver.HttpExchange;
import es.boffmedia.teras.Teras;
import es.boffmedia.teras.http.QuestActions.Action;
import es.boffmedia.teras.quests.QuestBridge;
import es.boffmedia.teras.util.TerasConfig;
import net.minecraft.server.MinecraftServer;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * {@code POST /quests/start}, {@code /quests/stop}, {@code /quests/finish}, body
 * {@code {uuid, questId}}: the SmartRotom website's "act from the phone" path (Misiones, SL9).
 *
 * <p>Registered as three exact contexts, not under {@code /quests}: that prefix belongs to the
 * read-only {@code handleQuests}, and the longest prefix wins (the {@code /pc/move} precedent).</p>
 *
 * <p>Always authenticated: unlike the read routes, a blank {@code httpToken} refuses everything
 * ({@link QuestActions#isWriteAuthorized}). The change runs on the server thread and the answer waits
 * for it ({@code handleMessage}'s hop). Response bodies and status codes are documented on
 * {@link QuestActions}.</p>
 */
final class QuestActionHandler {
    private QuestActionHandler() {}

    private static final long TIMEOUT_SECONDS = 8;

    static void handle(HttpExchange exchange, MinecraftServer mc, Action action) throws IOException {
        if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
            respond(exchange, 405, QuestActions.errorBody("method_not_allowed", "Method not allowed"));
            return;
        }
        String token = TerasConfig.getHttpToken();
        if (!QuestActions.isWriteAuthorized(exchange.getRequestHeaders().getFirst("Authorization"), token)) {
            if (token == null || token.isBlank()) {
                Teras.LOGGER.warn("Refusing {}: 'httpToken' is blank, and quest actions need one",
                        action.path());
            }
            // No detail: a caller learns nothing about what exists here.
            respond(exchange, 401, QuestActions.errorBody("unauthorized", "Unauthorized"));
            return;
        }
        if (!QuestBridge.isAvailable()) {
            respond(exchange, 503, QuestActions.errorBody("quests_unavailable",
                    "Quest system unavailable (CustomNPCs not installed)"));
            return;
        }
        try {
            JsonObject body = JsonBody.object(new String(
                    exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            UUID uuid = JsonBody.uuid(body);
            int questId = JsonBody.integer(body, "questId");
            QuestActions.Result result = TerasHttpServer.onServerThread(mc,
                    () -> QuestActionRunner.run(mc, action, uuid, questId), TIMEOUT_SECONDS);
            respond(exchange, result.status(), result.body());
        } catch (JsonBody.BadRequest e) {
            respond(exchange, 400, QuestActions.errorBody("bad_request", e.getMessage()));
        } catch (IllegalStateException e) {
            Teras.LOGGER.warn("Teras HTTP API: {}", e.getMessage());
            respond(exchange, 503, QuestActions.errorBody("server_busy", "Server busy"));
        } catch (Exception e) {
            Teras.LOGGER.error("Teras HTTP API: unhandled error on {}", exchange.getRequestURI(), e);
            respond(exchange, 500, QuestActions.errorBody("internal_error", "Internal error"));
        }
    }

    private static void respond(HttpExchange exchange, int status, String body) {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        try (OutputStream out = exchange.getResponseBody()) {
            exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
            exchange.sendResponseHeaders(status, bytes.length);
            out.write(bytes);
        } catch (IOException e) {
            Teras.LOGGER.warn("Teras HTTP API: failed writing response: {}", e.toString());
        }
    }
}
