package bro.maks.musicplugin.listener;

import org.bukkit.ChatColor;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.jetbrains.annotations.NotNull;

public class PlayerJoinListener implements Listener {
    @EventHandler
    public void onPlayerJoin(@NotNull PlayerJoinEvent event) {
        event.getPlayer().sendMessage(ChatColor.GREEN + "Пруэт, " + ChatColor.GOLD + event.getPlayer().getName() + ChatColor.GREEN + "!");
    }
}
