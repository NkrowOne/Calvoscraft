package gg.calvos.craft.ciudad;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.math.Transformation;
import gg.calvos.craft.juego.Texto;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Brightness;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Lo que se ve en la Sala de la Suerte, en el Palacio de las Artes: la rueda, las tragaperras y el panel del bote (herramientas/esculpir_suerte.py). Las reglas y los premios están en {@link gg.calvos.craft.juego.Suerte}.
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
	private static final Brightness LUZ = new Brightness(12, 15), PLENA = new Brightness(15, 15);

	private static final List<Maquina> MAQUINAS = new ArrayList<>();
	private static Rueda rueda;
	private static Bote bote;

	private SalaSuerte() {
	}

	/** Un sitio de la sala y hacia dónde mira. De frente a él: lado, a la derecha de quien mira; delante, hacia quien mira. */
	private record Sitio(double x, double y, double z, float giro) {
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
			MAQUINAS.add(new Maquina(nivel, Sitio.de(e.getAsJsonObject()), e.getAsJsonObject().get("apuesta").getAsInt()));
		}
		rueda = new Rueda(nivel, Sitio.de(sala.getAsJsonObject("rueda")));
		bote = new Bote(nivel, Sitio.de(sala.getAsJsonObject("bote")));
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
	private static Vida.Pieza pieza(ServerLevel nivel, String modelo, Vec3 p, float medio, Brightness luz, float lejos, Forma forma) {
		return Vida.poner(p.x, p.y - medio, p.z, () -> {
			Adorno.Figura f = new Adorno.Figura(nivel, "suerte/" + modelo, Adorno::conGraficos);
			f.setTransformation(forma.en(medio));
			f.setBrightnessOverride(luz);
			f.setViewRange(lejos);
			f.setWidth(2 * medio * 1.42F);
			f.setHeight(2 * medio);
			return f;
		});
	}

	private interface Forma {
		Transformation en(float medio);
	}

	private static Vida.Pieza quieta(ServerLevel nivel, String modelo, Sitio s, double alto, float escala, Brightness luz) {
		Vec3 p = s.en(0, alto, 0);
		Vida.poner(p.x, p.y, p.z, () -> new FigurasBedrock.Ancla(nivel, "obra").con("cual", FigurasBedrock.obra("suerte/" + modelo)).con("giro", s.giro));
		return pieza(nivel, modelo, p, 1.5F * escala, luz, 1.5F, medio -> Adorno.forma(0, medio, 0, s.frente(), escala));
	}

	private static void mover(Vida.Pieza p, Transformation forma, int tics) {
		if (p.viva()) {
			((Adorno.Figura) p.entidad).mover(forma, tics);
		}
	}

	private static void decir(Vida.Pieza p, String propiedad, float valor) {
		if (p.viva()) {
			((FigurasBedrock.Ancla) p.entidad).con(propiedad, valor);
		}
	}

	// --- Las tragaperras ---------------------------------------------------------------------------------------

	public static final class Maquina {
		private static final float MEDIO = 0.85F;

		public final int apuesta;
		private final Sitio sitio;
		private final Vida.Pieza[] carretes = new Vida.Pieza[3];
		private final Vida.Pieza palanca;
		private final Vida.Pieza enBedrock;
		/** La cara que enseña cada carrete, sin quitar las vueltas, y la que enseñaba al empezar a girar. */
		private final int[] cara = {1, 3, 5}, antes = {1, 3, 5};
		private int tiradas;
		private int t = Integer.MAX_VALUE;

		private Maquina(ServerLevel nivel, Sitio sitio, int apuesta) {
			this.sitio = sitio;
			this.apuesta = apuesta;
			quieta(nivel, "maquina_" + apuesta, sitio, 1.5, 1, LUZ);
			quieta(nivel, "cristal", sitio, 1.5, 1, PLENA);
			for (int i = 0; i < 3; i++) {
				int n = i;
				this.carretes[i] = pieza(nivel, "carrete" + i, sitio.en((i - 1) * ENTRE * PUNTO, CARRETES * PUNTO, HONDO * PUNTO), MEDIO, PLENA, 0.6F, medio -> this.carrete(this.cara[n]));
			}
			this.palanca = pieza(nivel, "palanca", sitio.en(17 * PUNTO, 21 * PUNTO, 3 * PUNTO), 0.9F, LUZ, 0.6F, medio -> this.palanca(0));
			Vec3 p = sitio.en(0, CARRETES * PUNTO, 0);
			this.enBedrock = Vida.poner(p.x, p.y, p.z, () -> new FigurasBedrock.Ancla(nivel, "tragaperras").con("giro", sitio.giro).con("tirada", this.tiradas)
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

		/** Un punto delante de la máquina, para sonidos y chispas. */
		public Vec3 frente(double alto, double delante) {
			return this.sitio.en(0, alto, delante);
		}

		public float giro() {
			return this.sitio.giro;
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

		/** Avanza un tic. @param gajos cuántos hay @return si un tope acaba de golpear la lengüeta */
		public boolean tick(int gajos) {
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
			return golpe;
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
				l.setTransformation(new Transformation(null, null, new Vector3f(4), null));
				l.setViewRange(1.5F);
				return l;
			});
			this.enBedrock = Vida.poner(p.x, p.y + 0.5, p.z, () -> new FigurasBedrock.Ancla(nivel, "bote").con("giro", sitio.giro).con("monedas", Math.min(99999, this.monedas)));
		}

		private Component texto() {
			return Texto.de("&e&l" + String.format(java.util.Locale.of("es"), "%,d", this.monedas));
		}

		public void poner(int monedas) {
			if (monedas == this.monedas) {
				return;
			}
			this.monedas = monedas;
			Entity e = this.cifra.viva() ? this.cifra.entidad : null;
			if (e instanceof Adorno.Letrero l) {
				l.setText(this.texto());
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
