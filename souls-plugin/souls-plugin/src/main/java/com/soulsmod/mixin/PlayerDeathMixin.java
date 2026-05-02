package com.soulsmod.mixin;

import com.soulsmod.SoulManager;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerPlayerEntity.class)
public class PlayerDeathMixin {

    @Inject(method = "onDeath", at = @At("HEAD"))
    private void onPlayerDeath(DamageSource source, CallbackInfo ci) {
        ServerPlayerEntity player = (ServerPlayerEntity)(Object)this;

        // Check if the killer is a player
        if (source.getAttacker() instanceof ServerPlayerEntity killer) {
            handlePvPDeath(killer, player);
        }
        // Natural death — no soul loss
    }

    private void handlePvPDeath(ServerPlayerEntity killer, ServerPlayerEntity victim) {
        int victimSouls = SoulManager.getSouls(victim);
        int killerSouls = SoulManager.getSouls(killer);

        if (victimSouls <= SoulManager.MIN_SOULS) {
            // Victim is at 1 soul — soul drops as item (handled in event listener)
            victim.sendMessage(Text.literal("Your last soul clings to you...").formatted(Formatting.DARK_RED), false);
            killer.sendMessage(Text.literal("Their last soul escaped as an item!").formatted(Formatting.YELLOW), false);
        } else {
            // Normal soul steal
            SoulManager.setSouls(victim, victimSouls - 1);

            if (killerSouls < SoulManager.MAX_SOULS) {
                SoulManager.setSouls(killer, killerSouls + 1);
                killer.sendMessage(Text.literal("You stole a soul! (" + SoulManager.getSouls(killer) + "/" + SoulManager.MAX_SOULS + ")").formatted(Formatting.LIGHT_PURPLE), false);
            } else {
                killer.sendMessage(Text.literal("You are at maximum souls — the stolen soul drops!").formatted(Formatting.YELLOW), false);
                // Soul drops as item — handled in SoulsMod event
            }

            victim.sendMessage(Text.literal("You lost a soul! (" + SoulManager.getSouls(victim) + "/" + SoulManager.MAX_SOULS + ")").formatted(Formatting.RED), false);
        }
    }
}
