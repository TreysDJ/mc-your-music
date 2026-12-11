package musicplugin.forge;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.permissions.Permissions;

import java.util.function.Supplier;

import static com.mojang.brigadier.arguments.IntegerArgumentType.getInteger;
import static com.mojang.brigadier.arguments.IntegerArgumentType.integer;
import static com.mojang.brigadier.arguments.StringArgumentType.getString;
import static com.mojang.brigadier.arguments.StringArgumentType.greedyString;
import static com.mojang.brigadier.arguments.StringArgumentType.string;
import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

final class ForgeMusicCommands {
    private static final SimpleCommandExceptionType UNAVAILABLE =
            new SimpleCommandExceptionType(Component.literal("YourMusic ещё не запущен."));

    private ForgeMusicCommands() {}

    static void register(CommandDispatcher<CommandSourceStack> dispatcher, Supplier<ForgeMusicService> service) {
        dispatcher.register(literal("music")
                .requires(source -> source.isPlayer())
                .then(literal("add").then(argument("link", string()).then(argument("name", greedyString())
                        .executes(ctx -> {
                            var music = getService(service);
                            music.add(ctx.getSource().getPlayerOrException(), getString(ctx, "link"),
                                    getString(ctx, "name"));
                            return 1;
                        }))))
                .then(literal("import").requires(source -> source.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER))
                        .then(argument("file", string()).then(argument("name", greedyString()).executes(ctx -> {
                            var music = getService(service);
                            music.importOgg(ctx.getSource().getPlayerOrException(), getString(ctx, "file"),
                                    getString(ctx, "name"));
                            return 1;
                        }))))
                .then(literal("get").then(argument("id", integer(1)).executes(ctx -> {
                    var music = getService(service);
                    music.get(ctx.getSource().getPlayerOrException(), getInteger(ctx, "id"));
                    return 1;
                })))
                .then(literal("infoMedia").then(argument("link", string()).executes(ctx -> {
                    getService(service).mediaInfo(ctx.getSource().getPlayerOrException(), getString(ctx, "link"));
                    return 1;
                })))
                .then(literal("infoRecord").executes(ctx -> {
                    getService(service).recordInfo(ctx.getSource().getPlayerOrException());
                    return 1;
                }))
                .then(literal("print").executes(ctx -> print(service, ctx, 1))
                        .then(argument("page", integer(1)).executes(ctx -> print(service, ctx, getInteger(ctx, "page")))))
                .then(literal("update").then(argument("id", integer(1)).then(argument("new_title", string())
                        .executes(ctx -> {
                            getService(service).rename(ctx.getSource().getPlayerOrException(), getInteger(ctx, "id"),
                                    getString(ctx, "new_title"));
                            return 1;
                        }))))
                .then(literal("delete").requires(source -> source.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER))
                        .then(argument("id", integer(1)).executes(ctx -> {
                            getService(service).delete(ctx.getSource().getPlayerOrException(), getInteger(ctx, "id"));
                            return 1;
                        }))));
    }

    private static int print(Supplier<ForgeMusicService> service, CommandContext<CommandSourceStack> context, int page)
            throws CommandSyntaxException {
        getService(service).print(context.getSource().getPlayerOrException(), page);
        return 1;
    }

    private static ForgeMusicService getService(Supplier<ForgeMusicService> supplier) throws CommandSyntaxException {
        var service = supplier.get();
        if (service == null) {
            throw UNAVAILABLE.create();
        }
        return service;
    }
}
