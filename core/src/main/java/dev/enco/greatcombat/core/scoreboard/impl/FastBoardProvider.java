package dev.enco.greatcombat.core.scoreboard.impl;

import dev.enco.greatcombat.api.models.IUser;
import dev.enco.greatcombat.api.models.ScoreboardProvider;
import fr.mrmicky.fastboard.FastBoard;
import it.unimi.dsi.fastutil.objects.Reference2ObjectMap;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import lombok.SneakyThrows;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Scoreboard;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.UUID;

public class FastBoardProvider implements ScoreboardProvider {
    private final Reference2ObjectMap<UUID, CombatBoard> boards = new Reference2ObjectOpenHashMap<>();

    public boolean hasBoard(IUser user) {
        return boards.containsKey(user.getPlayerUUID());
    }

    @Override
    public void setScoreboard(@NotNull IUser user, @NotNull String title, @NotNull List<String> lines) {
        UUID uuid = user.getPlayerUUID();
        CombatBoard board = boards.get(uuid);
        if (board == null) {
            board = new CombatBoard(user.asPlayer());
            boards.put(uuid, board);
        } else {
            board.show();
        }
        board.updateTitle(title);
        board.updateLines(lines);
    }

    @Override
    public void resetScoreboard(@NotNull IUser user) {
        CombatBoard board = boards.remove(user.getPlayerUUID());
        if (board == null) {
            return;
        }
        board.delete();
        Player player = user.asPlayer();
        Scoreboard current = player.getScoreboard();
        if (player.isOnline() && current.getObjective(DisplaySlot.SIDEBAR) != null) {
            player.setScoreboard(Bukkit.getScoreboardManager().getNewScoreboard());
            player.setScoreboard(current);
        }
    }

    private static final class CombatBoard extends FastBoard {
        private Object objective;

        private CombatBoard(Player player) {
            super(player);
        }

        @Override
        protected void sendDisplayObjectivePacket(Object objective) throws Throwable {
            this.objective = objective;
            super.sendDisplayObjectivePacket(objective);
        }

        @SneakyThrows
        private void show() {
            super.sendDisplayObjectivePacket(objective);
        }
    }
}
