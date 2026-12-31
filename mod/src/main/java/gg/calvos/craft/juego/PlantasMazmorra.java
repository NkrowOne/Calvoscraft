package gg.calvos.craft.juego;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import gg.calvos.craft.CalvosCraft;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.stream.IntStream;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * En qué mazmorra de Roguelike Dungeons está un sitio y en qué planta. El mod olvida cada mazmorra en cuanto termina de construirla,
 * así que aquí se apuntan sus salas al trazarla (MazmorrasTrazadas). Las que se terminaron antes de existir este apunte no se conocen.
 */
public final class PlantasMazmorra {
	/** De un suelo al siguiente. */
	private static final int ALTO = 10;
	/** Lo que baja una sala por debajo de su suelo, sin llegar a la planta siguiente. */
	private static final int FOSO = 3;
	private static final int DATOS = 6;

	/** @param torre el pie de su torre, que la distingue de las demás @param planta de 1, la de arriba, a plantas; 0, en la entrada o en la escalera que baja hasta la primera */
	public record Sitio(BlockPos torre, int planta, int plantas) {
		public boolean ultima() {
			return this.planta == this.plantas;
		}
	}

	/** @param primera el suelo de la primera planta @param ultima el de la última @param salas las seis esquinas de cada sala, seguidas */
	record Mazmorra(BlockPos torre, int primera, int ultima, int[] salas, BoundingBox entera) {
		static final Codec<Mazmorra> CODEC = RecordCodecBuilder.create(i -> i.group(
			BlockPos.CODEC.fieldOf("torre").forGetter(Mazmorra::torre),
			Codec.INT.fieldOf("primera").forGetter(Mazmorra::primera),
			Codec.INT.fieldOf("ultima").forGetter(Mazmorra::ultima),
			Codec.INT_STREAM.fieldOf("salas").forGetter(m -> IntStream.of(m.salas))
		).apply(i, (torre, primera, ultima, salas) -> de(torre, primera, ultima, salas.toArray())));

		static Mazmorra de(BlockPos torre, int primera, int ultima, int[] salas) {
			BoundingBox entera = new BoundingBox(torre);
			for (int k = 0; k + DATOS <= salas.length; k += DATOS) {
				entera = BoundingBox.encapsulating(entera, sala(salas, k));
			}
			return new Mazmorra(torre, primera, ultima, salas, entera);
		}

		private static BoundingBox sala(int[] s, int k) {
			return new BoundingBox(s[k], s[k + 1], s[k + 2], s[k + 3], s[k + 4], s[k + 5]);
		}

		private List<BoundingBox> todas() {
			return IntStream.range(0, this.salas.length / DATOS).mapToObj(n -> sala(this.salas, n * DATOS)).toList();
		}

		private int planta(int y) {
			return y + FOSO > this.primera + ALTO ? 0 : Math.clamp((this.primera - Math.floorDiv(y + FOSO, ALTO) * ALTO) / ALTO + 1, 1, this.plantas());
		}

		private int plantas() {
			return (this.primera - this.ultima) / ALTO + 1;
		}
	}

	private static final AttachmentType<List<Mazmorra>> MAZMORRAS = AttachmentRegistry.createPersistent(
		Identifier.fromNamespaceAndPath(CalvosCraft.ID, "mazmorras"), Mazmorra.CODEC.listOf()
	);

	private PlantasMazmorra() {
	}

	/** El juego tiene que conocer el dato antes de leer el mundo. */
	public static void registrar() {
	}

	static void apunta(ServerLevel nivel, Mazmorra nueva) {
		List<Mazmorra> l = new ArrayList<>(nivel.getAttachedOrElse(MAZMORRAS, List.of()));
		l.removeIf(m -> m.torre.equals(nueva.torre));
		l.add(nueva);
		nivel.setAttached(MAZMORRAS, List.copyOf(l));
	}

	/** @return null si no está dentro de ninguna */
	public static Sitio donde(ServerLevel nivel, BlockPos p) {
		for (Mazmorra m : nivel.getAttachedOrElse(MAZMORRAS, List.of())) {
			if (m.entera.isInside(p) && m.todas().stream().anyMatch(s -> s.isInside(p))) {
				return new Sitio(m.torre, m.planta(p.getY()), m.plantas());
			}
		}
		return null;
	}

	/** Las salas de una planta, de la más grande a la más pequeña. Vacía si no se conoce la mazmorra. */
	public static List<BoundingBox> salas(ServerLevel nivel, BlockPos torre, int planta) {
		return nivel.getAttachedOrElse(MAZMORRAS, List.of()).stream().filter(m -> m.torre.equals(torre)).flatMap(m -> m.todas().stream().filter(s -> m.planta(s.minY() + FOSO) == planta))
			.sorted(Comparator.comparingInt((BoundingBox s) -> -s.getXSpan() * s.getZSpan())).toList();
	}

	/** Los pies de todas las torres conocidas, para llevar a alguien hasta una. */
	public static List<BlockPos> torres(ServerLevel nivel) {
		return nivel.getAttachedOrElse(MAZMORRAS, List.of()).stream().map(Mazmorra::torre).toList();
	}
}
