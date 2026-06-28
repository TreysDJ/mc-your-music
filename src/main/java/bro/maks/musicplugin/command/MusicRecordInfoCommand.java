package bro.maks.musicplugin.command;

import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;

import bro.maks.musicplugin.MusicService;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;

public class MusicRecordInfoCommand {
    private final MusicService musicService;

    public MusicRecordInfoCommand(MusicService musicService) {
        this.musicService = musicService;
    }

    public LiteralArgumentBuilder<CommandSourceStack> createCommand() {
        return Commands.literal("infoRecord")
                .executes(this::runInfoCommand);
    }

    private int runInfoCommand(CommandContext<CommandSourceStack> ctx) {
        CommandSender sender = ctx.getSource().getSender();
        Entity executor = ctx.getSource().getExecutor();

        if (!(executor instanceof Player player)) {
            sender.sendPlainMessage("Только игроки могут получать информацию о пластинке");
            return Command.SINGLE_SUCCESS;
        }

        musicService.info(player);

        return Command.SINGLE_SUCCESS;
    }
}
