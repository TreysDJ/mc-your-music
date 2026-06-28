package bro.maks.musicplugin.command;

import java.io.IOException;

import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;

import bro.maks.musicplugin.MusicService;
import bro.maks.musicplugin.ytdlp.YtDlpService;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;

public class MusicAddCommand {

    private final Logger logger = LoggerFactory.getLogger(MusicAddCommand.class);

    private final MusicService musicService;
    private final YtDlpService info;

    public MusicAddCommand(MusicService musicService, YtDlpService info) {
        this.musicService = musicService;
        this.info = info;
    }

    public LiteralArgumentBuilder<CommandSourceStack> createCommand() {
        return Commands.literal("add")
                .then(Commands.argument("link", StringArgumentType.string())
                        .then(Commands.argument("name", StringArgumentType.greedyString())
                                .executes(this::runAddCommand)));
    }

    private int runAddCommand(CommandContext<CommandSourceStack> ctx) {
        String link = StringArgumentType.getString(ctx, "link");
        String title = StringArgumentType.getString(ctx, "name");

        CommandSender sender = ctx.getSource().getSender();
        Entity executor = ctx.getSource().getExecutor();

        if (!(executor instanceof Player player)) {
            sender.sendPlainMessage("Только игроки могут выдавать пластинки");
            return Command.SINGLE_SUCCESS;
        }
        logger.info("Adding song: player={}, link={}, title={}", player.getName(), link, title);

        player.sendPlainMessage(ChatColor.WHITE + "Пластинка " + ChatColor.YELLOW + title + ChatColor.WHITE + " обрабатывается. Это может занять немного времени");

        try {
            Integer duration = info.getInfo(link).getDuration();
            musicService.add(player, link, title, duration);
        } catch (IOException | InterruptedException e) {
            throw new RuntimeException(e);
        }
        return Command.SINGLE_SUCCESS;
    }
}
