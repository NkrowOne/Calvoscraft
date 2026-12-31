package gg.calvos.craft.ciudad;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.juego.Parcelas;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.VegetationBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;

/**
 * Lleva un barrio nuevo a un mundo en el que ese terreno ya existía.
 * Antes de empezar busca construcciones de jugadores y guarda una copia. Dentro de la muralla pone el dibujo tal cual;
 * por fuera, el terreno sube o baja poco a poco hasta encontrarse con el que había.
 */
final class Ampliacion {
	/** Lo que no aparece solo en la naturaleza: si está ahí, alguien lo ha puesto. */
	private static final List<TagKey<Block>> DE_JUGADORES = List.of(
		BlockTags.PLANKS, BlockTags.WOOL, BlockTags.WOOL_CARPETS, BlockTags.BUTTONS, BlockTags.DOORS, BlockTags.STAIRS, BlockTags.SLABS, BlockTags.FENCES,
		BlockTags.FENCE_GATES, BlockTags.WALLS, BlockTags.TRAPDOORS, BlockTags.PRESSURE_PLATES, BlockTags.BEDS, BlockTags.ALL_SIGNS, BlockTags.BANNERS,
		BlockTags.CANDLES, BlockTags.RAILS, BlockTags.SHULKER_BOXES, BlockTags.ANVIL, BlockTags.CAMPFIRES, BlockTags.LANTERNS, BlockTags.CHAINS, BlockTags.BARS,
		BlockTags.FLOWER_POTS, BlockTags.CONCRETE, BlockTags.CONCRETE_POWDERS, BlockTags.GLAZED_TERRACOTTA, BlockTags.STONE_BRICKS, BlockTags.CROPS,
		BlockTags.IMPERMEABLE, BlockTags.CAULDRONS, BlockTags.COPPER_CHESTS, BlockTags.SKULLS, BlockTags.WOODEN_SHELVES, BlockTags.BEACON_BASE_BLOCKS
	);
	private static final Set<Block> TAMBIEN = Set.of(
		Blocks.CRAFTING_TABLE, Blocks.FURNACE, Blocks.BLAST_FURNACE, Blocks.SMOKER, Blocks.TORCH, Blocks.WALL_TORCH, Blocks.SOUL_TORCH, Blocks.SOUL_WALL_TORCH,
		Blocks.REDSTONE_TORCH, Blocks.REDSTONE_WALL_TORCH, Blocks.REDSTONE_WIRE, Blocks.LADDER, Blocks.CHEST, Blocks.TRAPPED_CHEST, Blocks.BARREL, Blocks.ENDER_CHEST,
		Blocks.HOPPER, Blocks.FARMLAND, Blocks.GLASS_PANE, Blocks.SCAFFOLDING, Blocks.HAY_BLOCK, Blocks.BOOKSHELF, Blocks.BRICKS, Blocks.SMOOTH_STONE, Blocks.TNT,
		Blocks.BEEHIVE, Blocks.BREWING_STAND, Blocks.LODESTONE, Blocks.BEACON, Blocks.CONDUIT, Blocks.LECTERN, Blocks.LOOM, Blocks.CARTOGRAPHY_TABLE,
		Blocks.FLETCHING_TABLE, Blocks.SMITHING_TABLE, Blocks.STONECUTTER, Blocks.GRINDSTONE, Blocks.COMPOSTER, Blocks.JUKEBOX, Blocks.NOTE_BLOCK
	);
	/** Los adornos del terreno también ponen algunos de esos: si no hay ninguno de los demás cerca, hacen falta muchos para pensar en una persona. */
	private static final Set<Block> A_VECES_NATURAL = Set.of(
		Blocks.STONE_SLAB, Blocks.ANDESITE_SLAB, Blocks.SANDSTONE_SLAB, Blocks.SMOOTH_SANDSTONE_SLAB, Blocks.BEEHIVE, Blocks.FARMLAND, Blocks.WHEAT, Blocks.HAY_BLOCK,
		Blocks.SOUL_LANTERN, Blocks.IRON_CHAIN
	);
	private static final int DEMASIADOS = 60;
	private static final int MAZMORRA = 8;
	private static final int RUINA = 4;
	/** Medio ancho del camino que salía por la puerta de la muralla vieja: es de la ciudad, no de un jugador. */
	private static final int PUERTA = 12;
	/** Aire que tiene que haber bajo un techo de roca para tomarlo por un saliente y no por una grieta. */
	private static final int HUECO = 5;
	/** Con tanta roca encima, un hueco sin luz es una cueva: el suelo es el de arriba. */
	private static final int GROSOR = 8;
	private static final String[] CARPETAS = {"region", "entities", "poi"};
	private static final BlockState AIRE = Blocks.AIR.defaultBlockState();
	private static final BlockState TIERRA = Blocks.DIRT.defaultBlockState();
	private static final BlockState PIEDRA = Blocks.STONE.defaultBlockState();
	private static final BlockState PIZARRA = Blocks.DEEPSLATE.defaultBlockState();
	private static final BlockState CESPED = Blocks.GRASS_BLOCK.defaultBlockState();

	/** Lo que se deja de roca sin tocar entre la obra y algo enterrado para darlo por a salvo. */
	private static final int A_SALVO = 8;
	/** Lo que se aleja una tumba de la franja protegida, y lo que se mira alrededor para posarla: siempre queda fuera de la franja. */
	static final int APARTE = 24, CERCA = 16;

	/** Lo que alguien ha puesto en un chunk: dónde, cuántos bloques y qué. */
	record Hallazgo(BlockPos sitio, int cuantos, String que) {
		@Override
		public String toString() {
			return this.sitio.getX() + " " + this.sitio.getY() + " " + this.sitio.getZ() + ": " + this.cuantos + (this.cuantos == 1 ? " bloque (" : " bloques (") + this.que + ")";
		}
	}

	/** Una tumba que queda donde va la obra, y la columna de fuera a la que se lleva. */
	record Tumba(BlockPos sitio, int x, int z) {
	}

	/** Altura del terreno natural en cada columna antes de empezar, para que la obra se pueda retomar si se corta a medias. */
	private final short[] alturas;
	/** Las mismas alturas sin picos, salientes ni pozos: con ellas baja el terreno hasta la muralla. */
	private float[] suaves;
	/** Las columnas en las que había una casa de una aldea: se retira entera. */
	private final byte[] casa;
	private final Plano.Lado lado;
	private final int radio = Plano.LLANO;
	/** Hasta dónde llega el dibujo por ese lado, y hasta dónde llegaba el que tenía el mundo. */
	private final int llano;
	private final int viejo;
	private final Deque<ChunkPos> seres = new ArrayDeque<>();

	private Ampliacion(Plano.Lado lado, int viejo) {
		this.lado = lado;
		this.llano = lado.llano();
		this.viejo = viejo;
		this.alturas = new short[2 * this.radio * (this.llano - viejo)];
		this.casa = new byte[this.alturas.length];
	}

	/** Si esa zona es del barrio, contando los límites de sus parcelas, o de lo que lo rodea. */
	boolean toca(ChunkPos c) {
		return Math.max(this.lado.lejos(c.getMinBlockZ()), this.lado.lejos(c.getMaxBlockZ())) >= Plano.BORDE;
	}

	/** Si esa columna se rehace entera. */
	boolean rehace(int x, int z) {
		Plano.Parcela p = Plano.parcelaEn(x, z);
		return this.lado.esNueva(x, z) || p != null && this.lado.tiene(p);
	}

	// --- Antes de empezar -------------------------------------------------------------------------------

	/** Los chunks de la zona nueva, de la muralla hacia fuera. */
	static List<ChunkPos> zona(Plano.Lado lado) {
		List<ChunkPos> l = new ArrayList<>();
		for (int lejos = Plano.MURALLA >> 4 << 4; lejos < lado.llano(); lejos += 16) {
			int cz = lado.z(lejos) >> 4;
			for (int cx = -Plano.LLANO >> 4; cx < Plano.LLANO >> 4; cx++) {
				l.add(new ChunkPos(cx, cz));
			}
		}
		return l;
	}

	/** Mide el terreno de la zona nueva, que ya tiene que estar generada, y apunta en {@code hallazgos} lo que hayan puesto los jugadores. */
	/**
	 * @param hallazgos lo que hay de los jugadores donde va la obra
	 * @param hondos lo que hay bajo tierra, fuera de la muralla nueva, a donde la obra no llega
	 * @param tumbas las que hay que llevar fuera antes de empezar
	 */
	static Ampliacion estudiar(ServerLevel nivel, Boceto.Dibujo antes, Plano.Lado lado, List<Hallazgo> hallazgos, List<Hallazgo> hondos, List<Tumba> tumbas) {
		Ampliacion a = new Ampliacion(lado, Obras.llega(antes, lado));
		Set<BoundingBox> casas = new HashSet<>();
		List<Map<BlockPos, BlockState>> puestos = new ArrayList<>();
		for (ChunkPos c : zona(lado)) {
			ChunkAccess chunk = nivel.getChunk(c.x(), c.z());
			a.medir(nivel, chunk);
			puestos.add(a.buscar(nivel, chunk, antes));
			Casas.apuntar(nivel, chunk, casas);
		}
		Casas.suelos(casas, casas, (x, z) -> a.medida(x, z) ? a.alturas[a.indice(x, z)] : 0, (caja, x, z, suelo) -> {
			if (a.medida(x, z)) {
				a.alturas[a.indice(x, z)] = (short) suelo;
				a.casa[a.indice(x, z)] = 1;
			}
		});
		a.quitarPicos();
		a.quitarPicos();
		a.alisar();
		// Con el terreno nuevo ya calculado se sabe hasta dónde llega la obra: lo que queda a salvo bajo tierra no la detiene.
		for (Map<BlockPos, BlockState> chunk : puestos) {
			Map<BlockPos, BlockState> hondo = new HashMap<>();
			chunk.entrySet().removeIf(e -> {
				if (Tumbas.es(e.getValue())) {
					tumbas.add(a.tumba(e.getKey())); // También la que está bajo tierra: junto a la ciudad no se puede cavar para llegar a ella.
					return true;
				}
				if (a.alcanza(nivel, e.getKey())) {
					return false;
				}
				hondo.put(e.getKey(), e.getValue());
				return true;
			});
			contar(hondo, hondos);
			contar(chunk, hallazgos);
		}
		return a;
	}

	static boolean dePersona(BlockState b) {
		return !b.isAir() && (TAMBIEN.contains(b.getBlock()) || DE_JUGADORES.stream().anyMatch(b::is) || !(b.getBlock() instanceof VegetationBlock) && !BuiltInRegistries.BLOCK.getKey(b.getBlock()).getNamespace().equals("minecraft"));
	}

	static boolean natural(Block b) {
		return A_VECES_NATURAL.contains(b) || b.defaultBlockState().is(BlockTags.CONCRETE) || b.defaultBlockState().is(BlockTags.WOOL);
	}

	/** Lo que hay en ese chunk que no ha puesto el juego. */
	private Map<BlockPos, BlockState> buscar(ServerLevel nivel, ChunkAccess chunk, Boceto.Dibujo antes) {
		List<BlockPos> jaulas = new ArrayList<>();
		chunk.findBlocks(b -> b.is(Blocks.SPAWNER), (p, b) -> jaulas.add(p.immutable()));
		List<BoundingBox> ruinas = ruinas(nivel, chunk);
		Map<BlockPos, BlockState> puestos = new HashMap<>();
		chunk.findBlocks(Ampliacion::dePersona, (p, b) -> {
			if (!this.lado.esNueva(p.getX(), p.getZ())) {
				return;
			}
			// Una tumba cuenta esté donde esté, también en una mina o junto a una jaula: lo que guarda es de un jugador.
			if (!Tumbas.es(b) && (antes != null && antes.cubre(p.getX(), p.getZ()) && b.equals(antes.en(p.getX(), p.getY(), p.getZ()))
				|| jaulas.stream().anyMatch(j -> j.closerThan(p, MAZMORRA)) || chunk.getBlockEntity(p) instanceof RandomizableContainer c && c.getLootTable() != null
				|| ruinas.stream().anyMatch(e -> e.isInside(p)) || antes != null && antes.cubre(p.getX(), p.getZ()) && Math.abs(p.getX()) < PUERTA)) {
				return;
			}
			puestos.put(p.immutable(), b);
		});
		return puestos;
	}

	private static void contar(Map<BlockPos, BlockState> puestos, List<Hallazgo> hallazgos) {
		Map<Block, Integer> cuenta = new HashMap<>();
		BlockPos primero = null;
		for (Map.Entry<BlockPos, BlockState> e : puestos.entrySet()) {
			cuenta.merge(e.getValue().getBlock(), 1, Integer::sum);
			// El más alto y, a igual altura, siempre el mismo: así el aviso no cambia de un arranque a otro.
			if (primero == null || e.getKey().getY() > primero.getY() || e.getKey().getY() == primero.getY() && e.getKey().compareTo(primero) < 0) {
				primero = e.getKey();
			}
		}
		if (cuenta.entrySet().stream().anyMatch(e -> !natural(e.getKey()) || e.getValue() > DEMASIADOS)) {
			String que = cuenta.entrySet().stream().sorted(Map.Entry.<Block, Integer>comparingByValue().reversed().thenComparing(e -> e.getKey().getName().getString())).limit(3)
				.map(e -> e.getKey().getName().getString()).collect(Collectors.joining(", "));
			hallazgos.add(new Hallazgo(primero, cuenta.values().stream().mapToInt(Integer::intValue).sum(), que));
		}
	}

	/**
	 * Si la obra cambiaría ese bloque. Dentro de la muralla nueva, siempre. Fuera solo se rehace el terreno de arriba y se rellenan
	 * los huecos que quedan justo debajo: lo que está más hondo, con roca por medio, sigue como estaba.
	 */
	private boolean alcanza(ServerLevel nivel, BlockPos p) {
		int x = p.getX(), z = p.getZ();
		if (Plano.radioAcabada(x, z) < Plano.MURALLA || !this.medida(x, z)) {
			return true;
		}
		int altura = this.alturas[this.indice(x, z)];
		int fondo = Math.min(altura, this.suelo(x, z, altura) - 3);
		if (p.getY() >= fondo - A_SALVO) {
			return true;
		}
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int y = fondo - 1; y > p.getY(); y--) {
			if (nivel.getBlockState(pos.set(x, y, z)).isSolid()) {
				return false;
			}
		}
		return true; // Un pozo abierto hasta ahí: el relleno bajaría por él.
	}

	/**
	 * A dónde se lleva una tumba: a la columna más cercana de más allá de la franja protegida. Hasta ahí se arregla después el terreno,
	 * y dentro de ella no se puede cavar.
	 */
	private Tumba tumba(BlockPos p) {
		int ancho = p.getX() < 0 ? -p.getX() - 1 : p.getX();
		int alLado = Plano.MURALLA + Contorno.FRANJA + APARTE, alFondo = this.lado.muralla() + Contorno.FRANJA + APARTE;
		if (alFondo - this.lado.lejos(p.getZ()) <= alLado - ancho) {
			return new Tumba(p, p.getX(), this.lado.z(alFondo));
		}
		return new Tumba(p, p.getX() < 0 ? -alLado - 1 : alLado, p.getZ());
	}

	/** Dónde hay minas abandonadas, pecios o ruinas, que también son cosa del juego; algunas columnas se salen un poco de su caja. */
	static List<BoundingBox> ruinas(ServerLevel nivel, ChunkAccess chunk) {
		List<BoundingBox> l = new ArrayList<>();
		Casas.estructuras(nivel, chunk, (estructura, e) -> e.getPieces().forEach(p -> l.add(p.getBoundingBox().inflatedBy(RUINA))));
		return l;
	}

	private boolean medida(int x, int z) {
		return x >= -this.radio && x < this.radio && this.lado.lejos(z) >= this.viejo && this.lado.lejos(z) < this.llano;
	}

	private int indice(int x, int z) {
		return (x + this.radio) * (this.llano - this.viejo) + this.llano - 1 - this.lado.lejos(z);
	}

	private void medir(ServerLevel nivel, ChunkAccess chunk) {
		ChunkPos c = chunk.getPos();
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int x = c.getMinBlockX(); x <= c.getMaxBlockX(); x++) {
			for (int z = c.getMinBlockZ(); z <= c.getMaxBlockZ(); z++) {
				if (this.lado.lejos(z) < this.viejo) {
					continue;
				}
				int y = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x & 15, z & 15);
				while (y > chunk.getMinY() && !esTerreno(chunk.getBlockState(pos.set(x, y, z)))) {
					y--;
				}
				this.alturas[this.indice(x, z)] = (short) bajoSaliente(nivel, pos, y);
			}
		}
	}

	/** Si lo de arriba es el techo de un saliente, el suelo de verdad es el de debajo. Una cueva a oscuras bajo un monte no cuenta. */
	private static int bajoSaliente(ServerLevel nivel, BlockPos.MutableBlockPos pos, int techo) {
		int hueco = 0;
		boolean abierto = false;
		for (int y = techo - 1; y >= Plano.SUELO - 2; y--) {
			if (!nivel.getBlockState(pos.setY(y)).isSolid()) {
				hueco++;
				abierto |= nivel.getBrightness(LightLayer.SKY, pos) > 0;
			} else if (hueco >= HUECO && abierto || hueco >= 2 * HUECO && techo - y - hueco < GROSOR) {
				return y;
			} else {
				hueco = 0;
				abierto = false;
			}
		}
		return techo;
	}

	/** Una columna muy distinta de las ocho que la rodean es un resto suelto: cuenta como ellas. */
	private void quitarPicos() {
		int fondo = this.llano - this.viejo;
		short[] v = this.alturas.clone();
		short[] nueve = new short[9];
		for (int i = 0; i < v.length; i++) {
			int k = i % fondo, n = 0;
			for (int dx = -1; dx <= 1; dx++) {
				for (int dz = -1; dz <= 1; dz++) {
					int j = i + dx * fondo;
					nueve[n++] = v[(j < 0 || j >= v.length ? i : j) + (k + dz < 0 || k + dz >= fondo ? 0 : dz)];
				}
			}
			Arrays.sort(nueve);
			if (Math.abs(v[i] - nueve[4]) > HUECO) {
				this.alturas[i] = nueve[4];
			}
		}
	}

	private void alisar() {
		float[] v = new float[this.alturas.length];
		for (int i = 0; i < v.length; i++) {
			v[i] = this.alturas[i];
		}
		v = this.pasar(v, 3, Math::min, false);
		v = this.pasar(v, 3, Math::max, false);
		v = this.pasar(v, 4, Float::sum, true);
		this.suaves = this.pasar(v, 4, Float::sum, true);
	}

	/** Junta cada altura con las de alrededor, primero a lo largo y después a lo ancho. */
	private float[] pasar(float[] v, int vecinos, FloatBinaryOperator juntar, boolean media) {
		int fondo = this.llano - this.viejo;
		for (int paso : new int[] {1, fondo}) {
			float[] w = new float[v.length];
			for (int i = 0; i < v.length; i++) {
				int sitio = paso == 1 ? i % fondo : i / fondo, ultimo = (paso == 1 ? fondo : v.length / fondo) - 1;
				float t = v[i];
				for (int k = 1; k <= vecinos; k++) {
					t = juntar.apply(t, v[i - Math.min(k, sitio) * paso]);
					t = juntar.apply(t, v[i + Math.min(k, ultimo - sitio) * paso]);
				}
				w[i] = media ? t / (2 * vecinos + 1) : t;
			}
			v = w;
		}
		return v;
	}

	@FunctionalInterface
	private interface FloatBinaryOperator {
		float apply(float a, float b);
	}

	static boolean esTerreno(BlockState b) {
		return b.isSolid() && !b.is(BlockTags.LEAVES) && !b.is(BlockTags.LOGS) && !b.is(BlockTags.SNOW) && !b.is(BlockTags.BAMBOO_BLOCKS)
			&& !b.is(Blocks.BAMBOO) && !b.is(Blocks.CACTUS) && !b.is(Blocks.MUSHROOM_STEM) && !b.is(Blocks.RED_MUSHROOM_BLOCK) && !b.is(Blocks.BROWN_MUSHROOM_BLOCK)
			&& !b.is(Blocks.PUMPKIN) && !b.is(Blocks.MELON) && !b.is(Blocks.BEE_NEST);
	}

	/** Copia los archivos del mundo que va a tocar la obra. Si ya hay una copia, se queda la primera. */
	static void copiar(ServerLevel nivel, Path destino, Plano.Lado lado) {
		if (Files.exists(destino)) {
			return;
		}
		nivel.getServer().saveAllChunks(true, true, true);
		Path origen = nivel.getServer().getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).resolve("dimensions/minecraft/overworld");
		Path medias = destino.resolveSibling(destino.getFileName() + ".nuevo");
		try {
			for (String carpeta : CARPETAS) {
				Files.createDirectories(medias.resolve(carpeta));
				for (int x = -1; x <= 0; x++) {
					// La ciudad de siempre también cambia: van todas las regiones hasta el final del barrio.
					for (int z = Math.min(-1, lado.z(lado.llano()) >> 9); z <= Math.max(0, lado.z(lado.llano()) >> 9); z++) {
						String archivo = "r." + x + "." + z + ".mca";
						if (Files.exists(origen.resolve(carpeta).resolve(archivo))) {
							Files.copy(origen.resolve(carpeta).resolve(archivo), medias.resolve(carpeta).resolve(archivo), StandardCopyOption.REPLACE_EXISTING);
						}
					}
				}
			}
			try (Stream<Path> s = Files.list(medias.resolve(CARPETAS[0]))) {
				if (s.findAny().isEmpty()) {
					throw new IOException("no se encuentra el mundo en " + origen);
				}
			}
			Files.move(medias, destino);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	void guardar(Path archivo) {
		ByteBuffer b = ByteBuffer.allocate(4 + this.alturas.length * 3).putInt(this.viejo);
		b.asShortBuffer().put(this.alturas);
		b.position(4 + this.alturas.length * 2).put(this.casa);
		try {
			Path nuevo = archivo.resolveSibling(archivo.getFileName() + ".nuevo");
			Files.write(nuevo, b.array());
			Files.move(nuevo, archivo, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	static Ampliacion leer(Path archivo, Plano.Lado lado) {
		try {
			ByteBuffer b = ByteBuffer.wrap(Files.readAllBytes(archivo));
			Ampliacion a = new Ampliacion(lado, b.getInt());
			b.asShortBuffer().get(a.alturas);
			if (b.position(4 + a.alturas.length * 2).hasRemaining()) { // Los barrios de antes no lo apuntaban.
				b.get(a.casa);
			}
			a.alisar();
			return a;
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	// --- La obra ------------------------------------------------------------------------------------------

	private static int poner(ServerLevel nivel, BlockPos pos, BlockState b) {
		if (nivel.getBlockState(pos) == b) {
			return 0;
		}
		nivel.setBlock(pos, b, Obras.SIN_AVISOS);
		return 1;
	}

	/** Una columna del terreno nuevo. @return cuántos bloques ha cambiado */
	int columna(ServerLevel nivel, int x, int z) {
		Plano.Parcela p = Plano.parcelaEn(x, z);
		if (p != null && Parcelas.titulo(p.id()) != null) {
			return 0;
		}
		if (Plano.enCiudad(x, z)) {
			return rehacer(nivel, x, z);
		}
		return this.lado.lejos(z) >= this.viejo ? this.fundir(nivel, x, z, this.alturas[this.indice(x, z)]) : 0;
	}

	/** El muro que marca bajo tierra el límite de las parcelas nuevas. */
	int muro(ServerLevel nivel, int x, int z) {
		Plano.Parcela p = Ciudad.limite(x, z);
		if (p == null || !this.lado.tiene(p)) {
			return 0;
		}
		int n = 0;
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int y = nivel.getMinY() + 5; y < Boceto.yMin(); y++) {
			n += poner(nivel, pos.set(x, y, z), Ciudad.muro(y));
		}
		return n;
	}

	/** Dentro de la muralla: el dibujo tal cual, sin nada natural por encima y con suelo firme por debajo. */
	private static int rehacer(ServerLevel nivel, int x, int z) {
		int n = 0;
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int y = nivel.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1; y >= Boceto.yFin(); y--) {
			n += poner(nivel, pos.set(x, y, z), AIRE);
		}
		for (int y = Boceto.yFin() - 1; y >= Boceto.yMin(); y--) {
			n += poner(nivel, pos.set(x, y, z), Boceto.en(x, y, z));
		}
		for (int y = Boceto.yMin() - 1; y > nivel.getMinY() + 5 && !nivel.getBlockState(pos.set(x, y, z)).isSolid(); y--) {
			n += poner(nivel, pos, y >= 0 ? PIEDRA : PIZARRA);
		}
		return n;
	}

	/** Cuánto manda el terreno que había: 0 junto a la muralla, 1 donde acaba el dibujo. */
	private float natural(int x, int z) {
		float porX = (float) ((x < 0 ? -x - 1 : x) - Plano.MURALLA) / (this.radio - 1 - Plano.MURALLA);
		float porZ = (float) (this.lado.lejos(z) - this.lado.muralla()) / (this.llano - 1 - this.lado.muralla());
		return (float) Mth.smoothstep(Mth.clamp(Math.max(porX, porZ), 0.0F, 1.0F));
	}

	/** Si por encima del suelo queda el techo de un saliente. */
	private static boolean techado(ServerLevel nivel, int x, int z, int altura) {
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int y = nivel.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1; y > altura + HUECO; y--) {
			if (esTerreno(nivel.getBlockState(pos.set(x, y, z)))) {
				return true;
			}
		}
		return false;
	}

	/** A qué altura queda el suelo de fuera de la muralla en esa columna, que medía {@code altura}. */
	private int suelo(int x, int z, int altura) {
		float natural = this.natural(x, z);
		// Solo al final manda la altura exacta de cada columna; antes, la del conjunto.
		return Math.round(Mth.lerp(natural, Plano.SUELO, Mth.lerp(natural * natural * natural, this.suaves[this.indice(x, z)], altura)));
	}

	private int fundir(ServerLevel nivel, int x, int z, int altura) {
		float natural = this.natural(x, z);
		boolean casa = this.casa[this.indice(x, z)] != 0;
		int dibujo = Plano.SUELO; // Lo que va fuera de la muralla lo pone después Alrededores, ya sobre este terreno.
		int suelo = this.suelo(x, z, altura);
		if (Math.abs(suelo - altura) <= 1 && natural > 0.85F && !casa && !techado(nivel, x, z, altura)) {
			return 0; // Tan cerca del borde se queda como estaba, con sus árboles.
		}
		int n = 0;
		int mar = nivel.getSeaLevel();
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		BlockState cima = nivel.getBlockState(pos.set(x, altura, z));
		boolean sumergido = suelo + 1 < mar && nivel.getFluidState(pos.set(x, suelo + 1, z)).is(FluidTags.WATER);
		for (int y = Math.max(nivel.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1, suelo + Boceto.yFin() - dibujo); y > suelo; y--) {
			if (y < mar && nivel.getFluidState(pos.set(x, y, z)).is(FluidTags.WATER)) {
				continue;
			}
			n += poner(nivel, pos.set(x, y, z), AIRE);
		}
		n += poner(nivel, pos.set(x, suelo, z), sumergido ? TIERRA : natural < 0.6F || casa || !esTerreno(cima) || cima == TIERRA || cima.is(BlockTags.BASE_STONE_OVERWORLD) ? CESPED : cima);
		for (int y = suelo - 1; y >= Math.min(altura, suelo - 3); y--) {
			n += poner(nivel, pos.set(x, y, z), y >= suelo - 3 ? TIERRA : PIEDRA);
		}
		// Bajo un saliente, el suelo nuevo no puede quedar colgado.
		for (int y = Math.min(altura, suelo - 3) - 1; (natural < 0.95F || casa) && y > mar - 30 && !nivel.getBlockState(pos.set(x, y, z)).isSolid(); y--) {
			n += poner(nivel, pos, PIEDRA);
		}
		return n;
	}

	/** El clima del barrio es el del resto de la ciudad: el color del césped, la lluvia y los animales que salen. */
	void clima(ServerLevel nivel, ChunkAccess chunk) {
		Holder<Biome> ciudad = nivel.getBiome(new BlockPos(0, Plano.SUELO, 0));
		chunk.fillBiomesFromNoise((x, y, z) -> {
			int bx = (x << 2) + 2, bz = (z << 2) + 2;
			return this.lado.esNueva(bx, bz) && (Plano.enCiudad(bx, bz) || this.natural(bx, bz) < 0.5F) ? ciudad : chunk.getNoiseBiome(x, y, z);
		});
		chunk.markUnsaved();
		nivel.getChunkSource().chunkMap.resendBiomesForChunks(List.of(chunk));
	}

	// --- Animales y objetos que ya estaban ahí ------------------------------------------------------------

	void apuntar(ServerLevel nivel, ChunkPos chunk) {
		nivel.getChunkSource().addTicketWithRadius(TicketType.PORTAL, chunk, 2);
		this.seres.add(chunk);
	}

	/** Los animales salvajes se van; las mascotas y lo que es de alguien se quedan, pero encima del suelo. @return si ya no queda nada por mirar */
	boolean mudar(ServerLevel nivel) {
		for (int i = this.seres.size(); i > 0; i--) {
			ChunkPos c = this.seres.poll();
			if (!nivel.areEntitiesLoaded(c.pack())) {
				nivel.getChunkSource().addTicketWithRadius(TicketType.PORTAL, c, 2);
				this.seres.add(c);
				continue;
			}
			AABB zona = new AABB(c.getMinBlockX(), nivel.getMinY(), c.getMinBlockZ(), c.getMaxBlockX() + 1, nivel.getMaxY() + 1, c.getMaxBlockZ() + 1);
			for (Entity e : nivel.getEntitiesOfClass(Entity.class, zona, e -> !(e instanceof ServerPlayer) && this.lado.esNueva(e.getBlockX(), e.getBlockZ()))) {
				if (e instanceof Mob m && !m.hasCustomName() && !m.isLeashed() && !m.isPersistenceRequired() && !(m instanceof OwnableEntity o && o.getOwnerReference() != null)) {
					if (Plano.enCiudad(e.getBlockX(), e.getBlockZ())) {
						e.discard();
					}
				} else if (!nivel.noCollision(e)) {
					e.setPos(e.getX(), nivel.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, e.getBlockX(), e.getBlockZ()), e.getZ());
				}
			}
		}
		return this.seres.isEmpty();
	}
}
