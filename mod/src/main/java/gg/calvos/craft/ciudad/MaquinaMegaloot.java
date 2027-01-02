package gg.calvos.craft.ciudad;

import com.google.gson.JsonElement;
import com.mojang.math.Transformation;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.IntUnaryOperator;
import java.util.stream.IntStream;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * Lo que se ve de una Megaloot (herramientas/esculpir_maquinas.py): el cofre se cierra, giran los cinco rodillos y cada corona seguida sube el premio un nivel. Al final se abre y enseña lo que ha tocado.
 * Las reglas y los premios están en {@link gg.calvos.craft.juego.Megaloot}. En Bedrock los movimientos los hace el propio juego, con estas mismas cuentas: ver «megaloot» en herramientas/generar_bedrock.py.
 */
public final class MaquinaMegaloot {
	static final float TALLA = 1.76F, CABE = 0.89F;
	/** Lo que ocupa, en bloques. */
	private static final double ANCHO = 6, FONDO = 4, ALTO = 5;
	/** Hasta dónde se dibuja, en tramos de 64 bloques: desde el puente de la entrada se ve con su botín. */
	private static final float LEJOS = 0.85F;
	public static final int RODILLOS = 5, CARAS = 8;
	/** Las caras de cada rodillo que llevan corona. Cuantas menos, más alto es el nivel. */
	static final int[][] CORONAS = {{0, 2, 4, 6}, {0, 2, 4, 6}, {0, 3, 5}, {0, 4}, {0}};
	/** El centro de los rodillos: altura, lo que se adelanta, lo que se separan y su radio. */
	private static final float RODILLO = 15.1F, SALE = 5.6F, ENTRE = 5.36F, RADIO = 6.3F;
	/** La bisagra de la tapa: altura y lo que se adelanta; y los grados que se abre. */
	private static final float[] BISAGRA = {24.2F, -11.2F};
	private static final float ABIERTA = 62;
	/** Lo que se hunde el tesoro para que cierre la tapa. */
	private static final float HUNDE = 10;
	/** La placa con el precio y «Ver los premios»: lados, alturas y lo que sobresale. Enseña los premios entera, para que nadie pague sin querer. */
	private static final float[] PLACA = {-14.6F, 14.6F, 5.2F, 9.6F, 12.8F};

	/** Lo que tarda en cerrarse, cuándo para cada rodillo mientras salen coronas y cada cuánto paran los demás cuando ya no. */
	static final int CIERRA = 8, SIGUEN = 5;
	static final int[] PARA = {26, 42, 62, 86, 114};
	private static final int[] PASAN = {16, 24, 40, 56, 72};
	private static final double FRENA = 1.5;
	/** Desde que para el último rodillo hasta que se abre; con un premio épico o mejor, antes tiembla. */
	static final int ESPERA = 5, TIEMBLA = 26, ABRE = 9;
	/** Lo que tarda el premio en salir y en irse, y cuánto se queda según su nivel. */
	public static final int ASOMA = 16, SE_VA = 8;
	public static final int[] QUEDA = {16, 22, 32, 60, 90};
	/** De dónde sale el premio y dónde se queda: altura y lo que se adelanta. Y lo que miden los rayos que lleva detrás. */
	private static final float[] DENTRO = {25, 0}, FUERA = {19.5F, 16};
	private static final float[] RAYOS = {0, 0.5F, 0.66F, 0.9F, 1.2F};
	/** Desde el nivel en que el cofre tiembla y saltan cohetes. */
	public static final int EPICO = 3;

	private static final List<MaquinaMegaloot> TODAS = new ArrayList<>();

	private final Puesto sitio;
	private final Puesto monedas;
	private final Vida.Pieza tapa;
	private final Vida.Pieza botin;
	private final Vida.Pieza[] rodillos = new Vida.Pieza[RODILLOS];
	private final Vida.Pieza luces;
	private final Vida.Pieza enBedrock;
	private final int[] cara = {0, 0, 0, 0, 0}, antes = {0, 0, 0, 0, 0}, para = PARA.clone();
	private int tiradas;
	private int nivel;
	private int t = Integer.MAX_VALUE;
	/** Lo que se enseña al abrirse: un objeto o, si es null, monedas. */
	private ItemStack premio;
	private Adorno.Figura sacado;
	private Adorno.Figura rayos;
	private Objeto objeto;

	private MaquinaMegaloot(ServerLevel nivel, Puesto sitio) {
		this.sitio = sitio;
		this.monedas = sitio.monedas(8.4);
		float escala = sitio.escala();
		sitio.cuerpo(nivel, "casino/mega", LEJOS);
		this.botin = sitio.pieza(nivel, "casino/mega_botin", sitio.en(0, 24 / CABE, 0), 1.5F * escala, Puesto.PLENA, LEJOS, medio -> this.botin(1));
		this.tapa = sitio.pieza(nivel, "casino/mega_tapa", sitio.en(0, BISAGRA[0], BISAGRA[1]), 2.9F, Puesto.PLENA, LEJOS, medio -> this.tapa(1, 0));
		for (int i = 0; i < RODILLOS; i++) {
			int n = i;
			this.rodillos[i] = sitio.pieza(nivel, "casino/rodillo_" + i, sitio.en((i - 2) * ENTRE, RODILLO, SALE), 0.9F, Puesto.PLENA, LEJOS, medio -> this.rodillo(this.cara[n]));
		}
		this.luces = sitio.pieza(nivel, "casino/luces_5", sitio.en(0, 24 / CABE, 0), 1.5F * escala, Puesto.PLENA, 0.5F, medio -> this.luces(false));
		Vec3 p = sitio.en(0, 24 / CABE, 0);
		this.enBedrock = Vida.poner(p.x, p.y, p.z, () -> new FigurasBedrock.Ancla(nivel, "megaloot").con("giro", sitio.giro()).con("tirada", this.tiradas).con("nivel", this.nivel).con("monedas", 0)
			.con("a", this.vista(0)).con("b", this.vista(1)).con("c", this.vista(2)).con("d", this.vista(3)).con("e", this.vista(4)));
	}

	static void preparar(ServerLevel nivel) {
		TODAS.clear();
		for (JsonElement e : Boceto.DATOS.getAsJsonObject("casino").getAsJsonArray("megaloot")) {
			TODAS.add(new MaquinaMegaloot(nivel, Puesto.de(e.getAsJsonObject(), TALLA, CABE)));
		}
	}

	public static List<MaquinaMegaloot> todas() {
		return TODAS;
	}

	private int vista(int i) {
		return Math.floorMod(this.cara[i], CARAS);
	}

	// --- Las posturas ---------------------------------------------------------------------------------------------

	private static double suave(double u) {
		u = Math.clamp(u, 0, 1);
		return u * u * (3 - 2 * u);
	}

	/** Se pasa un poco y vuelve. */
	private static double salta(double u) {
		u = Math.clamp(u, 0, 1) - 1;
		return 1 + 2.6 * u * u * u + 1.6 * u * u;
	}

	private Transformation rodillo(double cara) {
		return this.sitio.postura(0.9F, 0, 0, 0, cara % CARAS * 360 / CARAS, 0, 0, this.sitio.escala());
	}

	/** @param abierta de 0 a 1 @param tiembla en grados */
	private Transformation tapa(double abierta, double tiembla) {
		return this.sitio.postura(2.9F, 0, 0, 0, -(ABIERTA * abierta + tiembla), 0, 0, this.sitio.escala());
	}

	private Transformation botin(double fuera) {
		return this.sitio.postura(1.5F * this.sitio.escala(), 0, HUNDE * (fuera - 1), 0, 0, 0, 0, this.sitio.escala());
	}

	private Transformation luces(boolean se) {
		return this.sitio.postura(1.5F * this.sitio.escala(), 0, 0, 0, 0, 0, 0, se ? this.sitio.escala() : 0);
	}

	/** @param tic desde que se abre */
	private double[] premio(double tic) {
		double u = suave(tic / ASOMA), fin = ASOMA + QUEDA[this.nivel], v = Math.clamp((tic - fin) / SE_VA, 0, 1);
		return new double[] {
			DENTRO[0] + (FUERA[0] - DENTRO[0]) * u + 4 * 9 * u * (1 - u) - 5 * v * v,
			DENTRO[1] + (FUERA[1] - DENTRO[1]) * u + 14 * v * v,
			360 * (1 - u) * (this.nivel >= EPICO ? 2 : 1) + 24 * Math.sin(Math.max(0, tic - ASOMA) * 0.13),
			Math.min(1, tic / 5) * Math.min(1, (1 - v) * 1.6)
		};
	}

	private Transformation sacado(double tic) {
		double[] p = this.premio(tic);
		return this.sitio.postura(1, 0, p[0], p[1], 0, p[2], 0, (this.nivel >= EPICO ? 0.92 : 0.74) * p[3]);
	}

	private Transformation rayos(double tic) {
		double[] p = this.premio(tic);
		double crece = salta((tic - 3) / 10) * p[3];
		return this.sitio.postura(2, 0, p[0], p[1] - 1.6, 0, 0, tic * 2.2 % 360, RAYOS[this.nivel] * crece);
	}

	// --- La tirada --------------------------------------------------------------------------------------------------

	/**
	 * @param caras la cara en la que para cada rodillo
	 * @param nivel el del premio: lleva una corona más que él
	 * @param premio lo que sale del cofre, o null si son monedas
	 */
	public void tirar(int[] caras, int nivel, ItemStack premio) {
		this.t = 0;
		this.nivel = nivel;
		this.premio = premio;
		this.tiradas = (this.tiradas + 1) % 256;
		for (int i = 0; i < RODILLOS; i++) {
			// El primero sin corona para como si nada; los siguientes ya no cuentan y paran seguidos.
			this.para[i] = i <= nivel + 1 ? PARA[i] : PARA[nivel + 1] + SIGUEN * (i - nivel - 1);
			this.antes[i] = this.vista(i);
			this.cara[i] = this.antes[i] + PASAN[i] + Math.floorMod(caras[i] - this.antes[i], CARAS);
			Puesto.decir(this.enBedrock, "abcde".substring(i, i + 1), caras[i]);
		}
		Puesto.decir(this.enBedrock, "nivel", nivel);
		Puesto.decir(this.enBedrock, "monedas", premio == null ? 1 : 0);
		Puesto.decir(this.enBedrock, "tirada", this.tiradas);
		Puesto.mover(this.luces, this.luces(false), 0);
	}

	/** Una cara al azar para cada rodillo: con corona hasta el del nivel y, a partir de ahí, sin ella. @param azar un número por debajo de otro */
	public static int[] caras(int nivel, IntUnaryOperator azar) {
		return IntStream.range(0, RODILLOS).map(i -> {
			int[] buenas = IntStream.range(0, CARAS).filter(c -> IntStream.of(CORONAS[i]).anyMatch(q -> q == c) == (i <= nivel)).toArray();
			return buenas[azar.applyAsInt(buenas.length)];
		}).toArray();
	}

	/** El rodillo que para en ese tic, o -1. */
	public int para(int tic) {
		for (int i = 0; i < RODILLOS; i++) {
			if (this.para[i] == tic) {
				return i;
			}
		}
		return -1;
	}

	/** Cuándo empieza a temblar el cofre, si tiembla. */
	public int tiembla() {
		return this.para[RODILLOS - 1] + ESPERA;
	}

	/** Cuándo se abre el cofre. */
	public int abre() {
		return this.tiembla() + (this.nivel >= EPICO ? TIEMBLA : 0);
	}

	/** Cuándo ha terminado de enseñar el premio. */
	public int termina() {
		return this.abre() + ASOMA + QUEDA[this.nivel] + SE_VA;
	}

	private double posicion(int i, double tic) {
		double u = Math.clamp(tic / this.para[i], 0, 1);
		return this.antes[i] + (this.cara[i] - this.antes[i]) * (1 - Math.pow(1 - u, FRENA));
	}

	/** Avanza un tic. */
	public void tick(ServerLevel nivel) {
		int n = this.t++, abre = this.abre();
		for (int i = 0; i <= this.nivel; i++) {
			if (n == this.para[i] && this.luces.viva()) { // Se enciende el marco de la corona que acaba de salir.
				((Adorno.Figura) this.luces.entidad).modelo("casino/luces_" + (i + 1));
				Puesto.mover(this.luces, this.luces(true), 0);
			}
		}
		if (n == abre) {
			this.sacar(nivel);
		}
		if (n >= this.termina()) {
			this.recoger();
			return;
		}
		if (n % Puesto.PASO != 0) {
			return;
		}
		double s = n + Puesto.LLEGA;
		if (n < CIERRA + 2) {
			double u = suave(s / CIERRA);
			Puesto.mover(this.tapa, this.tapa(1 - u, 0), Puesto.LLEGA);
			Puesto.mover(this.botin, this.botin(1 - Math.min(1, u * 1.5)), Puesto.LLEGA);
		} else if (n >= this.tiembla() && n < abre) {
			double u = (n - this.tiembla()) / (double) TIEMBLA;
			Puesto.mover(this.tapa, this.tapa(0, (n / Puesto.PASO % 2 == 0 ? 2 : 0) + 9 * u * (n / Puesto.PASO % 2)), Puesto.PASO);
		} else if (n >= abre && n < abre + ABRE + 2) {
			double u = salta((s - abre) / ABRE);
			Puesto.mover(this.tapa, this.tapa(u, 0), Puesto.LLEGA);
			Puesto.mover(this.botin, this.botin(u), Puesto.LLEGA);
		}
		for (int i = 0; i < RODILLOS; i++) {
			if (n < this.para[i] + Puesto.PASO) {
				Puesto.mover(this.rodillos[i], this.rodillo(this.posicion(i, s)), Puesto.LLEGA);
			}
		}
		if (this.sacado != null) {
			this.sacado.mover(this.sacado(s - abre), Puesto.LLEGA);
			if (this.rayos != null) {
				this.rayos.mover(this.rayos(s - abre), Puesto.LLEGA);
			}
			if (this.objeto != null) {
				double[] p = this.premio(n - abre);
				Vec3 q = this.sitio.en(0, p[0] - 3, p[1]);
				this.objeto.setPos(q.x, q.y, q.z);
				this.objeto.needsSync = true;
			}
		}
	}

	private void sacar(ServerLevel nivel) {
		this.recoger();
		Vec3 p = this.sitio.en(0, 0, 0);
		this.sacado = Puesto.figura(nivel, "suerte/moneda", 2, Puesto.PLENA, 0.5F, this.sacado(0));
		if (this.premio != null) {
			this.sacado.setItemStack(this.premio.copyWithCount(1));
		}
		this.sacado.setPos(p.x, p.y - 1, p.z);
		this.sacado.setHeight(6);
		Vida.pasajera(nivel, this.sacado);
		if (this.nivel > 0) {
			this.rayos = Puesto.figura(nivel, "casino/rayos_" + this.nivel, 3, Puesto.PLENA, 0.5F, this.rayos(0));
			this.rayos.setPos(p.x, p.y - 2, p.z);
			this.rayos.setHeight(8);
			Vida.pasajera(nivel, this.rayos);
		}
		if (this.premio != null) {
			this.objeto = new Objeto(nivel, this.premio.copyWithCount(1));
			Vec3 q = this.sitio.en(0, DENTRO[0], DENTRO[1]);
			this.objeto.setPos(q);
			Vida.pasajera(nivel, this.objeto);
		}
	}

	private void recoger() {
		for (var e : new net.minecraft.world.entity.Entity[] {this.sacado, this.rayos, this.objeto}) {
			if (e != null) {
				e.discard();
			}
		}
		this.sacado = this.rayos = null;
		this.objeto = null;
	}

	/** Un objeto suelto, solo para Bedrock, donde no hay otra manera de enseñar uno del juego. No se puede recoger. */
	private static final class Objeto extends ItemEntity {
		Objeto(ServerLevel nivel, ItemStack que) {
			super(EntityTypes.ITEM, nivel);
			this.setItem(que);
			this.setNeverPickUp();
			this.setUnlimitedLifetime();
			this.setNoGravity(true);
		}

		@Override
		public void tick() {
		}

		@Override
		public boolean broadcastToPlayer(ServerPlayer j) {
			return Adorno.esBedrock(j) && super.broadcastToPlayer(j);
		}

		@Override
		public boolean shouldBeSaved() {
			return false;
		}
	}

	// --- Lo que salta ------------------------------------------------------------------------------------------------

	/** Las monedas que mete quien juega. */
	public void pagar(ServerLevel nivel, UUID quien, int cuantas) {
		Lluvia.pagar(nivel, this.monedas, quien, cuantas);
	}

	/** Las monedas que saltan del cofre. */
	public void soltar(ServerLevel nivel, UUID quien, int cuantas) {
		Lluvia.ganar(nivel, this.monedas, quien, cuantas, null, (int) (30 * TALLA));
	}

	/** Lo que salta del cofre al abrirse. @param que el dibujo de los trozos */
	public void chispas(ServerLevel nivel, Item que) {
		Vec3 p = this.sitio.en(0, 28, 2);
		nivel.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, que), p.x, p.y, p.z, 14 + 16 * this.nivel, 0.5, 0.15, 0.35, 0.12 + 0.03 * this.nivel);
		if (this.nivel >= 2) {
			nivel.sendParticles(ParticleTypes.END_ROD, p.x, p.y, p.z, 14 * (this.nivel - 1), 0.6, 0.3, 0.4, 0.06);
		}
		if (this.nivel >= EPICO) {
			nivel.sendParticles(ParticleTypes.FIREWORK, p.x, p.y + 0.6, p.z, 50 * (this.nivel - 2), 0.5, 0.3, 0.3, 0.2);
		}
	}

	/** Mientras se enseña un premio épico o mejor, una chispa de vez en cuando. */
	public void centellea(ServerLevel nivel) {
		Vec3 p = this.sitio.en(0, 21, 16);
		nivel.sendParticles(this.nivel > EPICO ? ParticleTypes.WAX_ON : ParticleTypes.END_ROD, p.x, p.y, p.z, this.nivel > EPICO ? 5 : 2, 0.7, 0.5, 0.2, 0.03);
	}

	// --- Dónde está -----------------------------------------------------------------------------------------------------

	/** Hacia dónde mira: los carteles que salen delante miran igual. */
	public float rumbo() {
		return this.sitio.giro();
	}

	/** Delante de los rodillos, para los sonidos. */
	public Vec3 delante() {
		return this.sitio.en(0, 16, 20);
	}

	/** El del premio: su borde de arriba queda justo debajo de los rodillos, para no taparlos, y por delante de la peana. @param tamano el de {@link Globo}, con dos líneas */
	public Vec3 letrero(float tamano) {
		return this.sitio.en(0, 11.4 - 5.9 * tamano, 19);
	}

	/** Encima del rótulo, donde se celebran los grandes premios. */
	public Vec3 encima() {
		return this.sitio.en(0, 50.4, 4);
	}

	/** Donde se ve lo que cuesta. */
	public Vec3 junto() {
		return this.sitio.en(17, 12, 18);
	}

	public boolean es(int x, int y, int z) {
		return this.sitio.es(x, y, z, ANCHO, FONDO, ALTO);
	}

	/** @param y la altura del bloque que toca */
	public boolean tabla(ServerPlayer j, int y) {
		return this.sitio.placa(j, y, PLACA);
	}
}
