package gg.calvos.craft.mixin;

import gg.calvos.craft.Recordado;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** Un sitio en cada jugador para lo que se pregunta sin parar sobre él. Un solo campo y sin valor inicial: se crea la primera vez. */
@Mixin(ServerPlayer.class)
abstract class JugadorRecordadoMixin implements Recordado {
	@Unique private Recordado.Datos calvoscraft$datos;

	@Override
	public Recordado.Datos calvoscraft$recordado() {
		Recordado.Datos d = this.calvoscraft$datos;
		if (d == null) {
			this.calvoscraft$datos = d = new Recordado.Datos();
		}
		return d;
	}
}
