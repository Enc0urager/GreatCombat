package dev.enco.greatcombat.core.actions.impl;

import dev.enco.greatcombat.core.actions.Action;
import dev.enco.greatcombat.core.actions.context.TitleContext;
import dev.enco.greatcombat.core.utils.Placeholders;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

public class BroadcastTitleAction implements Action<TitleContext> {
    @Override
    public void execute(@NotNull Player player, TitleContext context, String... replacement) {
        String title = Placeholders.parseLocals(context.title(), replacement);
        String subtitle = Placeholders.parseLocals(context.subtitle(), replacement);
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.sendTitle(Placeholders.replace(p, title), Placeholders.replace(p, subtitle),
                    context.fadeIn(), context.stayIn(), context.fadeOut());
        }
    }
}
