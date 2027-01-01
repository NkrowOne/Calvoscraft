package gg.calvos.craft.juego;

import gg.calvos.craft.ciudad.Ciudad;
import gg.calvos.craft.juego.PlanoMazmorras.Mazmorra;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Util;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.placement.ConcentricRingsStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import net.minecraft.world.level.levelgen.structure.structures.JigsawStructure;

/**
 * Busca construcciones cercanas sin generar ni cargar terreno: repite, fuera del hilo del juego, las cuentas con las que el mundo decide dónde va cada una.
 * Donde ya hay terreno, se comprueba en el archivo que de verdad está.
 */
final class Rastreo {
	/** Lo que se dedica a cada búsqueda, en nanosegundos, y cuántas clases distintas bastan para elegir. */
	private static final long PLAZO = 5_000_000_000L;
	private static final int BASTAN = 5;
	/** Bloques de tierra que tiene encima lo que se da por enterrado. */
	private static final int ENTERRADA = 4;
	/** De una en una: mientras se busca, los demás hilos son para generar el mundo. */
	private static CompletableFuture<?> cola = CompletableFuture.completedFuture(null);

	/** @param trozo donde empieza, con el que Explora la da por visitada; @param segura false si es una mazmorra en terreno ya generado: hay que mirar si está su torre */
	record Hallazgo(String clave, ChunkPos trozo, BlockPos sitio, boolean enterrada, boolean segura) {
	}

	/** @param conjunto null si es una mazmorra */
	private record Candidata(StructureSet conjunto, ChunkPos trozo, double lejos) {
	}

	private final ServerLevel nivel;
	private final BlockPos desde;
	private final int cerca, lejos;
	private final Map<Structure, String> clases;
	private final Predicate<String> interesa;
	private final Set<String> visitadas;
	private final Map<ChunkPos, Mazmorra> mazmorras = new HashMap<>();
	private final ChunkGenerator generador;
	private final ChunkGeneratorStructureState estado;
	private final Climate.Sampler clima;

	private Rastreo(ServerLevel nivel, BlockPos desde, int cerca, int lejos, Predicate<String> interesa, Set<String> visitadas) {
		this.nivel = nivel;
		this.desde = desde;
		this.cerca = cerca;
		this.lejos = lejos;
		this.interesa = interesa;
		this.visitadas = visitadas;
		this.generador = nivel.getChunkSource().getGenerator();
		this.estado = nivel.getChunkSource().getGeneratorState();
		this.clima = this.estado.randomState().createClimateSampler(SamplerContext.builder().enableCaches().build());
		this.clases = Explora.clases(nivel, this.estado);
		PlanoMazmorras.todas().forEach(m -> this.mazmorras.put(m.trozo(), m));
	}

	/**
	 * Las más cercanas, una de cada clase. Contesta en el hilo del juego.
	 *
	 * @param interesa qué clases de {@link Explora}; @param visitadas las que no valen, como las guarda Explora
	 */
	static void buscar(ServerLevel nivel, BlockPos desde, int cerca, int lejos, Predicate<String> interesa, Set<String> visitadas, Consumer<List<Hallazgo>> sigue) {
		Rastreo r = new Rastreo(nivel, desde, cerca, lejos, interesa, Set.copyOf(visitadas));
		cola = cola.handleAsync((antes, error) -> r.mirar(), Util.backgroundExecutor()).whenComplete((l, error) -> nivel.getServer().execute(() -> sigue.accept(error == null ? l : List.of())));
	}

	private List<Hallazgo> mirar() {
		long fin = System.nanoTime() + PLAZO;
		List<Candidata> l = new ArrayList<>();
		for (Holder<StructureSet> c : this.estado.possibleStructureSets()) {
			if (this.falta(c.value(), Set.of())) {
				this.trozos(c.value().placement(), t -> this.anadir(l, c.value(), t));
			}
		}
		if (this.interesa.test(Explora.MAZMORRA) && this.nivel.dimension() == Level.OVERWORLD) {
			Set<ChunkPos> todas = new HashSet<>(this.mazmorras.keySet());
			todas.addAll(PlanoMazmorras.candidatas(this.nivel, this.desde.getX(), this.desde.getZ(), this.lejos));
			todas.forEach(t -> this.anadir(l, null, t));
		}
		l.sort(Comparator.comparingDouble(Candidata::lejos));
		List<Hallazgo> salen = new ArrayList<>();
		Set<String> ya = new HashSet<>();
		for (Candidata c : l) {
			if (ya.size() >= BASTAN || System.nanoTime() > fin) {
				break;
			}
			if (c.conjunto == null ? !ya.contains(Explora.MAZMORRA) : this.falta(c.conjunto, ya)) {
				Hallazgo h = c.conjunto == null ? this.mazmorra(c.trozo) : this.construccion(c);
				if (h != null && !ya.contains(h.clave)) {
					salen.add(h);
					if (h.segura) {
						ya.add(h.clave);
					}
				}
			}
		}
		return salen;
	}

	private boolean falta(StructureSet s, Set<String> ya) {
		return s.structures().stream().map(e -> this.clases.get(e.structure().value())).anyMatch(k -> k != null && this.interesa.test(k) && !ya.contains(k));
	}

	private void anadir(List<Candidata> l, StructureSet s, ChunkPos c) {
		double d = Math.hypot(c.getMiddleBlockX() - this.desde.getX(), c.getMiddleBlockZ() - this.desde.getZ());
		if (d >= this.cerca && d <= this.lejos && this.nivel.getWorldBorder().isWithinBounds(c) && (this.nivel.dimension() != Level.OVERWORLD || !Ciudad.cercaDeCiudad(c))) {
			l.add(new Candidata(s, c, d));
		}
	}

	/** Los trozos en los que puede empezar una de ese conjunto, según su reparto. */
	private void trozos(StructurePlacement reparto, Consumer<ChunkPos> da) {
		if (reparto instanceof ConcentricRingsStructurePlacement anillos) {
			this.estado.getRingPositionsFor(anillos).forEach(da);
			return;
		}
		int cx = this.desde.getX() >> 4, cz = this.desde.getZ() >> 4, radio = this.lejos / 16 + 1;
		int lado = reparto instanceof RandomSpreadStructurePlacement r ? r.spacing() : 1;
		for (int i = Math.floorDiv(cx - radio, lado); i <= Math.floorDiv(cx + radio, lado); i++) {
			for (int k = Math.floorDiv(cz - radio, lado); k <= Math.floorDiv(cz + radio, lado); k++) {
				ChunkPos c = reparto instanceof RandomSpreadStructurePlacement r ? r.getPotentialStructureChunk(this.estado.getLevelSeed(), i * lado, k * lado) : new ChunkPos(i, k);
				if (reparto.isStructureChunk(this.estado, c.x(), c.z())) {
					da.accept(c);
				}
			}
		}
	}

	private Hallazgo construccion(Candidata c) {
		StructureStart e = this.elegida(c.conjunto, c.trozo);
		String clave = e.isValid() ? this.clases.get(e.getStructure()) : null;
		if (clave == null || !this.interesa.test(clave) || this.visitadas.contains(Explora.sitio(this.nivel, clave, c.trozo))) {
			return null;
		}
		Optional<CompoundTag> hay = this.guardado(c.trozo);
		if (hay.isPresent()) {
			String id = String.valueOf(this.nivel.registryAccess().lookupOrThrow(Registries.STRUCTURE).getKey(e.getStructure()));
			String guardada = hay.get().getCompoundOrEmpty("structures").getCompoundOrEmpty("starts").getCompoundOrEmpty(id).getStringOr("id", StructureStart.INVALID_START_ID);
			if (guardada.equals(StructureStart.INVALID_START_ID)) {
				return null; // Ese terreno se generó antes de que existiera.
			}
		}
		BoundingBox caja = e.getPieces().getFirst().getBoundingBox();
		BlockPos p = caja.getCenter();
		// Las de superficie de Minecraft (la casa de bruja, el iglú) se posan en el suelo al construirse: aquí su altura aún no es la buena.
		boolean enterrada = this.nivel.dimension() == Level.OVERWORLD && (e.getStructure() instanceof JigsawStructure || e.getStructure().step() != GenerationStep.Decoration.SURFACE_STRUCTURES)
			&& caja.maxY() < this.generador.getBaseHeight(p.getX(), p.getZ(), Heightmap.Types.OCEAN_FLOOR_WG, this.nivel, this.estado.randomState()) - ENTERRADA;
		return new Hallazgo(clave, c.trozo, p, enterrada, true);
	}

	private Hallazgo mazmorra(ChunkPos c) {
		if (this.visitadas.contains(Explora.sitio(this.nivel, Explora.MAZMORRA, c))) {
			return null;
		}
		Mazmorra m = this.mazmorras.get(c);
		if (m != null) {
			return new Hallazgo(Explora.MAZMORRA, c, new BlockPos(m.x, m.y, m.z), false, true);
		}
		boolean generado = this.guardado(c).isPresent();
		return generado || PlanoMazmorras.cabra(this.nivel, c) ? new Hallazgo(Explora.MAZMORRA, c, c.getMiddleBlockPosition(this.nivel.getSeaLevel()), false, !generado) : null;
	}

	/** Lo que hay en el archivo de ese trozo del mundo, si ya se han decidido sus construcciones. */
	private Optional<CompoundTag> guardado(ChunkPos c) {
		return this.nivel.getChunkSource().chunkMap.read(c).join().filter(t -> !t.getStringOr("Status", "minecraft:empty").equals("minecraft:empty"));
	}

	/** La que sale en ese trozo, sorteada como al generar el mundo (ChunkGenerator.createStructures). */
	private StructureStart elegida(StructureSet s, ChunkPos c) {
		List<StructureSet.StructureSelectionEntry> quedan = new ArrayList<>(s.structures());
		WorldgenRandom azar = new WorldgenRandom(new LegacyRandomSource(0));
		azar.setLargeFeatureSeed(this.estado.getLevelSeed(), c.x(), c.z());
		int total = quedan.stream().mapToInt(StructureSet.StructureSelectionEntry::weight).sum();
		while (!quedan.isEmpty()) {
			int i = 0;
			for (int n = azar.nextInt(total) - quedan.getFirst().weight(); n >= 0; n -= quedan.get(i).weight()) {
				i++;
			}
			StructureSet.StructureSelectionEntry e = quedan.remove(i);
			total -= e.weight();
			Structure cual = e.structure().value();
			StructureStart sale = cual.generate(
				e.structure(), this.nivel.dimension(), this.nivel.registryAccess(), this.generador, this.generador.getBiomeSource(), this.clima, this.estado.randomState(),
				this.nivel.getServer().getStructureTemplateManager(), this.estado.getLevelSeed(), c, 0, this.nivel, cual.biomes()::contains
			);
			if (sale.isValid()) {
				return sale;
			}
		}
		return StructureStart.INVALID_START;
	}
}
