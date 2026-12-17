// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.command;

import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.tree.LiteralCommandNode;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import io.papermc.paper.command.brigadier.argument.ArgumentTypes;
import io.papermc.paper.command.brigadier.argument.resolvers.selector.PlayerSelectorArgumentResolver;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.sabafly.slotmachine.Permissions;
import net.sabafly.slotmachine.SlotMachine;
import net.sabafly.slotmachine.config.MessageService;
import net.sabafly.slotmachine.database.BallRepository;
import net.sabafly.slotmachine.database.MedalRepository;
import net.sabafly.slotmachine.menu.ExchangeMenu;
import net.sabafly.slotmachine.menu.PrizeMenu;
import net.sabafly.slotmachine.service.AdminItemService;
import net.sabafly.slotmachine.service.BallService;
import net.sabafly.slotmachine.service.EconomyService;
import net.sabafly.slotmachine.service.MachineService;
import net.sabafly.slotmachine.service.MedalService;
import net.sabafly.slotmachine.service.PrizeService;
import net.sabafly.slotmachine.service.TicketService;
import net.sabafly.slotmachine.slot.SlotMachineRegistry;
import net.sabafly.slotmachine.slot.SlotMachineType;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.IntSupplier;
import java.util.logging.Level;

public class SlotMachineCommand {
    private final SlotMachine plugin;
    private final MedalService medalService;
    private final BallService ballService;
    private final MachineService machineService;
    private final PrizeService prizeService;
    private final TicketService ticketService;
    private final EconomyService economy;
    private final MessageService messages;
    private final AdminItemService adminItemService;
    private final SlotMachineRegistry machineRegistry;
    private final IntSupplier ballsPerMedalSupplier;

    public SlotMachineCommand(
            SlotMachine plugin,
            MedalService medalService,
            BallService ballService,
            MachineService machineService,
            PrizeService prizeService,
            TicketService ticketService,
            EconomyService economy,
            MessageService messages,
            AdminItemService adminItemService,
            SlotMachineRegistry machineRegistry,
            IntSupplier ballsPerMedalSupplier
    ) {
        this.plugin = plugin;
        this.medalService = medalService;
        this.ballService = ballService;
        this.machineService = machineService;
        this.prizeService = prizeService;
        this.ticketService = ticketService;
        this.economy = economy;
        this.messages = messages;
        this.adminItemService = adminItemService;
        this.machineRegistry = machineRegistry;
        this.ballsPerMedalSupplier = ballsPerMedalSupplier;
    }

    public LiteralCommandNode<CommandSourceStack> buildNode() {
        return Commands.literal("slotmachine")
                .then(Commands.literal("reload")
                        .requires(src -> src.getSender().hasPermission(Permissions.RELOAD))
                        .executes(ctx -> {
                            CommandSender sender = ctx.getSource().getSender();
                            if (plugin.reloadAllConfigs()) {
                                sender.sendMessage(messages.get(sender, "command.reload-success"));
                            } else {
                                sender.sendMessage(messages.get(sender, "command.reload-failed"));
                            }
                            return 1;
                        }))
                .then(Commands.literal("give")
                        .requires(src -> src.getSender().hasPermission(Permissions.GIVE))
                        .then(buildSimpleGiveNode(AdminItemService.AdminItemType.ADMIN_WAND))
                        .then(buildSimpleGiveNode(AdminItemService.AdminItemType.SETTING_WAND))
                        .then(Commands.literal(AdminItemService.AdminItemType.PLACER.id())
                                .executes(ctx -> {
                                    CommandSender sender = ctx.getSource().getSender();
                                    if (!(sender instanceof Player player)) {
                                        sender.sendMessage(messages.get(sender, "command.player-only"));
                                        return 0;
                                    }
                                    return deliverItem(sender, player, adminItemService.createPlacer(player.locale()));
                                })
                                .then(Commands.argument("type", ArgumentTypes.key())
                                        .suggests((ctx, builder) -> {
                                            for (Key key : machineRegistry.keys()) {
                                                builder.suggest(key.asString());
                                            }
                                            return builder.buildFuture();
                                        })
                                        .executes(ctx -> {
                                            CommandSender sender = ctx.getSource().getSender();
                                            if (!(sender instanceof Player player)) {
                                                sender.sendMessage(messages.get(sender, "command.player-only"));
                                                return 0;
                                            }
                                            return executeGivePlacer(sender, player, ctx.getArgument("type", Key.class));
                                        })
                                        .then(Commands.argument("target", ArgumentTypes.player())
                                                .executes(ctx -> {
                                                    CommandSender sender = ctx.getSource().getSender();
                                                    Player target = ctx.getArgument("target", PlayerSelectorArgumentResolver.class)
                                                            .resolve(ctx.getSource()).getFirst();
                                                    return executeGivePlacer(sender, target, ctx.getArgument("type", Key.class));
                                                })))))
                .then(Commands.literal("prize_menu")
                        .requires(src -> src.getSender().hasPermission(Permissions.COMMAND_PRIZE_MENU)
                                || src.getSender().hasPermission(Permissions.PRIZE_MENU_OTHERS))
                        .executes(ctx -> {
                            CommandSender sender = ctx.getSource().getSender();
                            if (!sender.hasPermission(Permissions.COMMAND_PRIZE_MENU)) {
                                sender.sendMessage(messages.get(sender, "command.no-permission"));
                                return 0;
                            }
                            if (!(sender instanceof Player player)) {
                                sender.sendMessage(messages.get(sender, "command.player-only"));
                                return 0;
                            }
                            openPrizeMenu(player);
                            return 1;
                        })
                        .then(Commands.argument("target", ArgumentTypes.player())
                                .requires(src -> src.getSender().hasPermission(Permissions.PRIZE_MENU_OTHERS))
                                .executes(ctx -> {
                                    Player target = ctx.getArgument("target", PlayerSelectorArgumentResolver.class)
                                            .resolve(ctx.getSource()).getFirst();
                                    openPrizeMenu(target);
                                    return 1;
                                })))
                .then(Commands.literal("exchange")
                        .requires(src -> src.getSender().hasPermission(Permissions.COMMAND_EXCHANGE)
                                || src.getSender().hasPermission(Permissions.EXCHANGE_OTHERS))
                        .executes(ctx -> {
                            CommandSender sender = ctx.getSource().getSender();
                            if (!sender.hasPermission(Permissions.COMMAND_EXCHANGE)) {
                                sender.sendMessage(messages.get(sender, "command.no-permission"));
                                return 0;
                            }
                            if (!(sender instanceof Player player)) {
                                sender.sendMessage(messages.get(sender, "command.player-only"));
                                return 0;
                            }
                            openExchangeMenu(player);
                            return 1;
                        })
                        .then(Commands.argument("target", ArgumentTypes.player())
                                .requires(src -> src.getSender().hasPermission(Permissions.EXCHANGE_OTHERS))
                                .executes(ctx -> {
                                    Player target = ctx.getArgument("target", PlayerSelectorArgumentResolver.class)
                                            .resolve(ctx.getSource()).getFirst();
                                    openExchangeMenu(target);
                                    return 1;
                                })))
                .then(Commands.literal("medal")
                        .requires(src -> Permissions.hasAnyMedalPermission(src.getSender()))
                        .then(Commands.literal("list")
                                .requires(src -> src.getSender().hasPermission(Permissions.MEDAL_LIST))
                                .executes(ctx -> {
                                    CommandSender sender = ctx.getSource().getSender();
                                    medalService.listAllAsync().thenAccept(accounts -> {
                                        if (sender instanceof Player p && !p.isOnline()) return;
                                        sender.sendMessage(messages.get(sender, "command.medal-list-header"));
                                        for (MedalRepository.MedalAccount acc : accounts) {
                                            String name = acc.playerName() != null ? acc.playerName() : acc.playerUuid().toString();
                                            sender.sendMessage(messages.get(sender, "command.medal-list-entry",
                                                    Placeholder.unparsed("player", name),
                                                    Placeholder.unparsed("amount", String.valueOf(acc.balance()))));
                                        }
                                    }).exceptionally(ex -> {
                                        plugin.getLogger().log(Level.WARNING, "Failed to list medal accounts", ex);
                                        return null;
                                    });
                                    return 1;
                                }))
                        .then(Commands.literal("get")
                                .requires(src -> src.getSender().hasPermission(Permissions.MEDAL_GET))
                                .then(Commands.argument("player", StringArgumentType.word())
                                        .suggests((ctx, builder) -> {
                                            Bukkit.getOnlinePlayers().forEach(p -> builder.suggest(p.getName()));
                                            return builder.buildFuture();
                                        })
                                        .executes(this::executeMedalGet)))
                        .then(Commands.literal("add")
                                .requires(src -> src.getSender().hasPermission(Permissions.MEDAL_ADD))
                                .then(Commands.argument("player", StringArgumentType.word())
                                        .suggests((ctx, builder) -> {
                                            Bukkit.getOnlinePlayers().forEach(p -> builder.suggest(p.getName()));
                                            return builder.buildFuture();
                                        })
                                        .then(Commands.argument("amount", LongArgumentType.longArg(1))
                                                .executes(ctx -> executeMedalModify(ctx, MedalOp.ADD)))))
                        .then(Commands.literal("remove")
                                .requires(src -> src.getSender().hasPermission(Permissions.MEDAL_REMOVE))
                                .then(Commands.argument("player", StringArgumentType.word())
                                        .suggests((ctx, builder) -> {
                                            Bukkit.getOnlinePlayers().forEach(p -> builder.suggest(p.getName()));
                                            return builder.buildFuture();
                                        })
                                        .then(Commands.argument("amount", LongArgumentType.longArg(1))
                                                .executes(ctx -> executeMedalModify(ctx, MedalOp.REMOVE)))))
                        .then(Commands.literal("set")
                                .requires(src -> src.getSender().hasPermission(Permissions.MEDAL_SET))
                                .then(Commands.argument("player", StringArgumentType.word())
                                        .suggests((ctx, builder) -> {
                                            Bukkit.getOnlinePlayers().forEach(p -> builder.suggest(p.getName()));
                                            return builder.buildFuture();
                                        })
                                        .then(Commands.argument("amount", LongArgumentType.longArg(0))
                                                .executes(ctx -> executeMedalModify(ctx, MedalOp.SET))))))
                .then(Commands.literal("ball")
                        .requires(src -> Permissions.hasAnyBallPermission(src.getSender()))
                        .then(Commands.literal("list")
                                .requires(src -> src.getSender().hasPermission(Permissions.BALL_LIST))
                                .executes(ctx -> {
                                    CommandSender sender = ctx.getSource().getSender();
                                    ballService.listAllAsync().thenAccept(accounts -> {
                                        if (sender instanceof Player p && !p.isOnline()) return;
                                        sender.sendMessage(messages.get(sender, "command.ball-list-header"));
                                        for (BallRepository.BallAccount acc : accounts) {
                                            String name = acc.playerName() != null ? acc.playerName() : acc.playerUuid().toString();
                                            sender.sendMessage(messages.get(sender, "command.ball-list-entry",
                                                    Placeholder.unparsed("player", name),
                                                    Placeholder.unparsed("amount", String.valueOf(acc.balance()))));
                                        }
                                    }).exceptionally(ex -> {
                                        plugin.getLogger().log(Level.WARNING, "Failed to list ball accounts", ex);
                                        return null;
                                    });
                                    return 1;
                                }))
                        .then(Commands.literal("get")
                                .requires(src -> src.getSender().hasPermission(Permissions.BALL_GET))
                                .then(Commands.argument("player", StringArgumentType.word())
                                        .suggests((ctx, builder) -> {
                                            Bukkit.getOnlinePlayers().forEach(p -> builder.suggest(p.getName()));
                                            return builder.buildFuture();
                                        })
                                        .executes(this::executeBallGet)))
                        .then(Commands.literal("add")
                                .requires(src -> src.getSender().hasPermission(Permissions.BALL_ADD))
                                .then(Commands.argument("player", StringArgumentType.word())
                                        .suggests((ctx, builder) -> {
                                            Bukkit.getOnlinePlayers().forEach(p -> builder.suggest(p.getName()));
                                            return builder.buildFuture();
                                        })
                                        .then(Commands.argument("amount", LongArgumentType.longArg(1))
                                                .executes(ctx -> executeBallModify(ctx, MedalOp.ADD)))))
                        .then(Commands.literal("remove")
                                .requires(src -> src.getSender().hasPermission(Permissions.BALL_REMOVE))
                                .then(Commands.argument("player", StringArgumentType.word())
                                        .suggests((ctx, builder) -> {
                                            Bukkit.getOnlinePlayers().forEach(p -> builder.suggest(p.getName()));
                                            return builder.buildFuture();
                                        })
                                        .then(Commands.argument("amount", LongArgumentType.longArg(1))
                                                .executes(ctx -> executeBallModify(ctx, MedalOp.REMOVE)))))
                        .then(Commands.literal("set")
                                .requires(src -> src.getSender().hasPermission(Permissions.BALL_SET))
                                .then(Commands.argument("player", StringArgumentType.word())
                                        .suggests((ctx, builder) -> {
                                            Bukkit.getOnlinePlayers().forEach(p -> builder.suggest(p.getName()));
                                            return builder.buildFuture();
                                        })
                                        .then(Commands.argument("amount", LongArgumentType.longArg(0))
                                                .executes(ctx -> executeBallModify(ctx, MedalOp.SET))))))
                .then(Commands.literal("machine")
                        .requires(src -> Permissions.hasAnyMachinePermission(src.getSender()))
                        .then(Commands.literal("list")
                                .requires(src -> src.getSender().hasPermission(Permissions.MACHINE_LIST))
                                .executes(ctx -> {
                                    CommandSender sender = ctx.getSource().getSender();
                                    machineService.listAllMachinesAsync().thenAccept(all -> {
                                        if (sender instanceof Player p && !p.isOnline()) {
                                            return;
                                        }
                                        sender.sendMessage(messages.get(sender, "command.machine-list-header",
                                                Placeholder.unparsed("count", String.valueOf(all.size()))));
                                        for (var entry : all) {
                                            var rec = entry.record();
                                            Component status = messages.get(sender, entry.loaded()
                                                    ? "command.machine-list-status-loaded"
                                                    : "command.machine-list-status-unloaded");
                                            sender.sendMessage(messages.get(sender, "command.machine-list-entry",
                                                    Placeholder.unparsed("id", rec.id().toString()),
                                                    Placeholder.unparsed("type", rec.machineType().asString()),
                                                    Placeholder.unparsed("world", rec.worldName()),
                                                    Placeholder.unparsed("x", String.valueOf(rec.x())),
                                                    Placeholder.unparsed("y", String.valueOf(rec.y())),
                                                    Placeholder.unparsed("z", String.valueOf(rec.z())),
                                                    Placeholder.unparsed("setting", String.valueOf(rec.settingId())))
                                                    .append(status));
                                        }
                                    }).exceptionally(ex -> {
                                        plugin.getLogger().log(Level.WARNING, "Failed to list machines", ex);
                                        if (!(sender instanceof Player p) || p.isOnline()) {
                                            sender.sendMessage(messages.get(sender, "command.machine-list-failed"));
                                        }
                                        return null;
                                    });
                                    return 1;
                                }))
                        .then(Commands.literal("remove")
                                .requires(src -> src.getSender().hasPermission(Permissions.MACHINE_REMOVE))
                                .then(Commands.argument("uuid", StringArgumentType.word())
                                        .suggests((ctx, builder) -> {
                                            machineService.getAllMachines().forEach(m -> builder.suggest(m.id().toString()));
                                            return builder.buildFuture();
                                        })
                                        .executes(ctx -> {
                                            CommandSender sender = ctx.getSource().getSender();
                                            String raw = StringArgumentType.getString(ctx, "uuid");
                                            UUID id;
                                            try {
                                                id = UUID.fromString(raw);
                                            } catch (IllegalArgumentException ignored) {
                                                sender.sendMessage(messages.get(sender, "command.machine-not-found"));
                                                return 0;
                                            }
                                            machineService.destroyMachineIncludingUnloaded(id).thenAccept(removed -> {
                                                if (sender instanceof Player p && !p.isOnline()) {
                                                    return;
                                                }
                                                if (removed) {
                                                    sender.sendMessage(messages.get(sender, "command.machine-removed",
                                                            Placeholder.unparsed("id", raw)));
                                                } else {
                                                    sender.sendMessage(messages.get(sender, "command.machine-not-found"));
                                                }
                                            }).exceptionally(ex -> {
                                                plugin.getLogger().log(Level.WARNING, "Failed to remove machine " + raw, ex);
                                                if (!(sender instanceof Player p) || p.isOnline()) {
                                                    sender.sendMessage(messages.get(sender, "command.machine-remove-failed"));
                                                }
                                                return null;
                                            });
                                            return 1;
                                        }))))
                .build();
    }

    private com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> buildSimpleGiveNode(
            AdminItemService.AdminItemType type
    ) {
        return Commands.literal(type.id())
                .executes(ctx -> {
                    CommandSender sender = ctx.getSource().getSender();
                    if (!(sender instanceof Player player)) {
                        sender.sendMessage(messages.get(sender, "command.player-only"));
                        return 0;
                    }
                    return deliverItem(sender, player, adminItemService.createItem(type, player.locale()));
                })
                .then(Commands.argument("target", ArgumentTypes.player())
                        .executes(ctx -> {
                            CommandSender sender = ctx.getSource().getSender();
                            Player target = ctx.getArgument("target", PlayerSelectorArgumentResolver.class)
                                    .resolve(ctx.getSource()).getFirst();
                            return deliverItem(sender, target, adminItemService.createItem(type, target.locale()));
                        }));
    }

    public List<String> aliases() {
        return List.of("sm");
    }

    private int executeGivePlacer(CommandSender sender, Player target, Key rawKey) {
        SlotMachineType machineType = resolveMachineType(rawKey);
        if (machineType == null) {
            sender.sendMessage(messages.get(sender, "command.give-unknown-type",
                    Placeholder.unparsed("type", rawKey.asString())));
            return 0;
        }
        return deliverItem(sender, target, adminItemService.createPlacer(machineType, target.locale()));
    }

    private @Nullable SlotMachineType resolveMachineType(Key rawKey) {
        SlotMachineType exact = machineRegistry.get(rawKey);
        if (exact != null) {
            return exact;
        }
        if (Key.MINECRAFT_NAMESPACE.equals(rawKey.namespace())) {
            return machineRegistry.get(Key.key(SlotMachineRegistry.DEFAULT_NAMESPACE, rawKey.value()));
        }
        return null;
    }

    private int deliverItem(CommandSender sender, Player target, ItemStack stack) {
        String targetName = target.getName();
        var scheduled = target.getScheduler().run(plugin, task -> {
            var leftovers = target.getInventory().addItem(stack);
            leftovers.values().forEach(drop -> target.getWorld().dropItemNaturally(target.getLocation(), drop));
            sender.sendMessage(messages.get(sender, "command.give-success",
                    Placeholder.unparsed("player", targetName),
                    Placeholder.component("item", stack.displayName())));
        }, () -> sender.sendMessage(messages.get(sender, "command.player-not-found",
                Placeholder.unparsed("player", targetName))));
        if (scheduled == null) {
            sender.sendMessage(messages.get(sender, "command.player-not-found",
                    Placeholder.unparsed("player", targetName)));
            return 0;
        }
        return 1;
    }

    private void openPrizeMenu(Player player) {
        PrizeMenu.openAsync(plugin, player, 1, medalService, ballService, prizeService, ticketService, messages, ballsPerMedalSupplier.getAsInt());
    }

    private void openExchangeMenu(Player player) {
        player.getScheduler().run(plugin, task -> {
            ExchangeMenu menu = new ExchangeMenu(plugin, player, prizeService, economy, messages);
            player.openInventory(menu.getInventory());
        }, null);
    }

    private enum MedalOp { ADD, REMOVE, SET }

    private int executeMedalGet(CommandContext<CommandSourceStack> ctx) {
        CommandSender sender = ctx.getSource().getSender();
        String targetName = StringArgumentType.getString(ctx, "player");
        resolvePlayerAsync(targetName).thenCompose(target -> {
            if (target == null) {
                if (!(sender instanceof Player p) || p.isOnline()) {
                    sender.sendMessage(messages.get(sender, "command.player-not-found", Placeholder.unparsed("player", targetName)));
                }
                return CompletableFuture.completedFuture(null);
            }
            return medalService.getBalanceAsync(target.uuid()).thenAccept(balance -> {
                if (sender instanceof Player p && !p.isOnline()) return;
                sender.sendMessage(messages.get(sender, "command.medal-get",
                        Placeholder.unparsed("player", target.name()),
                        Placeholder.unparsed("amount", String.valueOf(balance))));
            });
        }).exceptionally(ex -> {
            plugin.getLogger().log(Level.WARNING, "Failed to get medal balance for " + targetName, ex);
            return null;
        });
        return 1;
    }

    private int executeMedalModify(CommandContext<CommandSourceStack> ctx, MedalOp op) {
        CommandSender sender = ctx.getSource().getSender();
        String targetName = StringArgumentType.getString(ctx, "player");
        long amount = LongArgumentType.getLong(ctx, "amount");
        resolvePlayerAsync(targetName).thenCompose(target -> {
            if (target == null) {
                if (!(sender instanceof Player p) || p.isOnline()) {
                    sender.sendMessage(messages.get(sender, "command.player-not-found", Placeholder.unparsed("player", targetName)));
                }
                return CompletableFuture.completedFuture(null);
            }
            return switch (op) {
                case ADD -> medalService.addMedalAsync(target.uuid(), target.name(), amount).thenAccept(next -> {
                    if (sender instanceof Player p && !p.isOnline()) return;
                    sender.sendMessage(messages.get(sender, "command.medal-added",
                            Placeholder.unparsed("player", target.name()),
                            Placeholder.unparsed("amount", String.valueOf(amount)),
                            Placeholder.unparsed("balance", String.valueOf(next))));
                });
                case REMOVE -> medalService.removeMedalAsync(target.uuid(), target.name(), amount).thenAccept(next -> {
                    if (sender instanceof Player p && !p.isOnline()) return;
                    sender.sendMessage(messages.get(sender, "command.medal-removed",
                            Placeholder.unparsed("player", target.name()),
                            Placeholder.unparsed("amount", String.valueOf(amount)),
                            Placeholder.unparsed("balance", String.valueOf(next))));
                });
                case SET -> medalService.setMedalAsync(target.uuid(), target.name(), amount).thenRun(() -> {
                    if (sender instanceof Player p && !p.isOnline()) return;
                    sender.sendMessage(messages.get(sender, "command.medal-set",
                            Placeholder.unparsed("player", target.name()),
                            Placeholder.unparsed("amount", String.valueOf(amount))));
                });
            };
        }).exceptionally(ex -> {
            plugin.getLogger().log(Level.WARNING, "Failed to modify medal balance for " + targetName, ex);
            return null;
        });
        return 1;
    }

    private int executeBallGet(CommandContext<CommandSourceStack> ctx) {
        CommandSender sender = ctx.getSource().getSender();
        String targetName = StringArgumentType.getString(ctx, "player");
        resolvePlayerAsync(targetName).thenCompose(target -> {
            if (target == null) {
                if (!(sender instanceof Player p) || p.isOnline()) {
                    sender.sendMessage(messages.get(sender, "command.player-not-found", Placeholder.unparsed("player", targetName)));
                }
                return CompletableFuture.completedFuture(null);
            }
            return ballService.getBalanceAsync(target.uuid()).thenAccept(balance -> {
                if (sender instanceof Player p && !p.isOnline()) return;
                sender.sendMessage(messages.get(sender, "command.ball-get",
                        Placeholder.unparsed("player", target.name()),
                        Placeholder.unparsed("amount", String.valueOf(balance))));
            });
        }).exceptionally(ex -> {
            plugin.getLogger().log(Level.WARNING, "Failed to get ball balance for " + targetName, ex);
            return null;
        });
        return 1;
    }

    private int executeBallModify(CommandContext<CommandSourceStack> ctx, MedalOp op) {
        CommandSender sender = ctx.getSource().getSender();
        String targetName = StringArgumentType.getString(ctx, "player");
        long amount = LongArgumentType.getLong(ctx, "amount");
        resolvePlayerAsync(targetName).thenCompose(target -> {
            if (target == null) {
                if (!(sender instanceof Player p) || p.isOnline()) {
                    sender.sendMessage(messages.get(sender, "command.player-not-found", Placeholder.unparsed("player", targetName)));
                }
                return CompletableFuture.completedFuture(null);
            }
            return switch (op) {
                case ADD -> ballService.addBallAsync(target.uuid(), target.name(), amount).thenAccept(next -> {
                    if (sender instanceof Player p && !p.isOnline()) return;
                    sender.sendMessage(messages.get(sender, "command.ball-added",
                            Placeholder.unparsed("player", target.name()),
                            Placeholder.unparsed("amount", String.valueOf(amount)),
                            Placeholder.unparsed("balance", String.valueOf(next))));
                });
                case REMOVE -> ballService.removeBallAsync(target.uuid(), target.name(), amount).thenAccept(next -> {
                    if (sender instanceof Player p && !p.isOnline()) return;
                    sender.sendMessage(messages.get(sender, "command.ball-removed",
                            Placeholder.unparsed("player", target.name()),
                            Placeholder.unparsed("amount", String.valueOf(amount)),
                            Placeholder.unparsed("balance", String.valueOf(next))));
                });
                case SET -> ballService.setBallAsync(target.uuid(), target.name(), amount).thenRun(() -> {
                    if (sender instanceof Player p && !p.isOnline()) return;
                    sender.sendMessage(messages.get(sender, "command.ball-set",
                            Placeholder.unparsed("player", target.name()),
                            Placeholder.unparsed("amount", String.valueOf(amount))));
                });
            };
        }).exceptionally(ex -> {
            plugin.getLogger().log(Level.WARNING, "Failed to modify ball balance for " + targetName, ex);
            return null;
        });
        return 1;
    }

    private CompletableFuture<@Nullable ResolvedPlayer> resolvePlayerAsync(String nameOrUuid) {
        Player online = Bukkit.getPlayerExact(nameOrUuid);
        if (online != null) {
            return CompletableFuture.completedFuture(new ResolvedPlayer(online.getUniqueId(), online.getName()));
        }
        return medalService.findByNameAsync(nameOrUuid).thenCompose(cached -> {
            if (cached.isPresent()) {
                return CompletableFuture.completedFuture(new ResolvedPlayer(
                        cached.get().playerUuid(),
                        cached.get().playerName() != null ? cached.get().playerName() : nameOrUuid
                ));
            }
            return ballService.findByNameAsync(nameOrUuid).thenApply(cachedBall -> {
                if (cachedBall.isPresent()) {
                    return new ResolvedPlayer(
                            cachedBall.get().playerUuid(),
                            cachedBall.get().playerName() != null ? cachedBall.get().playerName() : nameOrUuid
                    );
                }
                try {
                    UUID uuid = UUID.fromString(nameOrUuid);
                    OfflinePlayer off = Bukkit.getOfflinePlayer(uuid);
                    return new ResolvedPlayer(uuid, off.getName() != null ? off.getName() : nameOrUuid);
                } catch (IllegalArgumentException ignored) {
                }
                OfflinePlayer offline = Bukkit.getOfflinePlayerIfCached(nameOrUuid);
                if (offline != null) {
                    return new ResolvedPlayer(offline.getUniqueId(), offline.getName() != null ? offline.getName() : nameOrUuid);
                }
                return null;
            });
        });
    }

    private record ResolvedPlayer(UUID uuid, String name) {}
}
