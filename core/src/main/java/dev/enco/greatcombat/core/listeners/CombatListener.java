package dev.enco.greatcombat.core.listeners;

import com.google.inject.Inject;
import dev.enco.greatcombat.api.events.*;
import dev.enco.greatcombat.api.managers.ICombatManager;
import dev.enco.greatcombat.api.managers.ICooldownManager;
import dev.enco.greatcombat.api.managers.IScoreboardManager;
import dev.enco.greatcombat.api.models.IUser;
import dev.enco.greatcombat.api.models.WrappedTask;
import dev.enco.greatcombat.core.config.ConfigManager;
import dev.enco.greatcombat.core.config.settings.Messages;
import dev.enco.greatcombat.core.config.settings.Powerups;
import dev.enco.greatcombat.core.config.settings.Settings;
import dev.enco.greatcombat.core.powerups.PowerupsManager;
import dev.enco.greatcombat.core.utils.Time;
import lombok.RequiredArgsConstructor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

import java.util.Set;

@RequiredArgsConstructor(onConstructor_ = @Inject)
public class CombatListener implements Listener {
    private final ICombatManager combatManager;
    private final ConfigManager configManager;
    private final PowerupsManager powerupsManager;
    private final IScoreboardManager scoreboardManager;
    private final ICooldownManager cooldownManager;

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onPreStart(CombatPreStartEvent e) {
        Player damager = e.getDamager();
        Player target = e.getTarget();

        Settings settings = configManager.getSettings();

        if (settings.ignoredWorlds().contains(damager.getWorld().getName()) || powerupsManager.preventsCombat(damager, target)) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onContinue(CombatContinueEvent e) {
        long now = System.currentTimeMillis();
        refresh(e.getTarget(), now, false);
        refresh(e.getDamager(), now, true);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onJoin(CombatJoinEvent e) {
        IUser user = e.isDamagerJoiner() ? e.getTarget() : e.getDamager();
        IUser joiner = e.isDamagerJoiner() ? e.getDamager() : e.getTarget();
        addBoth(joiner, user);
        Player userPlayer = user.asPlayer();
        long now = System.currentTimeMillis();
        refresh(user, now, !e.isDamagerJoiner());
        Messages messages = configManager.getMessages();
        messages.onJoin().execute(joiner.asPlayer(), "%player%", userPlayer.getName());
        refresh(joiner, now, e.isDamagerJoiner());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onStart(CombatStartEvent e) {
        IUser damager = e.getDamager();
        IUser target = e.getTarget();
        addBoth(damager, target);
        long now = System.currentTimeMillis();

        refresh(damager, now, true);
        refresh(target, now, false);

        Messages messages = configManager.getMessages();
        Player damagerPlayer = damager.asPlayer();
        Player targetPlayer = target.asPlayer();
        messages.onStartDamager().execute(damagerPlayer, "%player%", targetPlayer.getName());
        messages.onStartTarget().execute(targetPlayer, "%player%", damagerPlayer.getName());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMerge(CombatMergeEvent e) {
        IUser damager = e.getDamager();
        IUser target = e.getTarget();
        addBoth(damager, target);
        long now = System.currentTimeMillis();
        refresh(damager, now, true);
        refresh(target, now, false);
        Player damagerPlayer = damager.asPlayer();
        Player targetPlayer = target.asPlayer();
        Messages messages = configManager.getMessages();
        messages.onMerge().execute(damagerPlayer, "%player%", targetPlayer.getName());
        messages.onMerge().execute(targetPlayer, "%player%", damagerPlayer.getName());
    }

    private void refresh(IUser user, long now, boolean damager) {
        Powerups powerups = configManager.getPowerups();
        powerupsManager.disablePowerups(user.asPlayer(), damager ? powerups.disablingDamagerPowerups() : powerups.disablingTargetPowerups());
        user.refresh(now);
    }

    private void addBoth(IUser user1, IUser user2) {
        user1.addOpponent(user2);
        user2.addOpponent(user1);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onEndCombat(CombatEndEvent e) {
        IUser user = e.getUser();
        WrappedTask<?> runnable = user.getRunnable();
        if (runnable != null) {
            runnable.cancel();
        }
        user.removeFromOpponentsMaps();
        user.deleteBossbar();
        scoreboardManager.resetScoreboard(user);
        combatManager.removeFromCombatMap(user);
        Player player = user.asPlayer();
        Messages messages = configManager.getMessages();
        messages.onStop().execute(player);
        cooldownManager.clearPlayerCooldowns(player);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onCombatQuit(PlayerLeaveInCombatEvent e) {
        IUser user = e.getUser();
        combatManager.stopCombat(user);
        Player player = user.asPlayer();
        Messages messages = configManager.getMessages();
        Settings settings = configManager.getSettings();
        if (settings.killOnLeave() && !player.hasPermission("greatcombat.kill.bypass")) {
            player.setHealth(0);
            messages.onPvpLeave().execute(player, "%player%", player.getName());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onCombatKick(PlayerKickInCombatEvent e) {
        IUser user = e.getUser();
        combatManager.stopCombat(user);
        Player player = user.asPlayer();
        Messages messages = configManager.getMessages();
        Settings settings = configManager.getSettings();
        if (settings.killOnKick() && !player.hasPermission("greatcombat.kill.bypass")) {
            Set<String> kickmessages = settings.kickMessages();
            if (kickmessages.isEmpty() || kickmessages.contains(e.getReason())) {
                player.setHealth(0);
                messages.onPvpLeave().execute(player, "%player%", player.getName());
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onCombatTick(CombatTickEvent e) {
        IUser user = e.getUser();
        long remainingTime = user.getRemaining();
        Messages messages = configManager.getMessages();
        Settings settings = configManager.getSettings();
        if (remainingTime < settings.minTime()) {
            combatManager.stopCombat(user);
        } else {
            messages.onTick().execute(user.asPlayer(), "%time%", Time.format((int) (remainingTime / 1000L)));
            user.updateBoardAndBar(remainingTime);
        }
    }
}
