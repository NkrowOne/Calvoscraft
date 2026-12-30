package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.ServerScoreboard;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import org.spongepowered.asm.mixin.Mixin;

/** Los equipos se borran siempre en el hilo del servidor. Si se está apagando, Solstice los limpia al arrancar. */
@Mixin(Scoreboard.class)
abstract class ScoreboardMixin {
	@WrapMethod(method = "removePlayerTeam")
	private void calvoscraft$enSuHilo(PlayerTeam equipo, Operation<Void> original) {
		MinecraftServer s = (Object) this instanceof ServerScoreboard m ? ((ServerScoreboardAccessor) m).calvoscraft$servidor() : null;
		if (s == null || s.isSameThread()) {
			original.call(equipo);
		} else {
			s.execute(() -> original.call(equipo));
		}
	}
}
