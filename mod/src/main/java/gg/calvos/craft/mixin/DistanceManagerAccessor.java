package gg.calvos.craft.mixin;

import net.minecraft.server.level.DistanceManager;
import net.minecraft.server.level.ThrottlingChunkTaskDispatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Para saber si el juego está cargando lo que rodea a un jugador (ver Lejania). */
@Mixin(DistanceManager.class)
public interface DistanceManagerAccessor {
	@Accessor("ticketDispatcher")
	ThrottlingChunkTaskDispatcher calvoscraft$turnos();
}
