package dev.enco.greatcombat.core.utils;

import dev.enco.greatcombat.core.config.settings.Locale;
import dev.enco.greatcombat.core.utils.logger.Logger;
import lombok.experimental.UtilityClass;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.*;
import java.lang.module.ModuleDescriptor.Version;
import java.net.URI;
import java.net.URL;
import java.net.URLConnection;
import java.util.function.Consumer;

@UtilityClass
public class UpdateUtils {

    public boolean isNewerVersion(String currentVersion, String remoteVersion) {
        return Version.parse(remoteVersion).compareTo(Version.parse(currentVersion)) > 0;
    }

    public void check(Locale locale, Consumer<String> consumer) {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                new URL("https://raw.githubusercontent.com/Enc0urager/GreatCombat/master/VERSION")
                        .openStream()))) {
            String line = reader.readLine();
            if (line == null) {
                throw new IOException("Empty VERSION file");
            }
            consumer.accept(line.trim());
        } catch (IOException | IllegalArgumentException e) {
            Logger.warn(locale.errorUpdates() + e);
        }

    }

    public void update(JavaPlugin plugin, String ver, CommandSender sender, Locale locale) {
        String currentVersion = plugin.getDescription().getVersion();
        if (!isNewerVersion(currentVersion, ver)) {
            sender.sendMessage(locale.updatesNotFound());
            return;
        }
        File installed = new File(URI.create(plugin.getClass().getProtectionDomain().getCodeSource().getLocation().toExternalForm()));
        String downloadUrl = "https://github.com/Enc0urager/GreatCombat/releases/download/" + ver + "/GreatCombat-" + ver + ".jar";
        try {
            File updateFolder = Bukkit.getUpdateFolderFile();
            if (!updateFolder.exists()) {
                if (updateFolder.mkdirs()) {
                    sender.sendMessage(locale.updateFolderCreated());
                } else {
                    sender.sendMessage(locale.updateFolderCreateError());
                    return;
                }
            }
            File targetFile = new File(updateFolder, installed.getName());
            downloadFile(downloadUrl, targetFile, sender);
            sender.sendMessage(locale.updated());
        } catch (IOException e) {
            sender.sendMessage(locale.errorUpdates() + e.getMessage());
        }
    }

    public void downloadFile(String fileURL, File targetFile, CommandSender sender) throws IOException {
        URL url = new URL(fileURL);
        URLConnection connection = url.openConnection();
        int fileSize = connection.getContentLength();

        try (BufferedInputStream in = new BufferedInputStream(connection.getInputStream());
             FileOutputStream out = new FileOutputStream(targetFile)) {

            byte[] data = new byte[2048];
            int bytesRead;
            int totalBytesRead = 0;
            int lastPercentage = 0;

            while ((bytesRead = in.read(data)) != -1) {
                out.write(data, 0, bytesRead);
                totalBytesRead += bytesRead;
                int progressPercentage = (int) ((double) totalBytesRead / fileSize * 100);

                if (progressPercentage >= lastPercentage + 10) {
                    lastPercentage = progressPercentage;
                    int downloadedKB = totalBytesRead / 1024;
                    int fullSizeKB = fileSize / 1024;
                    sender.sendMessage("§aЗагрузка: " + downloadedKB + "/" + fullSizeKB + "KB (" + progressPercentage + "%)");
                }
            }
        }
    }
}
