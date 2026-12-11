package musicplugin.listener;

import musicplugin.MusicService;
import org.bukkit.Bukkit;
import org.bukkit.GameEvent;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Jukebox;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.world.GenericGameEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

public class JukeboxUsageListener implements Listener {
    private final Plugin plugin;
    private final MusicService musicService;
    private final NamespacedKey musicIdKey;
    private final Map<Integer, Long> lastPlaybackUpdate = new HashMap<>();

    public JukeboxUsageListener(Plugin plugin, MusicService musicService) {
        this.plugin = plugin;
        this.musicService = musicService;
        this.musicIdKey = new NamespacedKey(plugin, "music_id");
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onInsert(PlayerInteractEvent event) {
        var clicked = event.getClickedBlock();
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || clicked == null || clicked.getType() != Material.JUKEBOX
                || !(clicked.getState(false) instanceof Jukebox jukebox) || jukebox.hasRecord()) {
            return;
        }
        Integer id = musicId(event.getItem());
        if (id != null && !musicService.isSavedTrack(id)) {
            event.setCancelled(true);
            event.getPlayer().sendPlainMessage("Пластинка #" + id + " удалена из каталога YourMusic.");
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onHopperInsert(InventoryMoveItemEvent event) {
        if (event.getDestination().getHolder() instanceof Jukebox) {
            Integer id = musicId(event.getItem());
            if (id != null && !musicService.isSavedTrack(id)) {
                event.setCancelled(true);
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayback(GenericGameEvent event) {
        if (event.getEvent() != GameEvent.JUKEBOX_PLAY) {
            return;
        }
        var block = event.getLocation().getBlock();
        if (!(block.getState(false) instanceof Jukebox jukebox)) {
            return;
        }
        Integer id = musicId(jukebox.getRecord());
        if (id == null) {
            return;
        }
        if (!musicService.isSavedTrack(id)) {
            lastPlaybackUpdate.remove(id);
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (block.getState(false) instanceof Jukebox current
                        && Objects.equals(id, musicId(current.getRecord())) && !musicService.isSavedTrack(id)) {
                    current.stopPlaying();
                }
            });
            return;
        }

        // Minecraft repeats the event while the record plays. Limit writes to SQLite.
        long now = System.currentTimeMillis();
        if (now - lastPlaybackUpdate.getOrDefault(id, 0L) >= 10_000) {
            lastPlaybackUpdate.put(id, now);
            musicService.recordPlayback(id, now);
        }
    }

    private Integer musicId(ItemStack item) {
        return item == null ? null : item.getPersistentDataContainer().get(musicIdKey, PersistentDataType.INTEGER);
    }
}
