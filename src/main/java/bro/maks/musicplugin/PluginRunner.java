package bro.maks.musicplugin;

import bro.maks.musicplugin.ZipArchive.ZipFolderService;
import bro.maks.musicplugin.command.*;
import bro.maks.musicplugin.datapack.DataPackService;
import bro.maks.musicplugin.listener.PlayerJoinListener;
import bro.maks.musicplugin.object.ObjectStorageService;
import bro.maks.musicplugin.object.S3EndpointProvider;
import bro.maks.musicplugin.object.YandexS3EndpointProvider;
import bro.maks.musicplugin.resource.ResourcePackService;
import bro.maks.musicplugin.sql.MusicRepository;
import bro.maks.musicplugin.ytdlp.YtDlpService;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;

import javax.sql.DataSource;
import java.net.URI;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Objects;

public class PluginRunner extends JavaPlugin {
    private HikariDataSource config;

    @Override
    public void onEnable() {
        HikariDataSource config = new HikariDataSource();

        config.setJdbcUrl("jdbc:postgresql://localhost:5433/mydb");
        config.setUsername("postgres");
        config.setPassword("mysecretpassword");
        config.setDriverClassName("org.postgresql.Driver");

        this.config = new HikariDataSource(config);

        Bukkit.getPluginManager().registerEvents(new PlayerJoinListener(), this);
        Path pluginFolder = Paths.get("C:/Users/Blinky/IdeaProjects/mc-your-music");

        Path srcResourcePackFolder = pluginFolder.resolve("generated-resource-packs");
        Path dstResourcePackFolder = pluginFolder.resolve("server");

        Path srcDataPackFolder = pluginFolder.resolve("generated-data-packs");
        Path dstDataPackFolder = pluginFolder
                .resolve("server")
                .resolve("world")
                .resolve("datapacks");

        Path downloadFolder = pluginFolder.resolve("yt_dlp");

        YtDlpService ytDlpService = new YtDlpService(downloadFolder);
        ResourcePackService resourcePackService = new ResourcePackService(srcResourcePackFolder, dstResourcePackFolder);
        DataPackService dataPackService = new DataPackService(srcDataPackFolder, dstDataPackFolder);
        Bukkit.getScheduler().runTask(this, dataPackService::ensureEnabled);
        ZipFolderService zipFolder = new ZipFolderService();

        S3EndpointProvider endpointProvider = new YandexS3EndpointProvider(
                URI.create("https://storage.yandexcloud.net"),
                "ru-central1"
        );

        ObjectStorageService objectStorageService = new ObjectStorageService(
                endpointProvider,
                Objects.requireNonNull(System.getenv("S3_BUCKET")),
                Objects.requireNonNull(System.getenv("S3_ACCESS_KEY_ID")),
                Objects.requireNonNull(System.getenv("S3_SECRET_ACCESS_KEY"))
        );

        MusicRepository musicRepository = new MusicRepository(this.config);
        MusicService musicService = new MusicService(this, resourcePackService, ytDlpService, zipFolder, objectStorageService, dataPackService, musicRepository);
        MusicAddCommand musicAddCommand = new MusicAddCommand(musicService, ytDlpService);
        MusicRecordInfoCommand musicRecordInfoCommand = new MusicRecordInfoCommand(musicService);
        MediaInfoCommand mediaInfoCommand = new MediaInfoCommand(ytDlpService);

        PrintRecordsCommand printRecords = new PrintRecordsCommand(musicRepository);
        UpdateRecordsCommand updateRecords = new UpdateRecordsCommand(musicRepository);
        MusicRootCommand musicRootCommand = new MusicRootCommand(musicAddCommand, musicRecordInfoCommand, mediaInfoCommand, printRecords, updateRecords);

        this.getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, commands -> {
            commands.registrar().register(musicRootCommand.createCommand().build());
        });
    }
}
