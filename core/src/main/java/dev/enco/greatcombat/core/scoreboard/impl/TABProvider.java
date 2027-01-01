package dev.enco.greatcombat.core.scoreboard.impl;

import dev.enco.greatcombat.api.models.IUser;
import dev.enco.greatcombat.api.models.ScoreboardProvider;
import me.neznamy.tab.api.TabAPI;
import me.neznamy.tab.api.TabPlayer;
import me.neznamy.tab.api.scoreboard.Line;
import me.neznamy.tab.api.scoreboard.Scoreboard;
import me.neznamy.tab.api.scoreboard.ScoreboardManager;
import org.jetbrains.annotations.NotNull;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class TABProvider implements ScoreboardProvider {
    private final Map<UUID, Scoreboard> boards = new IdentityHashMap<>();

    @Override
    public void setScoreboard(@NotNull IUser user, @NotNull String title, @NotNull List<String> lines) {
        TabAPI tabAPI = TabAPI.getInstance();
        ScoreboardManager scoreboardManager = tabAPI.getScoreboardManager();
        UUID uuid = user.getPlayerUUID();
        TabPlayer player = tabAPI.getPlayer(uuid);
        if (scoreboardManager == null || player == null || !scoreboardManager.hasScoreboardVisible(player)) {
            return;
        }
        Scoreboard board = boards.get(uuid);
        if (board == null || layoutChanged(board.getLines(), lines)) {
            board = scoreboardManager.createScoreboard("greatcombat", title, lines);
            scoreboardManager.showScoreboard(player, board);
            boards.put(uuid, board);
            return;
        }
        if (!title.equals(board.getTitle())) {
            board.setTitle(title);
        }
        board.setLines(lines);
    }

    private boolean layoutChanged(List<Line> previous, List<String> lines) {
        if (previous.size() != lines.size()) {
            return true;
        }
        for (int i = 0; i < lines.size(); i++) {
            if (previous.get(i).getText().isEmpty() != lines.get(i).isEmpty()) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void resetScoreboard(@NotNull IUser user) {
        UUID uuid = user.getPlayerUUID();
        Scoreboard board = boards.remove(uuid);
        if (board == null) {
            return;
        }
        TabAPI tabAPI = TabAPI.getInstance();
        ScoreboardManager scoreboardManager = tabAPI.getScoreboardManager();
        if (scoreboardManager == null) {
            return;
        }
        TabPlayer player = tabAPI.getPlayer(uuid);
        if (player != null) {
            scoreboardManager.resetScoreboard(player);
        }
        if (scoreboardManager.getRegisteredScoreboards().get(board.getName()) == board) {
            scoreboardManager.removeScoreboard(board);
        }
    }
}
