package com.gmail.necnionch.myplugin.p27sougen.bukkit.command;

import com.gmail.necnionch.myplugin.p27sougen.bukkit.sougen.SougenItem;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.sougen.SougenManager;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.sougen.SougenMap;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.util.Menus;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Optional;
import java.util.function.Supplier;
import java.util.stream.Stream;

public class SougenCommand extends Command {

    private final SougenManager manager;
    private final JavaPlugin plugin;

    public static class NotExistError extends CommandError {

        private final Class<?> argType;
        private final String input;

        public NotExistError(Class<?> argType, String input) {
            super(null);
            this.argType = argType;
            this.input = input;
        }

        public Class<?> getArgType() {
            return argType;
        }

        public String getInput() {
            return input;
        }
    }

    private final Argument<SougenMap> MAP_ARG = new Argument<>() {
        @Override
        public SougenMap execute(Context context, String input) {
            SougenMap map = manager.getMaps().get(input);
            if (map == null)
                throw new NotExistError(SougenMap.class, input);
            return map;
        }

        @Override
        public Stream<String> completeEntries(Context context, String input) {
            return manager.getMaps().keySet().stream();
        }
    };

    private final Argument<Player> PLAYER_ARG = new Argument<>() {
        @Override
        public Player execute(Context context, String input) {
            Player player = plugin.getServer().getPlayer(input);
            if (player == null)
                throw new NotExistError(Player.class, input);
            return player;
        }

        @Override
        public Stream<String> completeEntries(Context context, String input) {
            return plugin.getServer().getOnlinePlayers().stream().map(Player::getName);
        }
    };

    public static Component gradText(TextColor start, TextColor end, String text) {
        Component result = Component.empty();
        for (int i = 0; i < text.length(); i++) {
            float progress = (float) i / (text.length() - 1);
            TextColor color = TextColor.lerp(progress, start, end);
            result = result.append(Component.text(String.valueOf(text.charAt(i)), color));
        }

        return result;
    }


    public SougenCommand(String name, JavaPlugin plugin, SougenManager manager) {
        super(name, null);
        this.plugin = plugin;
        this.manager = manager;

        messagePrefix(gradText(TextColor.fromHexString("#00AA00"), TextColor.fromHexString("#55FFB0"), "| SOUGEN | "));

        addChildApply("map", c -> {
            c.addChild("set", executeMapToggle(false))
                    .argument("map", MAP_ARG)
                    .argument("player", PLAYER_ARG);
            c.addChild("unset", executeMapToggle(false))
                    .argument("player", PLAYER_ARG);
            c.addChild("setanimate", executeMapToggle(true))
                    .argument("map", MAP_ARG)
                    .argument("player", PLAYER_ARG);
            c.addChild("unsetanimate", executeMapToggle(true))
                    .argument("player", PLAYER_ARG);
        });
        addChildApply("giveitem", c -> {
            c.addChildPlayer("toggle", executeGiveItem(SougenItem::createToggle));
            c.addChildPlayer("entitymarker", executeGiveItem(SougenItem::createEntityMarker));
        });
        addChildPlayer("menu-left", executeMenuScroll(0)).hidden();
        addChildPlayer("menu-right", executeMenuScroll(1)).hidden();
        addChildPlayer("menu-up", executeMenuScroll(2)).hidden();
        addChildPlayer("menu-down", executeMenuScroll(3)).hidden();
    }

    @Override
    protected boolean processError(Context context, Throwable error) {
        if (error instanceof NotExistError notExist) {
            if (Player.class.equals(notExist.getArgType())) {
                context.send(Component.text("プレイヤー ", NamedTextColor.RED)
                        .append(Component.text(notExist.getInput()))
                        .append(Component.text(" が見つかりません")));
                return true;
            } else if (SougenMap.class.equals(notExist.getArgType())) {
                context.send(Component.text("想現マップ ", NamedTextColor.RED)
                        .append(Component.text(notExist.getInput()))
                        .append(Component.text(" は存在しません"))
                );
                return true;
            }
        }
        return super.processError(context, error);
    }

    private Executor executeMapToggle(boolean animate) {
        return context -> {
            Optional<Player> playerArg = context.getOptional(PLAYER_ARG);

            Player player;
            if (playerArg.isPresent()) {
                player = playerArg.get();
            } else if (context.getSenderObject() instanceof Player playerSender) {
                player = playerSender;
            } else {
                context.send(Component.text("プレイヤーを指定してください", NamedTextColor.RED));
                return;
            }

            if (context.arguments().stream().anyMatch(r -> MAP_ARG.equals(r.getArgument()))) {
                SougenMap map = context.get(MAP_ARG);
                manager.addPlayer(player, map.id(), animate);

                if (!player.equals(context.getSenderObject())) {
                    context.send(Component.text("プレイヤー ", NamedTextColor.WHITE)
                            .append(player.teamDisplayName().color(NamedTextColor.YELLOW))
                            .append(Component.text(" に想現マップ "))
                            .append(Component.text(map.id(), NamedTextColor.YELLOW))
                            .append(Component.text(" を表示します")));
                }
            } else {
                SougenMap map = manager.getPlayerMap(player);
                manager.removePlayer(player, animate);

                if (map != null && !player.equals(context.getSenderObject())) {
                    context.send(Component.text("プレイヤー ", NamedTextColor.WHITE)
                            .append(player.teamDisplayName().color(NamedTextColor.YELLOW))
                            .append(Component.text(" に表示していた想現マップ "))
                            .append(Component.text(map.id(), NamedTextColor.YELLOW))
                            .append(Component.text(" を解除します")));
                }
            }
        };
    }

    private SenderExecutor<PlayerSender> executeGiveItem(Supplier<ItemStack> itemStack) {
        return (sender, _) -> {
            PlayerInventory inv = ((Player) sender.getInstance()).getInventory();
            inv.addItem(inv.getItemInMainHand());
            inv.setItemInMainHand(itemStack.get());
        };
    }

    private SimpleExecutor<PlayerSender> executeMenuScroll(int orientation) {
        return (sender, args) -> {
            if (args.length == 0) return;
            Menus.playMenuScroll(plugin, (Player) sender.getInstance(), args[0], orientation);
        };
    }

}
