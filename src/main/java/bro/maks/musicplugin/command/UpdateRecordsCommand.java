package bro.maks.musicplugin.command;

import bro.maks.musicplugin.sql.MusicRepository;
import bro.maks.musicplugin.MusicTasks;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.IntegerArgumentType;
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
    private final MusicTasks tasks;

    public UpdateRecordsCommand(MusicRepository musicRepository, MusicTasks tasks) {
        this.musicRepository = musicRepository;
        this.tasks = tasks;
    }

    public LiteralArgumentBuilder<CommandSourceStack> createCommand() {
        return Commands.literal("update")
                .then(Commands.argument("id", IntegerArgumentType.integer())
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

        int id = IntegerArgumentType.getInteger(ctx, "id");
        String newTitle = StringArgumentType.getString(ctx, "new_title");
        String playerName = player.getName();
        tasks.submit(player, () -> musicRepository.updateRecord(playerName, id, newTitle));
        return Command.SINGLE_SUCCESS;
    }
}
