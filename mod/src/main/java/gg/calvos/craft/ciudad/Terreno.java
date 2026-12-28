package gg.calvos.craft.ciudad;

import java.util.HashMap;
import java.util.Map;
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

	private final Map<DensityFunction, Objetivo> objetivos = new HashMap<>();
	private final Map<DensityFunction, DensitySampler> envueltos = new ConcurrentHashMap<>();

	public Terreno(NoiseRouter router) {
		// Valores climáticos centrales de «llanuras».
		this.objetivos.put(router.temperature(), y -> 0.05F);
		this.objetivos.put(router.vegetation(), y -> -0.2F);
		this.objetivos.put(router.continents(), y -> 0.25F);
		this.objetivos.put(router.erosion(), y -> 0.3F);
		this.objetivos.put(router.ridges(), y -> 0.3F);
		this.objetivos.put(router.depth(), y -> (Plano.SUELO + 1 - y) / 128.0F);
		this.objetivos.put(router.chunkSurfaceLevel(), y -> Plano.SUELO);
		this.objetivos.put(router.finalDensity(), y -> Math.clamp((Plano.SUELO + 0.5F - y) / 24.0F, -1.0F, 1.0F));
	}

	public DensitySampler envolver(DensityFunction funcion, DensitySampler original) {
		Objetivo objetivo = this.objetivos.get(funcion);
		return objetivo == null ? original : this.envueltos.computeIfAbsent(funcion, f -> new Mezcla(original, objetivo));
	}

	private record Mezcla(DensitySampler original, Objetivo objetivo) implements DensitySampler {
		@Override
		public float sampleValue(SamplerContext ctx, int x, int y, int z) {
			float peso = Plano.peso(x, z);
			if (peso >= 1.0F) {
				return this.objetivo.en(y);
			}
			float natural = this.original.sampleValue(ctx, x, y, z);
			return peso <= 0.0F ? natural : natural + (this.objetivo.en(y) - natural) * peso;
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
						float natural = salida.get(i);
						salida.set(i, natural + (this.objetivo.en(v.blockY(iy)) - natural) * peso);
					}
				}
			}
		}
	}
}
