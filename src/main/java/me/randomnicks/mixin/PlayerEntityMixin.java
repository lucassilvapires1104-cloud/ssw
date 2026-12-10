package me.randomnicks.mixin;

import me.randomnicks.RandomNicks;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PlayerEntity.class)
public abstract class PlayerEntityMixin {
    // require = 0: se a versao nao tiver esse metodo na classe, nao quebra
    @Inject(method = "getName", at = @At("HEAD"), cancellable = true, require = 0)
    private void rn$getName(CallbackInfoReturnable<Text> cir) {
        if ((Object) this instanceof ServerPlayerEntity sp) {
            String nick = RandomNicks.nickOf(sp.getUuid());
            if (nick != null) cir.setReturnValue(Text.literal(nick));
        }
    }
}
