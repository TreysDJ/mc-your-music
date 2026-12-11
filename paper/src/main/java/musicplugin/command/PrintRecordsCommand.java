package musicplugin.command;

import musicplugin.sql.MusicRepository;
import musicplugin.MusicTasks;
import musicplugin.TrackDuration;
import musicplugin.sql.TrackData;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

import java.util.List;

public class PrintRecordsCommand {
    private static final int PAGE_SIZE = 10;

    private final MusicRepository musicRepository;
    private final MusicTasks tasks;

    public PrintRecordsCommand(MusicRepository musicRepository, MusicTasks tasks) {
        this.musicRepository = musicRepository;
        this.tasks = tasks;
    }

    public LiteralArgumentBuilder<CommandSourceStack> createCommand() {
        return Commands.literal("print")
                .executes(ctx -> print(ctx, 1))
                .then(Commands.argument("page", IntegerArgumentType.integer(1))
                        .executes(ctx -> print(ctx, IntegerArgumentType.getInteger(ctx, "page"))));
    }

    private int print(CommandContext<CommandSourceStack> ctx, int page) {
        CommandSender sender = ctx.getSource().getSender();
        Entity executor = ctx.getSource().getExecutor();

        if (!(executor instanceof Player player)) {
            sender.sendPlainMessage("Только игроки могут получать данные о своих пластинках");
            return 0;
        }

        var playerId = player.getUniqueId();
        String playerName = player.getName();
        tasks.submitLookup(player, () -> {
            long offset = (page - 1L) * PAGE_SIZE;
            List<TrackData> records = musicRepository.printRecords(playerName, PAGE_SIZE + 1, offset);
            tasks.reply(playerId, online -> showPage(online, page, records));
        });
        return Command.SINGLE_SUCCESS;
    }

    private static void showPage(Player player, int page, List<TrackData> records) {
        if (records.isEmpty()) {
            player.sendPlainMessage(page == 1 ? "У вас пока нет пластинок."
                    : "На этой странице нет пластинок. Чтобы вернуться к первой, выполните /music print.");
            return;
        }

        player.sendPlainMessage("Мои пластинки · страница " + page);
        for (TrackData track : records.subList(0, Math.min(PAGE_SIZE, records.size()))) {
            String description = "#" + track.getId() + " | " + track.getTitle()
                    + " | ДЛИТЕЛЬНОСТЬ: " + TrackDuration.format(track.getDuration()) + " ";
            player.sendMessage(Component.text(description).append(
                    button("[Получить]", "/music get " + track.getId())));
        }

        boolean hasNext = records.size() > PAGE_SIZE;
        Component navigation = Component.empty();
        if (page > 1) {
            navigation = navigation.append(button("[Назад]", "/music print " + (page - 1)));
        }
        if (hasNext) {
            navigation = navigation.append(Component.space())
                    .append(button("[Далее]", "/music print " + (page + 1)));
        }
        if (page > 1 || hasNext) {
            player.sendMessage(navigation);
        }
    }

    private static Component button(String label, String command) {
        return Component.text(label, NamedTextColor.AQUA).clickEvent(ClickEvent.runCommand(command));
    }
}
