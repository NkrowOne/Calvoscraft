package gg.calvos.craft.mixin;

import java.util.Map;
import java.util.UUID;
import org.geysermc.geyser.session.cache.BossBar;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Los carteles de arriba (misión, juego, jefe). En Bedrock cada uno cuelga de una criatura invisible, y quien cambia de mundo pierde las que llegaron mientras cargaba: se ponen otra vez con la suya.
 * Geyser solo repite el texto, que sin su criatura no se ve. Lo pide {@link BedrockLlegadaMixin}.
 */
@Pseudo
@Mixin(targets = "org.geysermc.geyser.session.cache.EntityCache", remap = false)
abstract class BedrockJefeMixin {
	@Shadow
	@Final
	private Map<UUID, BossBar> bossBars;

	@Inject(method = "updateBossBars()V", at = @At("HEAD"), cancellable = true, require = 0)
	private void calvoscraft$repone(CallbackInfo c) {
		this.bossBars.values().forEach(b -> {
			b.removeBossBar();
			b.addBossBar();
		});
		c.cancel();
	}
}
