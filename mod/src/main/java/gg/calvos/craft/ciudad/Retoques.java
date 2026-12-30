package gg.calvos.craft.ciudad;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import gg.calvos.craft.Archivos;
import gg.calvos.craft.CalvosCraft;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * Lo que un administrador ha construido a mano en las calles. Antes de aplicar un dibujo nuevo se compara el mundo con el dibujo que tenía:
 * donde hay varios bloques puestos o quitados a mano, esa zona se queda entera como está, para que no salga mitad de uno y mitad de otro.
 * Se guarda con el mundo, porque el dibujo siguiente también tiene que respetarla.
 */
final class Retoques {
	/** Los bloques sueltos no cuentan: por debajo de esta cantidad, manda el dibujo. */
	private static final int MINIMO = 6;
	/** Hasta qué distancia dos retoques son del mismo grupo, y cuánto se respeta alrededor. */
	private static final int JUNTOS = 4;
	private static final int MARGEN = 3;

	/** Cuántos retoques hay en cada columna. */
	private static final Map<Long, Integer> VISTOS = new TreeMap<>();
	private static final Set<Long> RESPETADAS = new HashSet<>();
	private static int zonas;

	private Retoques() {
	}

	private static long clave(int x, int z) {
		return ChunkPos.pack(x, z);
	}

	/** Antes de mirar nada: lo que ya se respetó otras veces. */
	static void abrir(Path archivo) {
		VISTOS.clear();
		RESPETADAS.clear();
		zonas = 0;
		if (!Files.exists(archivo)) {
			return;
		}
		try {
			JsonObject o = JsonParser.parseString(Files.readString(archivo)).getAsJsonObject();
			zonas = o.get("zonas").getAsInt();
			for (JsonElement e : o.getAsJsonArray("columnas")) {
				RESPETADAS.add(e.getAsLong());
			}
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	static boolean respeta(int x, int z) {
		return !RESPETADAS.isEmpty() && RESPETADAS.contains(clave(x, z));
	}

	static int zonas() {
		return zonas;
	}

	/** Compara una zona con el dibujo que tenía el mundo. */
	static void mirar(ServerLevel nivel, ChunkPos zona, Boceto.Dibujo antes) {
		LevelChunk chunk = nivel.getChunk(zona.x(), zona.z());
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		int abajo = Math.max(Boceto.yMin(), antes.base());
		for (int x = zona.getMinBlockX(); x <= zona.getMaxBlockX(); x++) {
			for (int z = zona.getMinBlockZ(); z <= zona.getMaxBlockZ(); z++) {
				if (Plano.zona(x, z) > 0 || !Plano.enCiudad(x, z) || !antes.cubre(x, z) || respeta(x, z) || Obras.rehace(x, z)) {
					continue;
				}
				int n = 0;
				for (int y = abajo; y < Boceto.yFin(); y++) {
					BlockState hay = chunk.getBlockState(pos.set(x, y, z));
					BlockState viejo = antes.en(x, y, z);
					if (hay != viejo && viejo != null && !hay.is(viejo.getBlock()) && hay != Boceto.en(x, y, z) && aMano(hay, viejo)) {
						n++;
					}
				}
				if (n > 0) {
					VISTOS.put(clave(x, z), n);
				}
			}
		}
	}

	/** Si ese cambio lo ha tenido que hacer alguien: ni la hierba que crece, ni el agua que corre, ni lo que pone el propio juego. */
	private static boolean aMano(BlockState hay, BlockState viejo) {
		if (cambiaSolo(hay) || cambiaSolo(viejo)) {
			return false;
		}
		return hay.isAir() ? viejo.isSolid() || viejo.is(BlockTags.LEAVES) : !hay.canBeReplaced() && (hay.isSolid() || hay.is(BlockTags.LEAVES) || hay.getLightEmission() > 0);
	}

	private static boolean cambiaSolo(BlockState b) {
		String n = BuiltInRegistries.BLOCK.getKey(b.getBlock()).toString();
		return b.is(BlockTags.DIRT) || b.is(BlockTags.ICE) || b.is(BlockTags.LEAVES) && !b.getValue(LeavesBlock.PERSISTENT) || n.startsWith(CalvosCraft.ID + ":")
			|| n.contains("copper") || n.contains("coral") || n.contains("snow") || n.contains("bamboo") || n.contains("farmland") || n.contains("dirt_path");
	}

	/** Con todo mirado: junta los retoques en grupos, aparta los que cuentan y los guarda. */
	static void cerrar(Path archivo) {
		List<int[]> grupos = new ArrayList<>();
		Set<Long> quedan = new HashSet<>(VISTOS.keySet());
		for (long primera : VISTOS.keySet()) {
			if (!quedan.remove(primera)) {
				continue;
			}
			List<Long> grupo = new ArrayList<>(List.of(primera));
			int bloques = 0;
			for (int i = 0; i < grupo.size(); i++) {
				int x = ChunkPos.getX(grupo.get(i));
				int z = ChunkPos.getZ(grupo.get(i));
				bloques += VISTOS.get(grupo.get(i));
				for (int dx = -JUNTOS; dx <= JUNTOS; dx++) {
					for (int dz = -JUNTOS; dz <= JUNTOS; dz++) {
						if (quedan.remove(clave(x + dx, z + dz))) {
							grupo.add(clave(x + dx, z + dz));
						}
					}
				}
			}
			if (bloques < MINIMO) {
				continue;
			}
			Set<JsonArray> puentes = new HashSet<>();
			for (long c : grupo) {
				int x = ChunkPos.getX(c);
				int z = ChunkPos.getZ(c);
				respetar(x - MARGEN, z - MARGEN, x + MARGEN, z + MARGEN);
				// Un puente retocado se queda entero.
				for (JsonElement e : Boceto.DATOS.getAsJsonArray("puentes")) {
					JsonArray p = e.getAsJsonArray();
					if (x >= p.get(0).getAsInt() && z >= p.get(1).getAsInt() && x <= p.get(2).getAsInt() && z <= p.get(3).getAsInt()) {
						puentes.add(p);
					}
				}
			}
			puentes.forEach(p -> respetar(p.get(0).getAsInt(), p.get(1).getAsInt(), p.get(2).getAsInt(), p.get(3).getAsInt()));
			grupos.add(new int[] {ChunkPos.getX(primera), ChunkPos.getZ(primera), bloques});
		}
		VISTOS.clear();
		if (grupos.isEmpty()) {
			return;
		}
		zonas += grupos.size();
		JsonArray columnas = new JsonArray();
		RESPETADAS.stream().sorted().forEach(columnas::add);
		JsonObject o = new JsonObject();
		o.addProperty("zonas", zonas);
		o.add("columnas", columnas);
		try {
			Archivos.escribir(archivo, o.toString());
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		grupos.forEach(g -> CalvosCraft.LOG.info("Construido a mano junto a x {}, z {} ({} bloques): esa zona se queda como está", g[0], g[1], g[2]));
	}

	private static void respetar(int x0, int z0, int x1, int z1) {
		for (int x = x0; x <= x1; x++) {
			for (int z = z0; z <= z1; z++) {
				RESPETADAS.add(clave(x, z));
			}
		}
	}
}
