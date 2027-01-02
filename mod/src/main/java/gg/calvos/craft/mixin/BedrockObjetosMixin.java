package gg.calvos.craft.mixin;

import gg.calvos.craft.red.BotonTactil;
import gg.calvos.craft.red.UnaCopia;
import org.cloudburstmc.nbt.NbtMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * La descripción de cada objeto de Bedrock, los del juego y los propios, una sola vez para todas las versiones que admite
 * Geyser ({@link UnaCopia}), y con su botón para el móvil si se usa con la mano ({@link BotonTactil}). Si Geyser cambia por dentro, se queda como estaba.
 */
@Pseudo
@Mixin(targets = {"org.geysermc.geyser.registry.populator.ItemRegistryPopulator", "org.geysermc.geyser.registry.populator.CustomItemRegistryPopulator"}, remap = false)
abstract class BedrockObjetosMixin {
	@ModifyArg(
		method = {"populate", "registerCustomItem"},
		at = @At(
			value = "INVOKE",
			target = "Lorg/geysermc/geyser/shaded/org/cloudburstmc/protocol/bedrock/data/definitions/SimpleItemDefinition;<init>(Ljava/lang/String;ILorg/geysermc/geyser/shaded/org/cloudburstmc/protocol/bedrock/data/inventory/ItemVersion;ZLorg/cloudburstmc/nbt/NbtMap;)V"
		),
		index = 4,
		require = 0
	)
	private static NbtMap calvoscraft$unaCopia(NbtMap datos) {
		return datos == null ? null : UnaCopia.de(BotonTactil.en(datos));
	}
}
