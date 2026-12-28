package gg.calvos.craft.ciudad;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;

/**
 * Geometría de la ciudad: funciones puras sobre coordenadas, sin tocar el mundo.
 * Cambiar estos números o las parcelas con un mundo ya generado descoloca las parcelas existentes.
 */
public final class Plano {
	/** Altura del terreno en el borde de la ciudad, donde se funde con el mundo. */
	public static final int SUELO = 72;
	public static final int LADO_PARCELA = 32;
	public static final int CELDA = 40;
	public static final int CELDAS = 5;
	/** Fin de la cuadrícula de calles; a partir de aquí empieza la muralla. */
	public static final int BORDE = CELDA * CELDAS + CELDA / 2;
	public static final int MURALLA = BORDE + 5;
	/** Hasta aquí llega el boceto de la ciudad. */
	public static final int LLANO = 256;
	/** Aquí el terreno natural ya manda del todo. */
	public static final int MEZCLA = LLANO + 130;

	public static final BlockPos SPAWN = spawn();

	/** {@code y} es la altura del césped. */
	public record Parcela(int id, int minX, int y, int minZ) {
		public int maxX() {
			return this.minX + LADO_PARCELA - 1;
		}

		public int maxZ() {
			return this.minZ + LADO_PARCELA - 1;
		}

		public BlockPos cartel() {
			return new BlockPos(this.minX + LADO_PARCELA / 2, this.y + 1, this.maxZ() + 1);
		}

		/** Punto de llegada: en la acera sur, junto al cartel y mirando a la parcela. */
		public BlockPos entrada() {
			BlockPos p = this.cartel().offset(-2, 0, 2);
			return p.atY(Boceto.pisar(p.getX(), p.getY(), p.getZ()));
		}
	}

	private static final Parcela[][] POR_CELDA = new Parcela[CELDAS * 2 + 1][CELDAS * 2 + 1];
	public static final List<Parcela> PARCELAS = crear();

	private Plano() {
	}

	private static BlockPos spawn() {
		JsonObject o = Boceto.DATOS.getAsJsonObject("spawn");
		return new BlockPos(o.get("x").getAsInt(), o.get("y").getAsInt(), o.get("z").getAsInt());
	}

	private static List<Parcela> crear() {
		List<Parcela> lista = new ArrayList<>();
		for (JsonElement e : Boceto.DATOS.getAsJsonArray("parcelas")) {
			JsonObject o = e.getAsJsonObject();
			Parcela p = new Parcela(o.get("id").getAsInt(), o.get("x").getAsInt(), o.get("y").getAsInt(), o.get("z").getAsInt());
			POR_CELDA[Math.floorDiv(p.minX + CELDA / 2, CELDA) + CELDAS][Math.floorDiv(p.minZ + CELDA / 2, CELDA) + CELDAS] = p;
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
