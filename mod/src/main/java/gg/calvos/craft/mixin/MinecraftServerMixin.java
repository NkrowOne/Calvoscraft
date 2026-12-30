package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import gg.calvos.craft.Modpack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** El estado que ve la lista de servidores lleva escondida la versión: la web la enseña en /api/estado y así se comprueba cada despliegue. */
@Mixin(MinecraftServer.class)
abstract class MinecraftServerMixin {
	@ModifyExpressionValue(
		method = "buildServerStatus",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/network/chat/Component;nullToEmpty(Ljava/lang/String;)Lnet/minecraft/network/chat/Component;")
	)
	private Component calvoscraft$version(Component descripcion) {
		return descripcion.copy().withStyle(estilo -> estilo.withInsertion(Modpack.VERSION + "/" + System.getProperty("calvoscraft.version", "pruebas")));
	}
}
