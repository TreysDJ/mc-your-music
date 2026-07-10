package bro.maks.musicplugin.command;

import bro.maks.musicplugin.sql.MusicRepository;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

public class UpdateRecordsCommand {
    private final MusicRepository musicRepository;

    public UpdateRecordsCommand(MusicRepository musicRepository) {
        this.musicRepository = musicRepository;
    }

    public LiteralArgumentBuilder<CommandSourceStack> createCommand() {
        return Commands.literal("update")
                .then(Commands.argument("old_title", StringArgumentType.string())
                        .then(Commands.argument("new_title", StringArgumentType.string())
                                .executes(this::runAddCommand)));
    }

    private int runAddCommand(CommandContext<CommandSourceStack> ctx) {
        CommandSender sender = ctx.getSource().getSender();
        Entity executor = ctx.getSource().getExecutor();

        if (!(executor instanceof Player player)) {
            sender.sendPlainMessage("Только игроки могут получать данные о своих пластинках");
            return Command.SINGLE_SUCCESS;
        }

        String oldTitle = StringArgumentType.getString(ctx, "cur_title");
        String newTitle = StringArgumentType.getString(ctx, "new_title");
        musicRepository.updateRecord(player, oldTitle, newTitle);
        return Command.SINGLE_SUCCESS;
    }
}
