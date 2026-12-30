package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.ServerScoreboard;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Los equipos solo se borran en el hilo del servidor.
 *
 * <p>Fabric avisa de la desconexión también desde el hilo de red, y ahí Solstice borra el equipo del jugador.
 * Si salían varios a la vez, los mapas del marcador se estropeaban y el servidor acababa cerrándose.
 */
@Mixin(Scoreboard.class)
abstract class ScoreboardMixin {
	@WrapMethod(method = "removePlayerTeam")
	private void calvoscraft$enSuHilo(PlayerTeam equipo, Operation<Void> original) {
		MinecraftServer s = (Object) this instanceof ServerScoreboard m ? ((ServerScoreboardAccessor) m).calvoscraft$servidor() : null;
		if (s == null || s.isSameThread() || !s.isRunning()) {
			original.call(equipo);
		} else {
			s.execute(() -> original.call(equipo));
		}
	}
}
