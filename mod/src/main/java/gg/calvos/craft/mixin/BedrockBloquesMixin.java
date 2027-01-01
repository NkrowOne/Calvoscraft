package gg.calvos.craft.mixin;

import gg.calvos.craft.red.UnaCopia;
import org.cloudburstmc.nbt.NbtMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** El estado de cada bloque de Bedrock, una sola vez para todas las versiones que admite Geyser ({@link UnaCopia}). */
@Pseudo
@Mixin(targets = "org.geysermc.geyser.registry.populator.BlockRegistryPopulator", remap = false)
abstract class BedrockBloquesMixin {
	@ModifyArg(
		method = "registerBedrockBlocks",
		at = @At(value = "INVOKE", target = "Lorg/geysermc/geyser/registry/type/GeyserBedrockBlock;<init>(ILorg/cloudburstmc/nbt/NbtMap;)V"),
		index = 1,
		require = 0
	)
	private static NbtMap calvoscraft$unaCopia(NbtMap estado) {
		return UnaCopia.de(estado);
	}
}
