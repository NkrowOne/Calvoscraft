package gg.calvos.craft.mixin;

import java.util.List;
import net.minecraft.network.protocol.game.ClientboundRecipeBookAddPacket;
import net.minecraft.stats.ServerRecipeBook;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Las recetas se aprenden igual, pero sin el aviso «¡Nuevas recetas!» cada dos por tres. */
@Mixin(ServerRecipeBook.class)
abstract class ServerRecipeBookMixin {
	@ModifyArg(
		method = "addRecipes",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/network/protocol/game/ClientboundRecipeBookAddPacket;<init>(Ljava/util/List;Z)V")
	)
	private List<ClientboundRecipeBookAddPacket.Entry> sinAviso(List<ClientboundRecipeBookAddPacket.Entry> recetas) {
		return recetas.stream().map(r -> new ClientboundRecipeBookAddPacket.Entry(r.contents(), false, r.highlight())).toList();
	}
}
