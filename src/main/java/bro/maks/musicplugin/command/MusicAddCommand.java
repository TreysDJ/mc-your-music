package bro.maks.musicplugin.command;

import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;

import bro.maks.musicplugin.MusicService;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;

public class MusicAddCommand {

    private final MusicService musicService;

    public MusicAddCommand(MusicService musicService) {
        this.musicService = musicService;
    }

    public LiteralArgumentBuilder<CommandSourceStack> createCommand() {
        return Commands.literal("add")
                .then(Commands.argument("link", StringArgumentType.string())
                        .then(Commands.argument("name", StringArgumentType.greedyString())
                                .executes(this::runAddCommand)));
    }

    public LiteralArgumentBuilder<CommandSourceStack> createImportCommand() {
        return Commands.literal("import")
                .requires(source -> source.getSender().isOp())
                .then(Commands.argument("file", StringArgumentType.string())
                        .then(Commands.argument("name", StringArgumentType.greedyString())
                                .executes(this::runImportCommand)));
    }

    private int runImportCommand(CommandContext<CommandSourceStack> ctx) {
        if (!(ctx.getSource().getExecutor() instanceof Player player)) {
            ctx.getSource().getSender().sendPlainMessage("Команду импорта нужно выполнить в игре.");
            return 0;
        }
        musicService.importOgg(player, StringArgumentType.getString(ctx, "file"),
                StringArgumentType.getString(ctx, "name"));
        return Command.SINGLE_SUCCESS;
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
        musicService.add(player, link, title);

        return Command.SINGLE_SUCCESS;
    }
}
