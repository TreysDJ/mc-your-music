package musicplugin.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import musicplugin.MusicService;
import org.bukkit.entity.Player;

public class GetRecordCommand {
    private final MusicService musicService;

    public GetRecordCommand(MusicService musicService) {
        this.musicService = musicService;
    }

    public LiteralArgumentBuilder<CommandSourceStack> createCommand() {
        return Commands.literal("get")
                .then(Commands.argument("id", IntegerArgumentType.integer(1))
                        .executes(this::getRecord));
    }

    private int getRecord(CommandContext<CommandSourceStack> ctx) {
        if (!(ctx.getSource().getExecutor() instanceof Player player)) {
            ctx.getSource().getSender().sendPlainMessage("Получить пластинку можно только из игры.");
            return 0;
        }
        musicService.get(player, IntegerArgumentType.getInteger(ctx, "id"));
        return Command.SINGLE_SUCCESS;
    }
}
