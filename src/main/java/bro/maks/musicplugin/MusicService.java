package bro.maks.musicplugin;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.file.Path;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.function.IntFunction;
import java.util.function.Supplier;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import bro.maks.musicplugin.sql.MusicRepository;
import bro.maks.musicplugin.storageProvider.StorageProvider;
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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import bro.maks.musicplugin.ZipArchive.ZipFolderService;
import bro.maks.musicplugin.datapack.DataPackService;
import bro.maks.musicplugin.resource.OggImport;
import bro.maks.musicplugin.resource.ResourcePackHasher;
import bro.maks.musicplugin.resource.ResourcePackService;
import bro.maks.musicplugin.sql.TrackData;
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
    private final DataPackService dataPackService;
    private final MusicRepository musicRepository;
    private final StorageProvider storageProvider;
    private final MusicTasks tasks;
    private final boolean usePlayerHost;
    private final Map<Integer, ResourcePackInfo> publishedPacks = new LinkedHashMap<>();

    private final NamespacedKey creatorNameKey;
    private final NamespacedKey creatorIdKey;

    private final NamespacedKey titleKey;
    private final NamespacedKey musicIdKey;
    private final NamespacedKey soundIdKey;
    private final NamespacedKey durationKey;

    public MusicService(Plugin plugin,
                        ResourcePackService resourcePackService,
                        YtDlpService ytDlpService,
                        ZipFolderService zipFolderService,
                        DataPackService dataPackService,
                        MusicRepository musicRepository,
                        StorageProvider storageProvider,
                        MusicTasks tasks,
                        boolean usePlayerHost
    ) {
        this.plugin = Objects.requireNonNull(plugin);
        this.resourcePackService = resourcePackService;
        this.ytDlpService = ytDlpService;
        this.zipFolderService = zipFolderService;
        this.dataPackService = dataPackService;
        this.musicRepository = musicRepository;
        this.storageProvider = Objects.requireNonNull(storageProvider);
        this.tasks = Objects.requireNonNull(tasks);
        this.usePlayerHost = usePlayerHost;

        this.creatorNameKey = new NamespacedKey(plugin, "creator_name");
        this.creatorIdKey = new NamespacedKey(plugin, "creator_UUID");

        this.titleKey = new NamespacedKey(plugin, "title");
        this.musicIdKey = new NamespacedKey(plugin, "music_id");
        this.soundIdKey = new NamespacedKey(plugin, "sound_id");
        this.durationKey = new NamespacedKey(plugin, "duration_seconds");
    }

    public void add(Player player, String link, String title) {
        queueTrack(player, title, () -> new TrackSource(ytDlpService.getInfo(link).getDuration(),
                id -> ytDlpService.downloadAudio(link, id)));
    }

    public void importOgg(Player player, String filename, String title) {
        queueTrack(player, title, () -> {
            OggImport ogg = OggImport.read(plugin.getDataFolder().toPath().resolve("import"), filename);
            return new TrackSource(ogg.duration(), id -> ogg.file());
        });
    }

    private record TrackSource(int duration, IntFunction<Path> audio) {}

    private void queueTrack(Player player, String title, Supplier<TrackSource> prepareTrack) {
        if (!dataPackService.hasSong(1)) {
            player.sendMessage("Датапак YourMusic не загружен. Проверьте журнал сервера.");
            return;
        }

        UUID playerId = player.getUniqueId();
        String creatorPlayerName = player.getName();

        boolean accepted = tasks.submit(player, () -> {
            TrackSource track = prepareTrack.get();
            int duration = track.duration();
            if (duration > 10 * 60) {
                tasks.reply(playerId, online -> online.sendMessage("Слишком длинное аудио"));
                return;
            }

            int musicId = musicRepository.nextId();
            if (!checkSongOnServer(musicId)) {
                tasks.reply(playerId, online -> online.sendMessage(
                        musicId > DataPackService.SLOT_COUNT
                                ? "Все слоты YourMusic исчерпаны."
                                : "Серверный слот для песни " + musicId + " не загружен."
                ));
                return;
            }

            Path oggFile = track.audio().apply(musicId);
            resourcePackService.createTrackPack(musicId, oggFile, title);
            try {
                ytDlpService.ensureMono(resourcePackService.soundFile(musicId));
            } catch (IOException e) {
                throw new UncheckedIOException("Couldn't prepare positional audio for track " + musicId, e);
            }
            File zip = zipFolderService.toZip(resourcePackService.getSrc(), resourcePackService.getDst(), musicId);
            String sha1 = ResourcePackHasher.sha1Hex(zip);
            URI uri = storageProvider.upload(zip.getName(), zip.toPath());
            try {
                musicRepository.insertIntoRecordsBase(musicId, title, duration, creatorPlayerName);
            } catch (RuntimeException e) {
                try {
                    storageProvider.delete(zip.getName());
                } catch (RuntimeException cleanupFailure) {
                    e.addSuppressed(cleanupFailure);
                }
                throw e;
            }

            ResourcePackInfo pack = packInfo(musicId, uri, sha1);
            if (plugin.isEnabled()) {
                Bukkit.getScheduler().runTask(plugin, () -> {
                    publishedPacks.put(musicId, pack);
                    for (Player online : Bukkit.getOnlinePlayers()) {
                        sendPacks(online, List.of(pack));
                    }
                    giveDisc(playerId, musicId, title, creatorPlayerName, duration);
                });
            }
        });
        if (accepted) {
            player.sendMessage("Пластинка " + title + " обрабатывается.");
        }
    }

    private boolean checkSongOnServer(int musicId) {
        if (musicId < 1 || musicId > DataPackService.SLOT_COUNT) {
            return false;
        }
        try {
            return Bukkit.getScheduler().callSyncMethod(plugin, () -> dataPackService.hasSong(musicId)).get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while checking the jukebox registry", e);
        } catch (ExecutionException e) {
            throw new IllegalStateException("Could not check the jukebox registry", e.getCause());
        }
    }

    public void restorePublishedPacks() {
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            Map<Integer, ResourcePackInfo> restored = new LinkedHashMap<>();
            for (TrackData track : musicRepository.listRecords()) {
                int id = track.getId();
                try {
                    String fileName = id + ".zip";
                    var pack = storageProvider.findPack(fileName).orElse(null);
                    if (pack == null) {
                        continue;
                    }
                    resourcePackService.recoverTrackSource(id, pack.file());
                    boolean audioChanged = ytDlpService.ensureMono(resourcePackService.soundFile(id));
                    boolean definitionChanged = resourcePackService.writeSoundDefinition(id);
                    boolean titleChanged = resourcePackService.writeTrackTitle(id, track.getTitle());
                    if (audioChanged || definitionChanged || titleChanged
                            || !resourcePackService.hasCurrentMetadata(id, pack.file())) {
                        File zip = zipFolderService.toZip(resourcePackService.getSrc(), resourcePackService.getDst(), id);
                        String sha1 = ResourcePackHasher.sha1Hex(zip);
                        URI uri = storageProvider.upload(fileName, zip.toPath());
                        restored.put(id, packInfo(id, uri, sha1));
                    } else {
                        restored.put(id, packInfo(id, pack.uri(), pack.sha1()));
                    }
                } catch (IOException | RuntimeException e) {
                    logger.warn("Could not restore resource pack for track {}", id, e);
                }
            }
            if (plugin.isEnabled()) {
                Bukkit.getScheduler().runTask(plugin, () -> {
                    restored.keySet().removeAll(publishedPacks.keySet());
                    publishedPacks.putAll(restored);
                    for (Player player : Bukkit.getOnlinePlayers()) {
                        sendPacks(player, List.copyOf(restored.values()));
                    }
                });
            }
        });
    }

    public void sendPublishedPacks(Player player) {
        sendPacks(player, List.copyOf(publishedPacks.values()));
    }

    private static ResourcePackInfo packInfo(int musicId, URI uri, String sha1) {
        UUID packId = UUID.nameUUIDFromBytes(("YourMusic:" + musicId).getBytes(StandardCharsets.UTF_8));
        return ResourcePackInfo.resourcePackInfo().id(packId).uri(uri).hash(sha1).build();
    }

    private void sendPacks(Player player, List<ResourcePackInfo> packs) {
        if (packs.isEmpty()) {
            return;
        }
        var host = usePlayerHost ? player.getConnection().getVirtualHost() : null;
        if (host != null) {
            packs = packs.stream().map(pack -> withPlayerHost(pack, host.getHostString())).toList();
        }
        player.sendResourcePacks(ResourcePackRequest.resourcePackRequest()
                .packs(packs)
                .prompt(Component.text("Загрузите ресурспаки YourMusic, чтобы слышать музыку."))
                .required(false)
                .build());
    }

    private static ResourcePackInfo withPlayerHost(ResourcePackInfo pack, String host) {
        URI source = pack.uri();
        try {
            URI uri = new URI(source.getScheme(), null, host, source.getPort(), source.getPath(), null, null);
            return ResourcePackInfo.resourcePackInfo().id(pack.id()).uri(uri).hash(pack.hash()).build();
        } catch (URISyntaxException e) {
            return pack;
        }
    }

    private void giveDisc(UUID playerId, int musicId, String title, String creatorPlayerName, int duration) {
        Player player = Bukkit.getPlayer(playerId);
        if (player == null) {
            logger.info("Skipping custom disc delivery: playerId={} is offline, musicId={}", playerId, musicId);
            return;
        }

        int min = duration / 60;
        int seconds = duration % 60;
        String soundId = MusicPluginIds.soundEventId(musicId);
        ItemStack record = new ItemStack(Material.MUSIC_DISC_CAT);
        ItemMeta meta = record.getItemMeta();

        JukeboxPlayableComponent jukeboxPlayable = meta.getJukeboxPlayable();
        NamespacedKey songKey = new NamespacedKey(MusicPluginIds.NAMESPACE, String.valueOf(musicId));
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
                Component.text("Creator: " + creatorPlayerName),
                Component.text("Длительность: " + min + " " + getMinCaseForm(min) + ", " + seconds + " " + getSecondCaseForm(seconds))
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
                PersistentDataType.INTEGER,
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

        Integer musicId = meta.getPersistentDataContainer().get(
                musicIdKey,
                PersistentDataType.INTEGER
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
