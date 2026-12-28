package gg.calvos.craft.mixin;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.List;
import net.minecraft.server.level.Ticket;
import net.minecraft.world.level.TicketStorage;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Las tumbas usan un tipo de marca que ni carga ni simula, y Minecraft deja su lista vacía sin borrar.
 * Al apagar espera a que no quede ninguna, así que con una sola tumba el servidor no se cerraba nunca.
 */
@Mixin(TicketStorage.class)
abstract class TicketStorageMixin {
	@Shadow
	@Final
	private Long2ObjectOpenHashMap<List<Ticket>> tickets;

	@Inject(method = "deactivateTicketsOnClosing", at = @At("HEAD"))
	private void calvoscraft$quitarVacias(CallbackInfo ci) {
		tickets.values().removeIf(List::isEmpty);
	}
}
