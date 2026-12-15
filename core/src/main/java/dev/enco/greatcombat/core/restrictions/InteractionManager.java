package dev.enco.greatcombat.core.restrictions;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import dev.enco.greatcombat.api.managers.ICombatManager;
import dev.enco.greatcombat.api.managers.ICooldownManager;
import dev.enco.greatcombat.api.managers.IInteractionManager;
import dev.enco.greatcombat.api.managers.IPreventionManager;
import dev.enco.greatcombat.api.models.ICooldownItem;
import dev.enco.greatcombat.api.models.IPreventableItem;
import dev.enco.greatcombat.api.models.InteractionHandler;
import dev.enco.greatcombat.api.models.PreventionType;
import dev.enco.greatcombat.core.config.ConfigManager;
import dev.enco.greatcombat.core.utils.Time;
import it.unimi.dsi.fastutil.objects.*;
import lombok.RequiredArgsConstructor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Trident;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageModifier;
import org.bukkit.event.entity.EntityResurrectEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.player.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Stream;

@Singleton
@RequiredArgsConstructor(onConstructor_ = @Inject)
public class InteractionManager implements IInteractionManager {
    private final JavaPlugin plugin;
    private final ICombatManager combatManager;
    private final ICooldownManager cooldownManager;
    private final IPreventionManager preventionManager;
    private final ConfigManager configManager;
    private final Reference2ObjectMap<Class<? extends Event>, List<InteractionHandler<?>>> handlerMap = new Reference2ObjectOpenHashMap<>();
    private final Object2ObjectMap<String, InteractionHandler<?>> nameMap = new Object2ObjectOpenHashMap<>(); // Это зачем-то нужно, но надо понять зачем
    private final ReferenceSet<Class<? extends Event>> registeredListeners = new ReferenceOpenHashSet<>();
    private final Map<EntityDamageByEntityEvent, List<DamageCooldown>> damageCooldowns = new HashMap<>();
    private final Map<Material, WrappedItem> blockItems = new EnumMap<>(Material.class);

    private record DamageCooldown(Player player, ICooldownItem item, boolean shieldBlock) {}

    @Override
    public <T extends Event> void registerMapping(@NotNull Class<T> eventClass, @NotNull InteractionHandler<T> handler) {
        //1.16 кал
        List<InteractionHandler<?>> handlers = handlerMap.get(eventClass);
        if (handlers == null) {
            handlers = new ArrayList<>();
            handlerMap.put(eventClass, handlers);
        }
        handlers.add(handler);
        nameMap.put(handler.name(), handler);
        if (!registeredListeners.contains(eventClass)) {
            registerDynamic(eventClass);
            registeredListeners.add(eventClass);
        }
    }

    @SafeVarargs
    @Override
    public final <T extends Event> InteractionHandler<T> newHandler(@NotNull String name, @NotNull Predicate<T> predicate, @NotNull Function<T, Player> playerExt, @NotNull Function<T, ItemStack>... itemExt) {
        return new InteractionHandler<>() {
            @Override
            public @NotNull String name() {
                return name;
            }

            @Override
            public @NotNull Predicate<T> predicate() {
                return predicate;
            }

            @Override
            public @NotNull Function<T, Player> playerExtractor() {
                return playerExt;
            }

            @Override
            public @NotNull Function<T, ItemStack>[] itemExtractor() {
                return itemExt;
            }
        };
    }

    @SuppressWarnings("unchecked")
    private <T extends Event> void registerDynamic(Class<T> eventClass) {
        boolean damage = EntityDamageByEntityEvent.class.isAssignableFrom(eventClass);
        Listener listener = new Listener() {};
        Bukkit.getPluginManager().registerEvent(
                eventClass,
                listener,
                EventPriority.HIGHEST,
                (ignored, event) -> {
                    if (eventClass == event.getClass()) {
                        processEvent((T) event);
                    }
                },
                plugin, damage
        );
        if (damage) {
            Bukkit.getPluginManager().registerEvent(eventClass, listener, EventPriority.MONITOR, (ignored, event) -> {
                if (eventClass == event.getClass()) {
                    finishDamage((EntityDamageByEntityEvent) event);
                }
            }, plugin);
        }
    }

    private void finishDamage(EntityDamageByEntityEvent event) {
        List<DamageCooldown> cooldowns = damageCooldowns.remove(event);
        if (cooldowns == null || event.isCancelled()) {
            return;
        }
        for (DamageCooldown cooldown : cooldowns) {
            if (!cooldown.shieldBlock() || event.getDamage(DamageModifier.BLOCKING) < 0) {
                Player player = cooldown.player();
                cooldownManager.putCooldown(player.getUniqueId(), player, cooldown.item());
            }
        }
    }

    private <T extends Event> void processEvent(T event) {
        for (InteractionHandler<?> registered : handlerMap.get(event.getClass())) {
            @SuppressWarnings("unchecked")
            InteractionHandler<T> handler = (InteractionHandler<T>) registered;
            if (!handler.predicate().test(event)) {
                continue;
            }
            if (applyHandler(event, handler)
                    || !(event instanceof EntityDamageByEntityEvent) || !handler.name().equals("SHIELD_BLOCK")) {
                return;
            }
        }
    }

    private <T extends Event> boolean applyHandler(T event, InteractionHandler<T> h) {
        Player player = h.playerExtractor().apply(event);
        if (!combatManager.isInCombat(player.getUniqueId())) {
            return false;
        }
        if (event instanceof PlayerInteractEvent interaction && interaction.getClickedBlock() != null) {
            Material block = interaction.getClickedBlock().getType();
            if (block.isItem()) {
                WrappedItem wrapped = blockItems.computeIfAbsent(block, type -> WrappedItem.wrap(new ItemStack(type)));
                if (isPrevented(player, preventionManager.getPreventableItem(wrapped), h.name(), PreventionType.INTERACTED_BLOCK)) {
                    interaction.setCancelled(true);
                    return true;
                }
            }
        }
        for (Function<T, ItemStack> itemExt : h.itemExtractor()) {
            ItemStack itemStack = itemExt.apply(event);
            if (itemStack == null) {
                continue;
            }
            if (runCoreChecks(event, player, itemStack, h) && event instanceof Cancellable cancellable) {
                if (event instanceof EntityDamageByEntityEvent damage) {
                    damageCooldowns.remove(damage);
                }
                cancellable.setCancelled(true);
                return true;
            }
        }
        return false;
    }

    private boolean matchesHandler(Set<String> names, String name) {
        return names.contains(name) || (name.equals("PLAYER_HIT_PLAYER") && names.contains("PLAYER_HIT_ENTITY"));
    }

    private boolean runCoreChecks(Event event, Player player, ItemStack is, InteractionHandler<?> handler) {
        WrappedItem wrapped = WrappedItem.wrap(is);
        ICooldownItem cooldownItem = cooldownManager.getCooldownItem(wrapped);
        if (cooldownItem != null && matchesHandler(cooldownItem.handlers(), handler.name())) {
            if (player.hasPermission("greatcombat.cooldowns.bypass")) {
                return false;
            }
            if (cooldownManager.hasCooldown(player.getUniqueId(), cooldownItem)) {
                int time = cooldownManager.getCooldownTime(player.getUniqueId(), cooldownItem);
                configManager.getMessages().onItemCooldown().execute(player, "%time%", Time.format(time), "%item%", cooldownItem.translation());
                return true;
            }
            if (event instanceof EntityDamageByEntityEvent damage) {
                damageCooldowns.computeIfAbsent(damage, key -> new ArrayList<>(2))
                        .add(new DamageCooldown(player, cooldownItem, handler.name().equals("SHIELD_BLOCK")));
            } else {
                cooldownManager.putCooldown(player.getUniqueId(), player, cooldownItem);
            }
        }
        return isPrevented(player, preventionManager.getPreventableItem(wrapped), handler.name(),
                event instanceof PlayerInteractEvent ? PreventionType.INTERACTED_ITEM : null);
    }

    private boolean isPrevented(Player player, IPreventableItem item, String handler, PreventionType type) {
        if (item == null || (type != null && !item.types().contains(type))
                || !matchesHandler(item.handlers(), handler) || player.hasPermission("greatcombat.prevention.bypass")) {
            return false;
        }
        configManager.getMessages().onInteract().execute(player, "%item%", item.translation());
        return true;
    }

    @Override
    public <T extends Event> @NotNull Stream<InteractionHandler<T>> getHandlers(@NotNull T event) {
        return cast(handlerMap.get(event.getClass()));
    }

    @Override
    public <T extends Event> InteractionHandler<T> getFirstPredicatedHandler(@NotNull T event) {
        return getHandlers(event).filter(h -> h.predicate().test(event)).findFirst().orElse(null);
    }

    @Override
    public <T extends Event> void handle(@NotNull T event, @NotNull Consumer<T> consumer) {
        consumer.accept(event);
    }

    @SuppressWarnings("unchecked")
    private <T extends Event> Stream<InteractionHandler<T>> cast(List<InteractionHandler<?>> uncasted) {
        return uncasted.stream()
                .map(handler -> (InteractionHandler<T>) handler);
    }

    public void registerDefaults() {
        registerMapping(EntityDamageByEntityEvent.class, newHandler(
                "SHIELD_BLOCK",
                e -> e.getEntity() instanceof Player && e.getDamage(DamageModifier.BLOCKING) < 0,
                e -> (Player) e.getEntity(),
                e -> ((Player) e.getEntity()).getActiveItem()));

        registerMapping(PlayerItemConsumeEvent.class, newHandler(
                "CONSUME", e -> true, PlayerEvent::getPlayer, PlayerItemConsumeEvent::getItem));

        registerMapping(PlayerInteractEvent.class, newHandler(
                "RIGHT_CLICK_AIR", e -> e.getAction() == Action.RIGHT_CLICK_AIR, PlayerEvent::getPlayer, PlayerInteractEvent::getItem));

        registerMapping(PlayerInteractEvent.class, newHandler(
                "RIGHT_CLICK_BLOCK", e -> e.getAction() == Action.RIGHT_CLICK_BLOCK, PlayerEvent::getPlayer, PlayerInteractEvent::getItem));

        registerMapping(PlayerInteractEvent.class, newHandler(
                "LEFT_CLICK_AIR", e -> e.getAction() == Action.LEFT_CLICK_AIR, PlayerEvent::getPlayer, PlayerInteractEvent::getItem));

        registerMapping(PlayerInteractEvent.class, newHandler(
                "LEFT_CLICK_BLOCK", e -> e.getAction() == Action.LEFT_CLICK_BLOCK, PlayerEvent::getPlayer, PlayerInteractEvent::getItem));

        registerMapping(BlockBreakEvent.class, newHandler(
                "BLOCK_BREAK", e -> true, BlockBreakEvent::getPlayer, e -> e.getPlayer().getInventory().getItemInMainHand()));

        registerMapping(EntityResurrectEvent.class, newHandler(
                "RESURRECT", e -> e.getEntity() instanceof Player,
                e -> (Player) e.getEntity(),
                e -> ((Player) e.getEntity()).getInventory().getItemInMainHand(),
                e -> ((Player) e.getEntity()).getInventory().getItemInOffHand()));

        registerMapping(EntityShootBowEvent.class, newHandler(
                "BOW_SHOOT", e -> e.getEntity() instanceof Player,
                e -> (Player) e.getEntity(), EntityShootBowEvent::getBow));

        registerMapping(ProjectileLaunchEvent.class, newHandler(
                "PROJECTILE_LAUNCH", e -> e.getEntity().getShooter() instanceof Player,
                e -> (Player) e.getEntity().getShooter(),
                e -> ((Player) e.getEntity().getShooter()).getInventory().getItemInMainHand(),
                e -> ((Player) e.getEntity().getShooter()).getInventory().getItemInOffHand()));

        registerMapping(EntityDamageByEntityEvent.class, newHandler(
                "PLAYER_HIT_PLAYER", e -> e.getDamager() instanceof Player
                        && e.getEntity() instanceof Player,
                e -> (Player) e.getDamager(),
                e -> ((Player) e.getDamager()).getInventory().getItemInMainHand()));

        registerMapping(EntityDamageByEntityEvent.class, newHandler(
                "PLAYER_HIT_ENTITY", e -> e.getDamager() instanceof Player,
                e -> (Player) e.getDamager(),
                e -> ((Player) e.getDamager()).getInventory().getItemInMainHand()));

        registerMapping(EntityDamageByEntityEvent.class, newHandler(
                "PROJECTILE_HIT_PLAYER",
                e -> e.getEntity() instanceof Player && e.getDamager() instanceof Projectile p
                        && p.getShooter() instanceof Player,
                e -> (Player) ((Projectile) e.getDamager()).getShooter(),
                e -> {
                    Projectile projectile = (Projectile) e.getDamager();
                    if (projectile instanceof Trident trident) {
                        return trident.getItemStack();
                    }
                    return ((Player) projectile.getShooter()).getInventory().getItemInMainHand();
                }));

        registerMapping(PlayerRiptideEvent.class, newHandler(
                "RIPTIDE", e -> true, PlayerRiptideEvent::getPlayer, PlayerRiptideEvent::getItem));

        registerMapping(PlayerFishEvent.class, newHandler(
                "FISHING", e -> true, PlayerEvent::getPlayer,
                e -> e.getPlayer().getInventory().getItemInMainHand()));
    }
}
