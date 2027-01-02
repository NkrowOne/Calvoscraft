package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import gg.calvos.craft.red.TextosGeyser;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** Los carteles de arriba, en dos renglones cuando no caben en uno junto al plano pequeño. El alto lo pone hud_screen.json (generar_rotulo_bedrock.py). */
@Pseudo
@Mixin(targets = "org.geysermc.geyser.session.cache.BossBar", remap = false)
abstract class BedrockCartelMixin {
	@ModifyReturnValue(method = "bossbarTitle", at = @At("RETURN"), require = 0)
	private String calvoscraft$dosRenglones(String titulo) {
		return TextosGeyser.cartel(titulo);
	}
}
