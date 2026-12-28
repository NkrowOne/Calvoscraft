package gg.calvos.craft.juego;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.Plano;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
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
			j.sendSystemMessage(Texto.de("&cEspera " + (falta / 20 + 1) + " segundos para volver a viajar."), true);
			return;
		}
		SIGUIENTE.put(j.getUUID(), ahora + ESPERA);
		j.sendSystemMessage(Texto.aviso("&dBuscando un sitio en el mundo salvaje..."));
		buscar(j, INTENTOS);
	}

	private static void buscar(ServerPlayer j, int quedan) {
		ServerLevel nivel = CalvosCraft.servidor().overworld();
		if (quedan == 0) {
			SIGUIENTE.remove(j.getUUID());
			j.sendSystemMessage(Texto.aviso("&cNo he encontrado un sitio seguro. Prueba otra vez."));
			return;
		}
		double maximo = Math.min(nivel.getWorldBorder().getSize() / 2 - 64, 5000);
		double angulo = j.getRandom().nextDouble() * Math.PI * 2;
		double radio = MINIMO + j.getRandom().nextDouble() * (maximo - MINIMO);
		int x = (int) (Math.cos(angulo) * radio);
		int z = (int) (Math.sin(angulo) * radio);
		ChunkPos chunk = ChunkPos.containing(new BlockPos(x, 0, z));
		// Se genera en segundo plano: cargarlo aquí mismo congelaría a todo el servidor.
		nivel.getChunkSource().addTicketAndLoadWithRadius(TicketType.PORTAL, chunk, 1).whenCompleteAsync((r, error) -> {
			if (j.hasDisconnected() || !j.isAlive()) {
				return;
			}
			BlockPos sitio = error == null ? sueloSeguro(nivel, chunk) : null;
			if (sitio == null) {
				buscar(j, quedan - 1);
				return;
			}
			if (Combate.enCombate(j)) {
				j.sendSystemMessage(Texto.de("&cViaje cancelado: estás en combate."), true);
				return;
			}
			j.teleportTo(nivel, sitio.getX() + 0.5, sitio.getY(), sitio.getZ() + 0.5, Set.of(), j.getYRot(), 0, true);
			j.sendSystemMessage(Texto.aviso("&aEstás en &f" + sitio.getX() + ", " + sitio.getZ() + "&a. Aquí vale todo: suerte. Vuelve con &e/ciudad"));
		}, CalvosCraft.servidor());
	}

	private static BlockPos sueloSeguro(ServerLevel nivel, ChunkPos c) {
		if (Plano.radio(c.getMiddleBlockX(), c.getMiddleBlockZ()) < Plano.MEZCLA) {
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
		}
		return null;
	}
}
