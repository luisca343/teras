package es.boffmedia.teras.gobierno;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import es.boffmedia.teras.Teras;
import es.boffmedia.teras.plot.PlotStore;
import es.boffmedia.teras.plot.model.PlotOwnership;
import es.boffmedia.teras.plot.model.PlotTransaction;
import es.boffmedia.teras.util.TerasConfig;
import es.boffmedia.teras.util.net.HttpText;
import net.minecraft.server.MinecraftServer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.ToLongFunction;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/**
 * Closes the town hall's auctions when their time is up, and hands the plot to the winner.
 *
 * <p>The backend owns the money and the verdict ({@code POST .../subastas/:id/settle} is idempotent);
 * this class only asks it to settle every live auction whose {@code endsAt} has passed and, when the
 * answer says {@code transfer:true}, makes {@link PlotStore} agree. One daemon thread, every
 * {@value #INTERVAL_SECONDS} s, between {@link ServerStartedEvent} and {@link ServerStoppingEvent}.
 * All network happens on that thread; the ownership write hops onto the server thread because
 * {@link PlotStore} mutations are server-thread only.</p>
 *
 * <p>On start it first re-settles auctions closed in the last {@value #RECONCILE_DAYS} days. A settled
 * auction answers again with its stored result ({@code alreadySettled}), and {@code transfer} stays true
 * only while the plot's latest history row is still that auction's, so a replay can finish a hand-over
 * the game missed (a crash between charge and owner) without undoing a later reassignment.</p>
 *
 * <p>Every {@value #PERIODIC_RECONCILE_MINUTES} minutes it also re-settles auctions closed in the last
 * {@value #PERIODIC_RECONCILE_HOURS} hours (a hand-over can fail after an officer closes early). A reconcile never
 * overwrites a plot whose latest in-game ownership change is newer than the auction's close time.</p>
 *
 * <p>Kill switch: {@code gobiernoAuctionCloser: false} in {@code config/teras/config.yml} (restart).
 * Failures are logged and retried the next minute, backing off to {@value #MAX_BACKOFF_SECONDS} s while the
 * API is unreachable; nothing here can throw into the server.</p>
 */
@EventBusSubscriber(modid = Teras.MOD_ID)
public final class AuctionCloser {

    static final int INTERVAL_SECONDS = 60;
    static final int MAX_BACKOFF_SECONDS = 300;
    static final int RECONCILE_DAYS = 7;
    /** Periodic reconcile: every 10 minutes, over auctions closed in the last 24 hours. */
    static final int PERIODIC_RECONCILE_MINUTES = 10;
    static final int PERIODIC_RECONCILE_HOURS = 24;
    private static final int PAGE_SIZE = 100;
    private static final int MAX_PAGES = 5;
    private static final long OWNER_TIMEOUT_SECONDS = 10;
    private static final String SUBASTAS = "/smartrotom/gobierno/urbanismo/subastas";

    // ---- Ports (so the cycle is testable without a server or a network) ----

    /** Blocking authenticated HTTP; each returns the body or {@code null} on any failure. */
    public interface Api {
        String get(String url);

        String post(String url, String jsonBody);

        Api LIVE = new Api() {
            @Override
            public String get(String url) {
                return HttpText.getAuthed(url);
            }

            @Override
            public String post(String url, String jsonBody) {
                return HttpText.postJsonAuthed(url, jsonBody);
            }
        };
    }

    /** The plot-ownership store, as the closer and {@code POST /plotOwner} both use it. */
    public interface PlotOwners {
        boolean available();

        PlotOwnership get(String regionName);

        /** Epoch millis of the plot's latest in-game ownership change; 0 when it has none. */
        default long lastChange(String regionName) {
            return 0L;
        }

        PlotStore.Result set(String regionName, String dimension, UUID owner,
                             PlotTransaction.Kind kind, UUID seller, long price);

        PlotOwners LIVE = new PlotOwners() {
            @Override
            public boolean available() {
                return PlotStore.isAvailable();
            }

            @Override
            public PlotOwnership get(String regionName) {
                return PlotStore.get(regionName);
            }

            @Override
            public long lastChange(String regionName) {
                return lastChangeOf(PlotStore.transactionsFor(regionName));
            }

            @Override
            public PlotStore.Result set(String regionName, String dimension, UUID owner,
                                        PlotTransaction.Kind kind, UUID seller, long price) {
                return PlotStore.setOwner(regionName, dimension, owner, null, kind, seller, price);
            }
        };
    }

    /** Newest ledger row's timestamp ({@link PlotStore#transactionsFor} lists newest first). */
    static long lastChangeOf(java.util.List<PlotTransaction> ledger) {
        long latest = 0;
        for (PlotTransaction t : ledger) {
            latest = Math.max(latest, t.createdAt());
        }
        return latest;
    }

    public enum Applied { NOT_FOUND, UNAVAILABLE, UNCHANGED, CHANGED, FAILED }

    /**
     * The one ownership write behind both {@code POST /plotOwner} and the closer. Server thread only
     * (when run against {@link PlotOwners#LIVE}). The seller recorded is the previous owner.
     */
    public static Applied applyOwner(PlotOwners plots, String regionName, UUID owner,
                                     PlotTransaction.Kind kind, long price) {
        if (!plots.available()) {
            return Applied.UNAVAILABLE;
        }
        PlotOwnership plot = plots.get(regionName);
        if (plot == null) {
            return Applied.NOT_FOUND;
        }
        if (java.util.Objects.equals(plot.owner(), owner)) {
            return Applied.UNCHANGED;
        }
        PlotStore.Result result = plots.set(regionName, plot.dimension(), owner, kind, plot.owner(), price);
        return switch (result) {
            case CHANGED -> Applied.CHANGED;
            case UNCHANGED -> Applied.UNCHANGED;
            case FAILED -> Applied.FAILED;
        };
    }

    /** Applies an owner on the server thread and reports the outcome; {@code FAILED} if it cannot. */
    public interface OwnerApplier {
        Applied apply(String regionName, UUID owner, PlotTransaction.Kind kind, long price);
    }

    // ---- Cycle ----

    /** A hand-over the backend confirmed but the game has not yet applied. */
    private record Pending(UUID owner, PlotTransaction.Kind kind, long price) {}

    /** What one settle answered. */
    record Settled(String status, UUID winner, String regionId, long amount, boolean transfer,
                   boolean alreadySettled) {}

    private final Api api;
    private final String base;
    private final OwnerApplier applier;
    private final Supplier<Instant> clock;
    private final ToLongFunction<String> lastChange;
    private final Map<String, Pending> pending = new LinkedHashMap<>();
    private Instant lastReconcile;

    AuctionCloser(Api api, String apiUrl, OwnerApplier applier, Supplier<Instant> clock,
                  ToLongFunction<String> lastChange) {
        this.lastChange = lastChange;
        this.api = api;
        this.base = apiUrl + SUBASTAS;
        this.applier = applier;
        this.clock = clock;
    }

    AuctionCloser(Api api, String apiUrl, OwnerApplier applier, Supplier<Instant> clock) {
        this(api, apiUrl, applier, clock, region -> 0L);
    }

    /**
     * Settles every live auction that is due, then retries hand-overs that failed earlier.
     *
     * @return false when the API could not be read at all (the caller backs off)
     */
    boolean tick() {
        retryPending();
        JsonArray live = list("live");
        if (live == null) {
            return false;
        }
        Instant now = clock.get();
        for (JsonElement el : live) {
            JsonObject auction = el.getAsJsonObject();
            Instant endsAt = instant(auction, "endsAt");
            if (endsAt == null || endsAt.isAfter(now)) {
                continue;
            }
            settle(auction, null);
        }
        return true;
    }

    /** Start reconcile: auctions closed in the last {@value #RECONCILE_DAYS} days. */
    boolean reconcile() {
        boolean ok = reconcile(Duration.ofDays(RECONCILE_DAYS));
        if (ok) {
            lastReconcile = clock.get();
        }
        return ok;
    }

    /**
     * Runs {@link #reconcile(Duration)} over the last 24 hours once every
     * {@value #PERIODIC_RECONCILE_MINUTES} minutes (a hand-over can fail after an officer closes early).
     * A failed read is retried on the next call.
     */
    boolean periodicReconcile() {
        Instant now = clock.get();
        if (lastReconcile != null
                && Duration.between(lastReconcile, now).toMinutes() < PERIODIC_RECONCILE_MINUTES) {
            return true;
        }
        boolean ok = reconcile(Duration.ofHours(PERIODIC_RECONCILE_HOURS));
        if (ok) {
            lastReconcile = now;
        }
        return ok;
    }

    /**
     * Re-settles auctions closed within {@code window} (idempotent on the API). A reconcile never undoes a
     * later in-game change: when the plot's latest ownership change is newer than the auction's close time
     * the owner is not applied.
     */
    boolean reconcile(Duration window) {
        JsonArray closed = list("closed");
        if (closed == null) {
            return false;
        }
        Instant since = clock.get().minus(window);
        int count = 0;
        for (JsonElement el : closed) {
            JsonObject auction = el.getAsJsonObject();
            Instant when = instant(auction, "updatedAt");
            if (when == null) {
                when = instant(auction, "endsAt");
            }
            if (when == null || when.isBefore(since)) {
                continue;
            }
            settle(auction, when);
            count++;
        }
        Teras.LOGGER.info("AuctionCloser: reconciled {} auction(s) closed in the last {} h",
                count, window.toHours());
        return true;
    }

    /** @param reconcileClosedAt close time when called from a reconcile (enables the W3 guard), else null */
    private void settle(JsonObject auction, Instant reconcileClosedAt) {
        JsonElement id = auction.get("id");
        if (id == null || !id.isJsonPrimitive()) {
            return;
        }
        String body = api.post(base + "/" + id.getAsString() + "/settle", "{}");
        Settled settled = parseSettle(body);
        if (settled == null) {
            Teras.LOGGER.warn("AuctionCloser: settle of auction {} failed or was unreadable; "
                    + "retrying next cycle", id.getAsString());
            return;
        }
        if (!settled.transfer() || settled.regionId() == null) {
            return;
        }
        if (reconcileClosedAt != null && lastChange.applyAsLong(settled.regionId()) > reconcileClosedAt.toEpochMilli()) {
            Teras.LOGGER.info("AuctionCloser: plot {} changed in-game after auction {} closed; "
                    + "reconcile leaves it alone", settled.regionId(), id.getAsString());
            return;
        }
        PlotTransaction.Kind kind = settled.winner() == null
                ? PlotTransaction.Kind.REVOKE : PlotTransaction.Kind.PURCHASE;
        long price = settled.winner() == null ? 0 : settled.amount();
        applyOrQueue(settled.regionId(), new Pending(settled.winner(), kind, price));
    }

    private void applyOrQueue(String region, Pending hand) {
        Applied result;
        try {
            result = applier.apply(region, hand.owner(), hand.kind(), hand.price());
        } catch (RuntimeException e) {
            Teras.LOGGER.warn("AuctionCloser: could not apply the owner of {}: {}", region, e.toString());
            result = Applied.FAILED;
        }
        switch (result) {
            case CHANGED -> {
                pending.remove(region);
                Teras.LOGGER.info("AuctionCloser: plot {} now belongs to {}", region,
                        hand.owner() == null ? "nobody" : hand.owner());
            }
            case UNCHANGED -> pending.remove(region);
            case NOT_FOUND -> {
                pending.remove(region);
                Teras.LOGGER.warn("AuctionCloser: {} is not a plot on this server; owner not applied", region);
            }
            case UNAVAILABLE, FAILED -> {
                pending.put(region, hand);
                Teras.LOGGER.warn("AuctionCloser: plot {} owner not applied ({}); retrying next cycle",
                        region, result);
            }
        }
    }

    private void retryPending() {
        for (Map.Entry<String, Pending> entry : Map.copyOf(pending).entrySet()) {
            applyOrQueue(entry.getKey(), entry.getValue());
        }
    }

    /** Up to {@value #MAX_PAGES} pages of the status list, or null if the first read failed. */
    private JsonArray list(String status) {
        JsonArray all = new JsonArray();
        for (int page = 1; page <= MAX_PAGES; page++) {
            String body = api.get(base + "?status=" + status + "&page=" + page + "&pageSize=" + PAGE_SIZE);
            JsonObject root = unwrap(parseObject(body), "items");
            if (root == null || !root.has("items") || !root.get("items").isJsonArray()) {
                return page == 1 ? null : all;
            }
            JsonArray items = root.getAsJsonArray("items");
            all.addAll(items);
            long total = root.has("total") && root.get("total").isJsonPrimitive()
                    ? root.get("total").getAsLong() : all.size();
            if (items.isEmpty() || all.size() >= total) {
                break;
            }
        }
        return all;
    }

    // ---- Parsing ----

    /** The settle answer {status, winnerUuid, regionId, amount, transfer, alreadySettled}; null if unreadable. */
    static Settled parseSettle(String body) {
        JsonObject root = unwrap(parseObject(body), "status");
        if (root == null) {
            return null;
        }
        try {
            if (!root.has("status") || !root.has("transfer")) {
                return null;
            }
            UUID winner = null;
            JsonElement w = root.get("winnerUuid");
            if (w != null && w.isJsonPrimitive() && !w.getAsString().isBlank()) {
                winner = UUID.fromString(w.getAsString());
            }
            JsonElement region = root.get("regionId");
            JsonElement amount = root.get("amount");
            JsonElement already = root.get("alreadySettled");
            return new Settled(
                    root.get("status").getAsString(),
                    winner,
                    region != null && region.isJsonPrimitive() ? region.getAsString() : null,
                    amount != null && amount.isJsonPrimitive() ? amount.getAsLong() : 0,
                    root.get("transfer").getAsBoolean(),
                    already != null && already.isJsonPrimitive() && already.getAsBoolean());
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** The API wraps every answer as {success,statusCode,data}; a bare object is tolerated too. */
    private static JsonObject unwrap(JsonObject root, String key) {
        if (root != null && !root.has(key) && root.has("data") && root.get("data").isJsonObject()) {
            return root.getAsJsonObject("data");
        }
        return root;
    }

    private static JsonObject parseObject(String body) {
        if (body == null || body.isBlank()) {
            return null;
        }
        try {
            JsonElement parsed = JsonParser.parseString(body);
            return parsed.isJsonObject() ? parsed.getAsJsonObject() : null;
        } catch (JsonParseException e) {
            return null;
        }
    }

    private static Instant instant(JsonObject json, String key) {
        JsonElement el = json.get(key);
        if (el == null || !el.isJsonPrimitive()) {
            return null;
        }
        String raw = el.getAsString();
        try {
            return Instant.parse(raw);
        } catch (DateTimeParseException e) {
            try {
                return OffsetDateTime.parse(raw).toInstant();
            } catch (DateTimeParseException ignored) {
                return null;
            }
        }
    }

    // ---- Lifecycle ----

    private static ScheduledExecutorService scheduler;
    private static volatile boolean running;

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        if (!TerasConfig.isGobiernoAuctionCloser()) {
            Teras.LOGGER.info("AuctionCloser: disabled (gobiernoAuctionCloser: false)");
            return;
        }
        stop();
        MinecraftServer mc = event.getServer();
        AuctionCloser closer = new AuctionCloser(Api.LIVE, TerasConfig.getApiUrl(),
                (region, owner, kind, price) -> onServerThread(mc, region, owner, kind, price),
                Instant::now, PlotOwners.LIVE::lastChange);
        ScheduledExecutorService pool = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "teras-auction-closer");
            t.setDaemon(true);
            return t;
        });
        scheduler = pool;
        running = true;
        pool.schedule(() -> cycle(pool, closer, true, 0), 0, TimeUnit.SECONDS);
        Teras.LOGGER.info("AuctionCloser: started (every {} s)", INTERVAL_SECONDS);
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        stop();
    }

    private static synchronized void stop() {
        running = false;
        if (scheduler != null) {
            scheduler.shutdownNow();
            scheduler = null;
        }
    }

    private static void cycle(ScheduledExecutorService pool, AuctionCloser closer, boolean first, int failures) {
        if (!running) {
            return;
        }
        boolean ok;
        try {
            ok = !first || closer.reconcile();
            ok = closer.tick() && ok;
            if (!first) {
                closer.periodicReconcile();
            }
        } catch (Throwable t) {
            Teras.LOGGER.error("AuctionCloser: cycle failed", t);
            ok = false;
        }
        int nextFailures = ok ? 0 : failures + 1;
        // 60 s healthy; doubling while the API is down, capped at 5 min.
        long delay = ok ? INTERVAL_SECONDS
                : Math.min(MAX_BACKOFF_SECONDS, (long) INTERVAL_SECONDS << Math.min(nextFailures, 3));
        boolean retryReconcile = first && !ok && nextFailures > 0;
        try {
            if (running && !pool.isShutdown()) {
                pool.schedule(() -> cycle(pool, closer, retryReconcile, nextFailures), delay, TimeUnit.SECONDS);
            }
        } catch (RuntimeException e) {
            // Pool shut down between the check and the schedule: the server is stopping.
        }
    }

    private static Applied onServerThread(MinecraftServer mc, String region, UUID owner,
                                          PlotTransaction.Kind kind, long price) {
        try {
            return mc.submit(() -> applyOwner(PlotOwners.LIVE, region, owner, kind, price))
                    .get(OWNER_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Applied.FAILED;
        } catch (Exception e) {
            Teras.LOGGER.warn("AuctionCloser: server thread did not apply {}: {}", region, e.toString());
            return Applied.FAILED;
        }
    }
}
