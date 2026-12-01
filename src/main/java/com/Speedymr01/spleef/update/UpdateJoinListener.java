package com.Speedymr01.spleef.update;

import com.Speedymr01.spleef.SpleefPlugin;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

/**
 * Reminds operators that a downloaded Spleef update is waiting to be installed.
 *
 * <p>The message is sent two seconds after the join so it lands after the join screen and
 * any "player joined" chat spam. It is repeated on every join until the update is installed.
 */
public final class UpdateJoinListener implements Listener {

    private static final long DELAY_TICKS = 40L;

    private final SpleefPlugin plugin;
    private final UpdateChecker checker;

    public UpdateJoinListener(SpleefPlugin plugin, UpdateChecker checker) {
        this.plugin = plugin;
        this.checker = checker;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerJoin(PlayerJoinEvent event) {
        if (!checker.isEnabled() || !checker.isNotifyOpsOnJoin() || !checker.hasPending()) {
            return;
        }

        Player player = event.getPlayer();
        if (!player.hasPermission("spleef.update")) {
            return;
        }

        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            if (checker.hasPending() && player.isOnline()) {
                player.sendMessage(checker.buildJoinNotice());
            }
        }, DELAY_TICKS);
    }
}
