package gg.calvos.craft.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Lo mismo que {@link WailaConfigGeneralMixin} en el panel de Jade: el nombre del mod bajo el del bloque o la criatura que se mira. */
@Pseudo
@Mixin(targets = {"snownee.jade.addon.core.ModNameProvider$ForBlock", "snownee.jade.addon.core.ModNameProvider$ForEntity"}, remap = false)
abstract class ModNameProviderMixin {
	@Inject(
		method = "appendTooltip(Lsnownee/jade/api/ITooltip;Lsnownee/jade/api/Accessor;Lsnownee/jade/api/config/IPluginConfig;)V",
		at = @At("HEAD"), cancellable = true, require = 0)
	private void calvoscraft$sinNombreDelMod(CallbackInfo ci) {
		ci.cancel();
	}
}
