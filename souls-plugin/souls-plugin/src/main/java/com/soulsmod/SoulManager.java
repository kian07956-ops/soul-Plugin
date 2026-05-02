package com.soulsmod;

import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class SoulManager {

    public static final int MIN_SOULS = 1;
    public static final int MAX_SOULS = 5;
    public static final int ABILITY_SOULS_THRESHOLD = 3;
    public static final int DEFAULT_SOULS = 3;

    // Soul counts per player UUID
    private static final Map<UUID, Integer> soulCounts = new HashMap<>();
    // Chosen ability per player UUID: 0=none, 1=hero, 2=dash, 3=speed
    private static final Map<UUID, Integer> abilityChoices = new HashMap<>();
    // Track if player has already chosen (so they can't rechoose)
    private static final Map<UUID, Boolean> hasChosen = new HashMap<>();

    public static int getSouls(ServerPlayerEntity player) {
        return soulCounts.getOrDefault(player.getUuid(), DEFAULT_SOULS);
    }

    public static void setSouls(ServerPlayerEntity player, int count) {
        int clamped = Math.max(MIN_SOULS, Math.min(MAX_SOULS, count));
        soulCounts.put(player.getUuid(), clamped);
    }

    public static void initPlayer(ServerPlayerEntity player) {
        UUID uuid = player.getUuid();
        if (!soulCounts.containsKey(uuid)) {
            soulCounts.put(uuid, DEFAULT_SOULS);
        }
    }

    public static boolean hasChosenAbility(ServerPlayerEntity player) {
        return hasChosen.getOrDefault(player.getUuid(), false);
    }

    public static int getAbility(ServerPlayerEntity player) {
        return abilityChoices.getOrDefault(player.getUuid(), 0);
    }

    public static boolean setAbility(ServerPlayerEntity player, int ability) {
        UUID uuid = player.getUuid();
        if (hasChosen.getOrDefault(uuid, false)) {
            return false; // Already chosen
        }
        abilityChoices.put(uuid, ability);
        hasChosen.put(uuid, true);
        return true;
    }

    public static boolean canLoseSoul(ServerPlayerEntity player) {
        return getSouls(player) > MIN_SOULS;
    }

    public static boolean hasAbilityActive(ServerPlayerEntity player) {
        return getSouls(player) >= ABILITY_SOULS_THRESHOLD;
    }

    public static boolean isImmuneToBadEffects(ServerPlayerEntity player) {
        return getSouls(player) >= MAX_SOULS;
    }

    public static void stealSoul(ServerPlayerEntity killer, ServerPlayerEntity victim) {
        int victimSouls = getSouls(victim);
        int killerSouls = getSouls(killer);

        if (victimSouls <= MIN_SOULS) {
            // Victim at 1 soul — soul drops as item instead
            if (killerSouls < MAX_SOULS) {
                // Killer picks up the drop (handled elsewhere with item drop)
            }
            return;
        }

        // Normal steal
        setSouls(victim, victimSouls - 1);
        if (killerSouls < MAX_SOULS) {
            setSouls(killer, killerSouls + 1);
        }
    }

    // Persistence: Save to NBT
    public static NbtCompound saveToNbt(ServerPlayerEntity player) {
        NbtCompound tag = new NbtCompound();
        tag.putInt("souls", getSouls(player));
        tag.putInt("ability", getAbility(player));
        tag.putBoolean("hasChosen", hasChosenAbility(player));
        return tag;
    }

    public static void loadFromNbt(ServerPlayerEntity player, NbtCompound tag) {
        UUID uuid = player.getUuid();
        if (tag.contains("souls")) {
            soulCounts.put(uuid, tag.getInt("souls"));
        } else {
            soulCounts.put(uuid, DEFAULT_SOULS);
        }
        if (tag.contains("ability")) {
            abilityChoices.put(uuid, tag.getInt("ability"));
        }
        if (tag.contains("hasChosen")) {
            hasChosen.put(uuid, tag.getBoolean("hasChosen"));
        }
    }

    public static void sendSoulStatus(ServerPlayerEntity player) {
        int souls = getSouls(player);
        String bar = buildSoulBar(souls);
        player.sendMessage(Text.literal("✦ Souls: " + bar + " (" + souls + "/" + MAX_SOULS + ")").formatted(Formatting.LIGHT_PURPLE), true);
    }

    private static String buildSoulBar(int souls) {
        StringBuilder sb = new StringBuilder();
        for (int i = 1; i <= MAX_SOULS; i++) {
            if (i <= souls) {
                sb.append("§d✦");
            } else {
                sb.append("§8✦");
            }
        }
        return sb.toString();
    }
}
