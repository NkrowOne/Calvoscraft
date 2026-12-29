package gg.calvos.craft.juego;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.Plano;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/** Salida al mundo salvaje: un sitio seco al azar, lejos de la ciudad. */
public final class Salvaje {
	private static final int ESPERA = 60 * 20;
	private static final int INTENTOS = 12;
	private static final int MINIMO = 700;
	private static final Map<UUID, Integer> SIGUIENTE = new HashMap<>();

	private Salvaje() {
	}

	public static void viajar(ServerPlayer j) {
		int ahora = CalvosCraft.servidor().getTickCount();
		int falta = SIGUIENTE.getOrDefault(j.getUUID(), 0) - ahora;
		if (falta > 0) {
			decir(j, "&cEspera " + (falta / 20 + 1) + " segundos para volver a viajar");
			return;
		}
		if (!Viajes.enCasa(j)) {
			return;
		}
		SIGUIENTE.put(j.getUUID(), ahora + ESPERA);
		decir(j, "&dBuscando un sitio en el mundo salvaje...");
		double maximo = Math.min(CalvosCraft.servidor().overworld().getWorldBorder().getSize() / 2 - 64, 5000);
		llevar(
			j, INTENTOS,
			() -> {
				double angulo = j.getRandom().nextDouble() * Math.PI * 2;
				double radio = MINIMO + j.getRandom().nextDouble() * (maximo - MINIMO);
				return ChunkPos.containing(new BlockPos((int) (Math.cos(angulo) * radio), 0, (int) (Math.sin(angulo) * radio)));
			},
			chunk -> suelo(chunk, Plano.MEZCLA, false),
			sitio -> j.sendSystemMessage(Texto.aviso("&fMundo salvaje: aquí vale todo. Vuelves con &e/ciudad")),
			() -> {
				SIGUIENTE.remove(j.getUUID());
				j.sendSystemMessage(Texto.aviso("&cNo he encontrado un sitio seguro. Prueba otra vez."));
			}
		);
	}

	private static void decir(ServerPlayer j, String texto) {
		j.sendSystemMessage(Texto.de(texto), true);
	}

	/** Prueba sitios hasta dar con uno donde se pueda pisar, y lleva allí al jugador. */
	static void llevar(
		ServerPlayer j, int intentos, Supplier<ChunkPos> candidato, Function<ChunkPos, BlockPos> donde, Consumer<BlockPos> alLlegar, Runnable sinSitio
	) {
		if (intentos == 0) {
			sinSitio.run();
			return;
		}
		ServerLevel nivel = CalvosCraft.servidor().overworld();
		ChunkPos chunk = candidato.get();
		// Se genera en segundo plano: cargarlo aquí mismo congelaría a todo el servidor.
		nivel.getChunkSource().addTicketAndLoadWithRadius(TicketType.PORTAL, chunk, 1).whenCompleteAsync((r, error) -> {
			if (j.hasDisconnected() || !j.isAlive()) {
				return;
			}
			BlockPos sitio = error == null ? donde.apply(chunk) : null;
			if (sitio == null) {
				llevar(j, intentos - 1, candidato, donde, alLlegar, sinSitio);
				return;
			}
			if (!Proteccion.ciudad(j) || Combate.enCombate(j)) {
				decir(j, "&cViaje cancelado: te has ido de la ciudad");
				return;
			}
			j.teleportTo(nivel, sitio.getX() + 0.5, sitio.getY(), sitio.getZ() + 0.5, Set.of(), j.getYRot(), 0, true);
			alLlegar.accept(sitio);
		}, CalvosCraft.servidor());
	}

	/** Donde se puede poner los pies en ese trozo de mundo, o null. @param agua si vale también quedarse a flote */
	static BlockPos suelo(ChunkPos c, int minimo, boolean agua) {
		ServerLevel nivel = CalvosCraft.servidor().overworld();
		if (Plano.radio(c.getMiddleBlockX(), c.getMiddleBlockZ()) < minimo) {
			return null;
		}
		for (int i = 0; i < 16; i++) {
			int x = c.getMinBlockX() + (i % 4) * 4 + 2;
			int z = c.getMinBlockZ() + (i / 4) * 4 + 2;
			BlockPos pies = new BlockPos(x, nivel.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
			BlockState suelo = nivel.getBlockState(pies.below());
			if (suelo.getFluidState().isEmpty() && suelo.isFaceSturdy(nivel, pies.below(), net.minecraft.core.Direction.UP)
				&& nivel.getBlockState(pies).getCollisionShape(nivel, pies).isEmpty() && nivel.getFluidState(pies).isEmpty()
				&& nivel.getBlockState(pies.above()).getCollisionShape(nivel, pies.above()).isEmpty()) {
				return pies;
			}
			if (agua && suelo.getFluidState().is(FluidTags.WATER)) {
				return pies;
			}
		}
		return null;
	}
}
