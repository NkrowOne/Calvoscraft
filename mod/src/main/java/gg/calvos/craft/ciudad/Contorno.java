package gg.calvos.craft.ciudad;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import gg.calvos.craft.Archivos;
import gg.calvos.craft.CalvosCraft;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.IntPredicate;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * Arregla el campo que rodea la muralla en los mundos que ya existían y planta lo que se ve al salir ({@link Alrededores}). Al crearlos, el generador dejó allí agua colgada en el aire,
 * trozos de roca flotando y claros de piedra; y las ampliaciones, laderas de tierra y salientes cortados a cuchillo.
 *
 * Se hace una sola vez, con la ciudad ya al día: primero se lee todo, después se decide en otro hilo y al final se cambia poco a poco.
 * Lo decidido se guarda antes de empezar: si el servidor se reinicia a mitad, se sigue con eso en vez de volver a decidir sobre un campo a medias.
 * Donde alguien haya construido no se toca nada. En un mundo nuevo solo se planta más allá del dibujo.
 */
final class Contorno {
	/** Hasta dónde se cambia el suelo desde la muralla: es la franja en la que los jugadores no pueden construir. */
	static final int FRANJA = 64;
	/** Hasta donde el generador mezcló la explanada con el terreno natural se arreglan también los lagos, los trozos sueltos y los claros de piedra. */
	private static final int VISTA = Plano.MEZCLA - Plano.MURALLA + 8;
	static final int BAJO = 56;
	static final int ALTO = 128;
	/** Bloques que se dejan en paz alrededor de lo que haya construido alguien. */
	private static final int AJENO = 6;
	/** Fuera de la franja, donde sí se puede construir, bastantes más. */
	private static final int AJENO_FUERA = 24;
	/** De lo que están hechas las minas abandonadas: junto a eso basta con no tocar el bloque de al lado. */
	private static final Set<Block> DE_MINA = Set.of(
		Blocks.OAK_PLANKS, Blocks.OAK_FENCE, Blocks.DARK_OAK_PLANKS, Blocks.DARK_OAK_FENCE, Blocks.RAIL, Blocks.IRON_CHAIN, Blocks.TORCH, Blocks.WALL_TORCH
	);
	/** Medio ancho de los caminos que salían por las cuatro puertas de siempre. */
	private static final int CAMINO = 7;
	/** Hasta aquí llega lo que tenían esos caminos; más arriba solo hay roca suelta. */
	private static final int ALTO_CAMINO = 20;
	/** Con más bloques fuera de sitio ya no son los restos de una ruina. */
	private static final int RESTOS = 40;
	/** Con menos bloques de agua al aire es un manantial. */
	private static final int MANANTIAL = 8;
	/** Aire que tiene que haber debajo de una roca para que sea un saliente. */
	private static final int SALIENTE = 4;
	/** Lo que se rehace alrededor de un lago vaciado. */
	private static final int ORILLA = 5;

	/** Qué hay en cada bloque. */
	static final byte AIRE = 0, PLANTA = 1, TRONCO = 2, HOJAS = 3, AGUA = 4, CORRIENTE = 5, TERRENO = 6, ROCA = 7, HIERBA = 8, AJENA = 9, CIUDAD = 10;
	/** Qué va a haber. */
	static final byte IGUAL = 0, NADA = 1, CESPED = 2, TIERRA = 3, PIEDRA = 4, ANDESITA = 5, TOBA = 6, MUSGO = 7, MATA = 8;
	private static final BlockState[] NUEVOS = {
		null, Blocks.AIR.defaultBlockState(), Blocks.GRASS_BLOCK.defaultBlockState(), Blocks.DIRT.defaultBlockState(), Blocks.STONE.defaultBlockState(),
		Blocks.ANDESITE.defaultBlockState(), Blocks.TUFF.defaultBlockState(), Blocks.MOSS_BLOCK.defaultBlockState(),
		Blocks.SHORT_GRASS.defaultBlockState()
	};
	static final int[][] SEIS = {{1, 0, 0}, {-1, 0, 0}, {0, 0, 1}, {0, 0, -1}, {0, 1, 0}, {0, -1, 0}};

	private static final Deque<ChunkPos> SIN_LEER = new ArrayDeque<>();
	private static final Deque<ChunkPos> SIN_CAMBIAR = new ArrayDeque<>();
	private static Contorno obra;
	private static CompletableFuture<Void> decidiendo;
	/**
	 * Al acabar se vuelve a pasar por los lagos vaciados hasta que no quede nada: el agua de lo que aún no se ha tocado entra mientras tanto
	 * en lo de al lado.
	 */
	private static int repasos;
	private static final int BASTANTES = 12;
	private static int antesDelRepaso;
	private static int cambiados;

	final int x0, z0, ancho, largo;
	/** Por chunk: null donde no se lee nada. */
	private final byte[][] hay, habra;
	/** Lo que se planta o se construye, por chunk y con el bloque exacto. Manda sobre lo demás. */
	private final Int2ObjectMap<BlockState>[] obras;
	private final boolean mundoNuevo;
	final boolean[] ajeno;
	/** Las columnas nevadas. */
	final boolean[] nevado;
	/** Los caminos que salían por las cuatro puertas de siempre y, después, todo lo que ya tiene su propio suelo. */
	final boolean[] camino;
	/** Donde había un lago colgado, con sus orillas. */
	private final boolean[] hoyo;
	private final Map<BlockState, Byte> clases = new IdentityHashMap<>();
	/** Lo que se respeta, para el registro: un bloque de cada zona. */
	private final List<String> respetado = new ArrayList<>();
	/** Donde había agua que se ha quitado, y las zonas de al lado. */
	private final Set<ChunkPos> mojadas = new HashSet<>();
	/** Las casas de las aldeas del mundo. */
	private final Set<BoundingBox> casas = new HashSet<>();
	private int lagos, trozos;

	@SuppressWarnings("unchecked")
	private Contorno(boolean mundoNuevo) {
		this.mundoNuevo = mundoNuevo;
		int lejos = Plano.MURALLA + VISTA >> 4;
		this.x0 = -lejos - 1 << 4;
		this.ancho = 2 * (lejos + 1) << 4;
		this.z0 = -(Plano.Lado.NORTE.muralla() + VISTA >> 4) - 1 << 4;
		this.largo = ((Plano.Lado.SUR.muralla() + VISTA >> 4) + 1 << 4) - this.z0;
		this.hay = new byte[(this.ancho >> 4) * (this.largo >> 4)][];
		this.habra = new byte[this.hay.length][];
		this.obras = new Int2ObjectMap[this.hay.length];
		this.ajeno = new boolean[this.ancho * this.largo];
		this.nevado = new boolean[this.ancho * this.largo];
		this.camino = new boolean[this.ajeno.length];
		this.hoyo = new boolean[this.ajeno.length];
	}

	// --- Cuándo -------------------------------------------------------------------------------------------

	private static Path marca(ServerLevel nivel) {
		return Obras.carpeta(nivel.getServer()).resolve("contorno.txt");
	}

	static void preparar(ServerLevel nivel, boolean mundoNuevo) {
		SIN_LEER.clear();
		SIN_CAMBIAR.clear();
		obra = null;
		decidiendo = null;
		repasos = 0;
		cambiados = 0;
		if (Files.exists(marca(nivel))) {
			return;
		}
		if (Files.exists(plan(nivel))) {
			try {
				obra = recuperar(plan(nivel));
				decidiendo = CompletableFuture.completedFuture(null);
				CalvosCraft.LOG.info("El campo de alrededor de la ciudad se había quedado a medias: se sigue donde estaba");
				return;
			} catch (IOException | RuntimeException e) {
				CalvosCraft.LOG.warn("No se puede seguir con el campo de alrededor donde estaba; se empieza de nuevo", e);
			}
		}
		obra = new Contorno(mundoNuevo);
		SIN_LEER.addAll(obra.zonas());
	}

	/** Lo decidido, mientras no esté todo puesto. */
	private static Path plan(ServerLevel nivel) {
		return Obras.carpeta(nivel.getServer()).resolve("contorno-plan.bin");
	}

	private void apuntar(Path archivo) {
		ByteArrayOutputStream memoria = new ByteArrayOutputStream();
		try (DataOutputStream d = new DataOutputStream(new GZIPOutputStream(memoria, 1 << 16))) {
			d.writeInt(Arrays.hashCode(Boceto.archivo()));
			d.writeBoolean(this.mundoNuevo);
			d.writeInt(this.lagos);
			d.writeInt(this.trozos);
			d.writeInt(this.hay.length);
			Set<ChunkPos> hacen = new HashSet<>(this.mojadas);
			hacen.addAll(this.conCambios());
			d.writeInt(hacen.size());
			for (ChunkPos c : hacen) {
				int i = this.zona(c.getMinBlockX(), c.getMinBlockZ());
				d.writeInt(c.x());
				d.writeInt(c.z());
				d.writeBoolean(this.mojadas.contains(c));
				d.writeBoolean(this.hay[i] != null);
				if (this.hay[i] != null) {
					d.write(this.hay[i]);
				}
				d.writeBoolean(this.habra[i] != null);
				if (this.habra[i] != null) {
					d.write(this.habra[i]);
				}
				d.writeInt(this.obras[i] == null ? 0 : this.obras[i].size());
				if (this.obras[i] != null) {
					for (Int2ObjectMap.Entry<BlockState> e : this.obras[i].int2ObjectEntrySet()) {
						d.writeInt(e.getIntKey());
						d.writeUTF(BlockStateParser.serialize(e.getValue()));
					}
				}
			}
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		try {
			Archivos.escribir(archivo, memoria.toByteArray());
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private static Contorno recuperar(Path archivo) throws IOException {
		try (DataInputStream d = new DataInputStream(new BufferedInputStream(new GZIPInputStream(Files.newInputStream(archivo), 1 << 16)))) {
			if (d.readInt() != Arrays.hashCode(Boceto.archivo())) {
				throw new IOException("se decidió con otro dibujo de la ciudad");
			}
			Contorno c = new Contorno(d.readBoolean());
			c.lagos = d.readInt();
			c.trozos = d.readInt();
			if (d.readInt() != c.hay.length) {
				throw new IOException("se decidió con otras medidas");
			}
			Map<String, BlockState> bloques = new HashMap<>();
			for (int n = d.readInt(); n > 0; n--) {
				ChunkPos zona = new ChunkPos(d.readInt(), d.readInt());
				int i = c.zona(zona.getMinBlockX(), zona.getMinBlockZ());
				if (d.readBoolean()) {
					c.mojadas.add(zona);
				}
				c.hay[i] = d.readBoolean() ? d.readNBytes(256 * ALTO) : null;
				c.habra[i] = d.readBoolean() ? d.readNBytes(256 * ALTO) : null;
				for (int k = d.readInt(); k > 0; k--) {
					if (c.obras[i] == null) {
						c.obras[i] = new Int2ObjectOpenHashMap<>();
					}
					int sitio = d.readInt();
					String bloque = d.readUTF();
					BlockState b = bloques.get(bloque);
					if (b == null) {
						b = BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK, bloque, false).blockState();
						bloques.put(bloque, b);
					}
					c.obras[i].put(sitio, b);
				}
			}
			return c;
		} catch (CommandSyntaxException e) {
			throw new IOException(e);
		}
	}

	private static void acabar(ServerLevel nivel) {
		obra = null;
		try {
			Archivos.escribir(marca(nivel), "1".getBytes());
			Files.deleteIfExists(plan(nivel));
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	static boolean enMarcha() {
		return obra != null;
	}

	/** Solo con la ciudad al día. */
	static void tick(ServerLevel nivel, long fin) {
		if (obra == null) {
			return;
		}
		if (!SIN_LEER.isEmpty()) {
			Obras.pedir(nivel, SIN_LEER, 0);
			while (!SIN_LEER.isEmpty() && System.nanoTime() < fin && Obras.cargado(nivel, SIN_LEER.peek(), 0)) {
				obra.leer(nivel, SIN_LEER.poll());
			}
			return;
		}
		if (decidiendo == null) {
			if (!obra.respetado.isEmpty()) {
				CalvosCraft.LOG.info("Alrededor de la ciudad no se toca nada junto a: {}", String.join(", ", obra.respetado));
			}
			Path plan = plan(nivel);
			Contorno esta = obra;
			decidiendo = CompletableFuture.runAsync(() -> {
				esta.decidir();
				esta.apuntar(plan);
			});
			return;
		}
		if (!decidiendo.isDone()) {
			return;
		}
		if (decidiendo.isCompletedExceptionally()) {
			CalvosCraft.LOG.error("No se ha podido arreglar el campo de alrededor de la ciudad; se queda como estaba", decidiendo.exceptionNow());
			obra = null;
			return;
		}
		if (SIN_CAMBIAR.isEmpty()) {
			SIN_CAMBIAR.addAll(repasos == 0 ? obra.conCambios() : obra.mojadas);
			antesDelRepaso = cambiados;
		}
		Obras.pedir(nivel, SIN_CAMBIAR, 1);
		while (!SIN_CAMBIAR.isEmpty() && System.nanoTime() < fin && Obras.cargado(nivel, SIN_CAMBIAR.peek(), 1)) {
			obra.cambiar(nivel, SIN_CAMBIAR.poll());
		}
		if (SIN_CAMBIAR.isEmpty() && !obra.mojadas.isEmpty() && (repasos == 0 || cambiados > antesDelRepaso) && repasos < BASTANTES) {
			repasos++;
		} else if (SIN_CAMBIAR.isEmpty()) {
			CalvosCraft.LOG.info("Campo de alrededor de la ciudad, arreglado y plantado: {} lagos colgados, {} trozos flotando y {} bloques cambiados", obra.lagos, obra.trozos, cambiados);
			acabar(nivel);
		}
	}

	private List<ChunkPos> zonas() {
		List<ChunkPos> l = new ArrayList<>();
		for (int x = this.x0; x < this.x0 + this.ancho; x += 16) {
			for (int z = this.z0; z < this.z0 + this.largo; z += 16) {
				int cerca = Math.min(Math.min(Plano.radio(x, z), Plano.radio(x + 15, z)), Math.min(Plano.radio(x, z + 15), Plano.radio(x + 15, z + 15)));
				int lejos = Math.max(Math.max(Plano.radio(x, z), Plano.radio(x + 15, z)), Math.max(Plano.radio(x, z + 15), Plano.radio(x + 15, z + 15)));
				if (this.mundoNuevo ? lejos >= Plano.LLANO - 8 && cerca <= Plano.MURALLA + FRANJA + 8 : lejos >= Plano.MURALLA) {
					l.add(new ChunkPos(x >> 4, z >> 4));
				}
			}
		}
		return l;
	}

	private List<ChunkPos> conCambios() {
		List<ChunkPos> l = new ArrayList<>();
		for (ChunkPos c : this.zonas()) {
			int i = this.zona(c.getMinBlockX(), c.getMinBlockZ());
			if (this.habra[i] != null || this.obras[i] != null) {
				l.add(c);
			}
		}
		return l;
	}

	// --- Leer y cambiar ------------------------------------------------------------------------------------

	private int zona(int x, int z) {
		return (x - this.x0 >> 4) * (this.largo >> 4) + (z - this.z0 >> 4);
	}

	boolean dentro(int x, int z) {
		return x >= this.x0 && x < this.x0 + this.ancho && z >= this.z0 && z < this.z0 + this.largo;
	}

	int columna(int x, int z) {
		return (x - this.x0) * this.largo + z - this.z0;
	}

	private static int sitio(int x, int y, int z) {
		return ((x & 15) << 4 | z & 15) * ALTO + y - BAJO;
	}

	/** Por debajo de lo que se lee todo cuenta como roca, y por encima, como aire. */
	private byte en(int x, int y, int z) {
		if (y < BAJO || y >= BAJO + ALTO) {
			return y < BAJO ? ROCA : AIRE;
		}
		byte[] b = this.dentro(x, z) ? this.hay[this.zona(x, z)] : null;
		return b == null ? CIUDAD : b[sitio(x, y, z)];
	}

	/** Lo que hay contando ya con lo que se va a cambiar. */
	byte queda(int x, int y, int z) {
		byte b = this.en(x, y, z);
		Int2ObjectMap<BlockState> o = b == CIUDAD ? null : this.obras[this.zona(x, z)];
		BlockState puesto = o == null ? null : o.get(sitio(x, y, z));
		if (puesto != null) {
			return this.clase(puesto);
		}
		byte[] n = b == CIUDAD ? null : this.habra[this.zona(x, z)];
		return n == null ? b : switch (n[sitio(x, y, z)]) {
			case IGUAL -> b;
			case NADA -> AIRE;
			case CESPED -> HIERBA;
			case TIERRA, MUSGO -> TERRENO;
			case MATA -> PLANTA;
			default -> ROCA;
		};
	}

	void poner(int x, int y, int z, BlockState b) {
		if (y < BAJO || y >= BAJO + ALTO) {
			return;
		}
		int i = this.zona(x, z);
		if (this.obras[i] == null) {
			this.obras[i] = new Int2ObjectOpenHashMap<>();
		}
		this.obras[i].put(sitio(x, y, z), b);
	}

	/** Lo mismo, si ahí no se ha puesto ya otra cosa. */
	void ponerSiLibre(int x, int y, int z, BlockState b) {
		Int2ObjectMap<BlockState> o = this.obras[this.zona(x, z)];
		if (o == null || !o.containsKey(sitio(x, y, z))) {
			this.poner(x, y, z, b);
		}
	}

	void poner(int x, int y, int z, byte b) {
		if (y < BAJO || y >= BAJO + ALTO) {
			return;
		}
		int i = this.zona(x, z);
		if (this.habra[i] == null) {
			this.habra[i] = new byte[256 * ALTO];
		}
		this.habra[i][sitio(x, y, z)] = b;
	}

	private byte clase(BlockState b) {
		return this.clases.computeIfAbsent(b, e -> {
			if (e.isAir()) {
				return AIRE;
			}
			if (Ampliacion.dePersona(e) && !Ampliacion.natural(e.getBlock())) {
				return AJENA;
			}
			if (e.is(BlockTags.LOGS)) {
				return TRONCO;
			}
			if (e.is(BlockTags.LEAVES)) {
				return HOJAS;
			}
			if (Ampliacion.esTerreno(e)) {
				return e.is(Blocks.GRASS_BLOCK) ? HIERBA : e.is(BlockTags.BASE_STONE_OVERWORLD) || e.is(Blocks.GRAVEL) ? ROCA : TERRENO;
			}
			if (e.getFluidState().is(FluidTags.WATER)) {
				return e.getFluidState().isSource() ? AGUA : CORRIENTE;
			}
			return PLANTA;
		});
	}

	private void leer(ServerLevel nivel, ChunkPos c) {
		ChunkAccess chunk = nivel.getChunk(c.x(), c.z());
		byte[] b = new byte[256 * ALTO];
		Casas.apuntar(nivel, chunk, this.casas);
		List<BoundingBox> ruinas = null;
		List<BlockPos> ajenos = new ArrayList<>();
		for (int k = 0; k < 256; k++) {
			int x = c.getMinBlockX() + (k >> 4), z = c.getMinBlockZ() + (k & 15);
			this.camino[this.columna(x, z)] = !this.mundoNuevo && !Plano.enCiudad(x, z) && Plano.radio(x, z) < Plano.LLANO + 8 && Math.min(Math.abs(x), Math.abs(z)) <= CAMINO;
		}
		for (int y = BAJO; y < BAJO + ALTO; y += 16 - (y & 15)) {
			LevelChunkSection s = chunk.getSection(chunk.getSectionIndex(y));
			if (s.hasOnlyAir()) {
				continue;
			}
			for (int yy = y; yy < Math.min(BAJO + ALTO, (y | 15) + 1); yy++) {
				for (int k = 0; k < 256; k++) {
					BlockState estado = s.getBlockState(k >> 4, yy & 15, k & 15);
					byte v = this.clase(estado);
					b[k * ALTO + yy - BAJO] = v;
					int x = c.getMinBlockX() + (k >> 4), z = c.getMinBlockZ() + (k & 15);
					this.nevado[this.columna(x, z)] |= estado.is(BlockTags.SNOW);
					if (v == AJENA && !Plano.enCiudad(x, z) && Tumbas.es(estado)) {
						this.respetar(x, z, AJENO); // Guarda las cosas de un jugador: se respeta siempre, también junto a una mina o ante una puerta.
					} else if (v == AJENA && !Plano.enCiudad(x, z) && !this.camino[this.columna(x, z)]) {
						ruinas = ruinas == null ? Ampliacion.ruinas(nivel, chunk) : ruinas;
						BlockPos p = new BlockPos(x, yy, z);
						if (ruinas.stream().anyMatch(e -> e.isInside(p)) || chunk.getBlockEntity(p) instanceof RandomizableContainer cofre && cofre.getLootTable() != null) {
							continue; // De una mina, una aldea o una mazmorra: es del juego.
						}
						ajenos.add(p);
					}
				}
			}
		}
		for (int k = 0; k < 256; k++) {
			if (Plano.enCiudad(c.getMinBlockX() + (k >> 4), c.getMinBlockZ() + (k & 15))) {
				Arrays.fill(b, k * ALTO, (k + 1) * ALTO, CIUDAD);
			}
		}
		// Unos pocos bloques junto a una mina o una aldea también son suyos: algunos postes se salen de su caja.
		if (!ajenos.isEmpty() && (ruinas.isEmpty() || ajenos.size() > RESTOS)) {
			ajenos.forEach(p -> this.respetar(p.getX(), p.getZ(), DE_MINA.contains(nivel.getBlockState(p).getBlock()) ? 1 : Plano.radio(p.getX(), p.getZ()) < Plano.MURALLA + FRANJA ? AJENO : AJENO_FUERA));
			BlockPos p = ajenos.getFirst();
			this.respetado.add(p.getX() + " " + p.getY() + " " + p.getZ() + " (" + ajenos.size() + ", " + nivel.getBlockState(p).getBlock().getName().getString() + ")");
		}
		int i = this.zona(c.getMinBlockX(), c.getMinBlockZ());
		this.hay[i] = b;
	}

	private void respetar(int x, int z, int lejos) {
		for (int dx = -lejos; dx <= lejos; dx++) {
			for (int dz = -lejos; dz <= lejos; dz++) {
				if (this.dentro(x + dx, z + dz)) {
					this.ajeno[this.columna(x + dx, z + dz)] = true;
				}
			}
		}
	}

	private void cambiar(ServerLevel nivel, ChunkPos c) {
		int i = this.zona(c.getMinBlockX(), c.getMinBlockZ());
		Int2ObjectMap<BlockState> puestos = this.obras[i];
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int k = 0; k < 256; k++) {
			// De arriba abajo: así no cae la arena ni queda nada en el aire entre medias.
			for (int y = ALTO - 1; y >= 0; y--) {
				byte v = this.habra[i] == null ? IGUAL : this.habra[i][k * ALTO + y], habia = this.hay[i][k * ALTO + y];
				BlockState puesto = puestos == null ? null : puestos.get(k * ALTO + y);
				if (puesto != null) {
					pos.set(c.getMinBlockX() + (k >> 4), BAJO + y, c.getMinBlockZ() + (k & 15));
					BlockState b = nivel.getBlockState(pos);
					byte ahora = this.clase(b);
					if (b != puesto && (ahora == habia || blando(ahora) && (blando(habia) || repasos > 0))) {
						nivel.setBlock(pos, puesto, Obras.SIN_AVISOS);
						cambiados++;
					}
					continue;
				}
				if (v == IGUAL && !(repasos > 0 && (habia == AIRE || habia == PLANTA))) {
					continue;
				}
				pos.set(c.getMinBlockX() + (k >> 4), BAJO + y, c.getMinBlockZ() + (k & 15));
				BlockState b = nivel.getBlockState(pos), nuevo = NUEVOS[v == IGUAL ? NADA : v];
				byte ahora = this.clase(b);
				if (v == IGUAL ? agua(ahora) : b != nuevo && (ahora == habia || blando(ahora) && (blando(habia) || repasos > 0))) {
					nivel.setBlock(pos, nuevo, Obras.SIN_AVISOS);
					cambiados++;
				}
			}
		}
	}

	private static boolean blando(byte b) {
		return b == AIRE || b == PLANTA || agua(b);
	}

	// --- Decidir --------------------------------------------------------------------------------------------

	private void decidir() {
		Alrededores fuera = new Alrededores(this);
		if (this.mundoNuevo) {
			fuera.seguir();
			return;
		}
		this.despejar();
		this.secar();
		this.allanar();
		this.soltar();
		this.morder();
		this.soltar();
		this.secar();
		fuera.limpiar();
		fuera.allanar();
		this.vestir();
		this.podar();
		fuera.dibujar();
		fuera.seguir();
	}

	/** Las casas que pisa el dibujo desaparecen enteras; junto a las demás no se toca nada. */
	private void despejar() {
		Set<BoundingBox> pisadas = new HashSet<>();
		for (BoundingBox c : this.casas) {
			if (Casas.pisada(c)) {
				pisadas.add(c);
				continue;
			}
			for (int x = c.minX(); x <= c.maxX(); x++) {
				for (int z = c.minZ(); z <= c.maxZ(); z++) {
					this.respetar(x, z, Casas.ALERO);
				}
			}
		}
		Casas.suelos(pisadas, this.casas, this::suelo, (casa, x, z, suelo) -> {
			if (!this.libre(x, z)) {
				return;
			}
			boolean alero = x < casa.minX() || x > casa.maxX() || z < casa.minZ() || z > casa.maxZ();
			for (int y = Math.min(casa.maxY() + 1, BAJO + ALTO - 1); y > suelo && y >= BAJO; y--) {
				byte b = this.queda(x, y, z);
				if (b != AIRE && !agua(b) && (!alero || b == AJENA)) {
					this.poner(x, y, z, NADA);
				}
			}
			if (alero) {
				return;
			}
			this.poner(x, suelo, z, CESPED);
			for (int y = suelo - 1; y >= BAJO && (y >= suelo - 2 || !firme(this.queda(x, y, z)) || this.queda(x, y, z) == AJENA); y--) {
				this.poner(x, y, z, TIERRA);
			}
		});
	}

	private static boolean firme(byte b) {
		return b == TERRENO || b == ROCA || b == HIERBA || b == AJENA;
	}

	static boolean agua(byte b) {
		return b == AGUA || b == CORRIENTE;
	}

	/** Una pila de bloques; cada uno son tres números. */
	static final class Pila {
		int[] v = new int[3 * 4096];
		int n;

		void meter(int x, int y, int z) {
			if (this.n + 3 > this.v.length) {
				this.v = Arrays.copyOf(this.v, 2 * this.v.length);
			}
			this.v[this.n++] = x;
			this.v[this.n++] = y;
			this.v[this.n++] = z;
		}
	}

	/** Bloques ya vistos. */
	final class Vistos {
		private final long[][] v = new long[Contorno.this.hay.length][];

		/** @return si es la primera vez que se ve */
		boolean ver(int x, int y, int z) {
			int i = Contorno.this.zona(x, z), k = sitio(x, y, z);
			if (this.v[i] == null) {
				this.v[i] = new long[256 * ALTO >> 6];
			}
			long bit = 1L << (k & 63);
			boolean nuevo = (this.v[i][k >> 6] & bit) == 0;
			this.v[i][k >> 6] |= bit;
			return nuevo;
		}
	}

	@FunctionalInterface
	interface Bloque {
		void ver(int x, int y, int z, byte b);
	}

	void recorrer(Bloque f) {
		for (int x = this.x0; x < this.x0 + this.ancho; x++) {
			for (int z = this.z0; z < this.z0 + this.largo; z++) {
				byte[] b = this.hay[this.zona(x, z)];
				if (b != null) {
					int k = sitio(x, BAJO, z);
					for (int y = 0; y < ALTO; y++) {
						if (b[k + y] != AIRE && b[k + y] != CIUDAD) {
							f.ver(x, BAJO + y, z, b[k + y]);
						}
					}
				}
			}
		}
	}

	private boolean borde(int x, int z) {
		return x == this.x0 || z == this.z0 || x == this.x0 + this.ancho - 1 || z == this.z0 + this.largo - 1;
	}

	/** Todos los bloques de esa clase unidos a los que ya hay en la pila. */
	void extender(Pila p, Vistos vistos, IntPredicate vale, boolean esquinas, int suelo) {
		for (int i = 0; i < p.n; i += 3) {
			int x = p.v[i], y = p.v[i + 1], z = p.v[i + 2];
			if (esquinas) {
				for (int k = 0; k < 27; k++) {
					this.probar(p, vistos, vale, x + k / 9 - 1, y + k / 3 % 3 - 1, z + k % 3 - 1, suelo);
				}
			} else {
				for (int[] d : SEIS) {
					this.probar(p, vistos, vale, x + d[0], y + d[1], z + d[2], suelo);
				}
			}
		}
	}

	void probar(Pila p, Vistos vistos, IntPredicate vale, int x, int y, int z, int suelo) {
		if (y >= suelo && y < BAJO + ALTO && vale.test(this.queda(x, y, z)) && vistos.ver(x, y, z)) {
			p.meter(x, y, z);
		}
	}

	/** Vacía los lagos que tienen agua quieta con aire al lado, y el agua que caía de una roca que ya no está. El mar no, que llega hasta la cota 62. */
	private void secar() {
		Vistos vistos = new Vistos();
		this.recorrer((x, y, z, b) -> {
			if (y < 63 || !agua(this.queda(x, y, z)) || !vistos.ver(x, y, z)) {
				return;
			}
			Pila p = new Pila();
			p.meter(x, y, z);
			this.extender(p, vistos, v -> agua((byte) v), false, 63);
			int abierto = 0;
			boolean deOtro = false, sinRoca = false, brota = false;
			for (int i = 0; i < p.n; i += 3) {
				int ax = p.v[i], ay = p.v[i + 1], az = p.v[i + 2];
				deOtro |= this.borde(ax, az) || this.ajeno[this.columna(ax, az)];
				brota |= this.en(ax, ay, az) == AGUA;
				for (int[] d : SEIS) {
					sinRoca |= firme(this.en(ax + d[0], ay + d[1], az + d[2])) && this.queda(ax + d[0], ay + d[1], az + d[2]) == AIRE;
				}
				for (int k = 0; k < 4 && this.en(ax, ay, az) == AGUA; k++) {
					int bx = ax + SEIS[k][0], bz = az + SEIS[k][2];
					byte l = this.en(bx, ay, bz), debajo = this.en(bx, ay - 1, bz);
					// Si el juego ya la ha movido, por el lado abierto cae una cortina de agua.
					if (l == AIRE || l == PLANTA || l == CORRIENTE && (debajo == CORRIENTE || debajo == AIRE) || l == CIUDAD && ay > Plano.SUELO + 2) {
						abierto++;
						break;
					}
				}
			}
			if ((abierto >= MANANTIAL || sinRoca || !brota) && !deOtro) {
				this.quitar(p);
				this.lagos += abierto >= MANANTIAL ? 1 : 0;
				for (int i = 0; i < p.n; i += 3) {
					for (int k = 0; k < 9; k++) {
						int cx = (p.v[i] >> 4) + k / 3 - 1, cz = (p.v[i + 2] >> 4) + k % 3 - 1;
						if (this.dentro(cx << 4, cz << 4) && this.hay[this.zona(cx << 4, cz << 4)] != null) {
							this.mojadas.add(new ChunkPos(cx, cz));
						}
					}
				}
				for (int i = 0; i < p.n && abierto >= MANANTIAL; i += 3) {
					for (int k = 0; k < (2 * ORILLA + 1) * (2 * ORILLA + 1); k++) {
						int dx = k / (2 * ORILLA + 1) - ORILLA, dz = k % (2 * ORILLA + 1) - ORILLA;
						if (dx * dx + dz * dz <= ORILLA * ORILLA && this.cambiable(p.v[i] + dx, p.v[i + 2] + dz)) {
							this.hoyo[this.columna(p.v[i] + dx, p.v[i + 2] + dz)] = true;
						}
					}
				}
			}
		});
	}

	/** Donde había un lago colgado, el suelo sigue el de alrededor: ni el hoyo ni las rocas que lo sujetaban. */
	private void allanar() {
		float[] h = new float[this.hoyo.length];
		Pila p = new Pila();
		for (int x = this.x0 + 1; x < this.x0 + this.ancho - 1; x++) {
			for (int z = this.z0 + 1; z < this.z0 + this.largo - 1; z++) {
				boolean hoyo = this.hoyo[this.columna(x, z)];
				if (hoyo) {
					p.meter(x, 0, z);
				}
				if (hoyo || this.hoyo[this.columna(x + 1, z)] || this.hoyo[this.columna(x - 1, z)] || this.hoyo[this.columna(x, z + 1)] || this.hoyo[this.columna(x, z - 1)]) {
					h[this.columna(x, z)] = Math.max(this.suelo(x, z), Plano.SUELO);
				}
			}
		}
		for (int vuelta = 0; vuelta < 600; vuelta++) {
			for (int i = 0; i < p.n; i += 3) {
				int c = this.columna(p.v[i], p.v[i + 2]);
				h[c] = (h[c - 1] + h[c + 1] + h[c - this.largo] + h[c + this.largo]) / 4;
			}
		}
		for (int i = 0; i < p.n; i += 3) {
			int x = p.v[i], z = p.v[i + 2], y = Math.round(h[this.columna(x, z)]);
			this.rehacer(x, y, z);
		}
	}

	/** Deja el suelo de esa columna en y, con hierba encima y sin nada por arriba ni huecos por debajo. */
	void rehacer(int x, int y, int z) {
		for (int yy = BAJO + ALTO - 1; yy > y; yy--) {
			if (this.queda(x, yy, z) != AIRE) {
				this.poner(x, yy, z, NADA);
			}
		}
		this.poner(x, y, z, CESPED);
		for (int yy = y - 1; yy > BAJO && (yy >= y - 3 || !firme(this.queda(x, yy, z))); yy--) {
			this.poner(x, yy, z, yy >= y - 3 ? TIERRA : PIEDRA);
		}
	}

	void quitar(Pila p) {
		for (int i = 0; i < p.n; i += 3) {
			this.poner(p.v[i], p.v[i + 1], p.v[i + 2], NADA);
		}
	}

	/** Quita la roca y la tierra que no se apoyan en nada. */
	private void soltar() {
		Vistos vistos = new Vistos();
		Pila firmes = new Pila();
		this.recorrer((x, y, z, b) -> {
			boolean camino = this.camino[this.columna(x, z)];
			if (firme(b) && (y == BAJO || y == BAJO + ALTO - 1 || this.borde(x, z) || b == AJENA && !camino || camino && y < Plano.SUELO + ALTO_CAMINO) && this.queda(x, y, z) == b && vistos.ver(x, y, z)) {
				firmes.meter(x, y, z);
			}
		});
		this.extender(firmes, vistos, b -> firme((byte) b), false, BAJO);
		this.recorrer((x, y, z, b) -> {
			if (!firme(b) || this.queda(x, y, z) != b || !vistos.ver(x, y, z)) {
				return;
			}
			Pila p = new Pila();
			p.meter(x, y, z);
			this.extender(p, vistos, v -> firme((byte) v), false, BAJO);
			int puestos = 0;
			for (int i = 0; i < p.n; i += 3) {
				if (this.ajeno[this.columna(p.v[i], p.v[i + 2])]) {
					return;
				}
				puestos += this.en(p.v[i], p.v[i + 1], p.v[i + 2]) == AJENA ? 1 : 0;
			}
			if (puestos * 60 > p.n) {
				return; // Más que roca suelta, es algo que ha puesto alguien.
			}
			this.quitar(p);
			this.trozos++;
		});
	}

	/** Donde acaba lo que rehízo una ampliación, los salientes están cortados en línea recta: se les da un borde irregular. */
	private void morder() {
		for (int x = this.x0; x < this.x0 + this.ancho; x++) {
			int lejos = (x < 0 ? -x - 1 : x) - Plano.LLANO;
			if (lejos < 0 || lejos > 14) {
				continue;
			}
			for (int z = this.z0; z < this.z0 + this.largo; z++) {
				if (z >= -Plano.LLANO && z < Plano.LLANO || !this.tocable(x, z)) {
					continue;
				}
				// Solo lo que asoma por encima de lo rehecho.
				int rehecho = this.suelo(x < 0 ? -Plano.LLANO : Plano.LLANO - 1, z);
				if (rehecho == 0) {
					continue;
				}
				int hueco = 0;
				boolean colgado = false;
				for (int y = BAJO; y < BAJO + ALTO; y++) {
					byte b = this.queda(x, y, z);
					if (!firme(b)) {
						hueco++;
						colgado |= hueco >= SALIENTE && y > Plano.SUELO - 4;
					} else {
						hueco = 0;
						if (colgado && y > rehecho + SALIENTE && lejos < 1 + 13 * ruido(x, y, z, 7.0F, 3)) {
							this.poner(x, y, z, NADA);
						}
					}
				}
			}
		}
	}

	/** Si esa columna se ha leído, es de fuera de la ciudad y nadie ha construido cerca. */
	boolean libre(int x, int z) {
		return this.dentro(x, z) && !this.borde(x, z) && this.hay[this.zona(x, z)] != null && !Plano.enCiudad(x, z) && !this.ajeno[this.columna(x, z)];
	}

	private boolean cambiable(int x, int z) {
		return this.libre(x, z) && !this.camino[this.columna(x, z)];
	}

	private boolean tocable(int x, int z) {
		return this.cambiable(x, z) && Plano.radio(x, z) < Plano.MURALLA + FRANJA;
	}

	/** El suelo de una columna, o 0 si no se sabe o si está dentro de la ciudad. */
	int suelo(int x, int z) {
		if (!this.dentro(x, z) || this.hay[this.zona(x, z)] == null || Plano.enCiudad(x, z)) {
			return 0;
		}
		for (int y = BAJO + ALTO - 1; y >= BAJO; y--) {
			if (firme(this.queda(x, y, z))) {
				return y;
			}
		}
		return 0;
	}

	/** Hierba en los claros de piedra y en el fondo de los lagos secos; roca y musgo en las laderas, donde antes se veía la tierra. */
	private void vestir() {
		int[] h = new int[this.ajeno.length];
		for (int x = this.x0; x < this.x0 + this.ancho; x++) {
			for (int z = this.z0; z < this.z0 + this.largo; z++) {
				h[this.columna(x, z)] = this.suelo(x, z);
			}
		}
		for (int x = this.x0 + 2; x < this.x0 + this.ancho - 2; x++) {
			for (int z = this.z0 + 2; z < this.z0 + this.largo - 2; z++) {
				int y = h[this.columna(x, z)];
				if (y <= BAJO + 3 || y >= BAJO + ALTO - 1 || !this.cambiable(x, z) || agua(this.queda(x, y + 1, z))) {
					continue;
				}
				// Al final de cada franja se deja como estaba poco a poco, sin marcar una línea.
				float borroso = ruido(x, 0, z, 6.0F, 5);
				boolean cerca = Plano.radio(x, z) <= Plano.MURALLA + FRANJA - 12 + 12 * borroso;
				if (!cerca && Plano.peso(x, z) < 0.05F + 0.2F * borroso) {
					continue;
				}
				int bajo = y, desnivel = 0;
				for (int k = 0; k < 4; k++) {
					int v = h[this.columna(x + SEIS[k][0], z + SEIS[k][2])], w = h[this.columna(x + 2 * SEIS[k][0], z + 2 * SEIS[k][2])];
					if (v > 0) {
						bajo = Math.min(bajo, v);
					}
					if (w > 0) {
						desnivel = Math.max(desnivel, Math.abs(y - w));
					}
				}
				byte cima = this.queda(x, y, z);
				if (desnivel < 2) {
					if (cima == ROCA || cima == HIERBA && this.en(x, y, z) != HIERBA) {
						this.poner(x, y, z, CESPED);
						if (this.queda(x, y + 1, z) == AIRE && azar(x, 0, z, 8) < 0.25F * ruido(x, 0, z, 11.0F, 9)) {
							this.poner(x, y + 1, z, MATA);
						}
						for (int d = 1; d <= 2; d++) {
							if (this.queda(x, y - d, z) == ROCA) {
								this.poner(x, y - d, z, TIERRA);
							}
						}
					}
					continue;
				}
				// Las vetas de roca siguen la ladera; el resto, musgo, que es verde también por los lados.
				float veta = ruido(x, y, z, 9.0F, 1) * 0.7F + ruido(x, y, z, 3.0F, 2) * 0.3F;
				boolean pelada = veta > (desnivel >= 5 ? 0.45F : desnivel >= 3 ? 0.56F : 0.66F);
				if (!cerca) {
					if (cima == ROCA && !pelada) {
						this.poner(x, y, z, desnivel < 3 ? CESPED : MUSGO);
					}
					continue;
				}
				if (cima != TERRENO || desnivel >= 3) {
					if (pelada) {
						this.poner(x, y, z, this.roca(x, y, z));
					} else if (cima == ROCA || y - bajo >= 1 && (desnivel >= 3 || ruido(x, y, z, 5.0F, 4) > 0.4F)) {
						this.poner(x, y, z, MUSGO);
					}
				}
				for (int yy = y - 1; yy > bajo; yy--) {
					byte b = this.queda(x, yy, z);
					if (b == TERRENO || b == HIERBA) {
						this.poner(x, yy, z, yy == y - 1 && !pelada ? MUSGO : this.roca(x, yy, z));
					}
				}
			}
		}
	}

	private byte roca(int x, int y, int z) {
		float v = ruido(x, 2 * y, z, 6.0F, 6) * 0.75F + ruido(x, y, z, 1.7F, 7) * 0.25F;
		return v < 0.42F ? ANDESITA : v < 0.64F ? PIEDRA : TOBA;
	}

	/** Troncos y hojas que se han quedado en el aire, y las plantas de lo que se ha quitado. */
	private void podar() {
		Vistos vistos = new Vistos();
		Pila p = new Pila();
		this.recorrer((x, y, z, b) -> {
			if (b == TRONCO && this.sujeto(x, y, z) && vistos.ver(x, y, z)) {
				p.meter(x, y, z);
			}
		});
		this.extender(p, vistos, b -> b == TRONCO, true, BAJO);
		this.recorrer((x, y, z, b) -> {
			if (b == HOJAS && this.sujeto(x, y, z) && vistos.ver(x, y, z)) {
				p.meter(x, y, z);
			}
		});
		this.extender(p, vistos, b -> b == HOJAS, true, BAJO);
		this.recorrer((x, y, z, b) -> {
			if ((b == TRONCO || b == HOJAS) && (this.tocable(x, z) || this.dentro(x, z) && this.hoyo[this.columna(x, z)]) && vistos.ver(x, y, z)) {
				this.poner(x, y, z, NADA);
			}
		});
		this.recorrer((x, y, z, b) -> {
			if (b == PLANTA && y > BAJO && !this.ajeno[this.columna(x, z)] && this.en(x, y - 1, z) != AIRE && this.queda(x, y - 1, z) == AIRE) {
				this.poner(x, y, z, NADA);
			}
		});
	}

	/** Si toca el suelo, la ciudad o el final de lo que se ha leído. */
	private boolean sujeto(int x, int y, int z) {
		if (this.borde(x, z) || y == BAJO || y == BAJO + ALTO - 1) {
			return true;
		}
		for (int[] d : SEIS) {
			byte b = this.queda(x + d[0], y + d[1], z + d[2]);
			if (b == CIUDAD || firme(b)) {
				return true;
			}
		}
		return false;
	}

	/** Un número entre 0 y 1 que cambia poco a poco de un bloque al siguiente. */
	static float ruido(int x, int y, int z, float grano, int semilla) {
		float fx = x / grano, fy = y / grano, fz = z / grano;
		int ix = Mth.floor(fx), iy = Mth.floor(fy), iz = Mth.floor(fz);
		float a = Mth.smoothstep(fx - ix), b = Mth.smoothstep(fy - iy), c = Mth.smoothstep(fz - iz);
		return Mth.lerp(a,
			Mth.lerp(b, Mth.lerp(c, azar(ix, iy, iz, semilla), azar(ix, iy, iz + 1, semilla)), Mth.lerp(c, azar(ix, iy + 1, iz, semilla), azar(ix, iy + 1, iz + 1, semilla))),
			Mth.lerp(b, Mth.lerp(c, azar(ix + 1, iy, iz, semilla), azar(ix + 1, iy, iz + 1, semilla)), Mth.lerp(c, azar(ix + 1, iy + 1, iz, semilla), azar(ix + 1, iy + 1, iz + 1, semilla))));
	}

	static float azar(int x, int y, int z, int semilla) {
		int h = x * 374761393 + y * 668265263 + z * 1440662683 + semilla * 1274126177;
		h = (h ^ h >>> 13) * 1274126177;
		h ^= h >>> 16;
		return (h & 0xFFFF) / 65535.0F;
	}
}
