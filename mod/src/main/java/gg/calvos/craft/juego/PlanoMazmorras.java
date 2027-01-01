package gg.calvos.craft.juego;

import com.google.gson.Gson;
import com.greymerk.roguelike.config.Config;
import com.greymerk.roguelike.dungeon.DungeonPlacement;
import com.greymerk.roguelike.dungeon.layout.ExclusionZones;
import com.greymerk.roguelike.editor.Coord;
import com.greymerk.roguelike.editor.WorldEditor;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.Guardado;
import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.BuiltinStructureSets;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.storage.LevelResource;

/**
 * Dónde está cada mazmorra de Roguelike Dungeons y cuáles son sus salas. El mod las olvida en cuanto termina de construirlas, así que se apuntan
 * al trazarlas (mixin/MazmorraPlanoMixin). Las de antes se reconocen por su torre: la semilla dice en qué trozo del mundo está cada una.
 */
public final class PlanoMazmorras {
	private static final boolean HAY = FabricLoader.getInstance().isModLoaded("roguelike");
	/** Hasta dónde puede quedar una sala de su torre, y lo que ocupa la torre desde su centro. */
	private static final int ALCANCE = 250, TORRE = 7;
	/** Lo que sube una sala desde su suelo. */
	private static final int ALTO = 6;
	/** Lo que baja el suelo de algunas salas de la última planta. */
	private static final int HUNDIDA = 3;
	/** El eje de la escalera de una torre: cuántos bloques se miran desde lo alto y cuántos tienen que ser ladrillos de piedra. */
	private static final int EJE = 48, LADRILLOS = 7;
	private static final Set<Block> PIEDRA = Set.of(Blocks.STONE_BRICKS, Blocks.CRACKED_STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS);
	/** Las paredes de la última planta: cuántas tejas de pizarra tiene que haber alrededor. */
	private static final int TEJAS = 12;
	private static final Set<Block> PIZARRA = Set.of(Blocks.DEEPSLATE_TILES, Blocks.CRACKED_DEEPSLATE_TILES);
	private static final Gson GSON = new Gson();

	static final class Mazmorra {
		/** El centro de su torre, y a qué altura se pisa la última planta. */
		int x, y, z, fondo;
		/**
		 * Las salas, con seis números cada una: sus dos esquinas, contadas desde la torre menos la altura, que es la del mundo. Las de la última planta van aparte.
		 * Vacías si es de antes de que se apuntaran.
		 */
		int[] salas = {}, ultima = {};
		/** El día en que vencieron a su jefe por última vez (ver JefeMazmorra). */
		long vencido;

		ChunkPos trozo() {
			return new ChunkPos(this.x >> 4, this.z >> 4);
		}

		/** Con la que se guarda quién ha cobrado ya en ella: no debe cambiar. */
		String clave() {
			return (this.x >> 4) + ":" + (this.z >> 4);
		}

		double lejos(int x, int z) {
			return Math.hypot(this.x - x, this.z - z);
		}

		/** El centro de una sala de la última planta, o null si no están apuntadas. */
		BlockPos sala() {
			return this.ultima.length == 0 ? null : new BlockPos(this.x + (this.ultima[0] + this.ultima[3]) / 2, this.fondo, this.z + (this.ultima[2] + this.ultima[5]) / 2);
		}

		/** Al pie de la escalera que baja a la última planta. */
		boolean escalera(BlockPos p, int margen) {
			for (int i = 0; i < this.salas.length; i += 6) {
				if (this.salas[i + 1] <= this.fondo && this.dentro(this.salas, i, p, margen)) {
					return true;
				}
			}
			return false;
		}

		private boolean dentro(int[] cuales, int i, BlockPos p, int margen) {
			int dx = p.getX() - this.x, dz = p.getZ() - this.z;
			return dx >= cuales[i] - margen && dx <= cuales[i + 3] + margen && p.getY() >= cuales[i + 1] && p.getY() <= cuales[i + 4] && dz >= cuales[i + 2] - margen && dz <= cuales[i + 5] + margen;
		}

		private boolean en(int[] cuales, BlockPos p) {
			for (int i = 0; i < cuales.length; i += 6) {
				if (this.dentro(cuales, i, p, 0)) {
					return true;
				}
			}
			return false;
		}
	}

	private static final class Datos {
		Collection<Mazmorra> mazmorras = List.of();
	}

	private static final Map<Long, Mazmorra> TODAS = new HashMap<>();
	/** Los trozos en los que ya se ha buscado una torre de las de antes. */
	private static final Set<Long> MIRADOS = new HashSet<>();
	/** De cada cuadrícula de aldeas, los trozos donde la semilla pone su mazmorra. Se consulta desde varios hilos. */
	private static final Map<Long, List<ChunkPos>> DE_ALDEA = new ConcurrentHashMap<>();
	private static Path archivo;

	private PlanoMazmorras() {
	}

	// --- Guardado -----------------------------------------------------------------------------------------------

	public static void cargar(MinecraftServer s) {
		archivo = s.getWorldPath(LevelResource.ROOT).resolve(CalvosCraft.ID).resolve("mazmorras.json");
		TODAS.clear();
		MIRADOS.clear();
		DE_ALDEA.clear();
		if (Files.exists(archivo)) {
			try (Reader r = Files.newBufferedReader(archivo)) {
				Datos leidos = GSON.fromJson(r, Datos.class);
				if (leidos != null) {
					leidos.mazmorras.forEach(m -> TODAS.put(m.trozo().pack(), m));
				}
			} catch (IOException | RuntimeException e) {
				CalvosCraft.LOG.error("No se puede leer dónde están las mazmorras: se volverán a reconocer por su torre", e);
			}
		}
	}

	static void guardar() {
		Guardado.apuntar(archivo, () -> {
			Datos d = new Datos();
			d.mazmorras = TODAS.values();
			return GSON.toJson(d);
		});
	}

	/** Una recién trazada o, al abrir el mundo, una que se quedó a medio construir. */
	public static void apuntar(BlockPos torre, int fondo, int[] salas, int[] ultima) {
		Mazmorra m = TODAS.computeIfAbsent(ChunkPos.pack(torre), k -> new Mazmorra());
		if (m.ultima.length > 0) {
			return;
		}
		m.x = torre.getX();
		m.y = torre.getY();
		m.z = torre.getZ();
		m.fondo = fondo;
		m.salas = salas;
		m.ultima = ultima;
		guardar();
		CalvosCraft.LOG.info("Mazmorra en {} con {} salas; su última planta, a la altura {}", torre.toShortString(), (salas.length + ultima.length) / 6, fondo);
	}

	// --- Dónde están --------------------------------------------------------------------------------------------

	static List<Mazmorra> todas() {
		return List.copyOf(TODAS.values());
	}

	static Mazmorra en(ChunkPos c) {
		return TODAS.get(c.pack());
	}

	/** El mismo cálculo que hace el mod para decidir hasta dónde baja. */
	private static int fondo(ServerLevel nivel) {
		return nivel.getMinY() - Math.floorMod(nivel.getMinY(), 10) + 20;
	}

	/** La mazmorra en cuya última planta está ese punto, o null. Con las de antes, la primera vez tarda un instante en saberse. */
	static Mazmorra aqui(ServerLevel nivel, BlockPos p) {
		int fondo = fondo(nivel);
		if (!HAY || nivel.dimension() != Level.OVERWORLD || p.getY() < fondo - HUNDIDA || p.getY() > fondo + ALTO) {
			return null;
		}
		Mazmorra antigua = null;
		for (Mazmorra m : TODAS.values()) {
			double lejos = m.lejos(p.getX(), p.getZ());
			if (lejos <= ALCANCE) {
				if (m.en(m.ultima, p)) {
					return m;
				}
				if (m.ultima.length == 0 && (antigua == null || lejos < antigua.lejos(p.getX(), p.getZ()))) {
					antigua = m;
				}
			}
		}
		if (!revestida(nivel, p)) {
			return null;
		}
		if (antigua == null) {
			reconocer(nivel, p);
		}
		return antigua;
	}

	/** Si alrededor están las paredes de una última planta. Las ciudades ancestrales usan los mismos bloques. */
	static boolean revestida(ServerLevel nivel, BlockPos p) {
		int n = 0;
		for (BlockPos b : BlockPos.betweenClosed(p.offset(-4, 0, -4), p.offset(4, 4, 4))) {
			if (PIZARRA.contains(nivel.getBlockState(b).getBlock()) && ++n >= TEJAS) {
				return !nivel.structureManager().getStructureWithPieceAt(p, e -> e.is(BuiltinStructures.ANCIENT_CITY)).isValid();
			}
		}
		return false;
	}

	/** Dentro de una sala: es de todos, también si encima hay una base (ver Bases). */
	static boolean sala(ServerLevel nivel, BlockPos p) {
		return nivel.dimension() == Level.OVERWORLD
			&& (TODAS.values().stream().anyMatch(m -> m.lejos(p.getX(), p.getZ()) <= ALCANCE && (m.en(m.salas, p) || m.en(m.ultima, p))) || aqui(nivel, p) != null);
	}

	/** Si en esa zona asoma una torre. */
	static boolean torre(ServerLevel nivel, BoundingBox zona) {
		if (!HAY || nivel.dimension() != Level.OVERWORLD) {
			return false;
		}
		BlockPos centro = zona.getCenter();
		int lejos = Math.max(zona.getXSpan(), zona.getZSpan()) + TORRE;
		candidatas(nivel, centro.getX(), centro.getZ(), lejos).forEach(c -> comprobar(nivel, c));
		return TODAS.values().stream().anyMatch(m -> zona.intersects(m.x - TORRE, m.z - TORRE, m.x + TORRE, m.z + TORRE));
	}

	// --- Las de antes ------------------------------------------------------------------------------------------

	/** Busca la torre de quien está en una última planta sin apuntar. */
	private static void reconocer(ServerLevel nivel, BlockPos p) {
		for (ChunkPos c : candidatas(nivel, p.getX(), p.getZ(), ALCANCE)) {
			if (en(c) == null && MIRADOS.add(c.pack())) {
				buscar(nivel, c);
			}
		}
	}

	/** La mazmorra que hay en ese trozo, que se carga si ya existía, o null. Contesta en el hilo del juego. */
	static CompletableFuture<Mazmorra> buscar(ServerLevel nivel, ChunkPos c) {
		CompletableFuture<Mazmorra> f = new CompletableFuture<>();
		nivel.getChunkSource().chunkMap.read(c).whenComplete((datos, error) -> nivel.getServer().execute(() -> {
			boolean existe = nivel.getChunkSource().getChunkNow(c.x(), c.z()) != null || error == null && datos.filter(t -> t.getStringOr("Status", "").endsWith("full")).isPresent();
			if (existe) {
				Trozos.cargar(nivel, c, 0, vale -> f.complete(comprobar(nivel, c)));
			} else {
				f.complete(null);
			}
		}));
		return f;
	}

	/** Apunta la mazmorra de ese trozo si está cargado y tiene su torre. */
	static Mazmorra comprobar(ServerLevel nivel, ChunkPos c) {
		Mazmorra ya = en(c);
		if (ya != null || nivel.getChunkSource().getChunkNow(c.x(), c.z()) == null) {
			return ya;
		}
		int x = c.getMiddleBlockX(), z = c.getMiddleBlockZ(), alto = nivel.getHeight(Heightmap.Types.WORLD_SURFACE, x, z), n = 0;
		for (int y = alto; y > alto - EJE; y--) {
			if (PIEDRA.contains(nivel.getBlockState(new BlockPos(x, y, z)).getBlock())) {
				n++;
			}
		}
		if (n < LADRILLOS) {
			return null;
		}
		Mazmorra m = new Mazmorra();
		m.x = x;
		m.y = alto;
		m.z = z;
		m.fondo = fondo(nivel);
		TODAS.put(c.pack(), m);
		guardar();
		CalvosCraft.LOG.info("Mazmorra de antes, reconocida por su torre en {} {}", x, z);
		return m;
	}

	/** Los trozos en los que la semilla pone una mazmorra, hasta esa distancia. Solo es cálculo: no toca el mundo y vale desde cualquier hilo. */
	static List<ChunkPos> candidatas(ServerLevel nivel, int x, int z, int lejos) {
		var estado = nivel.getChunkSource().getGeneratorState();
		if (!HAY || !(nivel.registryAccess().lookupOrThrow(Registries.STRUCTURE_SET).getValueOrThrow(BuiltinStructureSets.VILLAGES).placement() instanceof RandomSpreadStructurePlacement aldeas)) {
			return List.of();
		}
		int lado = aldeas.spacing(), radio = (lejos >> 4) + Semilla.distancia() + 1;
		List<ChunkPos> l = new ArrayList<>();
		for (int i = Math.floorDiv((x >> 4) - radio, lado); i <= Math.floorDiv((x >> 4) + radio, lado); i++) {
			for (int k = Math.floorDiv((z >> 4) - radio, lado); k <= Math.floorDiv((z >> 4) + radio, lado); k++) {
				ChunkPos aldea = aldeas.getPotentialStructureChunk(estado.getLevelSeed(), i * lado, k * lado);
				DE_ALDEA.computeIfAbsent(ChunkPos.pack(i, k), q -> aldeas.isStructureChunk(estado, aldea.x(), aldea.z()) ? Semilla.junto(nivel, aldea) : List.of())
					.stream().filter(c -> Math.hypot(c.getMiddleBlockX() - x, c.getMiddleBlockZ() - z) <= lejos).forEach(l::add);
			}
		}
		return l;
	}

	/** Si el mod la construirá al generar ese trozo: ni junto a unas cámaras de los desafíos ni en el agua. Vale desde cualquier hilo. */
	static boolean cabra(ServerLevel nivel, ChunkPos c) {
		int suelo = nivel.getChunkSource().getGenerator().getBaseHeight(c.getMiddleBlockX(), c.getMiddleBlockZ(), Heightmap.Types.OCEAN_FLOOR_WG, nivel, nivel.getChunkSource().randomState());
		return suelo >= nivel.getSeaLevel() && Semilla.libre(nivel, c);
	}

	/** Lo que se le pregunta al mod. Aparte, para que sin él no haga falta ninguna de sus clases. */
	private static final class Semilla {
		/** Hasta dónde mira el mod si hay cámaras de los desafíos, y lo que se aparta de ellas. */
		private static final int CAMARAS = 300, HUECO = 50;

		/** Trozos entre una aldea y su mazmorra, como los cuenta el mod. */
		static int distancia() {
			return Math.clamp(Config.ofInteger(Config.DISTANCE_TO_VILLAGE).orElse(6), 1, 20);
		}

		static List<ChunkPos> junto(ServerLevel nivel, ChunkPos aldea) {
			WorldEditor mundo = WorldEditor.of(nivel);
			List<ChunkPos> l = new ArrayList<>();
			for (int i = -distancia(); i <= distancia(); i++) {
				int resto = distancia() - Math.abs(i);
				for (int k : resto == 0 ? new int[] {0} : new int[] {-resto, resto}) {
					ChunkPos c = new ChunkPos(aldea.x() + i, aldea.z() + k);
					if (Mazmorras.cabe(c) && DungeonPlacement.validChunkPos(mundo, c)) {
						l.add(c);
					}
				}
			}
			return l;
		}

		static boolean libre(ServerLevel nivel, ChunkPos c) {
			Coord centro = Coord.of(c.getMiddleBlockX(), 0, c.getMiddleBlockZ());
			ExclusionZones zonas = new ExclusionZones();
			zonas.scan(WorldEditor.of(nivel), centro, CAMARAS);
			return !zonas.collides(centro, HUECO);
		}
	}
}
