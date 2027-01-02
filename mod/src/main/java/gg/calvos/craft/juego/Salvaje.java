package gg.calvos.craft.juego;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.EnCubos;
import gg.calvos.craft.ciudad.Plano;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/** Salida al mundo salvaje: un sitio seco al azar, lejos de la ciudad. */
public final class Salvaje {
	private static final int ESPERA = 60 * 20;
	private static final int INTENTOS = 12;
	private static final int MINIMO = 700;
	/** Sitios generados por adelantado, para que el viaje sea inmediato y no dé tirones a los demás. */
	private static final int PREPARADOS = 12;
	private static final int ALREDEDORES = 5;
	/** Con menos, se generan aunque alguien esté viajando: si se acabaran, habría que buscar sitio con el jugador esperando. */
	private static final int RESERVA = 4;
	private static final int CADA = 15 * 20;
	private static final long OCIOSO = 15_000_000;
	private static boolean preparando;
	/** El que se está generando y hasta qué distancia va. */
	private static ChunkPos aMedias;
	private static int hecho;
	private static final Map<UUID, Integer> SIGUIENTE = new HashMap<>();

	private Salvaje() {
	}

	/** Va generando sitios de uno en uno mientras el servidor tiene poco que hacer. */
	public static void tick(MinecraftServer servidor) {
		if (preparando || servidor.getTickCount() % 20 != 0 || servidor.getPlayerCount() == 0 || servidor.getAverageTickTimeNanos() > OCIOSO || Viajes.enCurso() && Parcelas.salidas().size() >= RESERVA) {
			return;
		}
		ServerLevel nivel = servidor.overworld();
		if (aMedias != null) {
			ampliar(nivel);
			return;
		}
		if (servidor.getTickCount() % CADA != 0 || Parcelas.salidas().size() >= PREPARADOS) {
			return;
		}
		preparando = true;
		ChunkPos chunk = azar(nivel);
		// Primero se mira si hay tierra firme; solo entonces merece la pena generar lo de alrededor.
		Trozos.cargar(nivel, chunk, 1, vale -> {
			if (!vale || suelo(chunk, Plano.MEZCLA, false) == null) {
				preparando = false;
				return;
			}
			preparando = false;
			aMedias = chunk;
			hecho = 1;
		});
	}

	/** Una vuelta más alrededor. De golpe, quien llegara mientras tanto a la ciudad esperaría a que se generase todo. */
	private static void ampliar(ServerLevel nivel) {
		preparando = true;
		Trozos.cargar(nivel, aMedias, hecho + 1, vale -> {
			preparando = false;
			if (vale && ++hecho < ALREDEDORES) {
				return;
			}
			if (vale) {
				Parcelas.salidas().add(aMedias.pack());
				Parcelas.guardar();
			}
			aMedias = null;
		});
	}

	private static ChunkPos azar(ServerLevel nivel) {
		double maximo = Math.min(nivel.getWorldBorder().getSize() / 2 - 64, 5000);
		double angulo = nivel.getRandom().nextDouble() * Math.PI * 2;
		double radio = MINIMO + nivel.getRandom().nextDouble() * (maximo - MINIMO);
		return ChunkPos.containing(new BlockPos((int) (Math.cos(angulo) * radio), 0, (int) (Math.sin(angulo) * radio)));
	}

	private static ChunkPos siguiente(ServerLevel nivel) {
		if (Parcelas.salidas().isEmpty()) {
			return azar(nivel);
		}
		ChunkPos c = ChunkPos.unpack(Parcelas.salidas().removeFirst());
		Parcelas.guardar();
		return c;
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
		decir(j, "&dBuscando un lugar en el mundo salvaje...");
		llevar(
			j, INTENTOS,
			() -> siguiente(CalvosCraft.servidor().overworld()),
			chunk -> suelo(chunk, Plano.MEZCLA, false),
			sitio -> j.sendSystemMessage(
				Casas.de(j.getUUID()).isEmpty()
					// El próximo viaje lleva a otro lugar: si no lo guarda, no volverá a encontrar lo que construya aquí.
					? Texto.aviso("&fMundo salvaje: hay PvP. Cada viaje te lleva a un lugar distinto: guarda el que te guste y podrás volver con &e/casa&f. ").append(Texto.boton("&a[Establecer mi ubicación como casa]", "/casa guardar", "&7Lo encontrarás en /casa"))
					: Texto.aviso("&fMundo salvaje: hay PvP. Protege tu base con &e/base &fy vuelve con &e/ciudad")
			),
			() -> {
				SIGUIENTE.remove(j.getUUID());
				j.sendSystemMessage(Texto.aviso("&cNo se ha encontrado un lugar seguro. Inténtalo de nuevo."));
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
		Trozos.cargar(nivel, chunk, 1, vale -> {
			if (j.hasDisconnected() || !j.isAlive()) {
				return;
			}
			BlockPos sitio = vale ? donde.apply(chunk) : null;
			if (sitio == null) {
				llevar(j, intentos - 1, candidato, donde, alLlegar, sinSitio);
				return;
			}
			if (!Proteccion.ciudad(j) || Combate.enCombate(j)) {
				decir(j, "&cViaje cancelado: has salido de la ciudad");
				return;
			}
			ServerLevel antes = (ServerLevel) j.level();
			Vec3 desde = j.position();
			j.teleportTo(nivel, sitio.getX() + 0.5, sitio.getY(), sitio.getZ() + 0.5, Set.of(), j.getYRot(), 0, true);
			EnCubos.viaja(j, antes, desde);
			alLlegar.accept(sitio);
		});
	}

	/** Donde se puede poner los pies en ese trozo de mundo, o null. @param agua si vale también quedarse a flote */
	static BlockPos suelo(ChunkPos c, int minimo, boolean agua) {
		ServerLevel nivel = CalvosCraft.servidor().overworld();
		if (Plano.radio(c.getMiddleBlockX(), c.getMiddleBlockZ()) < minimo || Bases.cerca(c)) {
			return null;
		}
		for (int i = 0; i < 16; i++) {
			int x = c.getMinBlockX() + (i % 4) * 4 + 2;
			int z = c.getMinBlockZ() + (i / 4) * 4 + 2;
			BlockPos pies = new BlockPos(x, nivel.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
			BlockState suelo = nivel.getBlockState(pies.below());
			if (pies.getY() < nivel.getSeaLevel()) {
				continue; // El fondo de un barranco o de una cueva abierta: allí se empieza a oscuras y sin salida.
			}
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
