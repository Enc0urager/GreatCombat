package dev.enco.greatcombat.core.utils;

import dev.enco.greatcombat.core.utils.colorizer.Colorizer;
import lombok.Setter;
import lombok.experimental.UtilityClass;
import me.clip.placeholderapi.PlaceholderAPI;
import org.bukkit.entity.Player;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

/**
 * Utility class for handling placeholder replacement in strings.
 * Supports both built-in placeholders and PlaceholderAPI placeholders.
 */
@UtilityClass
public class Placeholders {
    private final DecimalFormatSymbols symbols = new DecimalFormatSymbols(Locale.US);
    private final DecimalFormat df = new DecimalFormat("#.#", symbols);
    @Setter
    private boolean usingPapi;

    /**
     * Replaces placeholders in a string specifically for scoreboard display.
     *
     * @param player The player to use for placeholder replacement
     * @param s      The string containing placeholders to replace
     * @return The string with all placeholders replaced and colorized
     */
    public String replaceInBoard(Player player, String s) {
        return replace(player, s.replace("%player%", player.getName())
                .replace("%health%", df.format(player.getHealth()))
                .replace("%ping%", Integer.toString(player.getPing())));
    }

    /**
     * Replaces placeholders in a message string with formatted replacements.
     * First formats the message with replacements, then processes placeholders.
     *
     * @param player      The player to use for placeholder replacement
     * @param s           The message format string containing placeholders
     * @param replacement Variable arguments for message formatting
     * @return The formatted string with all placeholders replaced and colorized
     */
    public String replaceInMessage(Player player, String s, String... replacement) {
        return replace(player, parseLocals(s, replacement));
    }

    /**
     * Replacement method that handles PlaceholderAPI placeholders.
     * Detects and uses PlaceholderAPI if enabled and placeholders are present.
     *
     * @param player The player to use for placeholder replacement
     * @param s      The string containing placeholders to replace
     * @return The string with all placeholders replaced and colorized
     */
    public String replace(Player player, String s) {
        if (usingPapi && PlaceholderAPI.containsPlaceholders(s)) {
            return Colorizer.colorize(PlaceholderAPI.setPlaceholders(player, s));
        }
        return s;
    }

    public String replaceForRecipient(Player recipient, String message) {
        if (usingPapi && PlaceholderAPI.containsBracketPlaceholders(message)) {
            return Colorizer.colorize(PlaceholderAPI.setBracketPlaceholders(recipient, message));
        }
        return message;
    }

    /**
     * Replaces all occurrences of each local placeholder in the order the pairs are supplied.
     *
     * @param text         The message template
     * @param replacements Alternating placeholders and values, such as {@code "%player%", "Alex"}
     * @return The resulting text, or the original input if either argument is {@code null}
     * @throws ArrayIndexOutOfBoundsException if the last placeholder has no matching value
     * @throws NullPointerException           if a placeholder name is {@code null}
     */
    public String parseLocals(String text, String... replacements) {
        if (text == null || replacements == null) {
            return text;
        }
        for (int i = 0; i < replacements.length; i += 2) {
            text = text.replace(replacements[i], String.valueOf(replacements[i + 1]));
        }
        return text;
    }
}
