package gg.calvos.craft;

import it.unimi.dsi.fastutil.HashCommon;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.MobSpawnSettings;

/**
 * Qué criaturas salen en cada sitio. El juego lo pregunta miles de veces en cada tic, y dos o tres seguidas para el mismo
 * punto. Lithostitched repasa todas sus reglas cada vez, pero solo depende del bioma y del momento: con calcularlo una
 * vez por bioma y tic basta. El bioma de cada punto también se recuerda, porque casi todas las criaturas están quietas.
 */
public final class CriaturasDelBioma {
	private static final int PUNTOS = 8192;
	/** Cada cuántos tics se olvidan los biomas, por si un administrador los cambia. */
	private static final int OLVIDAR = 1200;
	private static final Map<ServerLevel, CriaturasDelBioma> POR_MUNDO = new IdentityHashMap<>();
	private static CriaturasDelBioma ultimo;

	private final ServerLevel nivel;
	private final Map<Biome, MobSpawnSettings> sabido = new IdentityHashMap<>();
	private int tic = -1;
	private final long[] puntos = new long[PUNTOS];
	@SuppressWarnings("unchecked")
	private final Holder<Biome>[] biomas = new Holder[PUNTOS];
	private int olvidado;

	private CriaturasDelBioma(ServerLevel nivel) {
		this.nivel = nivel;
	}

	private static CriaturasDelBioma de(ServerLevel nivel) {
		CriaturasDelBioma d = ultimo;
		if (d == null || d.nivel != nivel) {
			d = ultimo = POR_MUNDO.computeIfAbsent(nivel, CriaturasDelBioma::new);
		}
		return d;
	}

	public static Holder<Biome> bioma(ServerLevel nivel, BlockPos p) {
		return nivel.getServer().isSameThread() ? de(nivel).bioma(p) : nivel.getBiome(p);
	}

	public static MobSpawnSettings en(ServerLevel nivel, BlockPos p, Supplier<MobSpawnSettings> original) {
		return nivel.getServer().isSameThread() ? de(nivel).criaturas(p, original) : original.get();
	}

	private Holder<Biome> bioma(BlockPos p) {
		int ahora = this.nivel.getServer().getTickCount();
		if (ahora - this.olvidado >= OLVIDAR) {
			Arrays.fill(this.biomas, null);
			this.olvidado = ahora;
		}
		long punto = p.asLong();
		int i = (int) HashCommon.mix(punto) & PUNTOS - 1;
		Holder<Biome> b = this.biomas[i];
		if (b == null || this.puntos[i] != punto) {
			b = this.nivel.getBiome(p);
			this.biomas[i] = b;
			this.puntos[i] = punto;
		}
		return b;
	}

	private MobSpawnSettings criaturas(BlockPos p, Supplier<MobSpawnSettings> original) {
		int ahora = this.nivel.getServer().getTickCount();
		if (this.tic != ahora) {
			this.sabido.clear();
			this.tic = ahora;
		}
		Biome b = this.bioma(p).value();
		MobSpawnSettings r = this.sabido.get(b);
		if (r == null) {
			r = original.get();
			this.sabido.put(b, r);
		}
		return r;
	}
}
