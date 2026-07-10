package bro.maks.musicplugin;

import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Path;
import java.sql.*;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import bro.maks.musicplugin.sql.MusicRepository;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.components.JukeboxPlayableComponent;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import bro.maks.musicplugin.ZipArchive.ZipFolderService;
import bro.maks.musicplugin.datapack.DataPackService;
import bro.maks.musicplugin.object.ObjectStorageService;
import bro.maks.musicplugin.resource.ResourcePackHasher;
import bro.maks.musicplugin.resource.ResourcePackService;
import bro.maks.musicplugin.ytdlp.YtDlpService;
import net.kyori.adventure.resource.ResourcePackInfo;
import net.kyori.adventure.resource.ResourcePackRequest;
import net.kyori.adventure.text.Component;

public final class MusicService {
    private final Logger logger = LoggerFactory.getLogger(MusicService.class);

    private final Plugin plugin;
    private final ResourcePackService resourcePackService;
    private final YtDlpService ytDlpService;
    private final ZipFolderService zipFolderService;
    private final ObjectStorageService objectStorageService;
    private final DataPackService dataPackService;
    private final MusicRepository musicRepository;

    private final NamespacedKey creatorNameKey;
    private final NamespacedKey creatorIdKey;

    private final NamespacedKey titleKey;
    private final NamespacedKey musicIdKey;
    private final NamespacedKey soundIdKey;
    private final NamespacedKey durationKey;

    public MusicService(Plugin plugin, ResourcePackService resourcePackService, YtDlpService ytDlpService, ZipFolderService zipFolderService, ObjectStorageService objectStorageService, DataPackService dataPackService, MusicRepository musicRepository) {
        this.plugin = Objects.requireNonNull(plugin);
        this.resourcePackService = resourcePackService;
        this.ytDlpService = ytDlpService;
        this.zipFolderService = zipFolderService;
        this.objectStorageService = objectStorageService;
        this.dataPackService = dataPackService;
        this.musicRepository = musicRepository;

        this.creatorNameKey = new NamespacedKey(plugin, "creator_name");
        this.creatorIdKey = new NamespacedKey(plugin, "creator_UUID");

        this.titleKey = new NamespacedKey(plugin, "title");
        this.musicIdKey = new NamespacedKey(plugin, "music_id");
        this.soundIdKey = new NamespacedKey(plugin, "sound_id");
        this.durationKey = new NamespacedKey(plugin, "duration_seconds");
    }

    public void add(Player player, String link, String title, Integer duration) throws IOException, InterruptedException {
        String musicId = generateMusicId();
        String soundId = MusicPluginIds.soundEventId(MusicPluginIds.TEST_SLOT_ID);

        String creatorPlayerName = player.getName();

        int min = duration / 60;
        int seconds = duration - min * 60;

        if (min > 8) {
            player.sendMessage("Слишком длинное аудио");
            return;
        }

        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            Path oggFile = ytDlpService.downloadAudio(link, musicId);
            logger.info("Audio downloaded: musicId={}, link={}, oggFile={}", musicId, link, oggFile);

            Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
                resourcePackService.createTrackPack(musicId, oggFile);
                logger.info("Resource pack created: musicId={}", musicId);

                Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
                    File zipResourcePack;
                    try {
                        zipResourcePack = zipFolderService.toZip(resourcePackService.getSrc(), resourcePackService.getDst(), musicId);
                    } catch (Exception e) {
                        throw new RuntimeException("Couldn't convert resourcepack to zip", e);
                    }
                    String sha1Hash = ResourcePackHasher.sha1Hex(zipResourcePack);

                    Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
                        dataPackService.writeJukeboxSong(musicId, title, duration);
                        logger.info("Data pack updated: musicId={}", musicId);

                        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
                            URI uploadedPackURL = objectStorageService.upload(zipResourcePack, "application/zip", zipResourcePack.getName());
                            logger.info("Resource pack uploaded: musicId={}, url={}", musicId, uploadedPackURL);

                            Bukkit.getScheduler().runTask(plugin, () -> {
                                UUID playerId = player.getUniqueId();
                                musicRepository.insertIntoRecordsBase(title, duration, player.getName());
                                giveDisc(playerId, uploadedPackURL, sha1Hash, musicId, soundId, title, creatorPlayerName, min, seconds, duration);
                                musicRepository.insertIntoRecordsBase(title, duration, player.getName());
                            });
                        });
                    });
                });
            });
        });
    }

    private void giveDisc(@NotNull UUID playerId,
                          @NotNull URI uploadedPackURL,
                          @NotNull String sha1Hash,
                          @NotNull String musicId,
                          @NotNull String soundId,
                          @NotNull String title,
                          @NotNull String creatorPlayerName,
                          int min,
                          int seconds,
                          int duration) {
        Objects.requireNonNull(playerId);
        Objects.requireNonNull(uploadedPackURL);
        Objects.requireNonNull(sha1Hash);
        Objects.requireNonNull(musicId);
        Objects.requireNonNull(soundId);
        Objects.requireNonNull(title);
        Objects.requireNonNull(creatorPlayerName);

        logger.info("Giving disc: musicId={}", musicId);

        ResourcePackInfo packInfo = ResourcePackInfo.resourcePackInfo()
                .uri(uploadedPackURL)
                .hash(sha1Hash)
                .build();
        for (Player pl : Bukkit.getOnlinePlayers()) {
            logger.info("Sending resource pack: player={}, resourcePackURL={}", pl.getName(), uploadedPackURL);

            ResourcePackRequest request = ResourcePackRequest.resourcePackRequest()
                    .packs(packInfo)
                    .prompt(Component.text("Пожалуйста загрузите новый ресурпак для музыки!!!!!!"))
                    .required(true)
                    .build();
            pl.sendResourcePacks(request);
        }

        Player player = Bukkit.getPlayer(playerId);
        if (player == null) {
            logger.info("Skipping custom disc delivery: playerId={} is offline, musicId={}", playerId, musicId);
            return;
        }

        ItemStack record = new ItemStack(Material.MUSIC_DISC_CAT);
        ItemMeta meta = record.getItemMeta();

        JukeboxPlayableComponent jukeboxPlayable = meta.getJukeboxPlayable();
        NamespacedKey songKey = new NamespacedKey(MusicPluginIds.NAMESPACE, MusicPluginIds.TEST_SLOT_ID);
        boolean songPresent = Registry.JUKEBOX_SONG.get(songKey) != null;
        logger.info("Checking jukebox song registry: key={}, present={}", songKey, songPresent);
        if (!songPresent) {
            logger.error("Skipping custom disc delivery: jukebox song is not registered, key={}", songKey);
            player.sendMessage("Не удалось найти серверный слот песни. Перезапусти сервер после установки datapack: " + songKey);
            return;
        }

        jukeboxPlayable.setSongKey(songKey);
        meta.setJukeboxPlayable(jukeboxPlayable);

        meta.displayName(Component.text(title));

        meta.lore(List.of(
                Component.text("Custom music record"),
                Component.text("Creator: " + creatorPlayerName)
        ));

        meta.lore(List.of(
                (Component.text("Длительность: " + min + " " + getMinCaseForm(min) + ", " + seconds + " " + getSecondCaseForm(seconds)))
        ));

        PersistentDataContainer dataContainer = meta.getPersistentDataContainer();
        dataContainer.set(
                titleKey,
                PersistentDataType.STRING,
                title
        );

        dataContainer.set(
                creatorNameKey,
                PersistentDataType.STRING,
                creatorPlayerName
        );

        dataContainer.set(
                creatorIdKey,
                PersistentDataType.STRING,
                String.valueOf(player.getUniqueId())
        );

        dataContainer.set(
                musicIdKey,
                PersistentDataType.STRING,
                musicId
        );

        dataContainer.set(
                soundIdKey,
                PersistentDataType.STRING,
                soundId
        );

        dataContainer.set(
                durationKey,
                PersistentDataType.INTEGER,
                duration
        );
        record.setItemMeta(meta);

        player.getInventory().addItem(record);
        player.sendMessage(ChatColor.WHITE + "Пластинка " + ChatColor.YELLOW + title + ChatColor.WHITE + " выдана");
    }

    public void info(Player player) {
        ItemStack item = player.getInventory().getItemInMainHand();

        if (item.getType().isAir()) {
            player.sendMessage("Возьмите пластинку в руку");
            return;
        }

        ItemMeta meta = item.getItemMeta();

        if (meta == null) {
            player.sendMessage("Вы не держите в руках пластинку");
            return;
        }

        String creatorName = meta.getPersistentDataContainer().get(
                this.creatorNameKey,
                PersistentDataType.STRING
        );

        String creatorId = meta.getPersistentDataContainer().get(
                creatorIdKey,
                PersistentDataType.STRING
        );

        String title = meta.getPersistentDataContainer().get(
                titleKey,
                PersistentDataType.STRING
        );

        String musicId = meta.getPersistentDataContainer().get(
                musicIdKey,
                PersistentDataType.STRING
        );

        if (musicId == null) {
            player.sendMessage("Это не пластинка от плагина");
            return;
        }

        String soundId = meta.getPersistentDataContainer().get(
                soundIdKey,
                PersistentDataType.STRING
        );

        Integer duration = meta.getPersistentDataContainer().get(
                durationKey,
                PersistentDataType.INTEGER
        );
        player.sendMessage(ChatColor.YELLOW + "Создатель: " + ChatColor.WHITE + creatorName);
        player.sendMessage(ChatColor.YELLOW + "Трек: " + ChatColor.WHITE + title);
        player.sendMessage(ChatColor.YELLOW + "ID трека: " + ChatColor.WHITE + soundId);
        player.sendMessage(ChatColor.YELLOW + "Длительность " + ChatColor.WHITE + duration);
    }

    private static String generateMusicId() {
        UUID id = UUID.randomUUID();
        return "track_" + id.toString().replace("-", "");
    }

    private static String getMinCaseForm(int min) {
        int lastChar = min % 10;
        int lastTwoChar = min % 100;

        if (lastTwoChar >= 11 && lastTwoChar <= 14) {
            return "минут";
        }

        return switch (lastChar) {
            case 1 -> "минута";
            case 2, 3, 4 -> "минуты";
            default -> "минут";
        };
    }

    private static String getSecondCaseForm(int seconds) {
        int lastChar = seconds % 10;
        int lastTwoChar = seconds % 100;

        if (lastTwoChar >= 11 && lastTwoChar <= 14) {
            return "секунд";
        }

        return switch (lastChar) {
            case 1 -> "секунда";
            case 2, 3, 4 -> "секунды";
            default -> "секунд";
        };
    }
}
