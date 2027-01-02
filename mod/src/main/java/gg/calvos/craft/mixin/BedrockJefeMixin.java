package gg.calvos.craft.mixin;

import java.util.Map;
import java.util.UUID;
import org.geysermc.geyser.session.cache.BossBar;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Los carteles de arriba que tiene puestos quien juega en Bedrock, para {@link BedrockLlegadaMixin}. */
@Pseudo
@Mixin(targets = "org.geysermc.geyser.session.cache.EntityCache", remap = false)
interface BedrockJefeMixin {
	@Accessor("bossBars")
	Map<UUID, BossBar> calvoscraft$carteles();
}
