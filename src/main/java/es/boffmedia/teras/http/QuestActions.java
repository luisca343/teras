package es.boffmedia.teras.http;

/**
 * The decisions behind {@code POST /quests/start|stop|finish}, with no Minecraft and no CustomNPCs in
 * sight so they run in plain JUnit. {@link QuestActionRunner} gathers the {@link Facts} on the server
 * thread; this class says what to answer; {@link QuestActionHandler} is the HTTP glue.
 *
 * <h2>Response bodies</h2>
 * <pre>
 * 200  {"ok":true,"questId":12,"status":"ACTIVE"}
 * 4xx  {"ok":false,"error":"&lt;reason&gt;","message":"&lt;prose, for logs&gt;"}
 *
 * 400 bad_request | 401 unauthorized | 404 unknown_quest | 405 method_not_allowed
 * 409 already_active | cannot_accept (start), not_active (stop, finish)
 * 422 player_offline | completion_not_instant | objectives_not_met
 * 503 server_busy | quests_unavailable
 * </pre>
 * The caller branches on {@code error}, never on {@code message}. {@code status} uses the quest wire
 * shape's vocabulary ({@code QuestStatus}).
 */
final class QuestActions {
    private QuestActions() {}

    enum Action {
        START("start"),
        STOP("stop"),
        FINISH("finish");

        private final String segment;

        Action(String segment) {
            this.segment = segment;
        }

        String path() {
            return "/quests/" + segment;
        }
    }

    /** What the game says about one player and one quest, read on the server thread. */
    record Facts(boolean questExists, boolean online, boolean active, boolean canAccept,
                 String completion, boolean objectivesMet) {}

    /** A refusal. {@code null} from {@link #check} means the action may run. */
    record Refusal(int status, String error, String message) {
        String body() {
            return errorBody(error, message);
        }
    }

    /** The HTTP answer to send. */
    record Result(int status, String body) {}

    /**
     * What the game lets the routes do, in terms with no CustomNPCs in them: the seam
     * {@link #apply} calls and a unit test fakes. {@link QuestActionRunner} implements it over the
     * real player.
     *
     * <p>{@link #start} and {@link #turnIn} run the in-game paths (the cancellable
     * {@code onQuestStarted} hook; the {@code SPacketQuestCompletionCheck} turn-in with rewards,
     * the TurnedIn event, the finished entry and the next quest), so a script veto or an unmet
     * objective leaves the quest where it was. Whether they worked is read back from
     * {@link #hasActive}, never assumed.</p>
     */
    interface QuestGame {
        void start(int questId);

        void stop(int questId);

        void turnIn(int questId);

        boolean hasActive(int questId);

        boolean hasFinished(int questId);

        /** When the player last finished the quest (the finished entry's timestamp), or -1 if never. */
        long finishedAt(int questId);
    }

    /**
     * Runs an allowed action and answers from what the game says afterwards. 200 only when the effect
     * is visible: a started quest is active, a finished one is no longer active. Otherwise the
     * action did not happen and the answer is a refusal, never a 200 with an unchanged status.
     */
    static Result apply(Action action, int questId, QuestGame game) {
        switch (action) {
            case START:
                game.start(questId);
                if (!game.hasActive(questId)) {
                    // The quest script's onQuestStarted hook (or a re-check) said no.
                    return refused(new Refusal(409, "cannot_accept", "Quest cannot be accepted right now"));
                }
                break;
            case STOP:
                game.stop(questId);
                break;
            case FINISH:
                long finishedBefore = game.finishedAt(questId);
                game.turnIn(questId);
                // A quest whose next quest is itself is active again after a real turn-in: the finished
                // entry advancing is what proves the rewards went out.
                if (game.hasActive(questId) && game.finishedAt(questId) == finishedBefore) {
                    // The in-game turn-in returns early when the quest is not complete.
                    return refused(new Refusal(422, "objectives_not_met", "Not every objective is met"));
                }
                break;
            default:
                throw new IllegalArgumentException("Unhandled action " + action);
        }
        String status = statusAfter(action, game.hasActive(questId), game.hasFinished(questId));
        return new Result(200, okBody(questId, status));
    }

    private static Result refused(Refusal refusal) {
        return new Result(refusal.status(), refusal.body());
    }

    static final String COMPLETION_INSTANT = "Instant";

    /** The refusal for {@code action} given {@code facts}, or {@code null} when it is allowed. */
    static Refusal check(Action action, Facts facts) {
        if (!facts.questExists()) {
            return new Refusal(404, "unknown_quest", "Unknown quest");
        }
        if (!facts.online()) {
            // 422, the status /message and /giveitems give an offline player; the reason is what the
            // API maps to MISIONES_PLAYER_OFFLINE, so it must stay distinct from the finish refusals.
            return new Refusal(422, "player_offline", "Player not online");
        }
        switch (action) {
            case START:
                if (facts.active()) {
                    return new Refusal(409, "already_active", "Quest already active");
                }
                if (!facts.canAccept()) {
                    return new Refusal(409, "cannot_accept", "Quest cannot be accepted right now");
                }
                return null;
            case STOP:
                if (!facts.active()) {
                    return new Refusal(409, "not_active", "Quest is not active");
                }
                return null;
            case FINISH:
                // Completion type first: an Npc quest is turned in at the giver, active or not.
                if (!COMPLETION_INSTANT.equals(facts.completion())) {
                    return new Refusal(422, "completion_not_instant",
                            "Only Instant-completion quests can be finished remotely");
                }
                if (!facts.active()) {
                    return new Refusal(409, "not_active", "Quest is not active");
                }
                if (!facts.objectivesMet()) {
                    return new Refusal(422, "objectives_not_met", "Not every objective is met");
                }
                return null;
            default:
                throw new IllegalArgumentException("Unhandled action " + action);
        }
    }

    /**
     * The quest's state once the action has run, in the wire shape's words. After a stop it is
     * COMPLETED if the player had finished it before (a repeatable), else AVAILABLE: the quest was
     * taken, so it was offered, and the page refetches {@code /me} for the exact LOCKED/AVAILABLE.
     */
    static String statusAfter(Action action, boolean active, boolean finished) {
        if (active) {
            return "ACTIVE";
        }
        if (finished) {
            return "COMPLETED";
        }
        return action == Action.STOP ? "AVAILABLE" : "NOT_STARTED";
    }

    /**
     * Write routes refuse when no token is configured: unlike the read routes, which stay open for
     * the Wungill-era backend, these are new and change game state, so there is no legacy caller to
     * protect and an open door is never the right default.
     */
    static boolean isWriteAuthorized(String authHeader, String expectedToken) {
        return expectedToken != null && !expectedToken.isBlank()
                && TerasHttpServer.isTokenValid(authHeader, expectedToken);
    }

    static String okBody(int questId, String status) {
        return "{\"ok\":true,\"questId\":" + questId + ",\"status\":\"" + status + "\"}";
    }

    static String errorBody(String error, String message) {
        return "{\"ok\":false,\"error\":\"" + error + "\",\"message\":\""
                + message.replace("\\", "/").replace("\"", "'") + "\"}";
    }
}
