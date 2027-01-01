package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import eu.pb4.placeholders.api.PlaceholderContext;
import gg.calvos.craft.juego.Texto;
import java.util.Map;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

/** La casa sin nombre se llama «casa»: para volver basta con «/casa», no hace falta «/casa casa». */
@Pseudo
@Mixin(targets = "me.alexdevs.solstice.locale.Locale", remap = false)
abstract class SolsticeCasaMixin {
	@WrapMethod(method = "get(Ljava/lang/String;Leu/pb4/placeholders/api/PlaceholderContext;Ljava/util/Map;)Lnet/minecraft/network/chat/Component;")
	private Component calvoscraft$sinNombre(String clave, PlaceholderContext quien, Map<String, Component> datos, Operation<Component> original) {
		return clave.equals("homeSetSuccess") && datos.containsKey("home") && datos.get("home").getString().equals("casa")
			? Texto.de("&6Tu ubicación es ahora tu casa. Vuelve con &e/casa&6.") : original.call(clave, quien, datos);
	}
}
