package musicplugin;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.file.Path;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.IntFunction;
import java.util.function.Supplier;
import java.util.stream.IntStream;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import musicplugin.sql.MusicRepository;
import musicplugin.sql.MusicRepository.StoredTrack;
import musicplugin.storageProvider.StorageProvider;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.components.JukeboxPlayableComponent;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import musicplugin.ZipArchive.ZipFolderService;
import musicplugin.datapack.DataPackService;
import musicplugin.resource.OggImport;
import musicplugin.resource.ResourcePackHasher;
import musicplugin.resource.ResourcePackService;
import musicplugin.sql.TrackData;
import musicplugin.ytdlp.MediaSourceKey;
import musicplugin.ytdlp.YtDlpService;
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
    private final Set<Integer> savedTrackIds = ConcurrentHashMap.newKeySet();
    private final Object packMaintenance = new Object();
    private final List<ReentrantLock> downloadLocks = IntStream.range(0, 32)
            .mapToObj(index -> new ReentrantLock()).toList();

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
        UUID playerId = player.getUniqueId();
        tasks.submitLookup(player, () -> {
            String sourceKey = MediaSourceKey.fromUrl(link);
            if (!giveDownloadedDisc(playerId, sourceKey)) {
                tasks.reply(playerId, online -> queueTrack(online, title, sourceKey,
                        () -> new TrackSource(ytDlpService.getInfo(link).getDuration(),
                                id -> ytDlpService.downloadAudio(link, id))));
            }
        });
    }

    public void importOgg(Player player, String filename, String title) {
        queueTrack(player, title, null, () -> {
            OggImport ogg = OggImport.read(plugin.getDataFolder().toPath().resolve("import"), filename);
            return new TrackSource(ogg.duration(), id -> ogg.file());
        });
    }

    public void get(Player player, int musicId) {
        UUID playerId = player.getUniqueId();
        tasks.submitLookup(player, () -> {
            var track = musicRepository.findTrackById(musicId).orElse(null);
            if (track == null) {
                tasks.reply(playerId, online -> online.sendMessage("Пластинка с ID " + musicId + " не найдена."));
            } else if (!giveStoredDisc(playerId, track)) {
                tasks.reply(playerId, online -> online.sendMessage(
                        "Аудио для пластинки с ID " + musicId + " недоступно на сервере."));
            }
        });
    }

    public boolean isSavedTrack(int musicId) {
        return savedTrackIds.contains(musicId);
    }

    public void recordPlayback(int musicId, long playedAt) {
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> musicRepository.markTrackUsed(musicId, playedAt));
    }

    public void delete(CommandSender sender, int musicId) {
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            String message;
            synchronized (packMaintenance) {
                try {
                    if (musicRepository.deleteTrack(musicId)) {
                        savedTrackIds.remove(musicId);
                        Bukkit.getScheduler().runTask(plugin, () -> {
                            publishedPacks.remove(musicId);
                        });
                        storageProvider.delete(musicId + ".zip");
                        resourcePackService.deleteTrackFiles(musicId);
                        ytDlpService.deleteDownloadedAudio(musicId);
                        musicRepository.finishTrackCleanup(musicId);
                        message = "Пластинка #" + musicId + " удалена.";
                    } else {
                        message = "Пластинка с ID " + musicId + " не найдена.";
                    }
                } catch (IOException | RuntimeException e) {
                    logger.warn("Could not finish deleting track {}", musicId, e);
                    message = "Не удалось завершить удаление пластинки #" + musicId
                            + ". Проверьте журнал и повторите команду.";
                }
            }
            String result = message;
            Bukkit.getScheduler().runTask(plugin, () -> sender.sendPlainMessage(result));
        });
    }

    private record TrackSource(int duration, IntFunction<Path> audio) {}

    private boolean giveDownloadedDisc(UUID playerId, String sourceKey) {
        var track = musicRepository.findDownloadedTrack(sourceKey).orElse(null);
        return track != null && giveStoredDisc(playerId, track);
    }

    private boolean giveStoredDisc(UUID playerId, StoredTrack track) {
        var pack = storageProvider.findPack(track.id() + ".zip").orElse(null);
        if (pack == null) {
            return false;
        }
        try {
            if (!resourcePackService.hasTrackAudio(track.id(), pack.file())) {
                return false;
            }
        } catch (IOException e) {
            logger.warn("Could not read the resource pack for track {}", track.id(), e);
            return false;
        }
        if (!musicRepository.markTrackUsed(track.id(), System.currentTimeMillis())) {
            return false;
        }

        tasks.reply(playerId, player -> {
            if (!isSavedTrack(track.id())) {
                player.sendPlainMessage("Пластинка #" + track.id() + " удалена.");
                return;
            }
            ResourcePackInfo published = publishedPacks.get(track.id());
            if (published == null || !published.hash().equals(pack.sha1())) {
                sendPacks(player, List.of(packInfo(track.id(), pack.uri(), pack.sha1())));
            }
            giveDisc(playerId, track.id(), track.title(), track.creatorName(), track.creatorId(), track.duration());
        });
        return true;
    }

    private void queueTrack(Player player, String title, String sourceKey, Supplier<TrackSource> prepareTrack) {
        if (!dataPackService.hasSong(1)) {
            player.sendMessage("Датапак YourMusic не загружен. Проверьте журнал сервера.");
            return;
        }

        UUID playerId = player.getUniqueId();
        String creatorPlayerName = player.getName();

        boolean accepted = tasks.submit(player, () -> {
            if (sourceKey == null) {
                publishTrack(playerId, creatorPlayerName, title, null, prepareTrack.get());
                return;
            }

            // Recheck after acquiring the lock: a concurrent request may have published this track.
            ReentrantLock lock = downloadLocks.get(Math.floorMod(sourceKey.hashCode(), downloadLocks.size()));
            try {
                lock.lockInterruptibly();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
            try {
                if (!giveDownloadedDisc(playerId, sourceKey)) {
                    publishTrack(playerId, creatorPlayerName, title, sourceKey, prepareTrack.get());
                }
            } finally {
                lock.unlock();
            }
        });
        if (accepted) {
            player.sendMessage("Пластинка " + title + " обрабатывается.");
        }
    }

    private void publishTrack(UUID playerId, String creatorPlayerName, String title, String sourceKey,
                              TrackSource track) {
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
            synchronized (packMaintenance) {
                musicRepository.insertIntoRecordsBase(musicId, title, duration, creatorPlayerName, playerId, sourceKey);
                savedTrackIds.add(musicId);
            }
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
                if (!isSavedTrack(musicId)) {
                    return;
                }
                publishedPacks.put(musicId, pack);
                for (Player online : Bukkit.getOnlinePlayers()) {
                    sendPacks(online, List.of(pack));
                }
                giveDisc(playerId, musicId, title, creatorPlayerName, playerId, duration);
            });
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
        List<TrackData> tracks = musicRepository.listRecords();
        tracks.forEach(track -> savedTrackIds.add(track.getId()));
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            Map<Integer, ResourcePackInfo> restored = new LinkedHashMap<>();
            for (TrackData track : tracks) {
                int id = track.getId();
                synchronized (packMaintenance) {
                    if (!isSavedTrack(id)) {
                        continue;
                    }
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
            }
            if (plugin.isEnabled()) {
                Bukkit.getScheduler().runTask(plugin, () -> {
                    restored.keySet().retainAll(savedTrackIds);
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
        return ResourcePackInfo.resourcePackInfo().id(packId(musicId)).uri(uri).hash(sha1).build();
    }

    private static UUID packId(int musicId) {
        return UUID.nameUUIDFromBytes(("YourMusic:" + musicId).getBytes(StandardCharsets.UTF_8));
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

    private void giveDisc(UUID playerId, int musicId, String title, String creatorPlayerName,
                          UUID creatorId, int duration) {
        Player player = Bukkit.getPlayer(playerId);
        if (player == null) {
            logger.info("Skipping custom disc delivery: playerId={} is offline, musicId={}", playerId, musicId);
            return;
        }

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
                Component.text("Длительность: " + TrackDuration.format(duration))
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

        if (creatorId != null) {
            dataContainer.set(creatorIdKey, PersistentDataType.STRING, creatorId.toString());
        }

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

        if (!player.getInventory().addItem(record).isEmpty()) {
            player.sendMessage("Инвентарь заполнен. Освободите место и выполните /music get " + musicId + ".");
            return;
        }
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

}
