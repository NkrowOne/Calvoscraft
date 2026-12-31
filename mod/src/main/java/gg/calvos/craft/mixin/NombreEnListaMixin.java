package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/**
 * Solstice rehace en cada tic el nombre que cada jugador tiene en la lista: leer el formato y pedir su rango a LuckPerms
 * veinte veces por segundo. Con una basta. Envuelve también lo que añade Solstice.
 */
@Mixin(ServerPlayer.class)
abstract class NombreEnListaMixin {
	@Unique
	private static final int CALVOSCRAFT$CADA = 20;
	@Unique
	private Component calvoscraft$enLista;
	@Unique
	private int calvoscraft$hecho = -CALVOSCRAFT$CADA;

	@WrapMethod(method = "getTabListDisplayName")
	private Component calvoscraft$unaVezPorSegundo(Operation<Component> original) {
		int ahora = ((ServerPlayer) (Object) this).tickCount;
		if (ahora - this.calvoscraft$hecho >= CALVOSCRAFT$CADA || ahora < this.calvoscraft$hecho) {
			this.calvoscraft$enLista = original.call();
			this.calvoscraft$hecho = ahora;
		}
		return this.calvoscraft$enLista;
	}
}
