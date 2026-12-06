package bro.maks.musicplugin.datapack;

import io.papermc.paper.plugin.bootstrap.BootstrapContext;
import io.papermc.paper.plugin.bootstrap.PluginBootstrap;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;

import java.io.IOException;

public class YourMusicBootstrap implements PluginBootstrap {
    @Override
    public void bootstrap(BootstrapContext context) {
        var pack = context.getDataDirectory().resolve("jukebox-datapack");
        context.getLifecycleManager().registerEventHandler(LifecycleEvents.DATAPACK_DISCOVERY, event -> {
            try {
                DataPackService.prepare(pack);
                var registrar = event.registrar();
                registrar.discoverPack(pack, "jukebox", config -> config.autoEnableOnServerStart(true));
                registrar.removeDiscoveredPack("file/YourMusic");
            } catch (IOException e) {
                throw new IllegalStateException("Could not register the YourMusic datapack", e);
            }
        });
    }
}
