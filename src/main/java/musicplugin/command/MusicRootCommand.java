package musicplugin.command;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;

import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;

public class MusicRootCommand {
    private final MusicAddCommand add;
    private final MusicRecordInfoCommand infoRecord;
    private final MediaInfoCommand infoMedia;

    private final PrintRecordsCommand printRecords;
    private final GetRecordCommand getRecord;
    private final DeleteRecordCommand deleteRecord;
    private final UpdateRecordsCommand updateRecords;

    public MusicRootCommand(MusicAddCommand add, MusicRecordInfoCommand infoRecord, MediaInfoCommand infoMedia,
                            PrintRecordsCommand printRecords, GetRecordCommand getRecord, DeleteRecordCommand deleteRecord,
                            UpdateRecordsCommand updateRecords) {
        this.add = add;
        this.infoRecord = infoRecord;
        this.infoMedia = infoMedia;

        this.printRecords = printRecords;
        this.getRecord = getRecord;
        this.deleteRecord = deleteRecord;
        this.updateRecords = updateRecords;
    }

    public LiteralArgumentBuilder<CommandSourceStack> createCommand() {
        return Commands.literal("music")
                .then(add.createCommand())
                .then(add.createImportCommand())
                .then(infoRecord.createCommand())
                .then(infoMedia.createCommand())
                .then(printRecords.createCommand())
                .then(getRecord.createCommand())
                .then(deleteRecord.createCommand())
                .then(updateRecords.createCommand());
    }
}
