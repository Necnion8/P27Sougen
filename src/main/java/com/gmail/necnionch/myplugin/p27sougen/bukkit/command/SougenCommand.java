package com.gmail.necnionch.myplugin.p27sougen.bukkit.command;

import com.gmail.necnionch.myplugin.p27sougen.bukkit.badge.BadgeManager;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.badge.trigger.*;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.command.argument.NotExistError;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.command.argument.PlayerArgument;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.command.argument.SougenMapArgument;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.item.ItemManager;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.sougen.SougenItem;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.sougen.SougenManager;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.sougen.SougenMap;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.util.BlockPosition;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.util.Chairs;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.util.Menus;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.Nullable;

import java.util.*;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

public class SougenCommand extends Command {

    public static Component gradText(TextColor start, TextColor end, String text) {
        Component result = Component.empty();
        for (int i = 0; i < text.length(); i++) {
            float progress = (float) i / (text.length() - 1);
            TextColor color = TextColor.lerp(progress, start, end);
            result = result.append(Component.text(String.valueOf(text.charAt(i)), color));
        }

        return result;
    }

    private final JavaPlugin plugin;
    private final SougenManager manager;
    private final BadgeManager badgeManager;
    private final ItemManager itemManager;
    private final Argument<SougenMapArgument.Result> mapArg;
    private final Argument<Player> playerArg = new PlayerArgument();
    private final Argument<Trigger.Type> triggerTypeArg = createEnumArgument(Trigger.Type.class);
    private final Argument<TriggerAction.Type> triggerActionTypeArg = createEnumArgument(TriggerAction.Type.class);
    private final Argument<Trigger> triggerArg;
    private @Nullable Supplier<Boolean> handleReload;

    public static SougenCommand register(JavaPlugin plugin, String name, SougenManager sougenManager, BadgeManager badgeManager, ItemManager itemManager) {
        SougenCommand command = new SougenCommand(name, plugin, sougenManager, badgeManager, itemManager);
        BukkitCommand.register(plugin, command);
        return command;
    }

    public SougenCommand(String name, JavaPlugin plugin, SougenManager manager, BadgeManager badgeManager, ItemManager itemManager) {
        super(name, null);
        this.plugin = plugin;
        this.manager = manager;
        this.badgeManager = badgeManager;
        this.itemManager = itemManager;
        this.mapArg = new SougenMapArgument(manager, false);
        this.triggerArg = createCollectionArgument(() -> badgeManager.getConfig().getTriggers(), Trigger::getName);

        messagePrefix(gradText(TextColor.fromHexString("#00AA00"), TextColor.fromHexString("#55FFB0"), "| SOUGEN | "));

        addChild("reload", this::executeReload);

        addChildApply("map", c -> {
            c.addChild("set", executeMapToggle(false))
                    .argument("map", mapArg)
                    .argument("player", playerArg);
            c.addChild("unset", executeMapToggle(false))
                    .argument("player", playerArg);
            c.addChild("animset", executeMapToggle(true))
                    .argument("map", mapArg)
                    .argument("player", playerArg);
            c.addChild("animunset", executeMapToggle(true))
                    .argument("player", playerArg);
        });

        addChildApply("giveitem", c -> {
            c.addChildPlayer("toggle", executeGiveItem(SougenItem::createToggle));
            c.addChildPlayer("entitymarker", executeGiveItem(SougenItem::createEntityMarker));
        });

        addChildApply("lobby", c -> {
            c.addChildPlayer("setinv", this::executeSetLobbyInventory);
            c.addChildPlayer("testinv", this::executeTestLobbyInventory);
            c.addChildApply("itemcommand", cc -> {
                cc.addChildPlayer("set", executeSetCommandToItem(SougenItem.Type.PLAYER_COMMAND));
                cc.addChildPlayer("setconsole", executeSetCommandToItem(SougenItem.Type.CONSOLE_COMMAND));
                cc.addChildPlayer("get", this::executeGetCommandToItem);
            });
        });

        addChildApply("trigger", c -> {
            c.addChild("list", this::executeTriggerList);
            c.addChildPlayer("add", this::executeTriggerAdd)
                    .argument("type", triggerTypeArg)
                    .argumentString("name")
                    .argumentString("extra");
            c.addChild("remove", this::executeTriggerRemove)
                    .argument("name", triggerArg);
            c.addChildApply("action", cc -> {
                cc.argument("name", triggerArg);
                cc.addChild("list", this::executeTriggerActionList).defaultCommand();
                cc.addChildPlayer("add", this::executeTriggerActionAdd).argument("type", triggerActionTypeArg);
                cc.addChild("remove", this::executeTriggerActionRemove).argumentInt("index");
                cc.addChildPlayer("execute", this::executeTriggerAction).argumentInt("index");
            });
        });

        addChildApply("mscr", c -> {
            c.hidden();
            c.addChild("left", executeMenuScroll(0));
            c.addChild("right", executeMenuScroll(1));
            c.addChild("up", executeMenuScroll(2));
            c.addChild("down", executeMenuScroll(3));
        });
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

    private void executeReload(Context context) {
        if (handleReload == null) return;
        boolean result;
        try {
            result = handleReload.get();
        } catch (Exception e) {
            plugin.getLogger().log(Level.SEVERE, "Exception in reload", e);
            context.send(Component.text("再読み込みできませんでした。内部エラーです", NamedTextColor.RED));
            return;
        }
        if (result) {
            context.send(Component.text("再読み込みしました", NamedTextColor.GOLD));
        } else {
            context.send(Component.text("再読み込みできませんでした", NamedTextColor.RED));
        }
    }

    private Executor executeMapToggle(boolean animate) {
        return context -> {
            Optional<Player> playerArg = context.getOptional(this.playerArg);

            Player player;
            if (playerArg.isPresent()) {
                player = playerArg.get();
            } else if (context.getSenderObject() instanceof Player playerSender) {
                player = playerSender;
            } else {
                context.send(Component.text("プレイヤーを指定してください", NamedTextColor.RED));
                return;
            }

            if (context.getCurrentCommand().getArguments().stream().anyMatch(r -> mapArg.equals(r.getArgument()))) {
                SougenMap map = context.get(mapArg).selected();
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

    private void executeSetLobbyInventory(PlayerSender sender, Context context) {
        Player player = (Player) sender.getInstance();
        ItemStack[] items = player.getInventory().getStorageContents();
        Map<Integer, ItemStack> map = new HashMap<>();
        for (int i = 0; i < items.length; i++) {
            if (items[i] != null) {
                map.put(i, items[i]);
            }
        }
        itemManager.getLobbyConfig().setItems(map, true);
        context.send(Component.text("インベントリのアイテム " + map.size() + " 個を保存しました", NamedTextColor.GREEN));
    }

    private SenderExecutor<PlayerSender> executeSetCommandToItem(SougenItem.Type executeType) {
        return (sender, context) -> {
            Player player = (Player) sender.getInstance();

            String command = String.join(" ", context.argsList());
            if (command.isEmpty()) {
                context.send(Component.text("アイテムに埋め込むコマンドを指定してください", NamedTextColor.RED));
                return;
            }

            ItemStack itemStack = player.getInventory().getItemInMainHand();
            ItemMeta itemMeta = itemStack.getItemMeta();
            if (itemMeta == null || itemStack.getType().isAir()) {
                context.send(Component.text("コマンドを埋め込むアイテムを手に持って実行してください", NamedTextColor.RED));
                return;
            }

            switch (executeType) {
                case PLAYER_COMMAND -> itemManager.setItemCommandPlayer(itemMeta, command);
                case CONSOLE_COMMAND -> itemManager.setItemCommandConsole(itemMeta, command);
                default -> {
                    return;
                }
            }

            itemStack.setItemMeta(itemMeta);
            context.send(Component.text("指定されたコマンドを手持ちアイテムに埋め込みました", NamedTextColor.GREEN));
        };
    }

    private void executeGetCommandToItem(PlayerSender sender, Context context) {
        Player player = (Player) sender.getInstance();

        ItemStack itemStack = player.getInventory().getItemInMainHand();
        ItemMeta itemMeta = itemStack.getItemMeta();
        if (itemMeta == null || itemStack.getType().isAir()) {
            context.send(Component.text("評価するアイテムを手に持って実行してください", NamedTextColor.RED));
            return;
        }

        SougenItem.Type itemType = SougenItem.getTagType(itemStack);
        Component executorName;
        if (SougenItem.Type.PLAYER_COMMAND.equals(itemType)) {
            executorName = Component.text("プレイヤー", NamedTextColor.WHITE);
        } else if (SougenItem.Type.CONSOLE_COMMAND.equals(itemType)) {
            executorName = Component.text("コンソール", NamedTextColor.GOLD);
        } else {
            executorName = Component.text("不明なタイプ", NamedTextColor.GRAY);
        }

        String command = itemManager.getItemCommand(itemMeta);
        if (command != null) {
            context.send(Component.text("埋め込まれたコマンド: /" + command, NamedTextColor.WHITE));
            context.send(Component.text("実行者: ").append(executorName));
        } else {
            context.send(Component.text("このアイテムにはコマンドは埋め込まれていません", NamedTextColor.WHITE));
        }
    }

    private void executeTestLobbyInventory(PlayerSender sender, Context context) {
        Player player = (Player) sender.getInstance();
        player.getInventory().clear();
        itemManager.setupLobbyInventory(player);
    }

    private void executeTriggerList(Context context) {
        Collection<Trigger> triggers = badgeManager.getConfig().getTriggers();
        if (triggers.isEmpty()) {
            context.send(Component.text("設定されているトリガーはありません"));
            return;
        }

        context.send(Component.text("トリガー一覧:", NamedTextColor.DARK_AQUA));
        context.send(Component.join(JoinConfiguration.newlines(), triggers.stream().map(trigger -> {
            TextComponent.Builder text = Component.text()
                    .append(Component.text("- ", NamedTextColor.GRAY))
                    .append(Component.text(trigger.getName(), NamedTextColor.WHITE))
                    .append(Component.text(" (" + trigger.getType().name() + ") ", NamedTextColor.GRAY));

            Component infoText = trigger.infoText();
            if (infoText != null) {
                text.append(infoText.colorIfAbsent(NamedTextColor.GRAY));
            }

            return text;
        }).collect(Collectors.toList())));
    }

    private void executeTriggerAdd(PlayerSender sender, Context context) {
        Player player = (Player) sender.getInstance();
        Trigger.Type mode = context.get(triggerTypeArg);
        String name = context.get("name", StringArg.class);
        String extra = context.getOptional("extra", StringArg.class).orElse(null);

        Trigger exists = badgeManager.getConfig().getTrigger(name);
        if (exists != null) {
            context.send(Component.text("トリガー " + exists.getName() + " (" + exists.getType().name() + ") は既に追加されています", NamedTextColor.RED));
            return;
        }

        BlockPosition blockPosition = BlockPosition.of(player.getLocation());
        Trigger trigger;
        switch (mode) {
            case POINT -> trigger = new PointTrigger(name, extra, blockPosition);
            case BUTTON -> trigger = new ButtonTrigger(name, extra, blockPosition);
            case FALL_VOID -> trigger = new FallvoidTrigger(name, extra);
            case ADVANCEMENT -> {
                if (extra == null) {
                    context.send(Component.text("実績IDを指定してください", NamedTextColor.RED));
                    return;
                }
                trigger = new AdvancementTrigger(name, extra);
            }
            case BROKEN_BOOK -> {
                Block targetBlock = player.getTargetBlockExact(4);
                if (targetBlock == null || !Material.LECTERN.equals(targetBlock.getType())) {
                    context.send(Component.text("書見台を見つめながら実行してください", NamedTextColor.RED));
                    return;
                }
                blockPosition = BlockPosition.of(targetBlock.getLocation());
                trigger = new BrokenBookTrigger(name, extra, blockPosition);
            }
            case CHAIR_REPLACE -> {
                Block targetBlock = player.getTargetBlockExact(4);
                if (targetBlock == null || !Chairs.isChairBlock(targetBlock.getType())) {
                    context.send(Component.text("椅子ブロックを見つめながら実行してください", NamedTextColor.RED));
                    return;
                }
                blockPosition = BlockPosition.of(targetBlock.getLocation());
                trigger = new ChairReplaceTrigger(name, extra, blockPosition);
            }
            default -> {
                context.send(Component.text("トリガー " + mode.name() + " の追加コマンドが実装されていません", NamedTextColor.RED));
                return;
            }
        }
        trigger.actions().add(new BadgeAction());
        badgeManager.getConfig().addTriggerToConfig(trigger);
        context.send(Component.text("トリガー " + trigger.getName() + " (" + trigger.getType().name() + ") を追加しました"));
    }

    private void executeTriggerRemove(Context context) {
        Trigger trigger = context.get(triggerArg);
        boolean removed = badgeManager.getConfig().removeTriggerFromConfig(trigger.getName()) != null;
        if (removed) {
            context.send(Component.text("トリガー " + trigger.getName() + " (" + trigger.getType().name() + ") を削除しました"));
        } else {
            context.send(Component.text("トリガー " + trigger.getName() + " を削除できませんでした", NamedTextColor.RED));
        }
    }

    private void executeTriggerActionList(Context context) {
        Trigger trigger = context.get("name", triggerArg);

        if (trigger.actions().isEmpty()) {
            context.send(Component.text("トリガー " + trigger.getName() + " のアクションはありません", NamedTextColor.RED));
            return;
        }

        context.send(Component.text("トリガー " + trigger.getName() + " のアクション一覧:", NamedTextColor.DARK_AQUA));
        context.send(Component.join(JoinConfiguration.newlines(), IntStream.range(0, trigger.actions().size())
                .mapToObj(i -> Map.entry(i, trigger.actions().get(i)))
                .map(e -> {
                    Integer index = e.getKey();
                    TriggerAction action = e.getValue();

                    TextComponent.Builder text = Component.text()
                            .append(Component.text(index + ". ", NamedTextColor.GRAY))
                            .append(Component.text(action.getType().name() + " ", NamedTextColor.WHITE));

                    Component infoText = action.infoText();
                    if (infoText != null) {
                        text.append(infoText.colorIfAbsent(NamedTextColor.GRAY));
                    }
                    return text.build()
                            .clickEvent(ClickEvent.runCommand("/sougen trigger action " + trigger.getName() + " execute " + index))
                            .hoverEvent(HoverEvent.showText(Component.text("クリックしてこのアクションを実行")));
                }).collect(Collectors.toList())));
    }

    private void executeTriggerActionAdd(PlayerSender sender, Context context) {
        Player player = (Player) sender.getInstance();
        Trigger trigger = context.get(triggerArg);
        TriggerAction.Type actionType = context.get(triggerActionTypeArg);

        TriggerAction action = actionType.getProvider().create(player);
        if (action == null) {
            context.send(Component.text("アクション(" + actionType.name() + ") を作成できませんでした", NamedTextColor.RED));
            return;
        }

        trigger.actions().add(action);
        badgeManager.getConfig().save();
        context.send(Component.text("トリガー " + trigger.getName() + " にアクション #" + (trigger.actions().size() - 1) + " (" + actionType.name() + ") を追加しました"));
    }

    private void executeTriggerActionRemove(Context context) {
        Trigger trigger = context.get("name", triggerArg);
        Integer index = context.get(IntArg.class);

        if (trigger.actions().isEmpty()) {
            context.send(Component.text("トリガー " + trigger.getName() + " にはアクションがありません", NamedTextColor.RED));
            return;
        }

        if (index < 0 || trigger.actions().size() <= index) {
            context.send(Component.text("指定されたインデックスは範囲外です。0 から " + (trigger.actions().size() - 1) + " までです", NamedTextColor.RED));
            return;
        }

        TriggerAction action = trigger.actions().remove((int) index);
        badgeManager.getConfig().save();
        context.send(Component.text("トリガー " + trigger.getName() + " からアクション (" + action.getType().name() + ") を削除しました"));
    }

    private void executeTriggerAction(PlayerSender sender, Context context) {
        Player player = (Player) sender.getInstance();
        Trigger trigger = context.get("name", triggerArg);
        Integer index = context.get(IntArg.class);

        SougenMap map = manager.getPlayerMap(player);
        if (map == null) {
            context.send(Component.text("アクションの実行には想現マップを設定している必要があります", NamedTextColor.RED));
            return;
        }

        if (trigger.actions().isEmpty()) {
            context.send(Component.text("トリガー " + trigger.getName() + " にはアクションがありません", NamedTextColor.RED));
            return;
        }

        if (index < 0 || trigger.actions().size() <= index) {
            context.send(Component.text("指定されたインデックスは範囲外です。0 から " + (trigger.actions().size() - 1) + " までです", NamedTextColor.RED));
            return;
        }

        TriggerAction action = trigger.actions().get(index);
        context.send(Component.text("トリガー " + trigger.getName() + " のアクション #" + index + " " + action.getType().name() + " を実行します"));
        action.execute(player, trigger, map);
    }

    private Executor executeMenuScroll(int orientation) {
        return context -> {
            List<String> args = context.argsList();
            if (args.size() < 2) return;
            Player player = plugin.getServer().getPlayer(args.get(0));
            if (player == null) return;
            Menus.playMenuScroll(plugin, player, args.get(1), orientation);
        };
    }

    public void setHandleReload(@Nullable Supplier<Boolean> handleReload) {
        this.handleReload = handleReload;
    }

}
