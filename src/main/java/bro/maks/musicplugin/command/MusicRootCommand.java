package bro.maks.musicplugin.command;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;

import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;

public class MusicRootCommand {
    private final MusicAddCommand add;
    private final MusicRecordInfoCommand infoRecord;
    private final MediaInfoCommand infoMedia;

    public MusicRootCommand(MusicAddCommand add, MusicRecordInfoCommand infoRecord, MediaInfoCommand infoMedia) {
        this.add = add;
        this.infoRecord = infoRecord;
        this.infoMedia = infoMedia;
    }

    public LiteralArgumentBuilder<CommandSourceStack> createCommand() {
        return Commands.literal("music")
                .then(add.createCommand())
                .then(infoRecord.createCommand())
                .then(infoMedia.createCommand());
    }
}
