package dev.enco.greatcombat.core.manager;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import dev.enco.greatcombat.api.events.*;
import dev.enco.greatcombat.api.managers.ICombatManager;
import dev.enco.greatcombat.api.managers.IPowerupsManager;
import dev.enco.greatcombat.api.managers.IScoreboardManager;
import dev.enco.greatcombat.api.managers.ITaskManager;
import dev.enco.greatcombat.api.models.IUser;
import dev.enco.greatcombat.api.models.WrappedTask;
import dev.enco.greatcombat.core.config.ConfigManager;
import it.unimi.dsi.fastutil.objects.Reference2ObjectMap;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import lombok.RequiredArgsConstructor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.PluginManager;
import org.jetbrains.annotations.NotNull;

import java.util.UUID;

/**
 * Manager responsible for managing players combat state
 */
@Singleton
@RequiredArgsConstructor(onConstructor_ = @Inject)
public class CombatManager implements ICombatManager {
    private final Reference2ObjectMap<UUID, IUser> playersInCombat = new Reference2ObjectOpenHashMap<>();
    private final PluginManager pm = Bukkit.getPluginManager();
    private final IScoreboardManager scoreboardManager;
    private final IPowerupsManager powerupsManager;
    private final ITaskManager taskManager;
    private final ConfigManager configManager;

    /**
     * Stops all active combat modes
     */
    @Override
    public void stop() {
        for (IUser user : playersInCombat.values()) {
            user.deleteBossbar();
            scoreboardManager.resetScoreboard(user);
            WrappedTask<?> runnable = user.getRunnable();
            if (runnable != null) {
                runnable.cancel();
            }
        }
        playersInCombat.clear();
    }

    public void stopAll() {
        for (IUser user : playersInCombat.values().toArray(new IUser[0])) {
            if (getUser(user.getPlayerUUID()) == user) {
                stopCombat(user);
            }
        }
    }

    /**
     * Checks if the player with the specified UUID is in combat
     *
     * @param uuid UUID of checkable player
     * @return true if player in combat, false otherwise
     */
    @Override
    public boolean isInCombat(@NotNull UUID uuid) {
        return playersInCombat.containsKey(uuid);
    }

    /**
     * Removes specified user from combat map
     *
     * @param user User that will be removed
     */
    @Override
    public void removeFromCombatMap(@NotNull IUser user) {
        this.playersInCombat.remove(user.getPlayerUUID());
    }

    /**
     * Gets User from combat map with the specified player UUID
     *
     * @param uuid player UUID
     * @return User or null if not in combat
     */
    @Override
    public IUser getUser(@NotNull UUID uuid) {
        return playersInCombat.get(uuid);
    }

    /**
     * Initiates combat between two players and calls appropriate combat events.
     *
     * @param damager player giving the damage
     * @param target  player receiving the damage
     */
    @Override
    public void startCombat(@NotNull Player damager, @NotNull Player target) {
        if (damager == target) {
            return;
        }

        UUID damagerUUID = damager.getUniqueId();
        UUID targetUUID = target.getUniqueId();

        IUser damagerUser = playersInCombat.get(damagerUUID);
        IUser targetUser = playersInCombat.get(targetUUID);

        boolean isDamagerInCombat = damagerUser != null;
        boolean isTargetInCombat = targetUser != null;

        if (!isDamagerInCombat) {
            damagerUser = getOrCreateUser(damagerUUID);
        }
        if (!isTargetInCombat) {
            targetUser = getOrCreateUser(targetUUID);
        }

        boolean alreadyOpponents = damagerUser.containsOpponent(targetUser);

        if (!alreadyOpponents) {
            CombatPreStartEvent preStartEvent = new CombatPreStartEvent(damager, target);
            pm.callEvent(preStartEvent);
            if (preStartEvent.isCancelled()) {
                if (!isDamagerInCombat) {
                    removeFromCombatMap(damagerUser);
                }
                if (!isTargetInCombat) {
                    removeFromCombatMap(targetUser);
                }
                return;
            }
        }

        CombatDamageEvent event;

        if (alreadyOpponents) {
            event = new CombatContinueEvent(damagerUser, targetUser);
        } else if (!isDamagerInCombat && !isTargetInCombat) {
            event = new CombatStartEvent(damagerUser, targetUser);
        } else if (isDamagerInCombat && isTargetInCombat) {
            event = new CombatMergeEvent(damagerUser, targetUser);
        } else {
            event = new CombatJoinEvent(
                    damagerUser,
                    targetUser,
                    isTargetInCombat
            );
        }

        pm.callEvent(event);
    }

    /**
     * Starts combat for single player without precombat checks and events calls
     *
     * @param player player to start combat for
     * @apiNote This method don't call any events, use {@link #startCombat(Player, Player)} for 2 players instead
     */
    @Override
    public void startSingle(@NotNull Player player) {
        UUID playerUUID = player.getUniqueId();
        IUser user = getOrCreateUser(playerUUID);
        powerupsManager.disablePowerups(player, configManager.getPowerups().disablingDamagerPowerups());
        user.refresh(System.currentTimeMillis());
    }

    /**
     * Gets existing user or creates new one if not found
     *
     * @param uuid player UUID
     * @return existing or new User
     */
    @Override
    public @NotNull IUser getOrCreateUser(@NotNull UUID uuid) {
        IUser user = getUser(uuid);
        if (user != null) {
            return user;
        }
        Player player = Bukkit.getPlayer(uuid);
        User u = new User(
                player,
                uuid,
                this,
                taskManager.getEntityScheduler(player),
                configManager,
                scoreboardManager
        );
        playersInCombat.put(uuid, u);
        return u;
    }

    /**
     * Calls CombatEndEvent for specified user
     *
     * @param user User for whom combat ends
     */
    @Override
    public void stopCombat(@NotNull IUser user) {
        pm.callEvent(new CombatEndEvent(user));
    }
}
