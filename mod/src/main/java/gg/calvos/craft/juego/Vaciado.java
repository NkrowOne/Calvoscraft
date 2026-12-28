package gg.calvos.craft.juego;

import gg.calvos.craft.ciudad.Boceto;
import gg.calvos.craft.ciudad.Plano;
import java.util.ArrayDeque;
import java.util.Deque;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/** Devuelve una parcela abandonada a su estado de césped, unas columnas por tick para no congelar el servidor. */
public final class Vaciado {
	private static final int COLUMNAS_POR_TICK = 16;
	private static final BlockState PIEDRA = Blocks.STONE.defaultBlockState();
	private static final BlockState PIZARRA = Blocks.DEEPSLATE.defaultBlockState();

	private static final class Tarea {
		final Plano.Parcela parcela;
		int columna;

		Tarea(Plano.Parcela parcela) {
			this.parcela = parcela;
		}
	}

	private static final Deque<Tarea> COLA = new ArrayDeque<>();

	private Vaciado() {
	}

	public static void encolar(Plano.Parcela p) {
		COLA.add(new Tarea(p));
	}

	public static boolean enMarcha(Plano.Parcela p) {
		return COLA.stream().anyMatch(t -> t.parcela.id() == p.id());
	}

	/** Al apagar se termina lo pendiente: si no, la parcela quedaría a medias y ya figura como libre. */
	public static void terminar(ServerLevel nivel) {
		while (!COLA.isEmpty()) {
			tick(nivel);
		}
	}

	public static void tick(ServerLevel nivel) {
		Tarea t = COLA.peek();
		if (t == null) {
			return;
		}
		Plano.Parcela p = t.parcela;
		if (t.columna == 0) {
			AABB zona = new AABB(p.minX(), nivel.getMinY(), p.minZ(), p.maxX() + 1, nivel.getMaxY() + 1, p.maxZ() + 1);
			nivel.getEntitiesOfClass(Entity.class, zona, e -> !(e instanceof Player)).forEach(Entity::discard);
		}
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int i = 0; i < COLUMNAS_POR_TICK && t.columna < Plano.LADO_PARCELA * Plano.LADO_PARCELA; i++, t.columna++) {
			int x = p.minX() + t.columna % Plano.LADO_PARCELA;
			int z = p.minZ() + t.columna / Plano.LADO_PARCELA;
			for (int y = nivel.getMaxY(); y > nivel.getMinY() + 5; y--) {
				BlockState debe = y >= Boceto.yMin() ? Boceto.en(x, y, z) : y >= 0 ? PIEDRA : PIZARRA;
				if (nivel.getBlockState(pos.set(x, y, z)) != debe) {
					nivel.setBlock(pos, debe, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
				}
			}
		}
		if (t.columna >= Plano.LADO_PARCELA * Plano.LADO_PARCELA) {
			COLA.remove();
			Carteles.escribir(nivel, p, null);
		}
	}
}
