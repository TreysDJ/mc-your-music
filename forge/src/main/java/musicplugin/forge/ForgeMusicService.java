package musicplugin.forge;

import musicplugin.MusicPluginIds;
import musicplugin.TrackDuration;
import musicplugin.ZipArchive.ZipFolderService;
import musicplugin.datapack.JukeboxDataPack;
import musicplugin.resource.OggImport;
import musicplugin.resource.ResourcePackHasher;
import musicplugin.resource.ResourcePackService;
import musicplugin.sql.MusicDatabase;
import musicplugin.sql.MusicRepository;
import musicplugin.sql.MusicRepository.StoredTrack;
import musicplugin.sql.TrackData;
import musicplugin.storageProvider.LocalHttpStorage;
import musicplugin.ytdlp.MediaSourceKey;
import musicplugin.ytdlp.YtDlpService;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.ClientboundResourcePackPushPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.EitherHolder;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.JukeboxPlayable;
import net.minecraft.world.item.JukeboxSong;
import net.minecraft.world.item.component.ItemLore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

final class ForgeMusicService implements AutoCloseable {
    private static final Logger LOGGER = LoggerFactory.getLogger(ForgeMusicService.class);
    private static final int PAGE_SIZE = 10;
    private final MinecraftServer server;
    private final Path directory;
    private final MusicRepository repository;
    private final LocalHttpStorage storage;
    private final ResourcePackService resources;
    private final YtDlpService media;
    private final ZipFolderService archives = new ZipFolderService();
    private final Map<Integer, ClientboundResourcePackPushPacket> packs = new LinkedHashMap<>();
    private final Map<Integer, Long> lastPlaybackUpdate = new LinkedHashMap<>();
    private final ThreadPoolExecutor worker = new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(16), Thread.ofPlatform().daemon().name("YourMusic-Forge").factory());
    private volatile boolean closed;

    ForgeMusicService(MinecraftServer server, Path directory) throws Exception {
        this.server = server;
        this.directory = directory;
        if (song(1).isEmpty()) {
            throw new IllegalStateException("The YourMusic jukebox datapack was not loaded");
        }
        Properties config = new Properties();
        Path configFile = directory.resolve("yourmusic.properties");
        if (Files.notExists(configFile)) {
            Files.writeString(configFile, """
                    http.bind-host=0.0.0.0
                    http.port=8080
                    # Set a URL reachable by players for remote servers.
                    http.public-url=http://localhost:8080
                    playback.radius-blocks=40
                    media.auto-install=true
                    """);
        }
        try (var input = Files.newBufferedReader(configFile)) {
            config.load(input);
        }
        repository = new MusicRepository(MusicDatabase.open(directory.resolve("yourmusic.db"), null, null, null));
        int radius = Integer.parseInt(config.getProperty("playback.radius-blocks", "40"));
        resources = new ResourcePackService(directory.resolve("generated-resource-packs"),
                directory.resolve("archives"), Math.clamp(radius, 1, 64));
        media = new YtDlpService(directory.resolve("yt_dlp"),
                Boolean.parseBoolean(config.getProperty("media.auto-install", "true")));
        int httpPort = Integer.parseInt(config.getProperty("http.port", "8080"));
        storage = new LocalHttpStorage(directory.resolve("packs"), config.getProperty("http.bind-host", "0.0.0.0"),
                httpPort, config.getProperty("http.public-url", "http://localhost:" + httpPort));
        worker.execute(this::restore);
        LOGGER.info("YourMusic started on Forge");
    }

    void add(ServerPlayer player, String url, String title) {
        UUID playerId = player.getUUID();
        String creator = player.getGameProfile().name();
        submit(player, () -> {
            String source = MediaSourceKey.fromUrl(url);
            var existing = repository.findDownloadedTrack(source).orElse(null);
            if (existing != null && giveStored(playerId, existing)) {
                return;
            }
            int duration = media.getInfo(url).getDuration();
            int id = reserveId(duration);
            publish(playerId, creator, title, source, id, duration, media.downloadAudio(url, id));
        });
    }

    void importOgg(ServerPlayer player, String file, String title) {
        UUID playerId = player.getUUID();
        String creator = player.getGameProfile().name();
        submit(player, () -> {
            var audio = OggImport.read(directory.resolve("import"), file);
            publish(playerId, creator, title, null, reserveId(audio.duration()), audio.duration(), audio.file());
        });
    }

    void get(ServerPlayer player, int id) {
        UUID playerId = player.getUUID();
        submit(player, () -> {
            var track = repository.findTrackById(id).orElse(null);
            if (track == null || !giveStored(playerId, track)) {
                reply(playerId, online -> message(online, "Пластинка #" + id + " недоступна."));
            }
        });
    }

    void mediaInfo(ServerPlayer player, String url) {
        UUID playerId = player.getUUID();
        submit(player, () -> {
            var info = media.getInfo(url);
            reply(playerId, online -> message(online, "Автор: " + info.getAutor() + "\nНазвание: "
                    + info.getTitle() + "\nДлительность: " + TrackDuration.format(info.getDuration())));
        });
    }

    void recordInfo(ServerPlayer player) {
        int id = trackId(player.getMainHandItem());
        if (id == 0) {
            message(player, "Возьмите пластинку YourMusic в руку.");
            return;
        }
        UUID playerId = player.getUUID();
        submit(player, () -> {
            var track = repository.findTrackById(id).orElse(null);
            reply(playerId, online -> message(online, track == null ? "Пластинка #" + id + " удалена."
                    : "Создатель: " + track.creatorName() + "\nТрек: " + track.title() + "\nID трека: "
                    + MusicPluginIds.soundEventId(id) + "\nДлительность: " + TrackDuration.format(track.duration())));
        });
    }

    static int trackId(ItemStack disc) {
        JukeboxPlayable playable = disc.get(DataComponents.JUKEBOX_PLAYABLE);
        if (playable != null) {
            var key = playable.song().key().orElse(null);
            if (key != null && key.identifier().getNamespace().equals(MusicPluginIds.NAMESPACE)) {
                String path = key.identifier().getPath();
                if (path.matches("[0-9]{1,4}")) {
                    return Integer.parseInt(path);
                }
            }
        }
        return 0;
    }

    void recordPlayback(int id) {
        long now = System.currentTimeMillis();
        if (now - lastPlaybackUpdate.getOrDefault(id, 0L) < 10_000) {
            return;
        }
        try {
            worker.execute(() -> repository.markTrackUsed(id, now));
            lastPlaybackUpdate.put(id, now);
        } catch (RejectedExecutionException e) {
            LOGGER.debug("Could not queue playback update for YourMusic track {}", id);
        }
    }

    void print(ServerPlayer player, int page) {
        UUID playerId = player.getUUID();
        String playerName = player.getGameProfile().name();
        submit(player, () -> {
            long offset = (page - 1L) * PAGE_SIZE;
            List<TrackData> tracks = repository.printRecords(playerName, PAGE_SIZE + 1, offset);
            reply(playerId, online -> showPage(online, page, tracks));
        });
    }

    private static void showPage(ServerPlayer player, int page, List<TrackData> tracks) {
        if (tracks.isEmpty()) {
            message(player, page == 1 ? "У вас пока нет пластинок."
                    : "На этой странице нет пластинок. Чтобы вернуться к первой, выполните /music print.");
            return;
        }

        message(player, "Мои пластинки · страница " + page);
        for (TrackData track : tracks.subList(0, Math.min(PAGE_SIZE, tracks.size()))) {
            String description = "#" + track.getId() + " | " + track.getTitle()
                    + " | " + TrackDuration.format(track.getDuration()) + " ";
            player.sendSystemMessage(Component.literal(description)
                    .append(button("[Получить]", "/music get " + track.getId())));
        }

        boolean hasNext = tracks.size() > PAGE_SIZE;
        var navigation = Component.empty();
        if (page > 1) {
            navigation.append(button("[Назад]", "/music print " + (page - 1)));
        }
        if (hasNext) {
            navigation.append(" ").append(button("[Далее]", "/music print " + (page + 1)));
        }
        if (page > 1 || hasNext) {
            player.sendSystemMessage(navigation);
        }
    }

    private static Component button(String label, String command) {
        return Component.literal(label).withStyle(style -> style.withColor(ChatFormatting.AQUA)
                .withClickEvent(new ClickEvent.RunCommand(command)));
    }

    void rename(ServerPlayer player, int id, String title) {
        String playerName = player.getGameProfile().name();
        submit(player, () -> repository.updateRecord(playerName, id, title));
    }

    void delete(ServerPlayer player, int id) {
        UUID playerId = player.getUUID();
        submit(player, () -> {
            if (!repository.deleteTrack(id)) {
                reply(playerId, online -> message(online, "Пластинка #" + id + " не найдена."));
                return;
            }
            onServer(() -> packs.remove(id));
            storage.delete(id + ".zip");
            resources.deleteTrackFiles(id);
            media.deleteDownloadedAudio(id);
            repository.finishTrackCleanup(id);
            reply(playerId, online -> message(online, "Пластинка #" + id + " удалена."));
        });
    }

    private int reserveId(int duration) {
        if (duration > 600) {
            throw new IllegalArgumentException("Максимальная длительность трека — 10 минут.");
        }
        int id = repository.nextId();
        if (id > JukeboxDataPack.SLOT_COUNT) {
            throw new IllegalStateException("Все слоты YourMusic исчерпаны.");
        }
        return id;
    }

    private void publish(UUID playerId, String creator, String title, String source, int id,
                         int duration, Path audio) throws IOException {
        resources.createTrackPack(id, audio, title);
        media.ensureMono(resources.soundFile(id));
        var pack = archive(id);
        try {
            repository.insertIntoRecordsBase(id, title, duration, creator, playerId, source);
        } catch (RuntimeException e) {
            try {
                storage.delete(id + ".zip");
            } catch (RuntimeException cleanupFailure) {
                e.addSuppressed(cleanupFailure);
            }
            throw e;
        }
        var track = new StoredTrack(id, title, duration, creator, playerId);
        onServer(() -> {
            packs.put(id, pack);
            server.getPlayerList().getPlayers().forEach(player -> player.connection.send(pack));
            deliver(playerId, track);
        });
    }

    private boolean giveStored(UUID playerId, StoredTrack track) throws IOException {
        int id = track.id();
        var stored = storage.findPack(id + ".zip").orElse(null);
        if (stored == null || !resources.hasTrackAudio(id, stored.file())) {
            return false;
        }
        repository.markTrackUsed(id, System.currentTimeMillis());
        onServer(() -> {
            var player = server.getPlayerList().getPlayer(playerId);
            if (player != null && !packs.containsKey(id)) {
                player.connection.send(packet(id, stored.uri(), stored.sha1()));
            }
            deliver(playerId, track);
        });
        return true;
    }

    private void restore() {
        for (var track : repository.listRecords()) {
            int id = track.getId();
            try {
                var stored = storage.findPack(id + ".zip").orElse(null);
                if (stored == null) {
                    continue;
                }
                resources.recoverTrackSource(id, stored.file());
                boolean audioChanged = media.ensureMono(resources.soundFile(id));
                resources.writeSoundDefinition(id);
                resources.writeTrackTitle(id, track.getTitle());
                var pack = audioChanged || !resources.hasCurrentMetadata(id, stored.file())
                        ? archive(id) : packet(id, stored.uri(), stored.sha1());
                onServer(() -> {
                    packs.put(id, pack);
                    server.getPlayerList().getPlayers().forEach(player -> player.connection.send(pack));
                });
            } catch (IOException | RuntimeException e) {
                LOGGER.warn("Could not restore YourMusic track {}", id, e);
            }
        }
    }

    private ClientboundResourcePackPushPacket archive(int id) {
        var zip = archives.toZip(resources.getSrc(), resources.getDst(), id);
        String sha1 = ResourcePackHasher.sha1Hex(zip);
        return packet(id, storage.upload(zip.getName(), zip.toPath()), sha1);
    }

    private static ClientboundResourcePackPushPacket packet(int id, URI uri, String sha1) {
        UUID packId = UUID.nameUUIDFromBytes(("YourMusic:" + id).getBytes(StandardCharsets.UTF_8));
        return new ClientboundResourcePackPushPacket(packId, uri.toString(), sha1, false,
                Optional.of(Component.literal("Загрузите ресурспаки YourMusic, чтобы слышать музыку.")));
    }

    void sendPacks(ServerPlayer player) {
        packs.values().forEach(player.connection::send);
    }

    private Optional<Holder.Reference<JukeboxSong>> song(int id) {
        return server.registryAccess().lookupOrThrow(Registries.JUKEBOX_SONG)
                .get(Identifier.fromNamespaceAndPath(MusicPluginIds.NAMESPACE, Integer.toString(id)));
    }

    private void deliver(UUID playerId, StoredTrack track) {
        var player = server.getPlayerList().getPlayer(playerId);
        if (player == null) {
            return;
        }
        var song = song(track.id()).orElse(null);
        if (song == null) {
            message(player, "Серверный слот для песни #" + track.id() + " не загружен.");
            return;
        }
        ItemStack disc = new ItemStack(Items.MUSIC_DISC_CAT);
        disc.set(DataComponents.JUKEBOX_PLAYABLE, new JukeboxPlayable(new EitherHolder<>(song)));
        disc.set(DataComponents.CUSTOM_NAME, Component.literal(track.title()));
        disc.set(DataComponents.LORE, new ItemLore(List.of(
                Component.literal("Creator: " + track.creatorName()),
                Component.literal("Длительность: " + TrackDuration.format(track.duration())))));
        if (player.getInventory().add(disc)) {
            message(player, "Пластинка " + track.title() + " выдана.");
        } else {
            message(player, "Инвентарь заполнен. Освободите место и выполните /music get " + track.id() + ".");
        }
    }

    private void submit(ServerPlayer player, MusicJob task) {
        UUID playerId = player.getUUID();
        try {
            worker.execute(() -> {
                try {
                    task.run();
                } catch (Exception e) {
                    LOGGER.warn("YourMusic command failed", e);
                    String error = e instanceof YtDlpService.RequestRejected ? e.getMessage()
                            : "Не удалось выполнить команду YourMusic. Подробности в журнале сервера.";
                    reply(playerId, online -> message(online, error));
                }
            });
        } catch (RejectedExecutionException e) {
            message(player, "Очередь YourMusic заполнена. Попробуйте позже.");
        }
    }

    private void reply(UUID playerId, Consumer<ServerPlayer> action) {
        onServer(() -> {
            var player = server.getPlayerList().getPlayer(playerId);
            if (player != null) {
                action.accept(player);
            }
        });
    }

    private void onServer(Runnable action) {
        if (!closed) {
            server.execute(() -> {
                if (!closed) {
                    action.run();
                }
            });
        }
    }

    private static void message(ServerPlayer player, String message) {
        player.sendSystemMessage(Component.literal(message));
    }

    @Override
    public void close() {
        closed = true;
        worker.shutdownNow();
        storage.close();
    }

    @FunctionalInterface
    private interface MusicJob {
        void run() throws IOException;
    }
}
