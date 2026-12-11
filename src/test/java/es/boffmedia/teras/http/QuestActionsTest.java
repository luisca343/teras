package es.boffmedia.teras.http;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import es.boffmedia.teras.http.QuestActions.Action;
import es.boffmedia.teras.http.QuestActions.Facts;
import es.boffmedia.teras.http.QuestActions.Refusal;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The quest action routes' decisions and bodies. CustomNPCs and the HTTP server cannot be stood up in
 * plain JUnit, so the verdicts live in {@link QuestActions} and are tested here; {@link
 * QuestActionRunner} (reads the facts, calls IPlayer) and {@link QuestActionHandler} (HTTP glue) are
 * thin and covered only by the real request the slice ends with.
 */
class QuestActionsTest {

    private static Facts facts(boolean online, boolean active, boolean canAccept,
                               String completion, boolean objectivesMet) {
        return new Facts(true, online, active, canAccept, completion, objectivesMet);
    }

    private static void assertRefused(Refusal refusal, int status, String error) {
        assertNotNull(refusal, "expected a refusal");
        assertEquals(status, refusal.status());
        assertEquals(error, refusal.error());
    }

    // ---- B-88: the bearer ----

    @Test
    void missingBearerIsRefused() {
        assertFalse(QuestActions.isWriteAuthorized(null, "s3cret"));
        assertFalse(QuestActions.isWriteAuthorized("", "s3cret"));
        assertFalse(QuestActions.isWriteAuthorized("Bearer wrong", "s3cret"));
        assertTrue(QuestActions.isWriteAuthorized("Bearer s3cret", "s3cret"));
    }

    @Test
    void blankTokenRefusesEvenWhenTheHeaderIsPresent() {
        // The read routes are fail-open on a blank token; these writes are not.
        assertFalse(QuestActions.isWriteAuthorized(null, ""));
        assertFalse(QuestActions.isWriteAuthorized("Bearer ", ""));
        assertFalse(QuestActions.isWriteAuthorized("Bearer anything", "   "));
        assertFalse(QuestActions.isWriteAuthorized("Bearer anything", null));
    }

    // ---- offline and unknown ----

    @Test
    void offlinePlayerIsPlayerOffline422ForEveryAction() {
        for (Action action : Action.values()) {
            assertRefused(QuestActions.check(action, facts(false, false, true, "Instant", true)),
                    422, "player_offline");
        }
    }

    @Test
    void offlineIsDistinguishableFromTheFinishRefusals() {
        Refusal offline = QuestActions.check(Action.FINISH, facts(false, false, false, "Npc", false));
        Refusal npc = QuestActions.check(Action.FINISH, facts(true, true, false, "Npc", false));
        assertEquals(422, offline.status());
        assertEquals(422, npc.status());
        assertFalse(offline.error().equals(npc.error()));
    }

    @Test
    void unknownQuestIs404BeforeAnythingElse() {
        Facts unknown = new Facts(false, false, false, false, null, false);
        for (Action action : Action.values()) {
            assertRefused(QuestActions.check(action, unknown), 404, "unknown_quest");
        }
    }

    // ---- B-89: start ----

    @Test
    void startRunsWhenTheQuestCanBeAccepted() {
        assertNull(QuestActions.check(Action.START, facts(true, false, true, "Npc", false)));
    }

    @Test
    void startRefusesWith409WhenCanQuestBeAcceptedIsFalse() {
        assertRefused(QuestActions.check(Action.START, facts(true, false, false, "Npc", false)),
                409, "cannot_accept");
    }

    @Test
    void startRefusesAnAlreadyActiveQuest() {
        assertRefused(QuestActions.check(Action.START, facts(true, true, true, "Npc", false)),
                409, "already_active");
    }

    // ---- stop ----

    @Test
    void stopOnlyForAnActiveQuest() {
        assertNull(QuestActions.check(Action.STOP, facts(true, true, false, "Npc", false)));
        assertRefused(QuestActions.check(Action.STOP, facts(true, false, true, "Npc", false)),
                409, "not_active");
    }

    // ---- B-90: finish ----

    @Test
    void finishOnAnNpcQuestIs422EvenWithObjectivesMet() {
        assertRefused(QuestActions.check(Action.FINISH, facts(true, true, false, "Npc", true)),
                422, "completion_not_instant");
    }

    @Test
    void finishWithUnknownCompletionIsRefused() {
        assertRefused(QuestActions.check(Action.FINISH, facts(true, true, false, null, true)),
                422, "completion_not_instant");
    }

    @Test
    void finishAnInstantQuestWithObjectivesMetIsAllowed() {
        assertNull(QuestActions.check(Action.FINISH, facts(true, true, false, "Instant", true)));
    }

    @Test
    void finishAnInstantQuestWithObjectivesPendingIs422() {
        assertRefused(QuestActions.check(Action.FINISH, facts(true, true, false, "Instant", false)),
                422, "objectives_not_met");
    }

    @Test
    void finishAnInstantQuestThatIsNotActiveIs409() {
        assertRefused(QuestActions.check(Action.FINISH, facts(true, false, true, "Instant", false)),
                409, "not_active");
    }

    // ---- bodies and status ----

    @Test
    void okBodyCarriesQuestIdAndStatus() {
        JsonObject json = JsonParser.parseString(QuestActions.okBody(12, "ACTIVE")).getAsJsonObject();
        assertTrue(json.get("ok").getAsBoolean());
        assertEquals(12, json.get("questId").getAsInt());
        assertEquals("ACTIVE", json.get("status").getAsString());
    }

    @Test
    void errorBodyIsValidJsonWithAMachineReadableError() {
        Refusal refusal = QuestActions.check(Action.START, facts(false, false, true, null, false));
        JsonObject json = JsonParser.parseString(refusal.body()).getAsJsonObject();
        assertFalse(json.get("ok").getAsBoolean());
        assertEquals("player_offline", json.get("error").getAsString());
        assertTrue(json.has("message"));
    }

    @Test
    void errorBodyEscapesQuotesInTheMessage() {
        JsonObject json = JsonParser.parseString(
                QuestActions.errorBody("bad_request", "bad \"x\" \\ y")).getAsJsonObject();
        assertEquals("bad_request", json.get("error").getAsString());
    }

    @Test
    void statusAfterUsesTheWireVocabulary() {
        assertEquals("ACTIVE", QuestActions.statusAfter(Action.START, true, false));
        assertEquals("AVAILABLE", QuestActions.statusAfter(Action.STOP, false, false));
        assertEquals("COMPLETED", QuestActions.statusAfter(Action.FINISH, false, true));
        assertEquals("COMPLETED", QuestActions.statusAfter(Action.STOP, false, true));
        assertEquals("ACTIVE", QuestActions.statusAfter(Action.FINISH, true, true));
    }

    @Test
    void routesAreTheThreeExactPaths() {
        assertEquals("/quests/start", Action.START.path());
        assertEquals("/quests/stop", Action.STOP.path());
        assertEquals("/quests/finish", Action.FINISH.path());
    }

    // ---- apply: 200 only when the effect is visible ----

    /** A game whose start/turn-in do what the flags say, so the answer rule can be exercised. */
    private static final class FakeGame implements QuestActions.QuestGame {
        boolean active;
        boolean finished;
        long finishedAt = -1L;
        boolean rechain;
        final boolean startWorks;
        final boolean turnInWorks;
        int started;
        int turnedIn;
        int stopped;

        FakeGame(boolean active, boolean finished, boolean startWorks, boolean turnInWorks) {
            this.active = active;
            this.finished = finished;
            this.startWorks = startWorks;
            this.turnInWorks = turnInWorks;
        }

        @Override
        public void start(int questId) {
            started++;
            if (startWorks) {
                active = true;
            }
        }

        @Override
        public void stop(int questId) {
            stopped++;
            active = false;
        }

        @Override
        public void turnIn(int questId) {
            turnedIn++;
            if (turnInWorks) {
                active = rechain;
                finished = true;
                finishedAt = finishedAt + 1000L;
            }
        }

        @Override
        public boolean hasActive(int questId) {
            return active;
        }

        @Override
        public boolean hasFinished(int questId) {
            return finished;
        }

        @Override
        public long finishedAt(int questId) {
            return finishedAt;
        }
    }

    private static JsonObject json(QuestActions.Result result) {
        return JsonParser.parseString(result.body()).getAsJsonObject();
    }

    @Test
    void finishAnswers200CompletedOnlyWhenTheQuestLeftTheActiveList() {
        FakeGame game = new FakeGame(true, false, true, true);
        QuestActions.Result result = QuestActions.apply(Action.FINISH, 5, game);
        assertEquals(200, result.status());
        assertEquals("COMPLETED", json(result).get("status").getAsString());
        assertEquals(1, game.turnedIn);
    }

    @Test
    void finishThatLeavesTheQuestActiveIsARefusalNeverA200() {
        FakeGame game = new FakeGame(true, false, true, false);
        QuestActions.Result result = QuestActions.apply(Action.FINISH, 5, game);
        assertEquals(422, result.status());
        assertEquals("objectives_not_met", json(result).get("error").getAsString());
        assertFalse(json(result).get("ok").getAsBoolean());
    }

    @Test
    void finishOfAQuestThatChainsToItselfIs200BecauseTheFinishedEntryAdvanced() {
        FakeGame game = new FakeGame(true, false, true, true);
        game.rechain = true;
        QuestActions.Result result = QuestActions.apply(Action.FINISH, 5, game);
        assertEquals(200, result.status());
        assertEquals(1, game.turnedIn);
    }

    @Test
    void startCancelledByTheScriptHookIs409CannotAccept() {
        FakeGame game = new FakeGame(false, false, false, false);
        QuestActions.Result result = QuestActions.apply(Action.START, 7, game);
        assertEquals(409, result.status());
        assertEquals("cannot_accept", json(result).get("error").getAsString());
    }

    @Test
    void startThatWorksAnswers200Active() {
        FakeGame game = new FakeGame(false, false, true, false);
        QuestActions.Result result = QuestActions.apply(Action.START, 7, game);
        assertEquals(200, result.status());
        assertEquals("ACTIVE", json(result).get("status").getAsString());
    }

    @Test
    void stopAnswers200WithTheStateAfter() {
        QuestActions.Result abandoned = QuestActions.apply(Action.STOP, 7,
                new FakeGame(true, false, false, false));
        assertEquals("AVAILABLE", json(abandoned).get("status").getAsString());
        QuestActions.Result repeatable = QuestActions.apply(Action.STOP, 7,
                new FakeGame(true, true, false, false));
        assertEquals("COMPLETED", json(repeatable).get("status").getAsString());
    }
}
