package com.soulsmod;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.item.v1.FabricItemSettings;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.minecraft.server.command.CommandManager;
import net.minecraft.command.argument.EntityArgumentType;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class SoulsMod implements ModInitializer {

    public static final String MOD_ID = "soulsmod";

    // The custom Soul item
    public static final SoulItem SOUL_ITEM = new SoulItem(new FabricItemSettings().maxCount(64));

    // Tick counters per player for nausea (every 10 min = 12000 ticks)
    private static final Map<UUID, Integer> nauseaTimers = new HashMap<>();
    // General tick counter
    private static int globalTick = 0;
    // Nausea interval: 10 minutes in ticks
    private static final int NAUSEA_INTERVAL = 20 * 60 * 10;
    // Nausea duration: 10 seconds in ticks
    private static final int NAUSEA_DURATION = 20 * 10;
    // Passive effect refresh: every 5 seconds
    private static final int PASSIVE_REFRESH = 100;

    @Override
    public void onInitialize() {
        // Register custom soul item
        Registry.register(Registries.ITEM, new Identifier(MOD_ID, "soul"), SOUL_ITEM);

        registerPlayerJoinEvents();
        registerDeathEvents();
        registerTickEvents();
        registerCommands();

        System.out.println("[SoulsMod] Souls Mod initialized!");
    }

    private void registerPlayerJoinEvents() {
        // First join
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayerEntity player = handler.getPlayer();
            SoulManager.initPlayer(player);

            // Brief delay then prompt ability selection if needed
            server.execute(() -> {
                if (!SoulManager.hasChosenAbility(player)) {
                    sendAbilitySelectionPrompt(player);
                } else {
                    SoulManager.sendSoulStatus(player);
                    AbilityManager.updateAbilityEffects(player);
                }
            });
        });

        // Re-join (respawn)
        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
            SoulManager.initPlayer(newPlayer);
            AbilityManager.updateAbilityEffects(newPlayer);
            SoulManager.sendSoulStatus(newPlayer);
            if (!SoulManager.hasChosenAbility(newPlayer)) {
                sendAbilitySelectionPrompt(newPlayer);
            }
        });
    }

    private void registerDeathEvents() {
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, damageSource) -> {
            if (!(entity instanceof ServerPlayerEntity victim)) return;

            if (!(damageSource.getAttacker() instanceof ServerPlayerEntity killer)) return;

            int victimSouls = SoulManager.getSouls(victim);
            int killerSouls = SoulManager.getSouls(killer);

            boolean victimAtMin = (victimSouls <= SoulManager.MIN_SOULS);
            boolean killerAtMax = (killerSouls >= SoulManager.MAX_SOULS);

            if (victimAtMin || killerAtMax) {
                // Drop a soul item at victim's last position
                Vec3d pos = victim.getPos();
                ItemStack soulStack = new ItemStack(SOUL_ITEM, 1);
                ItemEntity soulDrop = new ItemEntity(victim.getWorld(), pos.x, pos.y, pos.z, soulStack);
                soulDrop.setPickupDelay(20);
                victim.getWorld().spawnEntity(soulDrop);
            }

            // Update ability effects after soul count changes
            AbilityManager.updateAbilityEffects(victim);
            AbilityManager.updateAbilityEffects(killer);
            SoulManager.sendSoulStatus(killer);
            SoulManager.sendSoulStatus(victim);
        });
    }

    private void registerTickEvents() {
        ServerTickEvents.END_SERVER_TICK.register((MinecraftServer server) -> {
            globalTick++;

            for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
                tickPlayer(player);
            }
        });
    }

    private void tickPlayer(ServerPlayerEntity player) {
        UUID uuid = player.getUuid();
        int souls = SoulManager.getSouls(player);

        // === Nausea at 1 soul every 10 minutes ===
        if (souls <= SoulManager.MIN_SOULS) {
            int timer = nauseaTimers.getOrDefault(uuid, 0) + 1;
            if (timer >= NAUSEA_INTERVAL) {
                player.addStatusEffect(new StatusEffectInstance(StatusEffects.NAUSEA, NAUSEA_DURATION, 0, false, true, true));
                nauseaTimers.put(uuid, 0);
            } else {
                nauseaTimers.put(uuid, timer);
            }
        } else {
            nauseaTimers.put(uuid, 0);
        }

        // === Bad effect immunity at 5 souls ===
        if (SoulManager.isImmuneToBadEffects(player)) {
            removeNegativeEffects(player);
        }

        // === Passive ability refresh every 5 seconds ===
        if (globalTick % PASSIVE_REFRESH == 0) {
            AbilityManager.tickPassiveEffects(player);
        }

        // === Action bar soul display every 40 ticks (2 seconds) ===
        if (globalTick % 40 == 0) {
            SoulManager.sendSoulStatus(player);
        }
    }

    private void removeNegativeEffects(ServerPlayerEntity player) {
        // List of bad effects to strip if player is at 5 souls
        StatusEffects[] badEffects = {
            StatusEffects.POISON, StatusEffects.WITHER, StatusEffects.WEAKNESS,
            StatusEffects.SLOWNESS, StatusEffects.MINING_FATIGUE, StatusEffects.BLINDNESS,
            StatusEffects.HUNGER, StatusEffects.NAUSEA, StatusEffects.LEVITATION,
            StatusEffects.BAD_OMEN, StatusEffects.UNLUCK
        };
        for (var effect : badEffects) {
            StatusEffectInstance instance = player.getStatusEffect(effect);
            // Only remove if not one of our managed buffs (they're flagged ambient=false, showIcon=true)
            if (instance != null && !instance.isAmbient()) {
                player.removeStatusEffect(effect);
            }
        }
    }

    private void registerCommands() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {

            // /ability choose <1|2|3>
            dispatcher.register(CommandManager.literal("ability")
                .then(CommandManager.literal("choose")
                    .then(CommandManager.argument("number", IntegerArgumentType.integer(1, 3))
                        .executes(ctx -> {
                            ServerPlayerEntity player = ctx.getSource().getPlayer();
                            if (player == null) return 0;
                            int choice = IntegerArgumentType.getInteger(ctx, "number");
                            return handleAbilityChoice(player, choice);
                        })
                    )
                )
                .then(CommandManager.literal("info")
                    .executes(ctx -> {
                        ServerPlayerEntity player = ctx.getSource().getPlayer();
                        if (player == null) return 0;
                        sendAbilityInfo(player);
                        return 1;
                    })
                )
                .then(CommandManager.literal("dash")
                    .executes(ctx -> {
                        ServerPlayerEntity player = ctx.getSource().getPlayer();
                        if (player == null) return 0;
                        AbilityManager.tryDash(player);
                        return 1;
                    })
                )
            );

            // /souls - check your souls
            dispatcher.register(CommandManager.literal("souls")
                .executes(ctx -> {
                    ServerPlayerEntity player = ctx.getSource().getPlayer();
                    if (player == null) return 0;
                    int souls = SoulManager.getSouls(player);
                    player.sendMessage(Text.literal("You have ").formatted(Formatting.WHITE)
                        .append(Text.literal(souls + " souls").formatted(Formatting.LIGHT_PURPLE))
                        .append(Text.literal(" (" + souls + "/" + SoulManager.MAX_SOULS + ")").formatted(Formatting.GRAY)), false);
                    String abilityName = AbilityManager.getAbilityName(SoulManager.getAbility(player));
                    player.sendMessage(Text.literal("Ability: ").formatted(Formatting.WHITE)
                        .append(Text.literal(abilityName).formatted(
                            SoulManager.hasAbilityActive(player) ? Formatting.GREEN : Formatting.DARK_GRAY
                        )), false);
                    return 1;
                })
            );

            // /givesouls <player> <amount> - admin command
            dispatcher.register(CommandManager.literal("givesouls")
                .requires(source -> source.hasPermissionLevel(2))
                .then(CommandManager.argument("target", EntityArgumentType.player())
                    .then(CommandManager.argument("amount", IntegerArgumentType.integer(-5, 5))
                        .executes(ctx -> {
                            ServerPlayerEntity target = EntityArgumentType.getPlayer(ctx, "target");
                            int amount = IntegerArgumentType.getInteger(ctx, "amount");
                            int newSouls = SoulManager.getSouls(target) + amount;
                            SoulManager.setSouls(target, newSouls);
                            AbilityManager.updateAbilityEffects(target);
                            ctx.getSource().sendFeedback(() -> Text.literal("Set " + target.getName().getString() + "'s souls to " + SoulManager.getSouls(target)), false);
                            return 1;
                        })
                    )
                )
            );
        });
    }

    private int handleAbilityChoice(ServerPlayerEntity player, int choice) {
        if (SoulManager.hasChosenAbility(player)) {
            player.sendMessage(Text.literal("You have already chosen your ability and cannot change it!").formatted(Formatting.RED), false);
            return 0;
        }

        boolean success = SoulManager.setAbility(player, choice);
        if (success) {
            String name = AbilityManager.getAbilityName(choice);
            player.sendMessage(Text.empty()
                .append(Text.literal("━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━\n").formatted(Formatting.DARK_PURPLE))
                .append(Text.literal("  ✦ Ability Chosen: ").formatted(Formatting.WHITE))
                .append(Text.literal(name + "\n").formatted(Formatting.LIGHT_PURPLE))
                .append(Text.literal("  This choice is permanent!\n").formatted(Formatting.GRAY))
                .append(Text.literal("━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━").formatted(Formatting.DARK_PURPLE)),
                false);
            AbilityManager.updateAbilityEffects(player);
        }
        return success ? 1 : 0;
    }

    private void sendAbilitySelectionPrompt(ServerPlayerEntity player) {
        player.sendMessage(Text.empty()
            .append(Text.literal("━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━\n").formatted(Formatting.DARK_PURPLE))
            .append(Text.literal("  ✦ SOULS MOD ✦\n").formatted(Formatting.LIGHT_PURPLE))
            .append(Text.literal("  You start with 3 souls.\n").formatted(Formatting.WHITE))
            .append(Text.literal("  Choose your permanent ability:\n\n").formatted(Formatting.GRAY))
            .append(Text.literal("  [1] ").formatted(Formatting.YELLOW))
            .append(Text.literal("Hero of the Village V (Passive)\n").formatted(Formatting.WHITE))
            .append(Text.literal("  [2] ").formatted(Formatting.YELLOW))
            .append(Text.literal("Dash 7 blocks (2min cooldown)\n").formatted(Formatting.WHITE))
            .append(Text.literal("  [3] ").formatted(Formatting.YELLOW))
            .append(Text.literal("Speed I (Passive)\n\n").formatted(Formatting.WHITE))
            .append(Text.literal("  Type: ").formatted(Formatting.GRAY))
            .append(Text.literal("/ability choose <1|2|3>").formatted(Formatting.AQUA))
            .append(Text.literal("\n  This choice is permanent!\n").formatted(Formatting.RED))
            .append(Text.literal("━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━").formatted(Formatting.DARK_PURPLE)),
            false);
    }

    private void sendAbilityInfo(ServerPlayerEntity player) {
        int souls = SoulManager.getSouls(player);
        int ability = SoulManager.getAbility(player);
        boolean active = SoulManager.hasAbilityActive(player);

        player.sendMessage(Text.empty()
            .append(Text.literal("━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━\n").formatted(Formatting.DARK_PURPLE))
            .append(Text.literal("  ✦ Soul Status ✦\n").formatted(Formatting.LIGHT_PURPLE))
            .append(Text.literal("  Souls: ").formatted(Formatting.WHITE))
            .append(Text.literal(souls + "/" + SoulManager.MAX_SOULS + "\n").formatted(Formatting.LIGHT_PURPLE))
            .append(Text.literal("  Ability: ").formatted(Formatting.WHITE))
            .append(Text.literal(AbilityManager.getAbilityName(ability) + "\n").formatted(active ? Formatting.GREEN : Formatting.DARK_GRAY))
            .append(Text.literal("  Status: ").formatted(Formatting.WHITE))
            .append(Text.literal(active ? "ACTIVE" : "INACTIVE (need 3+ souls)").formatted(active ? Formatting.GREEN : Formatting.RED))
            .append(Text.literal("\n━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━").formatted(Formatting.DARK_PURPLE)),
            false);

        if (ability == AbilityManager.DASH && active) {
            long remaining = AbilityManager.getDashCooldownRemaining(player) / 20;
            player.sendMessage(Text.literal("  Dash cooldown: " + remaining + "s remaining").formatted(
                remaining == 0 ? Formatting.GREEN : Formatting.YELLOW), false);
        }
    }
}
