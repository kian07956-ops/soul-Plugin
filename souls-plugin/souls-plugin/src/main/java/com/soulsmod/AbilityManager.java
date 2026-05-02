package com.soulsmod;

import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class AbilityManager {

    // Ability IDs
    public static final int NONE = 0;
    public static final int HERO_OF_VILLAGE = 1;
    public static final int DASH = 2;
    public static final int SPEED = 3;

    // Dash cooldown tracking (in ticks)
    private static final Map<UUID, Long> dashCooldowns = new HashMap<>();
    private static final long DASH_COOLDOWN_TICKS = 20 * 60 * 2; // 2 minutes in ticks
    private static final int DASH_BLOCKS = 7;

    public static void updateAbilityEffects(ServerPlayerEntity player) {
        int ability = SoulManager.getAbility(player);
        boolean active = SoulManager.hasAbilityActive(player);

        // Remove all managed effects first
        player.removeStatusEffect(StatusEffects.HERO_OF_THE_VILLAGE);
        player.removeStatusEffect(StatusEffects.SPEED);

        if (!active) return;

        switch (ability) {
            case HERO_OF_VILLAGE -> applyHeroEffect(player);
            case SPEED -> applySpeedEffect(player);
            // DASH is handled on tick / command, no passive effect
        }
    }

    public static void tickPassiveEffects(ServerPlayerEntity player) {
        if (!SoulManager.hasAbilityActive(player)) return;

        int ability = SoulManager.getAbility(player);

        if (ability == HERO_OF_VILLAGE) {
            // Reapply with a long duration so it never expires during normal play
            StatusEffectInstance current = player.getStatusEffect(StatusEffects.HERO_OF_THE_VILLAGE);
            if (current == null || current.getDuration() < 200) {
                applyHeroEffect(player);
            }
        } else if (ability == SPEED) {
            StatusEffectInstance current = player.getStatusEffect(StatusEffects.SPEED);
            if (current == null || current.getDuration() < 200) {
                applySpeedEffect(player);
            }
        }
    }

    private static void applyHeroEffect(ServerPlayerEntity player) {
        // Hero of the Village V (index 4 = level 5)
        player.addStatusEffect(new StatusEffectInstance(StatusEffects.HERO_OF_THE_VILLAGE, 6000, 4, false, false, true));
    }

    private static void applySpeedEffect(ServerPlayerEntity player) {
        // Speed I (index 0 = level 1)
        player.addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, 6000, 0, false, false, true));
    }

    public static boolean tryDash(ServerPlayerEntity player) {
        if (SoulManager.getAbility(player) != DASH) return false;
        if (!SoulManager.hasAbilityActive(player)) {
            player.sendMessage(Text.literal("You need at least 3 souls to use your ability!").formatted(Formatting.RED), false);
            return false;
        }

        UUID uuid = player.getUuid();
        long now = player.getWorld().getTime();
        long lastDash = dashCooldowns.getOrDefault(uuid, 0L);

        if (now - lastDash < DASH_COOLDOWN_TICKS) {
            long remaining = (DASH_COOLDOWN_TICKS - (now - lastDash)) / 20;
            player.sendMessage(Text.literal("Dash on cooldown! " + remaining + "s remaining.").formatted(Formatting.YELLOW), true);
            return false;
        }

        // Perform dash in look direction
        Vec3d look = player.getRotationVec(1.0f).normalize();
        Vec3d dashVec = look.multiply(DASH_BLOCKS);

        player.setVelocity(dashVec.x, Math.max(look.y * DASH_BLOCKS, 0.3), dashVec.z);
        player.velocityModified = true;
        dashCooldowns.put(uuid, now);

        player.sendMessage(Text.literal("Dash!").formatted(Formatting.AQUA), true);
        return true;
    }

    public static long getDashCooldownRemaining(ServerPlayerEntity player) {
        UUID uuid = player.getUuid();
        long now = player.getWorld().getTime();
        long lastDash = dashCooldowns.getOrDefault(uuid, 0L);
        long remaining = DASH_COOLDOWN_TICKS - (now - lastDash);
        return Math.max(0, remaining);
    }

    public static String getAbilityName(int ability) {
        return switch (ability) {
            case HERO_OF_VILLAGE -> "Hero of the Village V";
            case DASH -> "Dash (7 blocks, 2min cooldown)";
            case SPEED -> "Speed I (Passive)";
            default -> "None";
        };
    }
}
