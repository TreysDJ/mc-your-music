package musicplugin.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import musicplugin.MusicService;

public class DeleteRecordCommand {
    private final MusicService musicService;

    public DeleteRecordCommand(MusicService musicService) {
        this.musicService = musicService;
    }

    public LiteralArgumentBuilder<CommandSourceStack> createCommand() {
        return Commands.literal("delete")
                .requires(source -> source.getSender().isOp())
                .then(Commands.argument("id", IntegerArgumentType.integer(1))
                        .executes(ctx -> {
                            musicService.delete(ctx.getSource().getSender(), IntegerArgumentType.getInteger(ctx, "id"));
                            return Command.SINGLE_SUCCESS;
                        }));
    }
}
