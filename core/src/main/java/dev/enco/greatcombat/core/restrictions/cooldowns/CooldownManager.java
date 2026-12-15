package dev.enco.greatcombat.core.restrictions.cooldowns;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.RemovalCause;
import com.github.benmanes.caffeine.cache.Scheduler;
import com.google.common.collect.ImmutableMap;
import com.google.inject.Inject;
import com.google.inject.Singleton;
import dev.enco.greatcombat.api.managers.ICooldownManager;
import dev.enco.greatcombat.api.managers.IMetaManager;
import dev.enco.greatcombat.api.managers.ITaskManager;
import dev.enco.greatcombat.api.models.ICooldownItem;
import dev.enco.greatcombat.api.models.IWrappedItem;
import dev.enco.greatcombat.core.config.ConfigManager;
import dev.enco.greatcombat.core.config.settings.Locale;
import dev.enco.greatcombat.core.restrictions.CheckerHandle;
import dev.enco.greatcombat.core.restrictions.WrappedItem;
import dev.enco.greatcombat.core.utils.ItemUtils;
import dev.enco.greatcombat.core.utils.LangUtils;
import dev.enco.greatcombat.core.utils.colorizer.Colorizer;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.util.*;
import java.util.concurrent.TimeUnit;

@Singleton
public class CooldownManager implements ICooldownManager {
    private ImmutableMap<ICooldownItem, Cache<UUID, Long>> itemsCooldowns;
    private final Map<String, ICooldownItem> idsRefs = new HashMap<>();
    private final IMetaManager metaManager;
    private final ITaskManager taskManager;

    @Inject
    public CooldownManager(IMetaManager metaManager, ITaskManager taskManager, ConfigManager configManager) {
        this.metaManager = metaManager;
        this.taskManager = taskManager;
        setupCooldownItems(configManager);
    }

    @Override
    public ICooldownItem getCooldownItem(@NotNull ItemStack i) {
        WrappedItem wrapped = WrappedItem.wrap(i);
        return getCooldownItem(wrapped);
    }

    @Override
    public ICooldownItem getCooldownItem(@NotNull IWrappedItem wrapped) {
        for (ICooldownItem item : itemsCooldowns.keySet()) {
            if (metaManager.isSimilar(item.wrappedItem(), wrapped, item.checkedMetas())) {
                return item;
            }
        }
        return null;
    }

    public void setupCooldownItems(ConfigManager configManager) {
        FileConfiguration config = configManager.getMainConfig();
        final Locale locale = configManager.getLocale(); // Что касается ленгхелпера
        ConfigurationSection section = config.getConfigurationSection("items-cooldowns");
        Map<ICooldownItem, Cache<UUID, Long>> temp = new HashMap<>();
        for (String key : section.getKeys(false)) {
            ConfigurationSection itemSection = section.getConfigurationSection(key);

            Set<String> handlers = new HashSet<>(itemSection.getStringList("handlers"));

            List<String> metaKeys = itemSection.getStringList("checked-meta");
            int size = metaKeys.size();
            CheckerHandle[] handles = new CheckerHandle[size];

            for (int i = 0; i < size; i++) {
                handles[i] = (CheckerHandle) metaManager.getByID(metaKeys.get(i));
            }

            int time = itemSection.getInt("time");
            ItemStack itemStack = ItemUtils.decode(itemSection.getString("base64"));
            String translation = Colorizer.colorize(LangUtils.getTranslation(itemSection.getString("translation"), itemStack));

            CooldownItem item = new CooldownItem(
                    WrappedItem.wrap(itemStack),
                    translation,
                    handles,
                    handlers,
                    time,
                    itemSection.getBoolean("set-material-cooldown"),
                    new HashSet<>(itemSection.getStringList("linked-items"))
            );
            idsRefs.put(key, item);
            temp.put(item, Caffeine.newBuilder()
                    .expireAfterWrite(time, TimeUnit.SECONDS)
                    .scheduler(Scheduler.systemScheduler())
                    .removalListener(((k, v, cause) -> {
                        if (cause == RemovalCause.EXPIRED) {
                            Player player = Bukkit.getPlayer((UUID) k);
                            if (player == null || !player.isOnline()) {
                                return;
                            }
                            configManager.getMessages().onCooldownExpired().execute(player, "%item%", translation);
                        }
                    }))
                    .build());
        }
        itemsCooldowns = ImmutableMap.copyOf(temp);
    }

    @Override
    public boolean hasCooldown(@NotNull UUID playerUUID, @NotNull ICooldownItem item) {
        return itemsCooldowns.get(item).getIfPresent(playerUUID) != null;
    }

    @Override
    public int getCooldownTime(@NotNull UUID playerUUID, @NotNull ICooldownItem item) {
        long startTime = itemsCooldowns.get(item).getIfPresent(playerUUID);
        long leftTime = System.currentTimeMillis() - startTime;
        long remainingTime = item.time() * 1000L - leftTime;
        return (int) (remainingTime / 1000L);
    }

    @Override
    public void putCooldown(@NotNull UUID playerUUID, @NotNull Player player, @NotNull ICooldownItem item) {
        setCooldown(playerUUID, player, item);
        for (String id : item.linkedItems()) {
            setCooldown(playerUUID, player, idsRefs.get(id));
        }
    }

    private void setCooldown(UUID playerUUID, Player player, ICooldownItem item) {
        itemsCooldowns.get(item).put(playerUUID, System.currentTimeMillis());
        if (item.setMaterialCooldown()) {
            taskManager.getGlobalScheduler().runLater(() ->
                    player.setCooldown(
                            item.wrappedItem().itemStack().getType(), item.time() * 20
                    ), 1L
            );
        }
    }

    @Override
    public void clearPlayerCooldowns(@NotNull Player player) {
        for (Map.Entry<ICooldownItem, Cache<UUID, Long>> entry : itemsCooldowns.entrySet()) {
            player.setCooldown(entry.getKey().wrappedItem().itemStack().getType(), 0);
            entry.getValue().invalidate(player.getUniqueId());
        }
    }
}
