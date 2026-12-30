package gg.calvos.craft.ciudad;

import gg.calvos.craft.juego.Bases;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;

/**
 * Geometría de la ciudad: funciones puras sobre coordenadas, sin tocar el mundo.
 * Cambiar estos números o las parcelas con un mundo ya generado descoloca las parcelas existentes.
 */
public final class Plano {
	/** Altura del terreno en el borde de la ciudad, donde se funde con el mundo. */
	public static final int SUELO = 72;
	/** Fin de la cuadrícula de calles; a partir de aquí empieza el muro. */
	public static final int BORDE = 220;
	public static final int MURALLA = BORDE + 5;
	/** Hasta aquí llega el boceto de la ciudad. */
	public static final int LLANO = 256;
	/** Aquí el terreno natural ya manda del todo. */
	public static final int MEZCLA = LLANO + 130;
	/** Por donde ha crecido, el dibujo sobresale un poco más, para acabar en un chunk entero. */
	private static final int RESTO = 8;

	/** Los dos lados por los que ha crecido la ciudad. */
	enum Lado {
		/** El barrio norte: crece el NORTE de herramientas/ciudad/norte.py. */
		NORTE("barrio norte", 120, "relieve.bin", "antes-del-barrio-norte"),
		/** El barrio de las Artes: crece el SUR de herramientas/ciudad/sur.py. */
		SUR("barrio de las Artes", 280, "relieve-sur.bin", "antes-del-barrio-de-las-artes");

		final String nombre;
		private final int crece;
		/** Los archivos que deja su obra junto al mundo: las alturas del terreno que había y la copia de seguridad. */
		final String relieve;
		final String copia;

		/** Falso en un mundo de antes de ese barrio, hasta que {@link Obras} lo construye. Lo leen también los hilos que generan terreno. */
		private volatile boolean hecho = true;
		/** Si alrededor del barrio el terreno es el que había antes de construirlo, y no uno hecho a su medida. */
		private volatile boolean terrenoDeAntes;

		Lado(String nombre, int crece, String relieve, String copia) {
			this.nombre = nombre;
			this.crece = crece;
			this.relieve = relieve;
			this.copia = copia;
		}

		void poner(boolean hecho, boolean terrenoDeAntes) {
			this.terrenoDeAntes = terrenoDeAntes;
			this.hecho = hecho;
		}

		boolean hecho() {
			return this.hecho;
		}

		/** Hasta dónde llega el dibujo por este lado. */
		int llano() {
			return LLANO + this.crece + RESTO;
		}

		/** Hasta dónde llega la muralla por este lado cuando el barrio está hecho. */
		int muralla() {
			return MURALLA + this.crece;
		}

		private int ahora() {
			return this.hecho ? this.crece : 0;
		}

		private int terreno() {
			return this.hecho && !this.terrenoDeAntes ? this.crece + RESTO : 0;
		}

		/** Lo lejos que queda hacia este lado; las dos mitades de la ciudad miden igual. */
		int lejos(int z) {
			return this == NORTE ? -z - 1 : z;
		}

		/** La fila que queda a esa distancia. */
		int z(int lejos) {
			return this == NORTE ? -lejos - 1 : lejos;
		}

		/** Si la parcela es de este barrio. */
		boolean tiene(Parcela p) {
			return this.lejos(p.minZ) >= BORDE;
		}

		/** Terreno que no era de la ciudad antes de crecer por aquí, y que ahora lo es o la rodea. */
		boolean esNueva(int x, int z) {
			int lejos = this.lejos(z), ancho = this.ancho(x);
			return lejos >= 0 && lejos < this.llano() && ancho < LLANO && Math.max(ancho, lejos) >= MURALLA && (Math.max(ancho, lejos - this.crece) < MURALLA || lejos >= LLANO);
		}

		private int ancho(int x) {
			return x < 0 ? -x - 1 : x;
		}
	}

	public static final BlockPos SPAWN = spawn();

	/** Cada jugador puede tener una de cada tamaño, y se consiguen en este orden. */
	public enum Tamano {
		PEQUENA("pequeña", 0), MEDIANA("mediana", 3000), GRANDE("grande", 15000);

		public final String nombre;
		/** En monedas; la primera es un regalo. */
		public final int precio;

		Tamano(String nombre, int precio) {
			this.nombre = nombre;
			this.precio = precio;
		}
	}

	/** {@code y} es la altura del césped. */
	public record Parcela(int id, Tamano tamano, int minX, int y, int minZ, int lado) {
		public int maxX() {
			return this.minX + this.lado - 1;
		}

		public int maxZ() {
			return this.minZ + this.lado - 1;
		}

		/** El centro de la entrada: el camino ocupa este bloque y el de su izquierda. */
		public BlockPos umbral() {
			return new BlockPos(this.minX + this.lado / 2, this.y + 1, this.maxZ() + 1);
		}

		/** El baúl morado que activa el modo creativo, a la derecha del camino. */
		public BlockPos baul() {
			return this.umbral().east();
		}

		/** Punto de llegada: al sur y mirando a la parcela, a la distancia en que se lee la placa, salvo que ahí haya un desnivel. */
		public BlockPos entrada() {
			for (int lejos = 3;; lejos--) {
				BlockPos p = this.umbral().offset(-1, 0, lejos);
				int suelo = Boceto.pisar(p.getX(), p.getY(), p.getZ());
				if (lejos == 1 || Math.abs(suelo - p.getY()) <= 1) {
					return p.atY(suelo);
				}
			}
		}
	}

	/** Parcela de cada columna de la ciudad, o null. */
	private static final int LARGO = 2 * BORDE + Lado.NORTE.crece + Lado.SUR.crece;
	private static final Parcela[] POR_COLUMNA = new Parcela[2 * BORDE * LARGO];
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
			Parcela p = new Parcela(
				o.get("id").getAsInt(), Tamano.values()[o.get("t").getAsInt()], o.get("x").getAsInt(), o.get("y").getAsInt(), o.get("z").getAsInt(), o.get("l").getAsInt()
			);
			for (int x = p.minX; x <= p.maxX(); x++) {
				for (int z = p.minZ; z <= p.maxZ(); z++) {
					POR_COLUMNA[(x + BORDE) * LARGO + z + BORDE + Lado.NORTE.crece] = p;
				}
			}
			lista.add(p);
		}
		return List.copyOf(lista);
	}

	/** Si la parcela ya forma parte de la ciudad: las de los barrios nuevos, solo cuando están construidos. */
	public static boolean existe(Parcela p) {
		return (Lado.NORTE.hecho || !Lado.NORTE.tiene(p)) && (Lado.SUR.hecho || !Lado.SUR.tiene(p));
	}

	/** Distancia al centro medida en cuadrados. Al norte y al sur se descuenta lo que ha crecido la ciudad, así que la muralla queda siempre a la misma. */
	public static int radio(int x, int z) {
		return radio(x, z, Lado.NORTE.ahora(), Lado.SUR.ahora());
	}

	/** Como {@link #radio(int, int)}, pero contando ya con los barrios que falten por construir. */
	public static int radioAcabada(int x, int z) {
		return radio(x, z, Lado.NORTE.crece, Lado.SUR.crece);
	}

	private static int radio(int x, int z, int norte, int sur) {
		// La cuadrícula es [-n, n-1]; se simetriza para que ambos lados midan igual.
		return Math.max(x < 0 ? -x - 1 : x, z < 0 ? -z - 1 - norte : z - sur);
	}

	public static boolean enCiudad(int x, int z) {
		return radio(x, z) < MURALLA;
	}

	public static Parcela parcelaEn(int x, int z) {
		return radio(x, z) >= BORDE ? null : POR_COLUMNA[(x + BORDE) * LARGO + z + BORDE + Lado.NORTE.crece];
	}

	/** 0 = suelo público, >0 = parcela, -1 = fuera de la ciudad. Dos bloques con zona distinta no deben influirse. */
	public static int zona(int x, int z) {
		if (!enCiudad(x, z)) {
			return -1;
		}
		Parcela p = parcelaEn(x, z);
		return p == null ? 0 : p.id;
	}

	/** Si lo que pasa en un bloque puede afectar al otro. Fuera del mundo normal no hay zonas. */
	public static boolean mismaZona(Level nivel, BlockPos a, BlockPos b) {
		return nivel.dimension() != Level.OVERWORLD || Bases.zona(nivel, a.getX(), a.getZ()) == Bases.zona(nivel, b.getX(), b.getZ());
	}

	/** El sitio más cercano que ya es campo abierto, bien pasada la muralla. */
	public static BlockPos fuera(BlockPos p) {
		int r = radio(p.getX(), p.getZ());
		int lejos = LLANO + 40;
		if (r >= lejos) {
			return p;
		}
		int x = p.getX(), z = p.getZ(), norte = Lado.NORTE.ahora(), sur = Lado.SUR.ahora();
		if (Math.abs(x) >= (z < 0 ? -z - norte : z - sur)) {
			return new BlockPos(x < 0 ? -lejos : lejos, p.getY(), z);
		}
		return new BlockPos(x, p.getY(), z < 0 ? -lejos - norte : lejos + sur);
	}

	/** Cuánto pesa la ciudad sobre el terreno natural: 1 dentro, 0 lejos, transición suave entre medias. */
	public static float peso(int x, int z) {
		int norte = Lado.NORTE.terreno(), sur = Lado.SUR.terreno();
		if (radio(x, z, norte, sur) <= LLANO) {
			return 1.0F;
		}
		// Fuera del dibujo, distancia redondeada para que la transición no dibuje esquinas.
		double dx = Math.max(0, Math.abs(x) - LLANO);
		double dz = Math.max(0, (z < 0 ? -z - norte : z - sur) - LLANO);
		double d = Math.sqrt(dx * dx + dz * dz) / (MEZCLA - LLANO);
		return d >= 1.0 ? 0.0F : (float) (1.0 - Mth.smoothstep((float) d));
	}
}
