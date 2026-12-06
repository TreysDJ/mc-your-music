package bro.maks.musicplugin;

import bro.maks.musicplugin.ytdlp.YtDlpService;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.logging.Level;

public final class MusicTasks implements AutoCloseable {
    private final Plugin plugin;
    private final ThreadPoolExecutor executor = new ThreadPoolExecutor(
            2, 2, 0, TimeUnit.SECONDS, new ArrayBlockingQueue<>(16),
            Thread.ofPlatform().daemon().name("YourMusic-worker-", 1).factory()
    );

    public MusicTasks(Plugin plugin) {
        this.plugin = plugin;
    }

    public boolean submit(Player player, Runnable task) {
        UUID playerId = player.getUniqueId();
        try {
            executor.execute(() -> {
                try {
                    task.run();
                } catch (YtDlpService.RequestRejected e) {
                    plugin.getLogger().warning(e.getMessage());
                    reply(playerId, online -> online.sendMessage(e.getMessage()));
                } catch (RuntimeException e) {
                    plugin.getLogger().log(Level.WARNING, "Ошибка при выполнении команды музыки", e);
                    reply(playerId, online -> online.sendMessage("Не удалось выполнить команду музыки. Подробности в журнале сервера."));
                }
            });
            return true;
        } catch (RejectedExecutionException e) {
            player.sendMessage("Очередь обработки музыки заполнена. Попробуйте позже.");
            return false;
        }
    }

    public void reply(UUID playerId, Consumer<Player> action) {
        if (plugin.isEnabled()) {
            Bukkit.getScheduler().runTask(plugin, () -> {
                Player player = Bukkit.getPlayer(playerId);
                if (player != null) {
                    action.accept(player);
                }
            });
        }
    }

    @Override
    public void close() {
        executor.shutdownNow();
    }
}
