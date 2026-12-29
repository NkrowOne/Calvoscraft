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
import java.util.Deque;
import java.util.HashMap;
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
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

/**
 * Lleva el barrio norte a un mundo en el que ese terreno ya existía.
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
	private static final String[] CARPETAS = {"region", "entities", "poi"};
	private static final BlockState AIRE = Blocks.AIR.defaultBlockState();
	private static final BlockState TIERRA = Blocks.DIRT.defaultBlockState();
	private static final BlockState PIEDRA = Blocks.STONE.defaultBlockState();
	private static final BlockState PIZARRA = Blocks.DEEPSLATE.defaultBlockState();
	private static final BlockState CESPED = Blocks.GRASS_BLOCK.defaultBlockState();

	/** Lo que alguien ha puesto en un chunk: dónde, cuántos bloques y qué. */
	record Hallazgo(BlockPos sitio, int cuantos, String que) {
		@Override
		public String toString() {
			return this.sitio.getX() + " " + this.sitio.getY() + " " + this.sitio.getZ() + ": " + this.cuantos + (this.cuantos == 1 ? " bloque (" : " bloques (") + this.que + ")";
		}
	}

	/** Altura del terreno natural en cada columna antes de empezar, para que la obra se pueda retomar si se corta a medias. */
	private final short[] alturas;
	private final int radio;
	private final int norte;
	/** Hasta dónde llegaba el dibujo con el que se hizo el mundo. */
	private final int norteViejo;
	private final Deque<ChunkPos> seres = new ArrayDeque<>();

	private Ampliacion(int norteViejo) {
		this.radio = Plano.LLANO;
		this.norte = Plano.LLANO_NORTE;
		this.norteViejo = norteViejo;
		this.alturas = new short[2 * this.radio * (this.norte - norteViejo)];
	}

	// --- Antes de empezar -------------------------------------------------------------------------------

	/** Los chunks de la zona nueva, de la muralla hacia fuera. */
	static List<ChunkPos> zona() {
		List<ChunkPos> l = new ArrayList<>();
		for (int cz = -Plano.MURALLA >> 4; cz >= -Plano.LLANO_NORTE >> 4; cz--) {
			for (int cx = -Plano.LLANO >> 4; cx < Plano.LLANO >> 4; cx++) {
				l.add(new ChunkPos(cx, cz));
			}
		}
		return l;
	}

	/** Mide el terreno de la zona nueva, que ya tiene que estar generada, y apunta en {@code hallazgos} lo que hayan puesto los jugadores. */
	static Ampliacion estudiar(ServerLevel nivel, Boceto.Dibujo antes, int norteViejo, List<Hallazgo> hallazgos) {
		Ampliacion a = new Ampliacion(norteViejo);
		for (ChunkPos c : zona()) {
			ChunkAccess chunk = nivel.getChunk(c.x(), c.z());
			a.medir(chunk);
			buscar(chunk, antes, hallazgos);
		}
		return a;
	}

	private static boolean dePersona(BlockState b) {
		return !b.isAir() && (TAMBIEN.contains(b.getBlock()) || DE_JUGADORES.stream().anyMatch(b::is) || !BuiltInRegistries.BLOCK.getKey(b.getBlock()).getNamespace().equals("minecraft"));
	}

	private static boolean natural(Block b) {
		return A_VECES_NATURAL.contains(b) || b.defaultBlockState().is(BlockTags.CONCRETE) || b.defaultBlockState().is(BlockTags.WOOL);
	}

	private static void buscar(ChunkAccess chunk, Boceto.Dibujo antes, List<Hallazgo> hallazgos) {
		List<BlockPos> jaulas = new ArrayList<>();
		chunk.findBlocks(b -> b.is(Blocks.SPAWNER), (p, b) -> jaulas.add(p.immutable()));
		Map<Block, Integer> cuenta = new HashMap<>();
		BlockPos[] primero = {null};
		chunk.findBlocks(Ampliacion::dePersona, (p, b) -> {
			if (!Plano.esNueva(p.getX(), p.getZ()) || antes != null && antes.cubre(p.getX(), p.getZ()) && b.equals(antes.en(p.getX(), p.getY(), p.getZ()))
				|| jaulas.stream().anyMatch(j -> j.closerThan(p, MAZMORRA)) || chunk.getBlockEntity(p) instanceof RandomizableContainer c && c.getLootTable() != null) {
				return;
			}
			cuenta.merge(b.getBlock(), 1, Integer::sum);
			if (primero[0] == null || p.getY() > primero[0].getY()) {
				primero[0] = p.immutable();
			}
		});
		if (cuenta.entrySet().stream().anyMatch(e -> !natural(e.getKey()) || e.getValue() > DEMASIADOS)) {
			String que = cuenta.entrySet().stream().sorted(Map.Entry.<Block, Integer>comparingByValue().reversed()).limit(3)
				.map(e -> e.getKey().getName().getString()).collect(Collectors.joining(", "));
			hallazgos.add(new Hallazgo(primero[0], cuenta.values().stream().mapToInt(Integer::intValue).sum(), que));
		}
	}

	private int indice(int x, int z) {
		return (x + this.radio) * (this.norte - this.norteViejo) + z + this.norte;
	}

	private void medir(ChunkAccess chunk) {
		ChunkPos c = chunk.getPos();
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int x = c.getMinBlockX(); x <= c.getMaxBlockX(); x++) {
			for (int z = c.getMinBlockZ(); z <= c.getMaxBlockZ() && z < -this.norteViejo; z++) {
				int y = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x & 15, z & 15);
				while (y > chunk.getMinY() && !esTerreno(chunk.getBlockState(pos.set(x, y, z)))) {
					y--;
				}
				this.alturas[this.indice(x, z)] = (short) y;
			}
		}
	}

	private static boolean esTerreno(BlockState b) {
		return b.isSolid() && !b.is(BlockTags.LEAVES) && !b.is(BlockTags.LOGS) && !b.is(BlockTags.SNOW) && !b.is(BlockTags.BAMBOO_BLOCKS)
			&& !b.is(Blocks.BAMBOO) && !b.is(Blocks.CACTUS) && !b.is(Blocks.MUSHROOM_STEM) && !b.is(Blocks.RED_MUSHROOM_BLOCK) && !b.is(Blocks.BROWN_MUSHROOM_BLOCK)
			&& !b.is(Blocks.PUMPKIN) && !b.is(Blocks.MELON) && !b.is(Blocks.BEE_NEST);
	}

	/** Copia los archivos del mundo que va a tocar la obra. Si ya hay una copia, se queda la primera. */
	static void copiar(ServerLevel nivel, Path destino) {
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
					for (int z = -1; z <= 0; z++) {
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
		ByteBuffer b = ByteBuffer.allocate(4 + this.alturas.length * 2).putInt(this.norteViejo);
		b.asShortBuffer().put(this.alturas);
		try {
			Path nuevo = archivo.resolveSibling(archivo.getFileName() + ".nuevo");
			Files.write(nuevo, b.array());
			Files.move(nuevo, archivo, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	static Ampliacion leer(Path archivo) {
		try {
			ByteBuffer b = ByteBuffer.wrap(Files.readAllBytes(archivo));
			Ampliacion a = new Ampliacion(b.getInt());
			b.asShortBuffer().get(a.alturas);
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
		return z < -this.norteViejo ? this.fundir(nivel, x, z, this.alturas[this.indice(x, z)]) : 0;
	}

	/** El muro que marca bajo tierra el límite de las parcelas nuevas. */
	static int muro(ServerLevel nivel, int x, int z) {
		Plano.Parcela p = Ciudad.limite(x, z);
		if (p == null || !Plano.esDelNorte(p)) {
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
		int murallaNorte = Plano.MURALLA + Plano.radioDeAntes(0, z) - Plano.radio(0, z);
		float porZ = (float) (-z - 1 - murallaNorte) / (this.norte - 1 - murallaNorte);
		return (float) Mth.smoothstep(Mth.clamp(Math.max(porX, porZ), 0.0F, 1.0F));
	}

	private static int sueloDelDibujo(int x, int z) {
		int y = Boceto.yMin();
		while (y + 1 < Boceto.yFin() && esTerreno(Boceto.en(x, y + 1, z))) {
			y++;
		}
		return y;
	}

	private int fundir(ServerLevel nivel, int x, int z, int altura) {
		float natural = this.natural(x, z);
		int dibujo = sueloDelDibujo(x, z);
		int suelo = Math.round(Mth.lerp(natural, dibujo, altura));
		if (suelo == altura && natural > 0.85F) {
			return 0; // Tan cerca del borde se queda como estaba, con sus árboles.
		}
		int n = 0;
		int mar = nivel.getSeaLevel();
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		BlockState cima = nivel.getBlockState(pos.set(x, altura, z));
		boolean sumergido = suelo + 1 < mar && nivel.getFluidState(pos.set(x, suelo + 1, z)).is(FluidTags.WATER);
		for (int y = Math.max(nivel.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1, suelo + Boceto.yFin() - dibujo); y > suelo; y--) {
			BlockState b = sumergido || natural > 0.7F ? AIRE : Boceto.en(x, y - suelo + dibujo, z);
			if (b.isAir() && y < mar && nivel.getFluidState(pos.set(x, y, z)).is(FluidTags.WATER)) {
				continue;
			}
			n += poner(nivel, pos.set(x, y, z), b);
		}
		BlockState encima = Boceto.en(x, dibujo, z);
		boolean camino = !encima.is(Blocks.GRASS_BLOCK) && natural < 0.95F;
		n += poner(nivel, pos.set(x, suelo, z), camino ? encima : sumergido ? TIERRA : natural < 0.6F || !esTerreno(cima) || cima == TIERRA || cima.is(BlockTags.BASE_STONE_OVERWORLD) ? CESPED : cima);
		for (int y = suelo - 1; y >= Math.min(altura, suelo - 3); y--) {
			n += poner(nivel, pos.set(x, y, z), y >= suelo - 3 ? TIERRA : PIEDRA);
		}
		return n;
	}

	/** El clima del barrio es el del resto de la ciudad: el color del césped, la lluvia y los animales que salen. */
	void clima(ServerLevel nivel, ChunkAccess chunk) {
		Holder<Biome> ciudad = nivel.getBiome(new BlockPos(0, Plano.SUELO, 0));
		chunk.fillBiomesFromNoise((x, y, z) -> {
			int bx = (x << 2) + 2, bz = (z << 2) + 2;
			return Plano.esNueva(bx, bz) && (Plano.enCiudad(bx, bz) || this.natural(bx, bz) < 0.5F) ? ciudad : chunk.getNoiseBiome(x, y, z);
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
			for (Entity e : nivel.getEntitiesOfClass(Entity.class, zona, e -> !(e instanceof ServerPlayer) && Plano.esNueva(e.getBlockX(), e.getBlockZ()))) {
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
