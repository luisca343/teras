package es.boffmedia.teras.http;

import es.boffmedia.teras.Teras;
import es.boffmedia.teras.http.QuestActions.Action;
import es.boffmedia.teras.http.QuestActions.Facts;
import es.boffmedia.teras.http.QuestActions.QuestGame;
import es.boffmedia.teras.http.QuestActions.Refusal;
import es.boffmedia.teras.http.QuestActions.Result;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import noppes.npcs.api.NpcAPI;
import noppes.npcs.api.entity.IPlayer;
import noppes.npcs.api.handler.data.IQuest;
import noppes.npcs.api.handler.data.IQuestObjective;
import noppes.npcs.api.wrapper.PlayerWrapper;
import noppes.npcs.controllers.PlayerQuestController;
import noppes.npcs.controllers.data.PlayerData;
import noppes.npcs.controllers.data.Quest;
import noppes.npcs.packets.server.SPacketQuestCompletionCheck;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.UUID;

/**
 * The CustomNPCs half of the quest action routes: reads the {@link Facts}, asks {@link QuestActions}
 * for a verdict and, if it is clear, runs the action: {@code PlayerQuestController.addActiveQuest} to start, {@code IPlayer.stopQuest}
 * to stop, and the same {@code SPacketQuestCompletionCheck} turn-in a player triggers in game to finish.
 *
 * <p><b>Server thread only</b>, and only reachable behind {@code QuestBridge.isAvailable()}: it
 * imports {@code noppes}, so {@link QuestActionHandler} names it only after that check (the same
 * isolation {@code QuestService} relies on). Online players only: an offline uuid is refused rather
 * than edited through a {@code FakePlayer}, because a quest change on a copy that is never saved
 * back would answer 200 and change nothing.</p>
 *
 * <p>Thin glue over CustomNPCs; the decisions it makes are all in {@link QuestActions}, which is
 * what the unit tests cover.</p>
 */
final class QuestActionRunner {
    private QuestActionRunner() {}

    static Result run(MinecraftServer mc, Action action, UUID uuid, int questId) {
        IQuest quest = NpcAPI.Instance().getQuests().get(questId);
        ServerPlayer online = mc.getPlayerList().getPlayer(uuid);
        if (quest == null || online == null) {
            Refusal refusal = QuestActions.check(action,
                    new Facts(quest != null, online != null, false, false, null, false));
            return new Result(refusal.status(), refusal.body());
        }

        IPlayer<?> player = new PlayerWrapper<>(online);
        boolean active = player.hasActiveQuest(questId);
        String completion = quest instanceof Quest q && q.completion != null ? q.completion.name() : null;
        Facts facts = new Facts(true, true, active,
                action == Action.START && player.canQuestBeAccepted(questId),
                completion,
                action == Action.FINISH && active && allObjectivesMet(quest, player));

        Refusal refusal = QuestActions.check(action, facts);
        if (refusal != null) {
            return new Result(refusal.status(), refusal.body());
        }

        Result result = QuestActions.apply(action, questId, new Game(online, player, quest));
        Teras.LOGGER.info("Quest {} {} for {} (remote): {}", questId, action.name().toLowerCase(), uuid,
                result.status());
        return result;
    }

    /** {@link QuestGame} over the real player, calling the same code paths as the in-game flow. */
    private record Game(ServerPlayer online, IPlayer<?> player, IQuest quest) implements QuestGame {
        @Override
        public void start(int questId) {
            // PlayerQuestController.addActiveQuest, not IPlayer.startQuest: it re-checks
            // canQuestBeAccepted and fires the cancellable onQuestStarted script hook.
            if (quest instanceof Quest q) {
                PlayerQuestController.addActiveQuest(q, online);
            }
        }

        @Override
        public void stop(int questId) {
            player.stopQuest(questId);
        }

        /**
         * The turn-in a player triggers at the giver or from the Instant-completion screen:
         * {@code SPacketQuestCompletionCheck.handle()}. It returns early unless the quest is active and
         * complete, else fires the TurnedIn event, gives the item/exp/faction/mail/command rewards, runs
         * {@code handleComplete}, {@code PlayerQuestController.setQuestFinished} (removes it from active,
         * records it, marks the client for update) and starts the next quest. {@code handle()} is
         * protected, so it is reached by reflection. The static wrapper this skips only sets the
         * player and npc; this packet has no wand check (its {@code toolAllowed()} is always true), so
         * nothing the game enforces is bypassed.
         */
        @Override
        public void turnIn(int questId) {
            try {
                SPacketQuestCompletionCheck packet = new SPacketQuestCompletionCheck(questId);
                packet.player = online;
                Method handle = SPacketQuestCompletionCheck.class.getDeclaredMethod("handle");
                handle.setAccessible(true);
                handle.invoke(packet);
            } catch (InvocationTargetException e) {
                throw new RuntimeException("Quest turn-in failed", e.getCause());
            } catch (ReflectiveOperationException e) {
                throw new RuntimeException("Quest turn-in unavailable", e);
            }
        }

        @Override
        public boolean hasActive(int questId) {
            return player.hasActiveQuest(questId);
        }

        @Override
        public boolean hasFinished(int questId) {
            return player.hasFinishedQuest(questId);
        }

        @Override
        public long finishedAt(int questId) {
            Long at = PlayerData.get(online).questData.finishedQuests.get(questId);
            return at == null ? -1L : at;
        }
    }

    /**
     * Every objective complete. A quest with no objectives is not "met": finishing one remotely would
     * be a free completion, and the in-game flow has nothing to turn in either.
     */
    private static boolean allObjectivesMet(IQuest quest, IPlayer<?> player) {
        try {
            IQuestObjective[] objectives = quest.getObjectives(player);
            if (objectives == null || objectives.length == 0) {
                return false;
            }
            for (IQuestObjective objective : objectives) {
                if (!objective.isCompleted()) {
                    return false;
                }
            }
            return true;
        } catch (Exception e) {
            Teras.LOGGER.debug("Quest {} objectives unreadable ({})", quest.getId(), e.toString());
            return false;
        }
    }
}
