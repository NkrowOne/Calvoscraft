package gg.calvos.craft.juego;

import com.mojang.serialization.Codec;
import gg.calvos.craft.CalvosCraft;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Util;
import net.minecraft.world.Container;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractBedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.LevelResource;

/**
 * Quién ha construido en cada sitio del mundo salvaje. Sale del historial de Ledger, que guarda los últimos 60 días, y de lo que se apunta en cada trozo de mundo (chunk), que no caduca.
 * Solo cuenta lo que sigue en pie.
 */
final class Construido {
	/** Bloques que tiene que haber puesto alguien para que el sitio sea suyo: una antorcha al pasar no cuenta. */
	private static final int SUYO = 16;
	/** Los que se apuntan de cada jugador en un trozo de mundo: con estos sobra para saber que es suyo. */
	private static final int APUNTADOS = 64;
	private static final int CADUCA = 20 * 60 * 5;
	private static final AttachmentType<Map<UUID, List<Long>>> PUESTOS = AttachmentRegistry.createPersistent(
		Identifier.fromNamespaceAndPath(CalvosCraft.ID, "construido"), Codec.unboundedMap(UUIDUtil.STRING_CODEC, Codec.LONG.listOf())
	);

	private record Consulta(CompletableFuture<Map<Long, UUID>> respuesta, int hasta) {
	}

	private static final Map<Long, Consulta> CONSULTAS = new HashMap<>();

	private Construido() {
	}

	static void registrar() {
	}

	static void olvidar() {
		CONSULTAS.clear();
	}

	private static boolean importa(Level nivel, BlockPos p) {
		return nivel.getBlockEntity(p) instanceof Container || nivel.getBlockState(p).getBlock() instanceof AbstractBedBlock;
	}

	static void apuntar(ServerLevel nivel, BlockPos p, UUID quien) {
		var chunk = nivel.getChunkAt(p);
		Map<UUID, List<Long>> antes = chunk.getAttachedOrElse(PUESTOS, Map.of());
		List<Long> suyos = new ArrayList<>(antes.getOrDefault(quien, List.of()));
		long sitio = p.asLong();
		if (suyos.contains(sitio)) {
			return;
		}
		if (suyos.size() >= APUNTADOS) {
			suyos.removeIf(x -> vacio(nivel.getBlockState(BlockPos.of(x))));
			if (suyos.size() >= APUNTADOS && !importa(nivel, p)) {
				return;
			}
		}
		suyos.add(sitio);
		// Siempre un mapa nuevo: el anterior puede estar guardándose.
		Map<UUID, List<Long>> ahora = new HashMap<>(antes);
		ahora.replaceAll((id, l) -> l.contains(sitio) ? l.stream().filter(x -> x != sitio).toList() : l);
		ahora.put(quien, List.copyOf(suyos));
		chunk.setAttached(PUESTOS, ahora);
	}

	private static boolean vacio(BlockState b) {
		return b.isAir() || b.canBeReplaced() || !b.getFluidState().isEmpty() && b.liquid();
	}

	/** Si en ese trozo de mundo o a {@code lado} de él ha construido alguien que no le ha dado permiso, o null si aún se está consultando. */
	static Boolean deOtro(ServerLevel nivel, ServerPlayer j, int cx, int cz, int lado) {
		int ahora = CalvosCraft.servidor().getTickCount();
		CONSULTAS.values().removeIf(c -> ahora > c.hasta);
		Consulta c = CONSULTAS.computeIfAbsent(ChunkPos.pack(cx, cz), k -> new Consulta(
			CompletableFuture.supplyAsync(() -> historial(nivel, (cx - lado) * 16, (cz - lado) * 16, (cx + lado) * 16 + 15, (cz + lado) * 16 + 15), Util.ioPool()), ahora + CADUCA
		));
		if (!c.respuesta.isDone()) {
			return null;
		}
		Map<Long, UUID> puestos = new HashMap<>(c.respuesta.join());
		for (int x = cx - lado; x <= cx + lado; x++) {
			for (int z = cz - lado; z <= cz + lado; z++) {
				nivel.getChunk(x, z).getAttachedOrElse(PUESTOS, Map.<UUID, List<Long>>of()).forEach((id, l) -> l.forEach(p -> puestos.put(p, id)));
			}
		}
		Map<UUID, Boolean> cercano = new HashMap<>();
		Map<UUID, Integer> cuantos = new HashMap<>();
		for (var e : puestos.entrySet()) {
			UUID id = e.getValue();
			if (cercano.computeIfAbsent(id, k -> k.equals(j.getUUID()) || Parcelas.permite(k, j.getUUID()))) {
				continue;
			}
			BlockPos p = BlockPos.of(e.getKey());
			if (!vacio(nivel.getBlockState(p)) && cuantos.merge(id, importa(nivel, p) ? SUYO : 1, Integer::sum) >= SUYO) {
				return true;
			}
		}
		return false;
	}

	/** De cada bloque puesto por un jugador, el último que lo puso. Fuera del hilo del juego. */
	private static Map<Long, UUID> historial(ServerLevel nivel, int minX, int minZ, int maxX, int maxZ) {
		Map<Long, UUID> puestos = new HashMap<>();
		Path archivo = nivel.getServer().getWorldPath(LevelResource.ROOT).resolve("ledger.sqlite");
		if (!Files.exists(archivo)) {
			return puestos;
		}
		try (
			var base = DriverManager.getConnection("jdbc:sqlite:file:" + archivo.toAbsolutePath().normalize() + "?mode=ro");
			var consulta = base.prepareStatement(
				"SELECT a.x, a.y, a.z, p.player_id FROM actions a JOIN players p ON p.id = a.player_id WHERE a.x BETWEEN ? AND ? AND a.z BETWEEN ? AND ?"
					+ " AND a.action_id = (SELECT id FROM ActionIdentifiers WHERE action_identifier = 'block-place') AND a.world_id = (SELECT id FROM worlds WHERE identifier = ?) ORDER BY a.id"
			)
		) {
			consulta.setQueryTimeout(10);
			consulta.setInt(1, minX);
			consulta.setInt(2, maxX);
			consulta.setInt(3, minZ);
			consulta.setInt(4, maxZ);
			consulta.setString(5, nivel.dimension().identifier().toString());
			try (var filas = consulta.executeQuery()) {
				while (filas.next()) {
					ByteBuffer id = ByteBuffer.wrap(filas.getBytes(4));
					puestos.put(BlockPos.asLong(filas.getInt(1), filas.getInt(2), filas.getInt(3)), new UUID(id.getLong(), id.getLong()));
				}
			}
		} catch (SQLException | RuntimeException e) {
			CalvosCraft.LOG.warn("No se ha podido consultar quién ha construido en {}, {}", minX, minZ, e);
		}
		return puestos;
	}
}
