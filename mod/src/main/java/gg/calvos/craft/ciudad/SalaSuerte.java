package gg.calvos.craft.ciudad;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.math.Transformation;
import gg.calvos.craft.juego.Texto;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Brightness;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * La rueda, las tragaperras y el panel del bote del Casino (herramientas/esculpir_suerte.py). Los adornos y las pantallas de la entrada, en {@link SalaCasino}. Las reglas y los premios están en {@link gg.calvos.craft.juego.Suerte}.
 * El servidor manda una postura cada dos tics y el cliente dibuja lo de en medio. En Bedrock el giro lo hace el propio juego, con estas mismas cuentas: ver «suerte» en herramientas/generar_bedrock.py.
 */
public final class SalaSuerte {
	/** Caras de cada carrete y gajos de la rueda. */
	public static final int CARAS = 12;
	/** Lo que tarda en parar cada carrete, y las caras que pasan antes de la suya. */
	public static final int[] PARA = {34, 50, 66};
	private static final int[] PASAN = {24, 36, 48};
	private static final double FRENA = 1.5;
	/** Lo que tarda la rueda, las vueltas que da y cómo frena. */
	public static final int GIRO = 150;
	private static final int VUELTAS = 5;
	private static final double FRENA_RUEDA = 2.8;
	/** Cada cuánto se manda la postura y cuánto tarda en llegar: se pisan, y así el giro no va a tirones. */
	private static final int PASO = 2, LLEGA = 3;

	private static final float PUNTO = 1 / 16F;
	/** Lo que se agranda cada modelo. Un modelo mide 3 bloques por cada punto de escala. */
	private static final float RUEDA = 2.5F, BOTE = 2.2F;
	/** Altura del centro del disco y de la lengüeta, en puntos. */
	private static final float DISCO = 24.4F, LENGUETA = 45.4F;
	/** En puntos de la tragaperras: el centro de los carretes, lo que se separan y el pie de la palanca. */
	private static final float CARRETES = 27, HONDO = -0.8F, ENTRE = 7.9F;
	/** Los estilos, en el orden que usa Bedrock. */
	static final List<String> TEMAS = List.of("clasica", "animales", "materiales", "objetos", "creeper", "oceano", "nether");
	/** La figura de encima de cada una, en puntos: altura de la base, cuánto se adelanta y escala. La clásica no lleva. */
	private static final float[][] FIGURAS = {{0, 0, 0}, {45.6F, 5, 0.7F}, {47.4F, 3.5F, 0.85F}, {43, -1, 0.85F}, {43, 0, 0.95F}, {42.6F, 3, 0.75F}, {44.6F, 1, 0.85F}};
	/** Los gestos de la figura: con dos iguales, con premio y con premio grande. Y los tics que duran. */
	public static final int CASI = 1, GANA = 2, GRANDE = 3;
	static final int[] DURA = {0, 16, 34, 64};
	static final Brightness LUZ = new Brightness(12, 15), PLENA = new Brightness(15, 15);

	private static final List<Maquina> MAQUINAS = new ArrayList<>();
	private static Rueda rueda;
	private static Bote bote;

	private SalaSuerte() {
	}

	/** Un sitio de la sala y hacia dónde mira. De frente a él: lado, a la derecha de quien mira; delante, hacia quien mira. */
	record Sitio(double x, double y, double z, float giro) {
		static Sitio de(JsonObject o) {
			return new Sitio(o.get("x").getAsDouble(), o.get("y").getAsDouble(), o.get("z").getAsDouble(), o.get("giro").getAsFloat());
		}

		Vec3 en(double lado, double alto, double delante) {
			double g = Math.toRadians(-this.giro);
			return new Vec3(this.x + lado * Math.cos(g) + delante * Math.sin(g), this.y + alto, this.z - lado * Math.sin(g) + delante * Math.cos(g));
		}

		Quaternionf frente() {
			return new Quaternionf().rotateY((float) Math.toRadians(-this.giro));
		}
	}

	static void preparar(ServerLevel nivel) {
		MAQUINAS.clear();
		JsonObject sala = Boceto.DATOS.getAsJsonObject("suerte");
		for (JsonElement e : sala.getAsJsonArray("maquinas")) {
			MAQUINAS.add(new Maquina(nivel, Sitio.de(e.getAsJsonObject()), e.getAsJsonObject().get("tema").getAsString(), e.getAsJsonObject().get("apuesta").getAsInt()));
		}
		rueda = new Rueda(nivel, Sitio.de(sala.getAsJsonObject("rueda")));
		bote = new Bote(nivel, Sitio.de(sala.getAsJsonObject("bote")));
	}

	/** Avanza un tic las figuras de las máquinas y las monedas que estén en el aire. */
	public static void tick() {
		MAQUINAS.forEach(Maquina::figura);
		Lluvia.tick();
	}

	public static List<Maquina> maquinas() {
		return MAQUINAS;
	}

	public static Rueda rueda() {
		return rueda;
	}

	public static Bote bote() {
		return bote;
	}

	/** @param medio la mitad de lo que ocupa, en bloques: fuera de ahí el cliente no la dibuja */
	static Vida.Pieza pieza(ServerLevel nivel, String modelo, Vec3 p, float medio, Brightness luz, float lejos, Forma forma) {
		return Vida.poner(p.x, p.y - medio, p.z, () -> figura(nivel, modelo, medio, luz, lejos, forma));
	}

	static Adorno.Figura figura(ServerLevel nivel, String modelo, float medio, Brightness luz, float lejos, Forma forma) {
		Adorno.Figura f = new Adorno.Figura(nivel, "suerte/" + modelo, Adorno::conGraficos);
		f.setTransformation(forma.en(medio));
		f.setBrightnessOverride(luz);
		f.setViewRange(lejos);
		f.setWidth(2 * medio * 1.42F);
		f.setHeight(2 * medio);
		return f;
	}

	interface Forma {
		Transformation en(float medio);
	}

	static Vida.Pieza quieta(ServerLevel nivel, String modelo, Sitio s, double alto, float escala, Brightness luz) {
		return quieta(nivel, modelo, s, alto, escala, luz, 1.5F);
	}

	/** @param lejos hasta dónde se dibuja, en tramos de 64 bloques */
	static Vida.Pieza quieta(ServerLevel nivel, String modelo, Sitio s, double alto, float escala, Brightness luz, float lejos) {
		Vec3 p = s.en(0, alto, 0);
		Vida.poner(p.x, p.y, p.z, () -> new FigurasBedrock.Ancla(nivel, "obra").con("cual", FigurasBedrock.obra("suerte/" + modelo)).con("giro", s.giro));
		return pieza(nivel, modelo, p, 1.5F * escala, luz, lejos, medio -> Adorno.forma(0, medio, 0, s.frente(), escala));
	}

	static void mover(Vida.Pieza p, Transformation forma, int tics) {
		if (p.viva()) {
			((Adorno.Figura) p.entidad).mover(forma, tics);
		}
	}

	static void decir(Vida.Pieza p, String propiedad, float valor) {
		if (p.viva()) {
			((FigurasBedrock.Ancla) p.entidad).con(propiedad, valor);
		}
	}

	// --- Las tragaperras ---------------------------------------------------------------------------------------

	public static final class Maquina implements Lluvia.Fuente {
		private static final float MEDIO = 0.85F;

		public final int apuesta;
		public final String tema;
		private final int estilo;
		private final Sitio sitio;
		private final Vida.Pieza[] carretes = new Vida.Pieza[3];
		private final Vida.Pieza palanca;
		private final Vida.Pieza figura;
		private final Vida.Pieza enBedrock;
		/** La cara que enseña cada carrete, sin quitar las vueltas, y la que enseñaba al empezar a girar. */
		private final int[] cara = {1, 3, 5}, antes = {1, 3, 5};
		private int tiradas;
		private int t = Integer.MAX_VALUE;
		/** El gesto de la figura, por dónde va y cuántos lleva hechos. */
		private int gesto, tic, gestos;

		private Maquina(ServerLevel nivel, Sitio sitio, String tema, int apuesta) {
			this.sitio = sitio;
			this.tema = tema;
			this.estilo = TEMAS.indexOf(tema);
			this.apuesta = apuesta;
			quieta(nivel, "maquina_" + tema, sitio, 1.5, 1, LUZ);
			quieta(nivel, "cristal", sitio, 1.5, 1, PLENA);
			for (int i = 0; i < 3; i++) {
				int n = i;
				this.carretes[i] = pieza(nivel, "carrete_" + tema + "_" + i, sitio.en((i - 1) * ENTRE * PUNTO, CARRETES * PUNTO, HONDO * PUNTO), MEDIO, PLENA, 0.6F, medio -> this.carrete(this.cara[n]));
			}
			this.palanca = pieza(nivel, "palanca_" + tema, sitio.en(17 * PUNTO, 21 * PUNTO, 3 * PUNTO), 0.9F, LUZ, 0.6F, medio -> this.palanca(0));
			float[] f = FIGURAS[this.estilo];
			this.figura = this.estilo == 0 ? null : pieza(nivel, "remate_" + tema, sitio.en(0, (f[0] + 12 * f[2]) * PUNTO, f[1] * PUNTO), 1, LUZ, 1.5F, medio -> this.postura(0, 0));
			Vec3 p = sitio.en(0, CARRETES * PUNTO, 0);
			this.enBedrock = Vida.poner(p.x, p.y, p.z, () -> new FigurasBedrock.Ancla(nivel, "tragaperras").con("giro", sitio.giro).con("tirada", this.tiradas).con("tema", this.estilo).con("gesto", 0)
				.con("a", Math.floorMod(this.cara[0], CARAS)).con("b", Math.floorMod(this.cara[1], CARAS)).con("c", Math.floorMod(this.cara[2], CARAS)));
		}

		private Transformation carrete(double cara) {
			return Adorno.forma(0, MEDIO, 0, this.sitio.frente().rotateX((float) Math.toRadians(cara % CARAS * 360 / CARAS)), 1);
		}

		private Transformation palanca(float grados) {
			return Adorno.forma(0, 0.9F, 0, this.sitio.frente().rotateX((float) Math.toRadians(grados)), 1);
		}

		/** @param sale la cara en la que para cada carrete */
		public void tirar(int[] sale) {
			this.t = 0;
			this.tiradas = (this.tiradas + 1) % 256;
			for (int i = 0; i < 3; i++) {
				this.antes[i] = Math.floorMod(this.cara[i], CARAS);
				this.cara[i] = this.antes[i] + PASAN[i] + Math.floorMod(sale[i] - this.antes[i], CARAS);
				decir(this.enBedrock, "abc".substring(i, i + 1), sale[i]);
			}
			decir(this.enBedrock, "tirada", this.tiradas);
			mover(this.palanca, this.palanca(68), 5);
		}

		private double posicion(int i, int tic) {
			double u = Math.clamp(tic / (double) PARA[i], 0, 1);
			return this.antes[i] + (this.cara[i] - this.antes[i]) * (1 - Math.pow(1 - u, FRENA));
		}

		/** Avanza un tic. */
		public void tick() {
			int n = this.t++;
			if (n == 9) {
				mover(this.palanca, this.palanca(0), 9);
			}
			if (n % PASO != 0) {
				return;
			}
			for (int i = 0; i < 3; i++) {
				if (n < PARA[i] + PASO) {
					mover(this.carretes[i], this.carrete(this.posicion(i, n + LLEGA)), LLEGA);
				}
			}
		}

		/** Lo que hace la figura de encima. Las mismas cuentas, para Bedrock, están en «suerte» de herramientas/generar_bedrock.py. */
		public void gesto(int cual) {
			if (this.figura != null) {
				this.gesto = cual;
				this.tic = 0;
				this.gestos = (this.gestos + 1) % 32;
				decir(this.enBedrock, "gesto", this.gestos * 4 + cual);
			}
		}

		/** Avanza un tic el gesto que esté haciendo. */
		private void figura() {
			if (this.gesto > 0) {
				int n = this.tic++;
				if (n % PASO == 0) {
					double u = Math.min(1, (n + LLEGA) / (double) DURA[this.gesto]);
					mover(this.figura, this.postura(this.gesto, u), LLEGA);
				}
				if (n > DURA[this.gesto]) {
					this.gesto = 0;
				}
			}
		}

		/** @param u de 0 a 1, por dónde va el gesto; empieza y acaba en la postura de siempre */
		private Transformation postura(int gesto, double u) {
			float[] f = FIGURAS[this.estilo];
			double arco = Math.sin(Math.PI * u), suave = u * u * (3 - 2 * u), vueltas = gesto == GRANDE ? 3 : 1;
			double lado = 0, alto = 0, delante = 0, x = 0, y = 0, z = 0, escala = 1;
			if (gesto == CASI) {
				z = 5 * arco * Math.sin(u * 50);
			} else if (gesto > 0) {
				switch (this.estilo) {
					case 1 -> { // El cerdo salta y ladea la cabeza.
						alto = 5 * Math.abs(Math.sin(Math.PI * 2 * vueltas * u));
						z = 14 * arco * Math.sin(Math.PI * 4 * vueltas * u);
					}
					case 2 -> { // La vagoneta va y viene por sus vías.
						lado = 4.6 * Math.sin(Math.PI * 2 * vueltas * u);
						alto = 0.7 * arco * Math.abs(Math.sin(u * 40));
					}
					case 3 -> { // El dragón se adelanta y ruge.
						delante = 6 * arco;
						x = -20 * arco;
						y = 9 * arco * Math.sin(Math.PI * 4 * vueltas * u);
					}
					case 4 -> { // El creeper se hincha, tiembla y vuelve a su sitio de golpe.
						double hincha = Math.min(1, u / 0.7) * Math.min(1, (1 - u) / 0.08);
						escala = 1 + (gesto == GRANDE ? 0.3 : 0.16) * hincha + 0.03 * hincha * Math.sin(u * 70);
						alto = 12 * f[2] * (escala - 1);
					}
					case 5 -> { // El guardián flota y da vueltas.
						y = 360 * vueltas * suave;
						alto = 5 * arco;
					}
					default -> { // El blaze gira y sube.
						y = 720 * vueltas * suave;
						alto = 8 * arco;
					}
				}
			}
			Quaternionf giro = this.sitio.frente();
			Vector3f d = giro.transform(new Vector3f((float) lado * PUNTO, (float) alto * PUNTO, (float) delante * PUNTO));
			float r = (float) (Math.PI / 180);
			return Adorno.forma(d.x, 1 + d.y, d.z, giro.rotateY((float) y * r).rotateX((float) x * r).rotateZ((float) z * r), f[2] * (float) escala);
		}

		/** Las monedas que mete quien juega. */
		public void pagar(ServerLevel nivel, UUID quien, int cuantas) {
			Lluvia.pagar(nivel, this, quien, cuantas);
		}

		/** Lo que cae al ganar. @param objeto si el premio no son monedas */
		public void soltar(ServerLevel nivel, UUID quien, int cuantas, ItemStack objeto) {
			Lluvia.ganar(nivel, this, quien, cuantas, objeto);
		}

		@Override
		public Quaternionf frente() {
			return this.sitio.frente();
		}

		/** Hacia dónde mira: los carteles que salen delante miran igual. */
		public float rumbo() {
			return this.sitio.giro();
		}

		/** Un punto delante de la máquina, para sonidos y chispas. */
		@Override
		public Vec3 frente(double alto, double delante) {
			return this.sitio.en(0, alto, delante);
		}

		/** A la derecha, junto a la palanca: se ve desde muy cerca y no tapa los carretes. */
		public Vec3 junto(double alto) {
			return this.sitio.en(1.3, alto, 0.6);
		}

		@Override
		public float giro() {
			return this.sitio.giro;
		}

		/** Si esa altura es la de la tabla de los premios, bajo la repisa. */
		public boolean tabla(int y) {
			return y < this.sitio.y + 1;
		}

		/** Si ese bloque es suyo. */
		public boolean es(int x, int y, int z) {
			return Math.abs(x + 0.5 - this.sitio.x) < 1 && Math.abs(z + 0.5 - this.sitio.z) < 1 && y >= this.sitio.y && y < this.sitio.y + 3;
		}
	}

	// --- La rueda ------------------------------------------------------------------------------------------------

	public static final class Rueda {
		private static final float MEDIO = 1.5F * RUEDA;

		private final Sitio sitio;
		private final Vida.Pieza disco;
		private final Vida.Pieza lengueta;
		private final Vida.Pieza enBedrock;
		/** Grados que ha girado en el sentido de las agujas del reloj, y los que llevaba al empezar. */
		private double giro, antes;
		private int tiradas;
		private int t = Integer.MAX_VALUE;
		private long tope;

		private Rueda(ServerLevel nivel, Sitio sitio) {
			this.sitio = sitio;
			quieta(nivel, "aro", sitio, 1.5 * RUEDA, RUEDA, LUZ);
			Vec3 centro = sitio.en(0, DISCO * PUNTO * RUEDA, 0);
			this.disco = pieza(nivel, "rueda", centro, MEDIO, PLENA, 1.5F, medio -> this.disco(this.giro));
			this.lengueta = pieza(nivel, "lengueta", sitio.en(0, LENGUETA * PUNTO * RUEDA, 3.4 * PUNTO * RUEDA), 1.2F, LUZ, 1.5F, medio -> this.lengueta(0));
			this.enBedrock = Vida.poner(centro.x, centro.y, centro.z, () -> new FigurasBedrock.Ancla(nivel, "rueda").con("giro", sitio.giro).con("para", (float) (this.giro % 360)).con("tirada", this.tiradas));
		}

		private Transformation disco(double grados) {
			return Adorno.forma(0, MEDIO, 0, this.sitio.frente().rotateZ((float) -Math.toRadians(grados % 360)), RUEDA);
		}

		private Transformation lengueta(float grados) {
			return Adorno.forma(0, 1.2F, 0, this.sitio.frente().rotateZ((float) Math.toRadians(grados)), RUEDA);
		}

		/** @param para en qué punto se detiene, en grados */
		public void girar(double para) {
			this.t = 0;
			this.tiradas = (this.tiradas + 1) % 256;
			this.antes = this.giro % 360;
			this.giro = this.antes + VUELTAS * 360 + ((para - this.antes) % 360 + 360) % 360;
			decir(this.enBedrock, "para", (float) (this.giro % 360));
			decir(this.enBedrock, "tirada", this.tiradas);
		}

		private double posicion(int tic) {
			double u = Math.clamp(tic / (double) GIRO, 0, 1);
			return this.antes + (this.giro - this.antes) * (1 - Math.pow(1 - u, FRENA_RUEDA));
		}

		/**
		 * Avanza un tic.
		 *
		 * @param gajos cuántos hay
		 * @return si un tope acaba de golpear la lengüeta, en qué parte del tic, de 0 a 1; si no, -1
		 */
		public double tick(int gajos) {
			int n = this.t++;
			if (n < GIRO + PASO && n % PASO == 0) {
				mover(this.disco, this.disco(this.posicion(n + LLEGA)), LLEGA);
			}
			long pasa = (long) Math.floor(this.posicion(n) * gajos / 360 + 0.5);
			boolean golpe = n > 0 && pasa != this.tope;
			this.tope = pasa;
			if (golpe) {
				mover(this.lengueta, this.lengueta(24), 1);
			} else if (n % PASO == 1) {
				mover(this.lengueta, this.lengueta(0), 3);
			}
			if (!golpe) {
				return -1;
			}
			double vueltas = (this.giro - this.antes) * gajos / 360, van = pasa - 0.5 - this.antes * gajos / 360;
			double u = 1 - Math.pow(Math.clamp(1 - van / vueltas, 0, 1), 1 / FRENA_RUEDA);
			return Math.clamp(u * GIRO - (n - 1), 0, 1);
		}

		public float rumbo() {
			return this.sitio.giro();
		}

		public Vec3 frente(double lado, double alto, double delante) {
			return this.sitio.en(lado, alto, delante);
		}

		public boolean es(int x, int y, int z) {
			return cerca(this.sitio, x, y, z);
		}
	}

	private static boolean cerca(Sitio s, int x, int y, int z) {
		return Math.abs(x + 0.5 - s.x) < 3.5 && Math.abs(z + 0.5 - s.z) < 3.5 && y >= s.y && y < s.y + 8;
	}

	// --- El bote -------------------------------------------------------------------------------------------------

	public static final class Bote {
		private final Sitio sitio;
		private final Vida.Pieza cifra;
		private final Vida.Pieza enBedrock;
		private int monedas;

		private Bote(ServerLevel nivel, Sitio sitio) {
			this.sitio = sitio;
			quieta(nivel, "bote", sitio, 1.5 * BOTE, BOTE, LUZ);
			Vec3 p = sitio.en(0, 20.4 * PUNTO * BOTE, 2.4 * PUNTO * BOTE);
			this.cifra = Vida.poner(p.x, p.y, p.z, () -> {
				Adorno.Letrero l = new Adorno.Letrero(nivel, this.texto(), 1000, 0, j -> !Adorno.esBedrock(j));
				l.setBillboardConstraints(Display.BillboardConstraints.FIXED);
				l.setYRot(sitio.giro);
				l.setFlags(Display.TextDisplay.FLAG_SHADOW);
				l.setTransformation(this.tamano());
				l.setViewRange(1.5F);
				return l;
			});
			this.enBedrock = Vida.poner(p.x, p.y + 0.5, p.z, () -> new FigurasBedrock.Ancla(nivel, "bote").con("giro", sitio.giro).con("monedas", Math.min(99999, this.monedas)));
		}

		private Component texto() {
			return Globo.cifra(Texto.de("&e&l¤ " + Texto.numero(this.monedas)), true);
		}

		/** La cifra, con su moneda, ocupa el cartel de lado a lado sin llegar al marco. */
		private Transformation tamano() {
			float t = Math.min(4, 3.8F / 0.025F / Globo.medir("&l¤ " + Texto.numero(this.monedas)));
			return new Transformation(new Vector3f(0, (4 - t) * 0.11F, 0), null, new Vector3f(t), null);
		}

		public void poner(int monedas) {
			if (monedas == this.monedas) {
				return;
			}
			this.monedas = monedas;
			Entity e = this.cifra.viva() ? this.cifra.entidad : null;
			if (e instanceof Adorno.Letrero l) {
				l.setText(this.texto());
				l.setTransformation(this.tamano());
			}
			decir(this.enBedrock, "monedas", Math.min(99999, monedas));
		}

		public Vec3 frente(double alto, double delante) {
			return this.sitio.en(0, alto, delante);
		}

		public boolean es(int x, int y, int z) {
			return cerca(this.sitio, x, y, z);
		}
	}
}
