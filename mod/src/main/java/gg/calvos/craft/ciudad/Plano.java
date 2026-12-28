package gg.calvos.craft.ciudad;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;

/**
 * Geometría de la ciudad: funciones puras sobre coordenadas, sin tocar el mundo.
 * Cambiar estos números con un mundo ya generado descoloca las parcelas existentes.
 */
public final class Plano {
	/** Altura del bloque de suelo; se camina en SUELO + 1. */
	public static final int SUELO = 72;
	public static final int LADO_PARCELA = 32;
	public static final int CELDA = 40;
	public static final int CELDAS = 5;
	public static final int PLAZA = 60;
	/** Fin de la cuadrícula de calles; a partir de aquí empieza la muralla. */
	public static final int BORDE = CELDA * CELDAS + CELDA / 2;
	public static final int MURALLA = BORDE + 5;
	/** Dentro de este radio el terreno es completamente llano. */
	public static final int LLANO = MURALLA + 24;
	/** Aquí el terreno natural ya manda del todo. */
	public static final int MEZCLA = LLANO + 130;

	public static final BlockPos SPAWN = new BlockPos(0, SUELO + 1, 12);

	public record Parcela(int id, int minX, int minZ) {
		public int maxX() {
			return this.minX + LADO_PARCELA - 1;
		}

		public int maxZ() {
			return this.minZ + LADO_PARCELA - 1;
		}

		public BlockPos cartel() {
			return new BlockPos(this.minX + LADO_PARCELA / 2, SUELO + 1, this.maxZ() + 1);
		}

		/** Punto de llegada: en la acera sur, junto al cartel y mirando a la parcela. */
		public BlockPos entrada() {
			return this.cartel().offset(-2, 0, 1);
		}
	}

	private static final Parcela[][] POR_CELDA = new Parcela[CELDAS * 2 + 1][CELDAS * 2 + 1];
	public static final List<Parcela> PARCELAS = crear();

	private Plano() {
	}

	private static List<Parcela> crear() {
		record Celda(int i, int j) {
		}
		List<Celda> celdas = new ArrayList<>();
		for (int i = -CELDAS; i <= CELDAS; i++) {
			for (int j = -CELDAS; j <= CELDAS; j++) {
				boolean plaza = Math.max(Math.abs(i), Math.abs(j)) <= 1;
				if (i != 0 && j != 0 && !plaza) {
					celdas.add(new Celda(i, j));
				}
			}
		}
		// Las primeras parcelas son las más cercanas a la plaza, para que la ciudad crezca desde el centro.
		celdas.sort(Comparator.<Celda>comparingInt(c -> c.i * c.i + c.j * c.j).thenComparingDouble(c -> Math.atan2(c.j, c.i)));
		List<Parcela> lista = new ArrayList<>();
		for (Celda c : celdas) {
			Parcela p = new Parcela(lista.size() + 1, c.i * CELDA - LADO_PARCELA / 2, c.j * CELDA - LADO_PARCELA / 2);
			POR_CELDA[c.i + CELDAS][c.j + CELDAS] = p;
			lista.add(p);
		}
		return List.copyOf(lista);
	}

	public static int radio(int x, int z) {
		// La cuadrícula es [-n, n-1]; se simetriza para que ambos lados midan igual.
		return Math.max(x < 0 ? -x - 1 : x, z < 0 ? -z - 1 : z);
	}

	public static boolean enCiudad(int x, int z) {
		return radio(x, z) < MURALLA;
	}

	public static boolean enParcelaLocal(int x, int z) {
		return Math.floorMod(x + CELDA / 2, CELDA) - 4 >= 0
			&& Math.floorMod(x + CELDA / 2, CELDA) - 4 < LADO_PARCELA
			&& Math.floorMod(z + CELDA / 2, CELDA) - 4 >= 0
			&& Math.floorMod(z + CELDA / 2, CELDA) - 4 < LADO_PARCELA;
	}

	public static Parcela parcelaEn(int x, int z) {
		if (radio(x, z) >= BORDE || !enParcelaLocal(x, z)) {
			return null;
		}
		return POR_CELDA[Math.floorDiv(x + CELDA / 2, CELDA) + CELDAS][Math.floorDiv(z + CELDA / 2, CELDA) + CELDAS];
	}

	/** 0 = suelo público, >0 = parcela, -1 = fuera de la ciudad. Dos bloques con zona distinta no deben influirse. */
	public static int zona(int x, int z) {
		if (!enCiudad(x, z)) {
			return -1;
		}
		Parcela p = parcelaEn(x, z);
		return p == null ? 0 : p.id;
	}

	/** Cuánto pesa la ciudad sobre el terreno natural: 1 dentro, 0 lejos, transición suave entre medias. */
	public static float peso(int x, int z) {
		int r = radio(x, z);
		if (r <= LLANO) {
			return 1.0F;
		}
		// Fuera del cuadrado, distancia redondeada para que la transición no dibuje esquinas.
		double dx = Math.max(0, Math.abs(x) - LLANO);
		double dz = Math.max(0, Math.abs(z) - LLANO);
		double d = Math.sqrt(dx * dx + dz * dz) / (MEZCLA - LLANO);
		return d >= 1.0 ? 0.0F : (float) (1.0 - Mth.smoothstep((float) d));
	}
}
