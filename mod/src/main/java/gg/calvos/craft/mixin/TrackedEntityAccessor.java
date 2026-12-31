package gg.calvos.craft.mixin;

import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Para enviar o retirar una entidad a un jugador sin esperar a que cambie de cubo. */
@Mixin(targets = "net.minecraft.server.level.ChunkMap$TrackedEntity")
public interface TrackedEntityAccessor {
	@Invoker("updatePlayer")
	void calvoscraft$mirar(ServerPlayer j);
}
