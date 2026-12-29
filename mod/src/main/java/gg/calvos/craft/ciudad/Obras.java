package gg.calvos.craft.ciudad;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.juego.Bienvenida;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.storage.LevelResource;

/**
 * Lleva a un mundo ya creado los cambios del dibujo de la ciudad, sin entrar en ninguna parcela ni salir de la muralla.
 * Con el mundo se guarda una copia del último dibujo aplicado: solo se cambia lo que cambia entre los dos,
 * y se respeta lo que un administrador haya puesto a mano.
 */
public final class Obras {
	private static final long CON_GENTE = 12_000_000;
	private static final long SIN_GENTE = 40_000_000;
	private static final int SIN_AVISOS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;

	private static final Deque<ChunkPos> PENDIENTES = new ArrayDeque<>();
	/** El dibujo con el que se hizo el mundo, o null si es de antes de guardar la copia. */
	private static Boceto.Dibujo antes;
	private static int cambiados;

	private Obras() {
	}

	private static Path copia(ServerLevel nivel) {
		return nivel.getServer().getWorldPath(LevelResource.ROOT).resolve("calvoscraft/ciudad.bin");
	}

	private static void guardar(ServerLevel nivel) {
		Path copia = copia(nivel);
		try {
			Files.createDirectories(copia.getParent());
			Path nuevo = copia.resolveSibling("ciudad.bin.nuevo");
			Files.write(nuevo, Boceto.archivo());
			Files.move(nuevo, copia, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	public static void preparar(ServerLevel nivel, boolean mundoNuevo) {
		PENDIENTES.clear();
		antes = null;
		cambiados = 0;
		if (mundoNuevo) {
			guardar(nivel);
			return;
		}
		Path copia = copia(nivel);
		if (Files.exists(copia)) {
			try {
				byte[] viejo = Files.readAllBytes(copia);
				if (Arrays.equals(viejo, Boceto.archivo())) {
					return;
				}
				antes = new Boceto.Dibujo(viejo, false);
			} catch (IOException e) {
				throw new UncheckedIOException(e);
			}
		}
		int r = Boceto.radio() >> 4;
		List<ChunkPos> todos = new ArrayList<>();
		for (int x = -r; x < r; x++) {
			for (int z = -r; z < r; z++) {
				todos.add(new ChunkPos(x, z));
			}
		}
		todos.sort(Comparator.comparingInt(c -> Plano.radio(c.getMiddleBlockX(), c.getMiddleBlockZ())));
		PENDIENTES.addAll(todos);
		CalvosCraft.LOG.info("La ciudad tiene un dibujo nuevo: se aplica poco a poco, sin tocar las parcelas");
	}

	public static void tick(ServerLevel nivel) {
		if (PENDIENTES.isEmpty()) {
			return;
		}
		long fin = System.nanoTime() + (nivel.getServer().getPlayerCount() == 0 ? SIN_GENTE : CON_GENTE);
		do {
			renovar(nivel, PENDIENTES.poll());
		} while (!PENDIENTES.isEmpty() && System.nanoTime() < fin);
		if (PENDIENTES.isEmpty()) {
			guardar(nivel);
			antes = null;
			CalvosCraft.LOG.info("Ciudad al día: {} bloques cambiados", cambiados);
		}
	}

	private static void renovar(ServerLevel nivel, ChunkPos chunk) {
		// Lo que aún no se ha construido ya saldrá con el dibujo nuevo.
		if (!nivel.getChunk(chunk.x(), chunk.z(), ChunkStatus.EMPTY, true).getPersistedStatus().isOrAfter(ChunkStatus.FEATURES)) {
			return;
		}
		nivel.getChunk(chunk.x(), chunk.z());
		int previos = cambiados;
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int x = chunk.getMinBlockX(); x <= chunk.getMaxBlockX(); x++) {
			for (int z = chunk.getMinBlockZ(); z <= chunk.getMaxBlockZ(); z++) {
				// Ni parcelas ni nada de fuera de la muralla: ahí puede haber cosas de los jugadores.
				if (Plano.zona(x, z) > 0 || !Plano.enCiudad(x, z)) {
					continue;
				}
				for (int y = Boceto.yMin(); y < Boceto.yFin(); y++) {
					BlockState nuevo = Boceto.en(x, y, z);
					BlockState viejo = antes == null ? null : antes.en(x, y, z);
					if (nuevo == viejo) {
						continue;
					}
					BlockState hay = nivel.getBlockState(pos.set(x, y, z));
					if (hay != nuevo && (viejo == null || hay.is(viejo.getBlock()) || hay.canBeReplaced())) {
						nivel.setBlock(pos, nuevo, SIN_AVISOS);
						cambiados++;
					}
				}
			}
		}
		for (Plano.Parcela p : Plano.PARCELAS) {
			// Los carteles de madera que hubo en medio del camino no salían en el dibujo.
			if (chunk.contains(p.umbral()) && nivel.getBlockState(p.umbral()).is(BlockTags.STANDING_SIGNS)) {
				nivel.setBlock(p.umbral(), Blocks.AIR.defaultBlockState(), SIN_AVISOS);
			}
		}
		if (cambiados > previos) {
			for (ServerPlayer j : nivel.players()) {
				if (chunk.contains(j.blockPosition()) && j.isInWall()) {
					Bienvenida.alSpawn(j);
				}
			}
		}
	}
}
