package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import gg.calvos.craft.red.UnaCopia;
import org.geysermc.geyser.shaded.org.cloudburstmc.protocol.bedrock.data.BlockPropertyData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** La descripción de cada bloque propio de Bedrock, una sola vez en memoria ({@link UnaCopia}). Si Geyser cambia por dentro, se queda como estaba. */
@Pseudo
@Mixin(targets = "org.geysermc.geyser.registry.populator.CustomBlockRegistryPopulator", remap = false)
abstract class BedrockBloquesPropiosMixin {
	@ModifyReturnValue(method = "generateBlockPropertyData", at = @At("RETURN"), require = 0)
	private static BlockPropertyData calvoscraft$unaCopia(BlockPropertyData bloque) {
		return new BlockPropertyData(bloque.getName(), UnaCopia.de(bloque.getProperties()));
	}
}
