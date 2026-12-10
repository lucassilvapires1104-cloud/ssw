package me.randomnicks.mixin;

import me.randomnicks.RandomNicks;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerPlayerEntity.class)
public abstract class ServerPlayerEntityMixin {
    // Nome na lista de jogadores (TAB)
    @Inject(method = "getPlayerListName", at = @At("HEAD"), cancellable = true)
    private void rn$tabName(CallbackInfoReturnable<Text> cir) {
        String nick = RandomNicks.nickOf(((ServerPlayerEntity) (Object) this).getUuid());
        if (nick != null) cir.setReturnValue(Text.literal(nick));
    }
}
