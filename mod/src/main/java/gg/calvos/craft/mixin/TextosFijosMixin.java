package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import gg.calvos.craft.cliente.TextosFijos;
import net.minecraft.network.chat.MutableComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** Traduce los textos que estas pantallas llevan escritos en inglés en su código. Si el mod cambia, solo vuelve a verse el inglés. */
@Pseudo
@Mixin(targets = {
	"net.irisshaders.iris.Iris",
	"net.irisshaders.iris.compat.sodium.config.IrisConfig",
	"net.irisshaders.iris.gui.element.ShaderPackSelectionList",
	"net.irisshaders.iris.gui.screen.ShaderPackScreen",
	"net.caffeinemc.mods.sodium.client.gui.SodiumConfigBuilder",
	"net.caffeinemc.mods.sodium.client.gui.screen.ConfigCorruptedScreen",
	"yalter.mousetweaks.ConfigScreen"
}, remap = false)
abstract class TextosFijosMixin {
	@ModifyExpressionValue(method = "*", at = @At(value = "INVOKE", target = "Lnet/minecraft/network/chat/Component;literal(Ljava/lang/String;)Lnet/minecraft/network/chat/MutableComponent;"), require = 0)
	private static MutableComponent calvoscraft$traducir(MutableComponent original) {
		return TextosFijos.traducir(original);
	}
}
