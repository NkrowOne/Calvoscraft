package gg.calvos.craft.mixin;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.objects.ObjectSet;
import net.minecraft.server.level.ChunkTracker;
import net.minecraft.server.level.DistanceManager;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** PROTOTIPO para medir: el servidor carga alrededor de cada jugador la distancia que pide su juego, no la máxima para todos. */
@Mixin(targets = "net.minecraft.server.level.DistanceManager$PlayerTicketTracker")
public abstract class DistanciaPropiaMixin extends ChunkTracker {
	@Shadow
	private int viewDistance;

	@Shadow
	@Final
	DistanceManager this$0;

	private DistanciaPropiaMixin() {
		super(0, 0, 0);
	}

	@Override
	public void update(long zona, int nivel, boolean soloBaja) {
		super.update(zona, nivel == 0 ? this.getLevelFromSource(zona) : nivel, soloBaja);
	}

	@Override
	protected int getLevelFromSource(long zona) {
		Long2ObjectMap<ObjectSet<ServerPlayer>> porZona = ((DistanceManagerAccessor) this.this$0).calvoscraft$jugadores();
		ObjectSet<ServerPlayer> aqui = porZona.get(zona);
		if (aqui == null || aqui.isEmpty()) return Integer.MAX_VALUE;
		int mas = 2;
		for (ServerPlayer p : aqui) mas = Math.max(mas, p.requestedViewDistance());
		return this.viewDistance - Mth.clamp(mas, 2, this.viewDistance);
	}
}
