package musicplugin;

import musicplugin.ZipArchive.ZipFolderService;
import musicplugin.command.*;
import musicplugin.datapack.DataPackService;
import musicplugin.listener.JukeboxUsageListener;
import musicplugin.listener.PlayerJoinListener;
import musicplugin.resource.ResourcePackService;
import musicplugin.sql.MusicDatabase;
import musicplugin.sql.MusicRepository;
import musicplugin.storageProvider.LocalHttpStorage;
import musicplugin.storageProvider.StorageProvider;
import musicplugin.ytdlp.YtDlpService;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.net.BindException;
import java.net.URI;
import java.nio.file.Path;
import java.util.logging.Level;

public class PluginRunner extends JavaPlugin {
    private StorageProvider storageProvider;
    private MusicTasks tasks;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        Path pluginFolder = getDataFolder().toPath();
        String publicUrl = getConfig().getString("storage.local-http.public-url", "").trim();
        YtDlpService ytDlpService;
        MusicRepository musicRepository;
        DataPackService dataPackService = new DataPackService();
        try {
            if (!dataPackService.hasSong(1)) {
                throw new IllegalStateException("The YourMusic jukebox datapack was not loaded by Paper");
            }
            this.storageProvider = createStorageProvider(publicUrl);
            musicRepository = new MusicRepository(MusicDatabase.open(
                    pluginFolder.resolve("yourmusic.db"),
                    getConfig().getString("database.postgresql.jdbc-url"),
                    getConfig().getString("database.postgresql.username"),
                    getConfig().getString("database.postgresql.password")));
            ytDlpService = new YtDlpService(pluginFolder.resolve("yt_dlp"),
                    getConfig().getBoolean("media.auto-install", true));
        } catch (Exception e) {
            getLogger().log(Level.SEVERE, "Не удалось запустить YourMusic", e);
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        Path srcResourcePackFolder = pluginFolder.resolve("generated-resource-packs");
        Path dstResourcePackFolder = pluginFolder.resolve("archives");
        int radius = Math.clamp(getConfig().getInt("playback.radius-blocks", 40), 1, 64);
        ResourcePackService resourcePackService = new ResourcePackService(srcResourcePackFolder, dstResourcePackFolder,
                radius);
        ZipFolderService zipFolder = new ZipFolderService();

        this.tasks = new MusicTasks(this);
        MusicService musicService = new MusicService(
                this,
                resourcePackService,
                ytDlpService,
                zipFolder,
                dataPackService,
                musicRepository,
                storageProvider,
                tasks,
                publicUrl.isEmpty()
        );
        Bukkit.getPluginManager().registerEvents(new PlayerJoinListener(musicService), this);
        Bukkit.getPluginManager().registerEvents(new JukeboxUsageListener(this, musicService), this);
        musicService.restorePublishedPacks();

        MusicAddCommand musicAddCommand = new MusicAddCommand(musicService);
        MusicRecordInfoCommand musicRecordInfoCommand = new MusicRecordInfoCommand(musicService);
        MediaInfoCommand mediaInfoCommand = new MediaInfoCommand(ytDlpService, tasks);

        PrintRecordsCommand printRecords = new PrintRecordsCommand(musicRepository, tasks);
        UpdateRecordsCommand updateRecords = new UpdateRecordsCommand(musicRepository, tasks);
        MusicRootCommand musicRootCommand = new MusicRootCommand(
                musicAddCommand,
                musicRecordInfoCommand,
                mediaInfoCommand,
                printRecords,
                new GetRecordCommand(musicService),
                new DeleteRecordCommand(musicService),
                updateRecords
        );

        this.getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, commands ->
                commands.registrar().register(musicRootCommand.createCommand().build())
        );
    }

    private StorageProvider createStorageProvider(String publicUrl) throws IOException {
        String bindHost = getConfig().getString("storage.local-http.bind-host", "0.0.0.0");
        int port = getConfig().getInt("storage.local-http.port", 8080);
        if (port < 1 || port > 65535) {
            throw new IllegalArgumentException("storage.local-http.port must be between 1 and 65535");
        }
        String baseUrl = publicUrl.isEmpty() ? "http://localhost:" + port : URI.create(publicUrl).toString();
        try {
            var storage = new LocalHttpStorage(getDataFolder().toPath().resolve("packs"), bindHost, port, baseUrl);
            getLogger().info(publicUrl.isEmpty()
                    ? "Resource packs use the address players join with, on HTTP port " + port
                      + ". Set storage.local-http.public-url for a proxy or different public address."
                    : "Resource pack base URL: " + baseUrl);
            return storage;
        } catch (BindException e) {
            throw new IOException("Cannot listen on " + bindHost + ":" + port
                    + ". Choose an available storage.local-http.port in config.yml.", e);
        }
    }

    @Override
    public void onDisable() {
        if (tasks != null) {
            tasks.close();
        }
        if (storageProvider != null) {
            storageProvider.close();
        }
    }
}
