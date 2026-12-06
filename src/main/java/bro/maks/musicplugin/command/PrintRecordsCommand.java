package bro.maks.musicplugin.command;

import bro.maks.musicplugin.sql.MusicRepository;
import bro.maks.musicplugin.MusicTasks;
import bro.maks.musicplugin.sql.TrackData;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

import java.util.List;

public class PrintRecordsCommand {
    private final MusicRepository musicRepository;
    private final MusicTasks tasks;

    public PrintRecordsCommand(MusicRepository musicRepository, MusicTasks tasks) {
        this.musicRepository = musicRepository;
        this.tasks = tasks;
    }

    public LiteralArgumentBuilder<CommandSourceStack> createCommand() {
        return Commands.literal("print")
                .executes(this::runAddCommand);
    }

    private int runAddCommand(CommandContext<CommandSourceStack> ctx) {
        CommandSender sender = ctx.getSource().getSender();
        Entity executor = ctx.getSource().getExecutor();

        if (!(executor instanceof Player player)) {
            sender.sendPlainMessage("Только игроки могут получать данные о своих пластинках");
            return Command.SINGLE_SUCCESS;
        }

        var playerId = player.getUniqueId();
        String playerName = player.getName();
        tasks.submit(player, () -> {
            List<TrackData> records = musicRepository.printRecords(playerName);
            tasks.reply(playerId, online -> {
                online.sendPlainMessage(ChatColor.WHITE + "СПИСОК ПЛАСТИНОК:");
                for (TrackData track : records) {
                    online.sendMessage("ID: " + track.getId() + " | Название: " + track.getTitle() + ", длительность: " + track.getDuration());
                }
            });
        });
        return Command.SINGLE_SUCCESS;
    }
}
