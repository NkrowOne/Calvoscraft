package gg.calvos.craft.ciudad;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.math.Transformation;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.SalaSuerte.Sitio;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Brightness;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.equipment.EquipmentAssets;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Lo que se ve en las mesas del Casino: las cartas de la Veintiuna, el plato y las fichas de la ruleta, y los cerdos con su tablero (herramientas/esculpir_mesas.py).
 * Las reglas están en Veintiuna, MesaRuleta y CarreraCerdos. Cada mano es un solo texto, con las cartas como letras de una fuente propia, y las fichas de la mesa, otro.
 */
public final class MesasCasino {
	/** Los sitios de una mesa de Veintiuna. El último es el del crupier. */
	public static final int SITIOS = 5;
	private static final float PUNTO = 1 / 16F;
	/** Lo que se agranda cada modelo: las mismas cifras que en herramientas/esculpir_mesas.py. */
	private static final float VEINTIUNA = 1.5F, RULETA = 2.1F, TAQUILLA = 1.3F;
	private static final Brightness PLENA = new Brightness(15, 15);
	/** Hasta dónde se dibujan, en tramos de 64 bloques: las mesas, desde toda la sala; lo que hay encima, solo de cerca. */
	private static final float LEJOS = 0.6F, CERCA = 0.35F;

	private static final List<Mesa> MESAS = new ArrayList<>();
	private static final List<Plato> PLATOS = new ArrayList<>();
	private static Pista pista;

	private MesasCasino() {
	}

	static void preparar(ServerLevel nivel) {
		MESAS.clear();
		PLATOS.clear();
		JsonObject casino = Boceto.DATOS.getAsJsonObject("casino");
		JsonArray mesas = casino.getAsJsonArray("veintiuna");
		for (int i = 0; i < mesas.size(); i++) {
			MESAS.add(new Mesa(nivel, Sitio.de(mesas.get(i).getAsJsonObject())));
		}
		for (JsonElement e : ruletas(casino)) {
			PLATOS.add(new Plato(nivel, Sitio.de(e.getAsJsonObject())));
		}
		pista = new Pista(nivel, casino.getAsJsonObject("pista"), Sitio.de(casino.getAsJsonObject("taquilla")));
	}

	public static List<Mesa> mesas() {
		return MESAS;
	}

	public static List<Plato> platos() {
		return PLATOS;
	}

	/** Las ruletas, tantas como diga ciudad.json. */
	private static JsonArray ruletas(JsonObject casino) {
		if (casino.has("ruletas")) {
			return casino.getAsJsonArray("ruletas");
		}
		JsonArray una = new JsonArray();
		una.add(casino.getAsJsonObject("ruleta"));
		return una;
	}

	public static Pista pista() {
		return pista;
	}

	/** Cómo se llama en vecinos.json el puesto de quien lleva cada mesa: con su número detrás, desde el 0. */
	public static final String VEINTIUNA_DE = "veintiuna_", RULETA_DE = "ruleta_";

	/** Dónde se pone quien lleva esa mesa; null si no es de aquí o si la ciudad no tiene tantas. */
	public static JsonObject crupier(String puesto) {
		JsonObject casino = Boceto.DATOS.getAsJsonObject("casino");
		boolean cartas = puesto.startsWith(VEINTIUNA_DE);
		if (casino == null || !cartas && !puesto.startsWith(RULETA_DE)) {
			return null;
		}
		JsonArray mesas = cartas ? casino.getAsJsonArray("veintiuna") : ruletas(casino);
		int cual = Integer.parseInt(puesto.substring(puesto.indexOf('_') + 1));
		return cual < mesas.size() ? mesas.get(cual).getAsJsonObject().getAsJsonObject("crupier") : null;
	}

	private static boolean cerca(Sitio s, int x, int y, int z, double lado, double fondo, int alto) {
		double g = Math.toRadians(-s.giro()), dx = x + 0.5 - s.x(), dz = z + 0.5 - s.z();
		return Math.abs(dx * Math.cos(g) - dz * Math.sin(g)) < lado && Math.abs(dx * Math.sin(g) + dz * Math.cos(g)) < fondo && y >= s.y() && y < s.y() + alto;
	}

	/** Un texto quieto y tumbado sobre la mesa. @param grados lo que se levanta del tapete */
	private static Adorno.Letrero tumbado(ServerLevel nivel, Component texto, float giro, float grados, float tamano, boolean graficos) {
		Adorno.Letrero l = new Adorno.Letrero(nivel, texto, 1000, 0, graficos ? Adorno::conGraficos : Adorno::sencillo);
		l.setBillboardConstraints(Display.BillboardConstraints.FIXED);
		l.setYRot(giro);
		l.setTransformation(new Transformation(null, new Quaternionf().rotateX((float) Math.toRadians(grados - 90)), new Vector3f(tamano), null));
		l.setBrightnessOverride(PLENA);
		l.setViewRange(CERCA);
		return l;
	}

	private static MutableComponent letra(String texto, String fuente) {
		return Component.literal(texto).withStyle(s -> s.withFont(new FontDescription.Resource(Identifier.fromNamespaceAndPath(CalvosCraft.ID, fuente))).withColor(0xFFFFFF));
	}

	// --- Veintiuna -------------------------------------------------------------------------------------------------------------

	/** Las cartas van del 0 al 51: el palo es n / 13 y el valor, n % 13 (0 es el as). Esta es la que está boca abajo. */
	public static final int TAPADA = 52;
	private static final String[] PALOS = {"♠", "♥", "♣", "♦"}, VALORES = {"A", "2", "3", "4", "5", "6", "7", "8", "9", "10", "J", "Q", "K"};
	/** La primera letra de la fuente «cartas»; la de las mismas cartas con otra encima, de las que solo se dibuja lo que asoma, y el espacio que junta cada una con la anterior: ver herramientas/generar_menu_mesas.py. */
	private static final char NAIPE = '\uE000', DEBAJO = '\uE040', MONTA = '\uE0F0';

	/** Cómo se lee una carta: «K♠», con su color. */
	public static String nombre(int carta) {
		return carta == TAPADA ? "&8▮" : (carta / 13 % 2 == 1 ? "&c" : "&f") + VALORES[carta % 13] + PALOS[carta / 13];
	}

	public static final class Mesa {
		/** Lo que se retrasa el modelo para quedar encima de los bloques en los que se choca, en bloques. */
		private static final double ATRAS = 0.53;
		/** En puntos del modelo: a qué distancia del centro va cada mano, y dónde, la del crupier. */
		private static final double RADIO = 18.8, APLASTA = 1.22, CRUPIER = 2.3, TAPETE = 10.9;
		private static final int[] GRADOS = {-56, -28, 0, 28, 56};
		private static final int CABEN = 8;

		private final ServerLevel nivel;
		private final Sitio sitio;
		private final Adorno.Letrero[] manos = new Adorno.Letrero[SITIOS + 1], sencillas = new Adorno.Letrero[SITIOS + 1];
		private final FigurasBedrock.Ancla[] deBedrock = new FigurasBedrock.Ancla[SITIOS + 1];

		private Mesa(ServerLevel nivel, Sitio s) {
			this.nivel = nivel;
			Vec3 p = s.en(0, 0, -ATRAS);
			this.sitio = new Sitio(p.x, p.y, p.z, s.giro());
			SalaSuerte.quieta(nivel, "mesa_veintiuna", this.sitio, 1.5 * VEINTIUNA, VEINTIUNA, SalaSuerte.LUZ, LEJOS);
		}

		private static double puntos(double n) {
			return n * PUNTO * VEINTIUNA;
		}

		/** Un punto de la mesa delante de ese sitio. @param radio en puntos, desde el centro */
		private Vec3 delante(int cual, double radio, double alto) {
			if (cual == SITIOS) {
				return this.sitio.en(0, puntos(alto), puntos(CRUPIER));
			}
			double a = Math.toRadians(GRADOS[cual]);
			return this.sitio.en(puntos(radio * Math.sin(a)), puntos(alto), puntos(radio * Math.cos(a) / APLASTA - 3));
		}

		/** Encima de ese sitio, para el globo con lo que gana. */
		public Vec3 encima(int cual) {
			return this.delante(cual, 13, 24);
		}

		public Vec3 centro() {
			return this.sitio.en(0, 1.1, 0);
		}

		/** El sitio libre más cercano a ese jugador, de los que no estén ocupados. */
		public int cercano(ServerPlayer j, boolean[] ocupados) {
			int mejor = -1;
			for (int i = 0; i < SITIOS; i++) {
				if (!ocupados[i] && (mejor < 0 || this.delante(i, 24, 0).distanceTo(j.position()) < this.delante(mejor, 24, 0).distanceTo(j.position()))) {
					mejor = i;
				}
			}
			return mejor;
		}

		private static MutableComponent cartas(List<Integer> cartas) {
			StringBuilder s = new StringBuilder();
			for (int i = 0; i < cartas.size(); i++) {
				boolean ultima = i == cartas.size() - 1;
				s.append((char) ((ultima ? NAIPE : DEBAJO) + cartas.get(i))).append(ultima ? "" : MONTA);
			}
			return letra(s.toString(), "cartas");
		}

		/** Enseña una mano. @param cartas vacía si solo hay apuesta @param pie lo que se lee debajo, con los colores de Texto @param suma para Bedrock: el total, 22 si se ha pasado y 0 si no se dice */
		public void poner(int cual, List<Integer> cartas, String pie, int suma) {
			boolean crupier = cual == SITIOS;
			float giro = this.sitio.giro() - (crupier ? 0 : GRADOS[cual]);
			Vec3 p = this.delante(cual, RADIO, TAPETE);
			Component debajo = gg.calvos.craft.juego.Texto.de(pie);
			Component dibujo = Component.empty().append(cartas(cartas)).append("\n").append(debajo);
			MutableComponent sencillo = Component.empty();
			cartas.forEach(c -> sencillo.append(gg.calvos.craft.juego.Texto.de(nombre(c) + " ")));
			if (this.manos[cual] == null || this.manos[cual].isRemoved()) {
				this.quitar(cual);
				this.manos[cual] = tumbado(this.nivel, dibujo, giro, crupier ? 38 : 24, 0.55F, true);
				this.sencillas[cual] = tumbado(this.nivel, sencillo, giro, crupier ? 38 : 24, 0.8F, false);
				for (Adorno.Letrero l : List.of(this.manos[cual], this.sencillas[cual])) {
					l.setPos(p.x, p.y, p.z);
					Vida.pasajera(this.nivel, l);
				}
				this.deBedrock[cual] = new FigurasBedrock.Ancla(this.nivel, "mano").con("giro", giro).con("crupier", crupier ? 1 : 0).poner(p.x, p.y, p.z);
			}
			this.manos[cual].setText(dibujo);
			this.sencillas[cual].setText(sencillo.append("\n").append(debajo.copy()));
			for (int i = 0; i < CABEN; i++) {
				// En Bedrock, 0 es que no hay carta.
				this.deBedrock[cual].con("c" + i, i < cartas.size() ? cartas.get(i) + 1 : 0);
			}
			this.deBedrock[cual].con("suma", suma);
		}

		public void quitar(int cual) {
			for (Adorno.Letrero[] l : new Adorno.Letrero[][] {this.manos, this.sencillas}) {
				if (l[cual] != null) {
					l[cual].discard();
					l[cual] = null;
				}
			}
			if (this.deBedrock[cual] != null) {
				this.deBedrock[cual].discard();
				this.deBedrock[cual] = null;
			}
		}

		public boolean es(int x, int y, int z) {
			return cerca(this.sitio, x, y, z, 2.2, 1.6, 1);
		}
	}

	// --- La ruleta ------------------------------------------------------------------------------------------------------------------

	public static final class Plato {
		/** Lo que tarda la bola en caer y lo que gira el plato en total, en tics; las vueltas de uno y de otra. En Bedrock lo repite generar_bedrock.py con estas mismas cifras. */
		public static final int CAE = 120, GIRO = 150;
		private static final double VUELTAS = 2, VUELTAS_BOLA = 9, FRENA = 1.7, FRENA_BOLA = 2.1;
		/** En puntos: el centro del plato en la mesa, su altura y las distancias de la bola, por fuera y en su hueco. */
		private static final double CENTRO = 14.6, ALTO = 8.62, FUERA = 5.6, DENTRO = 4.05;
		private static final float MEDIO = 0.9F;
		private static final int COLUMNAS = 14, FILAS = 5, PASO = 2, LLEGA = 3;
		/** La primera de las cuatro fichas de la fuente «fichas» y el hueco sin ninguna. */
		private static final char FICHA = '\uE000', HUECO = '\uE0F0';

		private final ServerLevel nivel;
		private final Sitio sitio;
		private final int numeros;
		private final Vida.Pieza disco, enBedrock;
		private final Vec3 eje, tapete;
		/** Solo existen mientras se juega: la bola, desde que sale hasta que se recoge, y las fichas, mientras haya alguna. */
		private Adorno.Figura bola;
		private Adorno.Letrero fichas;
		private FigurasBedrock.Ancla fichasBedrock;
		/** El hueco en el que está la bola, contado en el sentido de las agujas del reloj. */
		private int hueco, tiradas;
		private int t = Integer.MAX_VALUE;

		private Plato(ServerLevel nivel, Sitio s) {
			this.nivel = nivel;
			this.sitio = s;
			this.numeros = 37;
			SalaSuerte.quieta(nivel, "mesa_ruleta", s, 1.5 * RULETA, RULETA, SalaSuerte.LUZ, LEJOS);
			// En el modelo el plato está hacia x positiva, que de frente queda a la izquierda.
			Vec3 p = s.en(-puntos(CENTRO), puntos(ALTO), 0);
			this.disco = SalaSuerte.pieza(nivel, "plato", p, MEDIO, SalaSuerte.LUZ, LEJOS, medio -> this.disco(1));
			this.eje = p;
			this.enBedrock = Vida.poner(p.x, p.y, p.z, () -> new FigurasBedrock.Ancla(nivel, "plato").con("giro", s.giro()).con("para", this.hueco).con("tirada", this.tiradas));
			this.tapete = s.en(puntos(7), puntos(7.7), puntos(5.0));
		}

		private static double puntos(double n) {
			return n * PUNTO * RULETA;
		}

		/** @param u de 0 a 1, por dónde va el giro */
		private static double plato(double u) {
			return VUELTAS * 360 * (1 - Math.pow(1 - u, FRENA));
		}

		private Transformation disco(double u) {
			return Adorno.forma(0, MEDIO, 0, this.sitio.frente().rotateY((float) Math.toRadians(plato(u) % 360)), RULETA);
		}

		/** Da vueltas al revés que el plato, cada vez más despacio; al final cae hacia dentro, rebota y se queda en su hueco. */
		private Transformation bola(double u) {
			double b = Math.min(1, u * GIRO / CAE), grados = plato(u) - this.hueco * 360.0 / this.numeros - VUELTAS_BOLA * 360 * Math.pow(1 - b, FRENA_BOLA);
			double cae = Math.clamp((b - 0.7) / 0.3, 0, 1), bote = Math.abs(Math.cos(cae * Math.PI * 2.5)) * (1 - cae);
			double lejos = b < 0.7 ? FUERA : DENTRO + (FUERA - DENTRO) * bote * 0.9, alto = b < 0.7 ? 0.9 : 0.42 + 0.48 * bote;
			return Adorno.forma(0, MEDIO + (float) puntos(alto), 0, this.sitio.frente().rotateY((float) Math.toRadians(grados % 360)), RULETA * (float) (lejos / FUERA));
		}

		/** @param hueco dónde cae, contado desde el cero en el sentido de las agujas del reloj */
		public void girar(int hueco) {
			this.t = 0;
			this.hueco = hueco;
			this.tiradas = (this.tiradas + 1) % 256;
			this.sinBola();
			this.bola = SalaSuerte.figura(this.nivel, "bola", MEDIO, PLENA, CERCA, medio -> this.bola(0));
			this.bola.setPos(this.eje.x, this.eje.y - MEDIO, this.eje.z);
			Vida.pasajera(this.nivel, this.bola);
			SalaSuerte.decir(this.enBedrock, "para", hueco);
			SalaSuerte.decir(this.enBedrock, "tirada", this.tiradas);
		}

		/** Avanza un tic. */
		public void tick() {
			int n = this.t++;
			if (n < GIRO + PASO && n % PASO == 0) {
				double u = Math.min(1, (n + LLEGA) / (double) GIRO);
				SalaSuerte.mover(this.disco, this.disco(u), LLEGA);
				this.bola.mover(this.bola(u), LLEGA);
			}
		}

		private void sinBola() {
			if (this.bola != null) {
				this.bola.discard();
				this.bola = null;
			}
		}

		/** Vacía la mesa para la tirada siguiente. */
		public void recoger() {
			this.sinBola();
			if (this.fichas != null) {
				this.fichas.discard();
				this.fichasBedrock.discard();
				this.fichas = null;
			}
		}

		/** Las fichas de la mesa. @param que la de cada casilla del tapete, de 1 a 4, o 0 si está vacía: cinco filas de catorce @param casillas las mismas, por su apuesta */
		public void fichas(int[] que, boolean[] casillas) {
			StringBuilder s = new StringBuilder();
			for (int f = 0; f < FILAS; f++) {
				s.append(f == 0 ? "" : "\n");
				for (int c = 0; c < COLUMNAS; c++) {
					int n = que[f * COLUMNAS + c];
					s.append(n == 0 ? HUECO : (char) (FICHA + n - 1));
				}
			}
			if (this.fichas == null || this.fichas.isRemoved()) {
				this.fichas = tumbado(this.nivel, Component.empty(), this.sitio.giro(), 0, RULETA * 2 * PUNTO / 0.25F, true);
				this.fichas.setPos(this.tapete);
				Vida.pasajera(this.nivel, this.fichas);
				this.fichasBedrock = new FigurasBedrock.Ancla(this.nivel, "fichas").con("giro", this.sitio.giro()).poner(this.tapete.x, this.tapete.y, this.tapete.z);
			}
			this.fichas.setText(letra(s.toString(), "fichas"));
			for (int i = 0; i < 3; i++) {
				int bits = 0;
				for (int k = 0; k < 15 && 15 * i + k < casillas.length; k++) {
					bits |= casillas[15 * i + k] ? 1 << k : 0;
				}
				this.fichasBedrock.con("abc".substring(i, i + 1), bits);
			}
		}

		/** Encima del plato. */
		public Vec3 encima() {
			return this.sitio.en(-puntos(CENTRO), 2.05, 0);
		}

		public Vec3 centro() {
			return this.sitio.en(0, 1.3, 0);
		}

		public boolean es(int x, int y, int z) {
			return cerca(this.sitio, x, y, z, 3.2, 1.2, 2);
		}
	}

	// --- La carrera de cerdos --------------------------------------------------------------------------------------------------------

	/** Hace solo lo que se le manda. No se puede montar, empujar ni atar. */
	private static final class Cerdo extends Pig {
		Cerdo(ServerLevel nivel, int cual) {
			super(EntityTypes.PIG, nivel);
			this.setNoAi(true);
			this.setSilent(true);
			this.setPermanentlyInvulnerable(true);
			this.setNoGravity(true);
			this.setPersistenceRequired();
			this.addTag(CARRERA);
			ItemStack silla = new ItemStack(Items.SADDLE);
			silla.set(DataComponents.EQUIPPABLE, Equippable.builder(EquipmentSlot.SADDLE).setAsset(ResourceKey.create(EquipmentAssets.ROOT_ID, Identifier.fromNamespaceAndPath(CalvosCraft.ID, "dorsal_" + (cual + 1)))).build());
			this.setItemSlot(EquipmentSlot.SADDLE, silla);
		}

		@Override
		public InteractionResult mobInteract(Player j, InteractionHand mano) {
			return InteractionResult.PASS;
		}

		@Override
		public boolean hurtServer(ServerLevel nivel, DamageSource por, float cuanto) {
			return false;
		}

		@Override
		public boolean isPushable() {
			return false;
		}

		@Override
		public boolean canBeLeashed() {
			return false;
		}

		@Override
		public boolean broadcastToPlayer(ServerPlayer j) {
			return !Adorno.esBedrock(j) && super.broadcastToPlayer(j);
		}

		@Override
		public boolean shouldBeSaved() {
			return false;
		}
	}

	public static final class Pista {
		/** Lo que sobresale el morro del cerdo por delante de su centro, en bloques. */
		private static final double MORRO = 0.9;
		private static final int LINEAS = 6;

		private final double salida, meta, y, z, entre;
		public final int calles;
		private final float giro;
		private final Sitio taquilla;
		private final Vida.Pieza[] cerdos, deBedrock;
		private final Vida.Pieza pagos, estado, pizarra;
		private Component dePagos = Component.empty(), deEstado = Component.empty();
		private final int[] cuanto = new int[LINEAS];
		private int fase;
		/** Lo que lleva corrido cada uno, de 0 a 1, y lo que ha saltado. */
		private final double[] van, saltan;

		private Pista(ServerLevel nivel, JsonObject o, Sitio taquilla) {
			this.salida = o.get("salida").getAsDouble() + 0.5;
			this.meta = o.get("meta").getAsDouble() + 1;
			this.y = o.get("y").getAsDouble();
			this.z = o.get("z").getAsDouble();
			this.entre = o.get("entre").getAsDouble();
			this.calles = o.get("calles").getAsInt();
			this.giro = o.get("giro").getAsFloat();
			this.taquilla = taquilla;
			this.cerdos = new Vida.Pieza[this.calles];
			this.deBedrock = new Vida.Pieza[this.calles];
			this.van = new double[this.calles];
			this.saltan = new double[this.calles];
			for (int i = 0; i < this.calles; i++) {
				int n = i;
				Vec3 p = this.donde(i);
				this.cerdos[i] = Vida.poner(p.x, p.y, p.z, () -> {
					Cerdo c = new Cerdo(nivel, n);
					this.mirar(c);
					return c;
				});
				this.deBedrock[i] = Vida.poner(p.x, p.y, p.z, () -> {
					FigurasBedrock.Persona c = new FigurasBedrock.Persona(nivel, "cerdo").con("cual", n);
					c.addTag(CARRERA);
					c.mirar(this.giro, this.giro, 0);
					return c;
				});
			}
			SalaSuerte.quieta(nivel, "taquilla", taquilla, 1.5 * TAQUILLA, TAQUILLA, SalaSuerte.LUZ, LEJOS);
			// Las cifras del tablero: la columna de la derecha y la línea del título.
			Vec3 p = taquilla.en(puntos(16), puntos(18.6), -puntos(5.4)), q = taquilla.en(0, puntos(18.6 + 6 * 3.75 + 0.55), -puntos(5.4));
			this.pagos = Vida.poner(p.x, p.y, p.z, () -> letrero(nivel, this.dePagos, taquilla.giro(), (float) puntos(3.75) / 0.25F));
			this.estado = Vida.poner(q.x, q.y, q.z, () -> letrero(nivel, this.deEstado, taquilla.giro(), (float) puntos(2.7) / 0.25F));
			this.pizarra = Vida.poner(p.x, p.y, p.z, () -> {
				FigurasBedrock.Ancla a = new FigurasBedrock.Ancla(nivel, "pizarra").con("giro", taquilla.giro()).con("fase", this.fase);
				for (int i = 0; i < LINEAS; i++) {
					a.con("p" + i, this.cuanto[i]);
				}
				return a;
			});
		}

		private static double puntos(double n) {
			return n * PUNTO * TAQUILLA;
		}

		private static Adorno.Letrero letrero(ServerLevel nivel, Component texto, float giro, float tamano) {
			Adorno.Letrero l = new Adorno.Letrero(nivel, texto, 1000, 0, j -> !Adorno.esBedrock(j));
			l.setBillboardConstraints(Display.BillboardConstraints.FIXED);
			l.setYRot(giro);
			l.setTransformation(new Transformation(null, null, new Vector3f(tamano), null));
			l.setViewRange(LEJOS);
			return l;
		}

		private void mirar(Pig c) {
			c.setYRot(this.giro);
			c.setYBodyRot(this.giro);
			c.setYHeadRot(this.giro);
		}

		/** Dónde está ahora ese cerdo. */
		public Vec3 donde(int cual) {
			double x = this.salida + (this.meta + MORRO - this.salida) * this.van[cual];
			// En los cajones, de un bloque, salen medio bloque a un lado; después se van al centro de su calle.
			double lado = 0.5 * (1 - Math.clamp((this.van[cual] - 0.09) / 0.11, 0, 1));
			return new Vec3(x, this.y + this.saltan[cual], this.z - lado + this.entre * cual);
		}

		/** @param va de 0, en su cajón, a 1, con el morro en la meta; puede pasar de ahí @param salta lo que se levanta del suelo */
		public void mover(int cual, double va, double salta) {
			this.van[cual] = va;
			this.saltan[cual] = salta;
			Vec3 p = this.donde(cual);
			for (Vida.Pieza c : List.of(this.cerdos[cual], this.deBedrock[cual])) {
				if (c.viva()) {
					c.entidad.setPos(p.x, p.y, p.z);
				}
			}
		}

		/** Lo que paga cada uno y la línea de arriba. @param cual para Bedrock: 0, se admiten apuestas; 1, están corriendo; 2, ya hay ganador */
		public void anunciar(int[] pagan, String frase, int cual) {
			MutableComponent t = Component.empty();
			for (int i = 0; i < LINEAS; i++) {
				t.append(gg.calvos.craft.juego.Texto.de((i == 0 ? "" : "\n") + "&e&l×" + pagan[i]));
				this.cuanto[i] = pagan[i];
				SalaSuerte.decir(this.pizarra, "p" + i, pagan[i]);
			}
			this.fase = cual;
			SalaSuerte.decir(this.pizarra, "fase", cual);
			this.dePagos = t;
			this.deEstado = gg.calvos.craft.juego.Texto.de(frase);
			poner(this.pagos, this.dePagos);
			poner(this.estado, this.deEstado);
		}

		private static void poner(Vida.Pieza p, Component texto) {
			if (p.viva()) {
				((Adorno.Letrero) p.entidad).setText(texto);
			}
		}

		public Vec3 enTaquilla() {
			return this.taquilla.en(0, 1.4, 0);
		}

		/** El centro de la meta y el de los cajones de salida. */
		public Vec3 enMeta() {
			return new Vec3(this.meta, this.y + 1, this.z + this.entre * (this.calles - 1) / 2);
		}

		public Vec3 enSalida() {
			return new Vec3(this.salida, this.y + 1, this.z + this.entre * (this.calles - 1) / 2);
		}

		/** Si está mirando la carrera: junto a la pista o en la grada. */
		public boolean mira(ServerPlayer j) {
			return j.getX() > this.meta - 8 && j.getX() < this.salida + 6 && Math.abs(j.getZ() - this.enMeta().z) < 16;
		}

		public boolean es(int x, int y, int z) {
			return cerca(this.taquilla, x, y, z, 2.2, 1.6, 4);
		}
	}

	/** La etiqueta de los cerdos de la carrera: un clic en ellos abre las apuestas. */
	public static final String CARRERA = "calvoscraft_carrera";
}
