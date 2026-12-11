package musicplugin.forge;

import musicplugin.datapack.JukeboxDataPack;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraftforge.event.AddPackFindersEvent;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.VanillaGameEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLPaths;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.Optional;

@Mod("yourmusic")
public final class YourMusicForge {
    private final Path directory = FMLPaths.CONFIGDIR.get().resolve("yourmusic");
    private ForgeMusicService service;

    public YourMusicForge() {
        AddPackFindersEvent.BUS.addListener(this::addPack);
        RegisterCommandsEvent.BUS.addListener(event -> ForgeMusicCommands.register(event.getDispatcher(), () -> service));
        ServerStartedEvent.BUS.addListener(this::start);
        ServerStoppingEvent.BUS.addListener(this::stop);
        PlayerEvent.PlayerLoggedInEvent.BUS.addListener(event -> {
            if (service != null && event.getEntity() instanceof ServerPlayer player) {
                service.sendPacks(player);
            }
        });
        VanillaGameEvent.BUS.addListener(this::onPlayback);
    }

    private void onPlayback(VanillaGameEvent event) {
        if (service != null && event.getVanillaEvent() == GameEvent.JUKEBOX_PLAY.value()
                && event.getLevel().getBlockEntity(BlockPos.containing(event.getEventPosition()))
                instanceof JukeboxBlockEntity jukebox) {
            int id = ForgeMusicService.trackId(jukebox.getTheItem());
            if (id > 0) {
                service.recordPlayback(id);
            }
        }
    }

    private void addPack(AddPackFindersEvent event) {
        if (event.getPackType() != PackType.SERVER_DATA) {
            return;
        }
        Path dataPack = directory.resolve("jukebox-datapack");
        try {
            JukeboxDataPack.prepare(dataPack);
        } catch (IOException e) {
            throw new UncheckedIOException("Could not generate the YourMusic datapack", e);
        }
        event.addRepositorySource(output -> {
            var location = new PackLocationInfo("yourmusic/jukebox", Component.literal("YourMusic jukebox"),
                    PackSource.BUILT_IN, Optional.empty());
            var selection = new PackSelectionConfig(true, Pack.Position.TOP, false);
            Pack pack = Pack.readMetaAndCreate(location, new PathPackResources.PathResourcesSupplier(dataPack),
                    PackType.SERVER_DATA, selection);
            if (pack == null) {
                throw new IllegalStateException("Could not load the YourMusic datapack");
            }
            output.accept(pack);
        });
    }

    private void start(ServerStartedEvent event) {
        try {
            service = new ForgeMusicService(event.getServer(), directory);
        } catch (Exception e) {
            throw new IllegalStateException("Could not start YourMusic", e);
        }
    }

    private void stop(ServerStoppingEvent event) {
        if (service != null) {
            service.close();
            service = null;
        }
    }
}
