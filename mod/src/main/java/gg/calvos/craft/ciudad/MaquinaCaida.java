package gg.calvos.craft.ciudad;

import com.google.gson.JsonElement;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/**
 * Lo que se ve de La Caída (herramientas/esculpir_maquinas.py): un tablero de clavos por el que baja una bola hasta su casilla. Pueden caer a la vez las de varios jugadores.
 * Las reglas y los premios están en {@link gg.calvos.craft.juego.Caida}. En Bedrock la bola la mueve el propio juego, con estas mismas cuentas: ver «caida» en herramientas/generar_bedrock.py.
 */
public final class MaquinaCaida {
	static final float TALLA = 1.42F, CABE = 0.8F;
	/** Lo que ocupa, en bloques. */
	private static final double ANCHO = 4.2, FONDO = 1.42, ALTO = 5;
	/** Las filas de clavos; lo que se separan; la altura de la primera y lo que baja cada una; y dónde se queda la bola. */
	public static final int FILAS = 12;
	static final float PASO_X = 2.923077F, PRIMERA = 44, BAJA = 2.3F, SUELO = 15.2F;
	/** La bola: lo que mide, lo que sobresale, la altura a la que toca el clavo y desde la que sale. */
	private static final float RADIO = 1.25F, SALE = 2.6F, ENCIMA = 1.5F, ARRIBA = 49.5F;
	/** La placa con el precio y «Ver los premios»: lados, alturas y lo que sobresale. Enseña los premios entera, para que nadie pague sin querer. */
	private static final float[] PLACA = {-15, 15, 0.8F, 5.6F, 7.6F};

	/** Lo que tarda en llegar al primer clavo, en pasar de uno a otro y en caer en su casilla; y lo que se queda en ella. */
	public static final int ENTRA = 9, SALTO = 4, CAE = 8, QUEDA = 26;
	/** Lo que sube en cada salto, en puntos. */
	private static final float BOTA = 1.5F;

	private static final List<MaquinaCaida> TODAS = new ArrayList<>();

	private final Puesto sitio;
	private final Puesto monedas;
	private final ServerLevel nivel;
	private final List<Bola> bolas = new ArrayList<>();

	private MaquinaCaida(ServerLevel nivel, Puesto sitio) {
		this.nivel = nivel;
		this.sitio = sitio;
		this.monedas = sitio.monedas(-1.6);
		sitio.cuerpo(nivel, "casino/caida", 0.6F);
	}

	static void preparar(ServerLevel nivel) {
		TODAS.clear();
		for (JsonElement e : Boceto.DATOS.getAsJsonObject("casino").getAsJsonArray("caidas")) {
			TODAS.add(new MaquinaCaida(nivel, Puesto.de(e.getAsJsonObject(), TALLA, CABE)));
		}
	}

	public static List<MaquinaCaida> todas() {
		return TODAS;
	}

	/** Cuándo está en su casilla. */
	public static int llega() {
		return ENTRA + SALTO * (FILAS - 1) + CAE;
	}

	/** Dónde está la bola, en puntos: lado y alto. @param camino un bit por clavo, desde el primero: 1, a la derecha */
	private static double[] donde(int camino, double tic) {
		if (tic < ENTRA) {
			double u = Math.max(0, tic / ENTRA);
			return new double[] {0, ARRIBA + (PRIMERA + ENCIMA - ARRIBA) * u * u};
		}
		int fila = (int) Math.min(FILAS - 1, (tic - ENTRA) / SALTO);
		double lado = PASO_X * (Integer.bitCount(camino & (1 << fila) - 1) - fila / 2.0), alto = PRIMERA + ENCIMA - BAJA * fila, va = (camino >> fila & 1) - 0.5;
		boolean ultima = fila == FILAS - 1;
		double u = Math.min(1, (tic - ENTRA - fila * SALTO) / (ultima ? CAE : SALTO)), baja = ultima ? alto - SUELO : BAJA;
		return new double[] {lado + PASO_X * va * Math.min(1, u * (ultima ? 2 : 1)), alto - baja * (ultima ? u * u : u) + 4 * BOTA * u * (1 - u)};
	}

	/** Una bola en el tablero. */
	public final class Bola {
		public final UUID quien;
		private final int camino;
		private final Adorno.Figura figura;
		private final FigurasBedrock.Ancla enBedrock;
		private Adorno.Figura brillo;
		private int t;

		private Bola(UUID quien, int camino) {
			this.quien = quien;
			this.camino = camino;
			Vec3 p = MaquinaCaida.this.sitio.en(0, 24, 0);
			this.figura = Puesto.figura(MaquinaCaida.this.nivel, "casino/bola", 3, Puesto.PLENA, 0.5F, this.postura(0));
			this.figura.setPos(p.x, p.y - 3, p.z);
			Vida.pasajera(MaquinaCaida.this.nivel, this.figura);
			this.enBedrock = new FigurasBedrock.Ancla(MaquinaCaida.this.nivel, "caida").con("giro", MaquinaCaida.this.sitio.giro()).con("camino", camino).poner(p.x, p.y, p.z);
		}

		private com.mojang.math.Transformation postura(double tic) {
			double[] d = donde(this.camino, tic);
			double fin = llega() + QUEDA, escala = Math.clamp((fin - tic) / 5, 0, 1);
			return MaquinaCaida.this.sitio.postura(3, d[0], d[1] - 24, SALE, 0, 0, -tic * 13, RADIO * TALLA / 3.7 * escala);
		}

		/** Si en ese tic toca un clavo, cuál; si no, -1. */
		public int clavo() {
			int n = this.t - ENTRA;
			return n >= 0 && n % SALTO == 0 && n / SALTO < FILAS ? n / SALTO : -1;
		}

		public MaquinaCaida maquina() {
			return MaquinaCaida.this;
		}

		/** La casilla en la que entra, desde la izquierda. */
		public int cual() {
			return Integer.bitCount(this.camino);
		}

		/** Los tics que lleva. */
		public int tic() {
			return this.t;
		}

		/** Avanza un tic. @return si ha terminado */
		public boolean tick() {
			int n = this.t++;
			this.figura.mover(this.postura(n + 2), 2);
			if (n == llega()) {
				Puesto s = MaquinaCaida.this.sitio;
				Vec3 p = s.en(PASO_X * (this.cual() - FILAS / 2.0), 8.4, 4.6);
				this.brillo = Puesto.figura(MaquinaCaida.this.nivel, "casino/casilla", 1, Puesto.PLENA, 0.5F, s.postura(0, 0, 0, 0, 0, 0, 0, s.escala()));
				this.brillo.setPos(p);
				Vida.pasajera(MaquinaCaida.this.nivel, this.brillo);
			}
			if (this.brillo != null && n % 6 == 3) { // parpadea
				this.brillo.mover(MaquinaCaida.this.sitio.postura(0, 0, 0, 0, 0, 0, 0, n / 6 % 2 == 0 ? 0 : MaquinaCaida.this.sitio.escala()), 2);
			}
			if (n < llega() + QUEDA) {
				return false;
			}
			this.quitar();
			return true;
		}

		private void quitar() {
			this.figura.discard();
			this.enBedrock.discard();
			if (this.brillo != null) {
				this.brillo.discard();
			}
			MaquinaCaida.this.bolas.remove(this);
		}

		/** Encima de su casilla. */
		public Vec3 casilla() {
			return MaquinaCaida.this.sitio.en(PASO_X * (this.cual() - FILAS / 2.0), SUELO + 4, 7);
		}
	}

	/** Suelta una bola. @param camino un bit por clavo, desde el primero: 1, a la derecha */
	public Bola soltar(UUID quien, int camino) {
		Bola b = new Bola(quien, camino);
		this.bolas.add(b);
		return b;
	}

	public int cuantas() {
		return this.bolas.size();
	}

	// --- Lo que salta ------------------------------------------------------------------------------------------------

	public void pagar(UUID quien, int cuantas) {
		Lluvia.pagar(this.nivel, this.monedas, quien, cuantas);
	}

	public void dar(UUID quien, int cuantas) {
		Lluvia.ganar(this.nivel, this.monedas, quien, cuantas, null, (int) (9 * TALLA));
	}

	public void chispas(Vec3 p, int cuantas) {
		this.nivel.sendParticles(ParticleTypes.FIREWORK, p.x, p.y, p.z, cuantas, 0.15, 0.15, 0.1, 0.12);
	}

	// --- Dónde está -----------------------------------------------------------------------------------------------------

	/** Hacia dónde mira: los carteles que salen delante miran igual. */
	public float rumbo() {
		return this.sitio.giro();
	}

	/** Delante del tablero, para los sonidos. */
	public Vec3 delante() {
		return this.sitio.en(0, 24, 8);
	}

	/** En medio del tablero, para la tirada gratis: por encima de lo que se gana y se ve también de cerca. */
	public Vec3 centro() {
		return this.sitio.en(0, 32.5, 9);
	}

	/** Encima del rótulo, donde se celebran los grandes premios. */
	public Vec3 encima() {
		return this.sitio.en(0, 58.6, 3);
	}

	/** Donde se ve lo que cuesta. */
	public Vec3 junto() {
		return this.sitio.en(13, 20, 9);
	}

	public boolean es(int x, int y, int z) {
		return this.sitio.es(x, y, z, ANCHO, FONDO, ALTO);
	}

	/** @param y la altura del bloque que toca */
	public boolean tabla(ServerPlayer j, int y) {
		return this.sitio.placa(j, y, PLACA);
	}
}
