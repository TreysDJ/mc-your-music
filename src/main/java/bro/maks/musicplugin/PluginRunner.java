package bro.maks.musicplugin;

import java.net.URI;
import java.nio.file.Path;
import java.nio.file.Paths;

import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;

import bro.maks.musicplugin.command.MediaInfoCommand;
import bro.maks.musicplugin.command.MusicAddCommand;
import bro.maks.musicplugin.command.MusicRecordInfoCommand;
import bro.maks.musicplugin.command.MusicRootCommand;
import bro.maks.musicplugin.datapack.DataPackService;
import bro.maks.musicplugin.object.ObjectStorageService;
import bro.maks.musicplugin.listener.PlayerJoinListener;
import bro.maks.musicplugin.object.S3EndpointProvider;
import bro.maks.musicplugin.object.YandexS3EndpointProvider;
import bro.maks.musicplugin.resource.ResourcePackService;
import bro.maks.musicplugin.ZipArchive.ZipFolderService;
import bro.maks.musicplugin.ytdlp.YtDlpService;

import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;

public class PluginRunner extends JavaPlugin {

    @Override
    public void onEnable() {
        Bukkit.getPluginManager().registerEvents(new PlayerJoinListener(), this);
        Path pluginFolder = Paths.get("/Users/dmitryalexandrov/IdeaProjects/maks/mc-your-music");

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
                "mc-your-music"
        );

        MusicService musicService = new MusicService(this, resourcePackService, ytDlpService, zipFolder, objectStorageService, dataPackService);
        MusicAddCommand musicAddCommand = new MusicAddCommand(musicService, ytDlpService);
        MusicRecordInfoCommand musicRecordInfoCommand = new MusicRecordInfoCommand(musicService);
        MediaInfoCommand mediaInfoCommand = new MediaInfoCommand(ytDlpService);
        MusicRootCommand musicRootCommand = new MusicRootCommand(musicAddCommand, musicRecordInfoCommand, mediaInfoCommand);

        this.getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, commands -> {
            commands.registrar().register(musicRootCommand.createCommand().build());
        });
    }
}
