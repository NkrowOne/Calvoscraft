package gg.calvos.craft.ciudad;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.world.level.levelgen.NoiseRouter;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;

/**
 * Funde el generador del overworld con una explanada de pradera en el centro del mapa.
 * Actúa sobre los muestreadores de ruido, así que respeta a Terralith y no deja cortes en el terreno.
 */
public final class Terreno {
	@FunctionalInterface
	private interface Objetivo {
		float en(int y);
	}

	/** Lo más que puede asomar el terreno natural entre medias, en bloques: su densidad no pasa de medio, y la explanada baja a razón de 24 por unidad. */
	private static final float ASOMA = 12.0F;

	private final Map<DensityFunction, Objetivo> objetivos = new HashMap<>();
	/** Las que dicen a qué altura queda el suelo: una para la hierba y otra para el agua. */
	private final Set<DensityFunction> cotas = new HashSet<>();
	private final Map<DensityFunction, DensitySampler> envueltos = new ConcurrentHashMap<>();

	public Terreno(NoiseRouter router) {
		// Valores climáticos centrales de «llanuras».
		this.objetivos.put(router.temperature(), y -> 0.05F);
		this.objetivos.put(router.vegetation(), y -> -0.2F);
		this.objetivos.put(router.continents(), y -> 0.25F);
		this.objetivos.put(router.erosion(), y -> 0.3F);
		this.objetivos.put(router.ridges(), y -> 0.3F);
		this.objetivos.put(router.depth(), y -> (Plano.SUELO + 1 - y) / 128.0F);
		this.cota(router.chunkSurfaceLevel());
		this.objetivos.put(router.finalDensity(), y -> Math.clamp((Plano.SUELO + 0.5F - y) / 24.0F, -1.0F, 1.0F));
	}

	/** Aplana también una función que dice la altura del suelo. */
	public void cota(DensityFunction funcion) {
		this.objetivos.put(funcion, y -> Plano.SUELO);
		this.cotas.add(funcion);
	}

	public DensitySampler envolver(DensityFunction funcion, DensitySampler original) {
		Objetivo objetivo = this.objetivos.get(funcion);
		return objetivo == null ? original : this.envueltos.computeIfAbsent(funcion, f -> new Mezcla(original, objetivo, this.cotas.contains(f)));
	}

	private record Mezcla(DensitySampler original, Objetivo objetivo, boolean cota) implements DensitySampler {
		private float fundir(float natural, int y, float peso) {
			float v = natural + (this.objetivo.en(y) - natural) * peso;
			// Bajo una montaña el suelo fundido queda mucho más bajo que la media de las dos alturas. Con la media, el juego dejaría
			// lagos colgados en el aire y piedra sin hierba.
			return this.cota ? Math.min(v, Plano.SUELO + ASOMA * (1.0F - peso) / peso) : v;
		}

		@Override
		public float sampleValue(SamplerContext ctx, int x, int y, int z) {
			float peso = Plano.peso(x, z);
			if (peso >= 1.0F) {
				return this.objetivo.en(y);
			}
			float natural = this.original.sampleValue(ctx, x, y, z);
			return peso <= 0.0F ? natural : this.fundir(natural, y, peso);
		}

		@Override
		public void sampleVolume(SamplerContext ctx, DensityBuffer salida, DensityVolume v) {
			this.original.sampleVolume(ctx, salida, v);
			for (int iz = 0; iz < v.sizeZ(); iz++) {
				for (int ix = 0; ix < v.sizeX(); ix++) {
					float peso = Plano.peso(v.blockX(ix), v.blockZ(iz));
					if (peso <= 0.0F) {
						continue;
					}
					for (int iy = 0; iy < v.sizeY(); iy++) {
						int i = v.indexUnchecked(ix, iy, iz);
						salida.set(i, this.fundir(salida.get(i), v.blockY(iy), peso));
					}
				}
			}
		}
	}
}
