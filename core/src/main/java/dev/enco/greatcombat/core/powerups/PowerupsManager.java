package dev.enco.greatcombat.core.powerups;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import dev.enco.greatcombat.api.managers.IPowerupsManager;
import dev.enco.greatcombat.api.models.Powerup;
import dev.enco.greatcombat.api.models.PowerupProvider;
import dev.enco.greatcombat.api.models.PowerupType;
import dev.enco.greatcombat.core.config.ConfigManager;
import dev.enco.greatcombat.core.config.settings.Powerups;
import dev.enco.greatcombat.core.powerups.impl.CMI;
import dev.enco.greatcombat.core.powerups.impl.EssentialsX;
import dev.enco.greatcombat.core.powerups.impl.Vanilla;
import lombok.Getter;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.PluginManager;
import org.jetbrains.annotations.NotNull;

import java.util.EnumSet;

@Singleton
@Getter
@SuppressWarnings("unused")
public class PowerupsManager implements IPowerupsManager {
    private final ConfigManager configManager;
    private PowerupProvider provider;

    @Inject
    public PowerupsManager(ConfigManager configManager) {
        this.configManager = configManager;
        setServerManager(configManager.getServerManager());
    }

    @Override
    public void setPowerupProvider(@NotNull PowerupProvider provider) {
        this.provider = provider;
        provider.setup();
        for (PowerupType type : PowerupType.values()) {
            type.initialize(provider);
        }
    }

    public void setServerManager(String manager) {
        PluginManager pm = Bukkit.getPluginManager();
        setPowerupProvider(switch (manager) {
            case "CMI" -> pm.isPluginEnabled("CMI") ? new CMI(configManager) : new Vanilla(configManager);
            case "Essentials", "EssentialsX" -> pm.isPluginEnabled("Essentials") ? new EssentialsX(configManager) : new Vanilla(configManager);
            default -> new Vanilla(configManager);
        });
    }

    public boolean preventsCombat(Player damager, Player target) {
        Powerups powerups = configManager.getPowerups();
        return hasPowerups(damager, powerups.preventableDamagerPowerups())
                || hasPowerups(target, powerups.preventableTargetPowerups());
    }

    @Override
    public boolean hasPowerups(@NotNull Player player, @NotNull EnumSet<PowerupType> checks) {
        if (player.hasPermission("greatcombat.powerups.bypass")) {
            return false;
        }

        for (PowerupType check : checks) {
            if (check.getPowerup().hasPowerup(player)) {
                return true;
            }
        }

        return false;
    }

    @Override
    public void disablePowerups(@NotNull Player player, @NotNull EnumSet<PowerupType> checks) {
        if (player.hasPermission("greatcombat.powerups.bypass")) {
            return;
        }
        for (PowerupType check : checks) {
            Powerup powerup = check.getPowerup();
            if (powerup.hasPowerup(player) || check == PowerupType.FLY && player.getAllowFlight()) {
                powerup.disablePowerup(player);
            }
        }
    }
}
