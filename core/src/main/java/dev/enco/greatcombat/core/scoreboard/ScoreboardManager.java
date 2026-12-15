package dev.enco.greatcombat.core.scoreboard;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import dev.enco.greatcombat.api.managers.IScoreboardManager;
import dev.enco.greatcombat.api.models.IUser;
import dev.enco.greatcombat.api.models.ScoreboardProvider;
import dev.enco.greatcombat.core.config.ConfigManager;
import dev.enco.greatcombat.core.config.settings.Locale;
import dev.enco.greatcombat.core.config.settings.Scoreboard;
import dev.enco.greatcombat.core.utils.Placeholders;
import dev.enco.greatcombat.core.utils.logger.Logger;
import org.jetbrains.annotations.NotNull;

import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Utility class for managing scoreboard operations during combat.
 * Provides functionality to set, update, and reset combat scoreboards for players.
 *
 * @see ScoreboardProvider
 */
@Singleton
public class ScoreboardManager implements IScoreboardManager {
    private static final int MAX_OPPONENTS = 16;
    private static final int MAX_LINES = 21;
    private final ConfigManager configManager;
    private ScoreboardProvider provider;

    @Inject
    public ScoreboardManager(ConfigManager configManager) {
        this.configManager = configManager;
        setProvider(configManager.getMainConfig().getString("scoreboard-manager"));
    }

    /**
     * Sets the scoreboard provider implementation based on the specified provider name.
     *
     * @param s The name of the scoreboard provider to use
     */
    public void setProvider(String s) {
        Locale locale = configManager.getLocale();
        try {
            ScoreboardProviderType type = ScoreboardProviderType.valueOf(s.toUpperCase());
            setProvider(type);
            Logger.info(locale.sbProvider().replace("{0}", s));
        } catch (IllegalArgumentException e) {
            Logger.warn(MessageFormat.format(locale.sbError(), s));
            setProvider(ScoreboardProviderType.FASTBOARD);
        }
    }

    /**
     * Sets the scoreboard provider implementation directly.
     *
     * @param scoreboardProvider The scoreboard provider instance to use
     */
    @Override
    public void setProvider(@NotNull ScoreboardProvider scoreboardProvider) {
        provider = scoreboardProvider;
    }

    /**
     * Sets the scoreboard provider implementation based on the provider type.
     *
     * @param type The type of scoreboard provider to use
     */
    public void setProvider(ScoreboardProviderType type) {
        setProvider(type.getProvider());
    }

    /**
     * Sets the combat scoreboard for a user with the specified time display.
     * Only sets the scoreboard if scoreboards are enabled in the configuration.
     *
     * @param user User to set the scoreboard for
     * @param time The formatted time string to display on the scoreboard
     */
    @Override
    public void setScoreboard(@NotNull IUser user, @NotNull String time) {
        Scoreboard boardSettings = configManager.getScoreboard();
        if (boardSettings.enable()) {
            provider.setScoreboard(user, boardSettings.title(), getLines(user, time));
        }
    }

    /**
     * Resets the scoreboard for a user when combat ends.
     * Only resets the scoreboard if scoreboards are enabled in the configuration.
     *
     * @param user User to reset the scoreboard for
     */
    @Override
    public void resetScoreboard(@NotNull IUser user) {
        Scoreboard boardSettings = configManager.getScoreboard();
        if (boardSettings.enable()) {
            provider.resetScoreboard(user);
        }
    }

    /**
     * Generates the formatted lines for the scoreboard based on the user's current state.
     * Processes placeholders and handles opponent list expansion.
     *
     * @param user The User object to generate scoreboard lines for
     * @param time The formatted time string to include in the lines
     * @return List of formatted scoreboard lines with placeholders replaced
     */
    private List<String> getLines(IUser user, String time) {
        Scoreboard boardSettings = configManager.getScoreboard();
        List<String> replaced = new ArrayList<>(boardSettings.lines().size());
        for (String line : boardSettings.lines()) {
            if (replaced.size() == MAX_LINES) {
                break;
            }
            if (line.contains("{opponents}")) {
                addOpponents(user, replaced);
            } else {
                replaced.add(Placeholders.replace(user.asPlayer(), line.replace("{time}", time)));
            }
        }
        return replaced;
    }

    /**
     * Appends one formatted line per opponent, up to {@value #MAX_OPPONENTS} opponents
     * and {@value #MAX_LINES} total scoreboard lines.
     * If the user has no opponents, appends the configured {@code empty} line instead.
     *
     * @param user  The user whose opponents are displayed
     * @param lines The scoreboard lines to append to
     */
    private void addOpponents(IUser user, List<String> lines) {
        Scoreboard boardSettings = configManager.getScoreboard();
        Set<IUser> opponents = user.getOpponents();
        if (opponents.isEmpty()) {
            lines.add(Placeholders.replace(user.asPlayer(), boardSettings.empty()));
            return;
        }
        int limit = Math.min(MAX_LINES, lines.size() + MAX_OPPONENTS);
        for (IUser opponent : opponents) {
            if (lines.size() == limit) {
                break;
            }
            lines.add(Placeholders.replaceInBoard(opponent.asPlayer(), boardSettings.opponent()));
        }
    }
}
