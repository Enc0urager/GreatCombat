package dev.enco.greatcombat.core.config;

import dev.enco.greatcombat.core.GreatCombat;
import dev.enco.greatcombat.core.utils.logger.Logger;
import lombok.Getter;
import lombok.SneakyThrows;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.*;

@Getter
public class ConfigFile {
    private final JavaPlugin plugin = JavaPlugin.getPlugin(GreatCombat.class);
    private FileConfiguration fileConfiguration;
    private File file;
    private final String name;
    private final File folder;
    private final String filePath;

    public ConfigFile(String name, File folder, String lang, boolean replace) {
        this.folder = folder;
        this.name = name;
        filePath = "resources-" + lang + "/" + name + ".yml";
        this.file = new File(folder, name + ".yml");
        if (replace || !this.file.exists()) {
            try {
                try (InputStream is = plugin.getResource(filePath)) {
                    Files.copy(is, file.toPath(), StandardCopyOption.REPLACE_EXISTING);
                }
            } catch (Exception e) {
                Logger.error("Unable to create config file " + name + ".yml: " + e.getMessage());
            }
        }
        this.fileConfiguration = YamlConfiguration.loadConfiguration(this.file);
        update();
    }

    public void reload() {
        if (this.fileConfiguration == null) {
            this.file = new File(this.folder, this.name + ".yml");
        }
        this.fileConfiguration = YamlConfiguration.loadConfiguration(this.file);
        InputStreamReader inputStreamReader = new InputStreamReader(plugin.getResource(filePath), StandardCharsets.UTF_8);
        YamlConfiguration configuration = YamlConfiguration.loadConfiguration(inputStreamReader);
        this.fileConfiguration.setDefaults(configuration);
    }

    private static final Map<String, Integer> versions = Map.of(
            "config", 6,
            "logger", 4,
            "messages", 3,
            "scoreboard", 3
    );
    private static final Set<String> IGNORED = Set.of("preventable-items", "items-cooldowns");

    @SneakyThrows
    public void update() {
        int ver = fileConfiguration.getInt("config-version");
        int latest = versions.get(name);
        if (ver < latest) {
            InputStream def = plugin.getResource(filePath);
            YamlConfiguration defConfig = YamlConfiguration.loadConfiguration(
                    new InputStreamReader(def, StandardCharsets.UTF_8));

            for (String key : defConfig.getKeys(true)) {
                if (IGNORED.contains(key.split("\\.")[0])) {
                    continue;
                }
                if (!fileConfiguration.contains(key)) {
                    Object val = defConfig.get(key);
                    fileConfiguration.set(key, val);
                }
            }

            if (name.equals("config") && ver < 4) {
                if (fileConfiguration.isList("commands.commands")) {
                    List<?> list = fileConfiguration.getList("commands.commands");
                    if (list != null && !list.isEmpty()) {
                        List<Map<String, List<String>>> newList = new ArrayList<>();
                        for (Object obj : list) {
                            if (obj instanceof String cmd) {
                                Map<String, List<String>> map = new HashMap<>();
                                map.put(cmd, new ArrayList<>());
                                newList.add(map);
                            }
                        }
                        fileConfiguration.set("commands.commands", newList);
                    }
                }
            }

            if (name.equals("scoreboard") && ver < 3) {
                List<String> lines = fileConfiguration.getStringList("lines");
                lines.replaceAll(line -> line.replace("{time}", "%time%").replace("{opponents}", "%opponents%"));
                fileConfiguration.set("lines", lines);
                String opponent = fileConfiguration.getString("opponent")
                        .replace("{player}", "%player%")
                        .replace("{health}", "%health%")
                        .replace("{ping}", "%ping%");
                fileConfiguration.set("opponent", migrateText(opponent, "%player%", "%health%", "%ping%"));
            }

            if (name.equals("messages") && ver < 3) {
                fileConfiguration.set("bossbar.title", fileConfiguration.getString("bossbar.title").replace("{time}", "%time%"));
                migrate("actions.on-start-damager", "%player%");
                migrate("actions.on-start-target", "%player%");
                migrate("actions.on-join", "%player%");
                migrate("actions.on-merge", "%player%");
                migrate("actions.on-pvp-leave", "%player%");
                migrate("actions.on-player-command", "%player%");
                migrate("actions.on-item-cooldown", "%time%", "%item%");
                migrate("actions.on-interact-prevention", "%item%");
                migrate("actions.on-tick", "%time%");
                migrate("actions.on-cooldown-expired", "%item%");
                migrate("actions.on-held", "%item%", "%time%");
            }

            fileConfiguration.set("config-version", latest);
            fileConfiguration.save(file);
            reload();
            def.close();
        }
    }

    private void migrate(String key, String... placeholders) {
        List<String> actions = fileConfiguration.getStringList(key);
        actions.replaceAll(action -> {
            if (action.startsWith("[TITLE]") || action.startsWith("[BROADCASTTITLE]")) {
                int separator = action.indexOf(';');
                if (separator != -1) {
                    return migrateText(action.substring(0, separator), placeholders) + ";"
                            + migrateText(action.substring(separator + 1), placeholders);
                }
            }
            return migrateText(action, placeholders);
        });
        fileConfiguration.set(key, actions);
    }

    private String migrateText(String text, String... placeholders) {
        for (int i = 0; i < placeholders.length; i++) {
            text = text.replace("{" + i + "}", placeholders[i]);
            if (text.contains("{}")) {
                text = text.replaceFirst("\\{\\}", placeholders[i]);
            }
        }
        return text;
    }

    public FileConfiguration get() {
        return this.fileConfiguration;
    }
}

