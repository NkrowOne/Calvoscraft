package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** Emotecraft avisaba en una esquina de que cargaba los gestos, y otra vez al acabar, con los segundos que había tardado. */
@Pseudo
@Mixin(targets = "io.github.kosmx.emotes.arch.screen.utils.EmoteListener", remap = false)
abstract class AvisosGestosMixin {
	@WrapWithCondition(method = {"load", "lambda$load$0"}, at = @At(value = "INVOKE", target = "Lio/github/kosmx/emotes/PlatformTools;addToast(Lnet/minecraft/network/chat/Component;)V"), require = 0)
	private static boolean calvoscraft$callar(Component aviso) {
		return false;
	}
}
