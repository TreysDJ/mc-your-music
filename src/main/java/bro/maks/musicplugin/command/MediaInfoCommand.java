package bro.maks.musicplugin.command;

import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;

import bro.maks.musicplugin.ytdlp.MediaInfo;
import bro.maks.musicplugin.ytdlp.YtDlpService;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;

public class MediaInfoCommand {
    private final YtDlpService ytDlpService;

    public MediaInfoCommand(YtDlpService ytDlpService) {
        this.ytDlpService = ytDlpService;
    }

    public LiteralArgumentBuilder<CommandSourceStack> createCommand() {
        return Commands.literal("infoMedia")
                .then(Commands.argument("link", StringArgumentType.string())
                        .executes(this::runInfoCommand));
    }

    private int runInfoCommand(CommandContext<CommandSourceStack> ctx) {
        String link = StringArgumentType.getString(ctx, "link");

        CommandSender sender = ctx.getSource().getSender();
        Entity executor = ctx.getSource().getExecutor();

        if (!(executor instanceof Player player)) {
            sender.sendPlainMessage("Только игроки могут получать информацию о медиа");
            return Command.SINGLE_SUCCESS;
        }
        MediaInfo info = ytDlpService.getInfo(link);
        player.sendMessage(ChatColor.YELLOW + "Автор: " + ChatColor.WHITE + info.getAutor());
        player.sendMessage(ChatColor.YELLOW + "Название: " + ChatColor.WHITE + info.getTitle());
        player.sendMessage(ChatColor.YELLOW + "Длительность: " + ChatColor.WHITE + info.getDuration());
        return Command.SINGLE_SUCCESS;
    }
}
