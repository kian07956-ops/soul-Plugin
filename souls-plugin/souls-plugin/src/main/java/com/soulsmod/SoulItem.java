package com.soulsmod;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;

public class SoulItem extends Item {

    public SoulItem(Settings settings) {
        super(settings);
    }

    @Override
    public Text getName(ItemStack stack) {
        return Text.literal("Soul").formatted(Formatting.LIGHT_PURPLE);
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        if (!world.isClient && user instanceof ServerPlayerEntity player) {
            ItemStack stack = player.getStackInHand(hand);
            int currentSouls = SoulManager.getSouls(player);

            if (currentSouls >= SoulManager.MAX_SOULS) {
                player.sendMessage(Text.literal("Your soul is already at maximum capacity!").formatted(Formatting.RED), false);
                return TypedActionResult.fail(stack);
            }

            // Absorb the soul
            SoulManager.setSouls(player, currentSouls + 1);
            stack.decrement(1);

            player.sendMessage(Text.literal("You absorbed a soul! ").formatted(Formatting.LIGHT_PURPLE)
                    .append(Text.literal("(" + SoulManager.getSouls(player) + "/" + SoulManager.MAX_SOULS + " souls)").formatted(Formatting.GRAY)), false);

            SoulManager.sendSoulStatus(player);
            AbilityManager.updateAbilityEffects(player);
        }
        return TypedActionResult.success(user.getStackInHand(hand));
    }
}
