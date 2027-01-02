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
	/** Lo guardado en los cofres se borra con ellos: con las opciones corrientes caería al suelo. */
	private static final int SIN_SOLTAR = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS | Block.UPDATE_SKIP_BLOCK_ENTITY_SIDEEFFECTS;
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

	/** Si ya estaba en ello, empieza otra vez: dos vaciados seguidos borrarían lo construido entre uno y otro. */
	public static void encolar(Plano.Parcela p) {
		Paseo.vaciar(p);
		Concurso.vaciar(p);
		Expositor.vaciar(p);
		COLA.removeIf(t -> t.parcela.id() == p.id());
		COLA.add(new Tarea(p));
	}

	public static boolean enMarcha(Plano.Parcela p) {
		return enMarcha(p.id());
	}

	static boolean enMarcha(int zona) {
		return !COLA.isEmpty() && COLA.stream().anyMatch(t -> t.parcela.id() == zona);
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
		AABB zona = new AABB(p.minX(), nivel.getMinY(), p.minZ(), p.maxX() + 1, nivel.getMaxY() + 1, p.maxZ() + 1);
		if (t.columna == 0) {
			nivel.getEntitiesOfClass(Entity.class, zona, e -> !(e instanceof Player)).forEach(Entity::discard);
		}
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int i = 0; i < COLUMNAS_POR_TICK && t.columna < p.lado() * p.lado(); i++, t.columna++) {
			int x = p.minX() + t.columna % p.lado();
			int z = p.minZ() + t.columna / p.lado();
			for (int y = nivel.getMaxY(); y > nivel.getMinY() + 5; y--) {
				BlockState debe = y >= Boceto.yMin() ? Boceto.en(x, y, z) : y >= 0 ? PIEDRA : PIZARRA;
				if (nivel.getBlockState(pos.set(x, y, z)) != debe) {
					nivel.setBlock(pos, debe, SIN_SOLTAR);
				}
			}
		}
		if (t.columna >= p.lado() * p.lado()) {
			// Otra vez al final: al empezar podía haber cosas sin cargar.
			nivel.getEntitiesOfClass(Entity.class, zona, Obra::creada).forEach(Entity::discard);
			COLA.remove();
			Inmobiliaria.vaciada(nivel, p);
		}
	}
}
