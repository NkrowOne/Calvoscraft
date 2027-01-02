package gg.calvos.craft.mixin;

import gg.calvos.craft.ciudad.CartelBedrock;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Lo que se escribe en un poste de cartel, también para quien entra desde Bedrock. */
@Pseudo
@Mixin(targets = "eu.pb4.polydecorations.block.extension.SignPostBlockEntity", remap = false)
abstract class PosteDeCartelMixin {
	@Inject(method = {"setUpperText", "setLowerText", "loadAdditional"}, at = @At("TAIL"), require = 0)
	private void calvoscraft$otroTexto(CallbackInfo c) {
		CartelBedrock.cambia((BlockEntity) (Object) this);
	}
}
