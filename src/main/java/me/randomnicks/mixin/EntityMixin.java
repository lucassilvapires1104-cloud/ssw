package me.randomnicks.mixin;

import me.randomnicks.RandomNicks;
import net.minecraft.entity.Entity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
public abstract class EntityMixin {
    // Cobre o caso em que PlayerEntity nao sobrescreve getName()
    @Inject(method = "getName", at = @At("HEAD"), cancellable = true)
    private void rn$getName(CallbackInfoReturnable<Text> cir) {
        if ((Object) this instanceof ServerPlayerEntity sp) {
            String nick = RandomNicks.nickOf(sp.getUuid());
            if (nick != null) cir.setReturnValue(Text.literal(nick));
        }
    }
}
