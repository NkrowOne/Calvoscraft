package gg.calvos.craft.ciudad;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.math.Transformation;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.SalaSuerte.Sitio;
import gg.calvos.craft.juego.Tapete;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Brightness;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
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
		pista = new Pista(nivel, casino.getAsJsonObject("pista"), casino.getAsJsonArray("podio"), Sitio.de(casino.getAsJsonObject("taquilla")));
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
		/** Cada propiedad de Bedrock lleva las fichas de quince casillas. */
		private static final int JUNTAS = 15;
		/** La primera de las cuatro fichas de la fuente «fichas» y el hueco sin ninguna. */
		private static final char FICHA = '\uE000', HUECO = '\uE0F0';

		private final ServerLevel nivel;
		private final Sitio sitio;
		private final int numeros;
		private final Vida.Pieza disco, enBedrock;
		private final Vec3 eje;
		/** Solo existen mientras se juega: la bola, desde que sale hasta que se recoge, y las fichas, mientras haya alguna. */
		private Adorno.Figura bola;
		private final Adorno.Letrero[] fichas = new Adorno.Letrero[4];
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
			for (int i = 0; i < this.fichas.length; i++) {
				this.fichas(i, "");
			}
			if (this.fichasBedrock != null) {
				this.fichasBedrock.discard();
				this.fichasBedrock = null;
			}
		}

		/** Las fichas de la mesa. @param que la de cada casilla del {@link Tapete}, de 1 a 4, o 0 si está vacía */
		public void fichas(int[] que) {
			// Las que van en el centro de una casilla y las que van en las líneas: cuatro láminas de cinco filas de catorce, cada una a media casilla de la anterior.
			char[][] laminas = new char[this.fichas.length][FILAS * (COLUMNAS + 1)];
			for (char[] l : laminas) {
				Arrays.fill(l, HUECO);
				for (int f = 1; f < FILAS; f++) {
					l[f * (COLUMNAS + 1) - 1] = '\n';
				}
			}
			int[] bits = new int[(que.length + JUNTAS - 1) / JUNTAS];
			for (int c = 0; c < que.length; c++) {
				if (que[c] > 0) {
					int x = Tapete.x(c) + 1, y = Tapete.y(c) - 1;
					laminas[2 * (y % 2) + x % 2][y / 2 * (COLUMNAS + 1) + x / 2] = (char) (FICHA + que[c] - 1);
					bits[c / JUNTAS] |= 1 << c % JUNTAS;
				}
			}
			for (int i = 0; i < laminas.length; i++) {
				String s = new String(laminas[i], 0, laminas[i].length - 1);
				this.fichas(i, s.chars().allMatch(c -> c == HUECO || c == '\n') ? "" : s);
			}
			if (this.fichasBedrock == null || this.fichasBedrock.isRemoved()) {
				Vec3 p = this.tapete(0);
				this.fichasBedrock = new FigurasBedrock.Ancla(this.nivel, "fichas").con("giro", this.sitio.giro()).poner(p.x, p.y, p.z);
			}
			for (int i = 0; i < bits.length; i++) {
				this.fichasBedrock.con(String.valueOf((char) ('a' + i)), bits[i]);
			}
		}

		/** Dónde empieza cada lámina: la segunda, media casilla a la derecha; la tercera, media hacia los jugadores, y la cuarta, las dos cosas. Cada una, un poco por encima de la anterior. */
		private Vec3 tapete(int lamina) {
			return this.sitio.en(puntos(7 + lamina % 2), puntos(7.7 + 0.08 * lamina), puntos(5 + lamina / 2));
		}

		private void fichas(int lamina, String texto) {
			Adorno.Letrero l = this.fichas[lamina];
			if (texto.isEmpty()) {
				if (l != null) {
					l.discard();
					this.fichas[lamina] = null;
				}
				return;
			}
			if (l == null || l.isRemoved()) {
				l = this.fichas[lamina] = tumbado(this.nivel, Component.empty(), this.sitio.giro(), 0, RULETA * 2 * PUNTO / 0.25F, true);
				l.setPos(this.tapete(lamina));
				Vida.pasajera(this.nivel, l);
			}
			l.setText(letra(texto, "fichas"));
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
		private final int cual;
		private boolean sucio;

		Cerdo(ServerLevel nivel, int cual) {
			super(EntityTypes.PIG, nivel);
			this.cual = cual;
			this.setNoAi(true);
			this.setSilent(true);
			this.setPermanentlyInvulnerable(true);
			this.setNoGravity(true);
			this.setPersistenceRequired();
			this.addTag(CARRERA);
			this.pintar();
		}

		/** Su piel y su paño van en el hueco de la silla: ver herramientas/cerdos.py. */
		private void pintar() {
			ItemStack silla = new ItemStack(Items.SADDLE);
			silla.set(DataComponents.EQUIPPABLE, Equippable.builder(EquipmentSlot.SADDLE).setAsset(ResourceKey.create(EquipmentAssets.ROOT_ID, Identifier.fromNamespaceAndPath(CalvosCraft.ID, "dorsal_" + (this.cual + 1) + (this.sucio ? "_barro" : "")))).build());
			this.setItemSlot(EquipmentSlot.SADDLE, silla);
		}

		void manchar(boolean si) {
			if (this.sucio != si) {
				this.sucio = si;
				this.pintar();
			}
		}

		void mirar(float cuerpo, float cabeza) {
			this.setYRot(cuerpo);
			this.setYBodyRot(cuerpo);
			this.setYHeadRot(cabeza);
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

	/**
	 * La pista: una ida y vuelta. Lo recorrido, en bloques, empieza a contar en la salida: un cerdo corre hacia el este por un lado de su calle, rodea la bandera y vuelve por el otro.
	 * Antes de la salida, de -{@link #MEDIA} a 0, se da la vuelta en su sitio, porque espera mirando a la taquilla.
	 */
	public static final class Pista {
		/** Lo que sobresale el morro del cerdo por delante de su centro, y lo que se aparta del centro de su calle. */
		private static final double MORRO = 0.9, RADIO = 0.5;
		/** Lo que mide media vuelta. */
		public static final double MEDIA = Math.PI * RADIO;
		/** Al saltar una valla: lo que vuela a cada lado de ella y lo que sube, contando con que pasa por encima con las cuatro patas. */
		public static final double VUELA = 1.7;
		private static final double SUBE = 0.5;
		private static final int LINEAS = 6;
		/** Dónde se sienta cada grupo del público: cuál es, x y fila de la grada. */
		private static final double[][] GRADA = {{0, 54.5, 3}, {1, 61, 3}, {2, 67.5, 3}, {2, 57.7, 2}, {0, 64.3, 2}};

		private final double casa, meta, vuelta, y, z, entre, alto, barroDesde, barroHasta, recta, grada;
		private final double[] vallas;
		public final int calles;
		private final Sitio taquilla;
		private final Vida.Pieza[] cerdos, gorros, deBedrock;
		private final List<Vida.Pieza> publico = new ArrayList<>();
		private final Vida.Pieza pagos, estado, pizarra;
		private final List<Vec3> podio = new ArrayList<>();
		private Component dePagos = Component.empty(), deEstado = Component.empty();
		private final int[] cuanto = new int[LINEAS];
		private int fase;
		/** Dónde está cada uno, hacia dónde mira y si se ha llenado de barro. */
		private final Vec3[] sitios;
		private final float[] miran;
		private final boolean[] sucios;
		/** El cerdo de cada jugador que ha apostado y la flecha que lo señala. */
		private final Map<UUID, Flecha> flechas = new HashMap<>();
		/** La altura a la que flota la flecha desde el suelo, por encima de cualquier gorro, y cada cuántos tics cambia de postura. */
		private static final float FLECHA = 2.1F;
		private static final int BALANCEO = 10;
		/** El número que lleva encima cada cerdo mientras corre: a qué altura, lo que mide y los colores, del primero al último. La flecha se aparta para dejarle sitio. */
		private static final float PUESTO = 1.75F, TALLA = 2.6F, SITIO = 0.75F;
		private static final int[] METALES = {0xFFD84A, 0xE4EAF2, 0xF0A060, 0xFFFFFF, 0xFFFFFF, 0xFFFFFF};
		private final Adorno.Letrero[] puestos;
		private boolean numerados;

		private Pista(ServerLevel nivel, JsonObject o, JsonArray podio, Sitio taquilla) {
			this.casa = o.get("casa").getAsDouble();
			this.meta = o.get("meta").getAsDouble();
			this.vuelta = o.get("vuelta").getAsDouble();
			this.recta = this.vuelta - this.casa;
			this.y = o.get("y").getAsDouble();
			this.z = o.get("z").getAsDouble();
			this.entre = o.get("entre").getAsDouble();
			this.calles = o.get("calles").getAsInt();
			this.grada = o.get("grada").getAsDouble();
			this.alto = o.get("alto").getAsDouble();
			this.barroDesde = o.getAsJsonArray("barro").get(0).getAsDouble();
			this.barroHasta = o.getAsJsonArray("barro").get(1).getAsDouble();
			this.vallas = o.getAsJsonArray("vallas").asList().stream().mapToDouble(JsonElement::getAsDouble).toArray();
			for (JsonElement e : podio) {
				JsonObject p = e.getAsJsonObject();
				this.podio.add(new Vec3(p.get("x").getAsDouble(), p.get("y").getAsDouble(), p.get("z").getAsDouble()));
			}
			this.taquilla = taquilla;
			this.cerdos = new Vida.Pieza[this.calles];
			this.gorros = new Vida.Pieza[this.calles];
			this.deBedrock = new Vida.Pieza[this.calles];
			this.sitios = new Vec3[this.calles];
			this.miran = new float[this.calles];
			this.sucios = new boolean[this.calles];
			this.puestos = new Adorno.Letrero[this.calles];
			for (int i = 0; i < this.calles; i++) {
				int n = i;
				this.miran[i] = this.rumbo(-MEDIA);
				Vec3 p = this.sitios[i] = this.en(i, -MEDIA);
				this.cerdos[i] = Vida.poner(p.x, p.y, p.z, () -> {
					Cerdo c = new Cerdo(nivel, n);
					c.mirar(this.miran[n], this.miran[n]);
					return c;
				});
				this.gorros[i] = Vida.poner(p.x, p.y + 1, p.z, () -> gorro(nivel, n));
				this.deBedrock[i] = Vida.poner(p.x, p.y, p.z, () -> {
					FigurasBedrock.Persona c = new FigurasBedrock.Persona(nivel, "cerdo").con("cual", n).con("barro", 0);
					c.addTag(CARRERA);
					c.mirar(this.miran[n], this.miran[n], 0);
					return c;
				});
			}
			SalaSuerte.quieta(nivel, "taquilla", taquilla, 1.5 * TAQUILLA, TAQUILLA, SalaSuerte.LUZ, LEJOS);
			SalaSuerte.quieta(nivel, "postes", new Sitio(this.vuelta, this.y, this.z + this.entre * (this.calles - 1) / 2, 90), 6, 4, SalaSuerte.LUZ, 1);
			for (double[] g : GRADA) {
				this.publico.add(SalaSuerte.quieta(nivel, "publico_" + (int) g[0], new Sitio(g[1], this.y + g[2] + 0.5, this.grada + 0.4 + g[2], 180), 1.5, 1, SalaSuerte.LUZ, LEJOS));
			}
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

		/** Lo que lleva en la cabeza: va montado en el cerdo, así que se mueve con él sin mandar nada más. Las medidas, desde la barbilla, son las de herramientas/cerdos.py. */
		private static Adorno.Figura gorro(ServerLevel nivel, int cual) {
			Adorno.Figura f = SalaSuerte.figura(nivel, "gorro_" + (cual + 1), 0.8F, null, LEJOS, medio -> Adorno.forma(0, 0.5F - EntityTypes.PIG.getHeight(), 10 * PUNTO, new Quaternionf(), 1));
			f.setPosRotInterpolationDuration(3);
			return f;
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

		// --- El recorrido ---------------------------------------------------------------------------------------------------------

		/** Lo que ha recorrido un cerdo cuando toca la meta con el morro. */
		public double hastaMeta() {
			return this.recta + MEDIA + this.vuelta - this.meta - MORRO;
		}

		/** Y cuando vuelve a estar donde esperaba. */
		public double hastaCasa() {
			return 2 * this.recta + MEDIA;
		}

		/** Lo recorrido al pasar por encima de cada valla: primero a la ida y después a la vuelta. */
		public double[] saltos() {
			double[] s = new double[2 * this.vallas.length];
			for (int i = 0; i < this.vallas.length; i++) {
				s[i] = this.vallas[i] - this.casa;
				s[s.length - 1 - i] = this.recta + MEDIA + this.vuelta - this.vallas[i];
			}
			return s;
		}

		private double x(double s) {
			return s < 0 ? this.casa - RADIO * Math.sin(-s / RADIO) : s < this.recta ? this.casa + s : s < this.recta + MEDIA ? this.vuelta + RADIO * Math.sin((s - this.recta) / RADIO) : this.vuelta - (s - this.recta - MEDIA);
		}

		private Vec3 en(int cual, double s) {
			double lado = s < 0 ? Math.cos(s / RADIO) : s < this.recta ? 1 : s < this.recta + MEDIA ? Math.cos((s - this.recta) / RADIO) : -1;
			return new Vec3(this.x(s), this.y + this.vuelo(s), this.z + this.entre * cual + RADIO * lado);
		}

		private float rumbo(double s) {
			double g = s < 0 ? -s / RADIO : s < this.recta ? 0 : -Math.min(MEDIA, s - this.recta) / RADIO;
			return (float) Math.toDegrees(g) - 90;
		}

		/** Lo que se levanta del suelo por ir saltando una valla. */
		private double vuelo(double s) {
			return this.sobreValla(this.x(s));
		}

		private double sobreValla(double x) {
			for (double v : this.vallas) {
				double d = Math.abs(x - v) / VUELA;
				if (d < 1) {
					return (this.alto + SUBE) * (1 - d * d);
				}
			}
			return 0;
		}

		public boolean enBarro(double s) {
			double x = this.x(s);
			return x > this.barroDesde - 0.3 && x < this.barroHasta + 0.3;
		}

		public boolean enVuelta(double s) {
			return s > this.recta - 0.4 && s < this.recta + MEDIA + 0.4;
		}

		/** Dónde está ahora ese cerdo. */
		public Vec3 donde(int cual) {
			return this.sitios[cual];
		}

		/** @param s lo recorrido @param bota lo que se levanta del suelo al galope, si no va ya saltando @param cabeza lo que la gira, en grados */
		public void mover(int cual, double s, double bota, float cabeza) {
			Vec3 p = this.en(cual, s);
			this.llevar(cual, p.y > this.y ? p : p.add(0, bota, 0), this.rumbo(s), cabeza);
		}

		/** Lo mismo, a cualquier sitio. */
		public void llevar(int cual, Vec3 p, float mira, float cabeza) {
			this.sitios[cual] = p;
			this.miran[cual] = mira;
			if (this.cerdos[cual].viva()) {
				Cerdo c = (Cerdo) this.cerdos[cual].entidad;
				c.setPos(p.x, p.y, p.z);
				c.mirar(mira, mira + cabeza);
				c.needsSync = true;
				if (this.gorros[cual].viva()) {
					Entity g = this.gorros[cual].entidad;
					if (g.getVehicle() != c) {
						g.startRiding(c, true, false);
					}
					g.setYRot(mira + cabeza);
				}
			}
			if (this.deBedrock[cual].viva()) {
				FigurasBedrock.Persona c = (FigurasBedrock.Persona) this.deBedrock[cual].entidad;
				c.setPos(p.x, p.y, p.z);
				c.mirar(mira, mira + cabeza, 0);
				c.needsSync = true;
			}
		}

		/** Los sombreros que acaben de aparecer, o los de un cerdo que ha vuelto a aparecer, a su sitio. */
		public void vestir() {
			for (int i = 0; i < this.calles; i++) {
				if (this.cerdos[i].viva() && this.gorros[i].viva() && this.gorros[i].entidad.getVehicle() != this.cerdos[i].entidad) {
					this.llevar(i, this.sitios[i], this.miran[i], 0);
				}
				if (this.cerdos[i].viva()) {
					((Cerdo) this.cerdos[i].entidad).manchar(this.sucios[i]);
				}
			}
		}

		public void manchar(int cual, boolean sucio) {
			if (this.sucios[cual] != sucio) {
				this.sucios[cual] = sucio;
				if (this.cerdos[cual].viva()) {
					((Cerdo) this.cerdos[cual].entidad).manchar(sucio);
				}
				if (this.deBedrock[cual].viva()) {
					((FigurasBedrock.Persona) this.deBedrock[cual].entidad).con("barro", sucio ? 1 : 0);
				}
			}
		}

		// --- La flecha ------------------------------------------------------------------------------------------------------------

		private static final class Flecha {
			private final int cual;
			/** En Bedrock es una pieza de la figura del cerdo, y aquí no hay nada. */
			private Display entidad;

			private Flecha(int cual) {
				this.cual = cual;
			}
		}

		/** Desde ahora ese jugador, y nadie más, ve una flecha sobre ese cerdo. */
		public void senalar(UUID quien, int cual) {
			this.quitar(quien);
			this.flechas.put(quien, new Flecha(cual));
		}

		public void quitar(UUID quien) {
			Flecha f = this.flechas.remove(quien);
			if (f == null) {
				return;
			}
			if (f.entidad != null) {
				f.entidad.discard();
			}
			if (this.deBedrock[f.cual].viva()) {
				((FigurasBedrock.Persona) this.deBedrock[f.cual].entidad).para(quien, "flecha", 0);
			}
		}

		/** @param cual el cerdo, o -1 para quitarlas todas */
		public void quitar(int cual) {
			List.copyOf(this.flechas.keySet()).forEach(quien -> {
				if (cual < 0 || this.flechas.get(quien).cual == cual) {
					this.quitar(quien);
				}
			});
		}

		/** Las pone, las repone si ha desaparecido el cerdo y las hace subir y bajar. Van montadas en el cerdo, como los gorros. */
		public void apuntar(MinecraftServer s, int tic) {
			if (this.flechas.isEmpty() || tic % BALANCEO != 0) {
				return;
			}
			int k = tic / BALANCEO;
			this.flechas.forEach((quien, f) -> {
				ServerPlayer j = s.getPlayerList().getPlayer(quien);
				if (j == null) {
					return;
				}
				if (Adorno.esBedrock(j)) {
					if (this.deBedrock[f.cual].viva()) {
						((FigurasBedrock.Persona) this.deBedrock[f.cual].entidad).para(quien, "flecha", 1);
					}
					return;
				}
				if (!this.cerdos[f.cual].viva()) {
					return;
				}
				Entity cerdo = this.cerdos[f.cual].entidad;
				if (f.entidad == null || f.entidad.isRemoved()) {
					f.entidad = flecha((ServerLevel) cerdo.level(), quien, Adorno.conGraficos(j), k - 1, this.numerados);
					f.entidad.setPos(cerdo.position());
					Vida.pasajera((ServerLevel) cerdo.level(), f.entidad);
				}
				if (f.entidad.getVehicle() != cerdo) {
					f.entidad.startRiding(cerdo, true, false);
				}
				f.entidad.setTransformationInterpolationDuration(BALANCEO);
				f.entidad.setTransformationInterpolationDelay(0);
				f.entidad.setTransformation(postura(f.entidad, k, this.numerados));
			});
		}

		private static Display flecha(ServerLevel nivel, UUID quien, boolean dibujada, int k, boolean alta) {
			Display d;
			if (dibujada) {
				Adorno.Figura f = new Adorno.Figura(nivel, "suerte/flecha", j -> j.getUUID().equals(quien) && Adorno.conGraficos(j));
				f.setBrightnessOverride(SalaSuerte.PLENA);
				f.setBillboardConstraints(Display.BillboardConstraints.CENTER);
				d = f;
			} else {
				Adorno.Letrero l = new Adorno.Letrero(nivel, gg.calvos.craft.juego.Texto.de("&e&l▼"), 1000, 0, j -> j.getUUID().equals(quien));
				l.setFlags(Display.TextDisplay.FLAG_SHADOW);
				d = l;
			}
			d.setViewRange(1);
			d.setWidth(2);
			d.setHeight(3);
			d.setTransformation(postura(d, k, alta));
			return d;
		}

		private static Transformation postura(Display d, int k, boolean alta) {
			float y = FLECHA + (alta ? SITIO : 0) - EntityTypes.PIG.getHeight() + (k % 2 == 0 ? 0.1F : -0.1F);
			return d instanceof Adorno.Figura ? Adorno.forma(0, y, 0, new Quaternionf(), 1) : Adorno.forma(0, y - 0.4F, 0, new Quaternionf(), 3);
		}

		// --- El puesto ------------------------------------------------------------------------------------------------------------

		/** Pone sobre cada cerdo el puesto en el que va, a la vista de todos. @param orden del primero al último */
		public void numerar(List<Integer> orden) {
			this.numerados = true;
			for (int k = 0; k < orden.size(); k++) {
				int c = orden.get(k);
				this.rotular(c, Component.literal(k + 1 + ".º").withStyle(s -> s.withBold(true)).withColor(METALES[k]), TALLA);
				if (this.deBedrock[c].viva()) {
					((FigurasBedrock.Persona) this.deBedrock[c].entidad).con("puesto", k + 1);
				}
			}
		}

		/** Un texto sobre ese cerdo, para los jugadores de Java. Va montado en él, como el gorro. */
		public void rotular(int cual, Component texto, float talla) {
			if (!this.cerdos[cual].viva()) {
				return;
			}
			Entity cerdo = this.cerdos[cual].entidad;
			Adorno.Letrero l = this.puestos[cual];
			if (l == null || l.isRemoved()) {
				l = this.puestos[cual] = new Adorno.Letrero((ServerLevel) cerdo.level(), texto, 1000, 0, j -> !Adorno.esBedrock(j));
				l.setFlags(Display.TextDisplay.FLAG_SHADOW);
				l.setViewRange(1);
				l.setWidth(2);
				l.setHeight(3);
				l.setPos(cerdo.position());
				Vida.pasajera((ServerLevel) cerdo.level(), l);
			}
			l.setText(texto);
			l.setTransformation(Adorno.forma(0, PUESTO - EntityTypes.PIG.getHeight(), 0, new Quaternionf(), talla));
			if (l.getVehicle() != cerdo) {
				l.startRiding(cerdo, true, false);
			}
		}

		public void sinNumeros() {
			this.numerados = false;
			for (int i = 0; i < this.calles; i++) {
				if (this.puestos[i] != null) {
					this.puestos[i].discard();
					this.puestos[i] = null;
				}
				if (this.deBedrock[i].viva()) {
					((FigurasBedrock.Persona) this.deBedrock[i].entidad).con("puesto", 0);
				}
			}
		}

		// --- El podio -------------------------------------------------------------------------------------------------------------

		/** Por dónde va quien sale de su cajón hacia el podio, o vuelve de él: por la pista, saltando las vallas, hasta el pie de su escalón. @param u de 0 a 1 */
		public Vec3 paseo(int cual, int puesto, double u) {
			Vec3 casa = this.en(cual, this.hastaCasa()), pie = new Vec3(this.podio.get(puesto).x, this.y, this.z - this.entre / 2 + 0.6);
			Vec3 p = casa.lerp(pie, u);
			return p.add(0, this.sobreValla(p.x), 0);
		}

		/** El sitio del podio para el primero, el segundo o el tercero. */
		public Vec3 podio(int puesto) {
			return this.podio.get(puesto);
		}

		/** El público salta por turnos. @param brio de 0 a 1: lo alto y lo seguido que lo hace */
		public void animar(int tic, double brio) {
			int cada = 26 - (int) (12 * brio);
			for (int i = 0; i < this.publico.size(); i++) {
				int k = (tic + 7 * i) % cada;
				if (k == 0 || k == 5) {
					float sube = k == 0 ? (float) (0.1 + 0.3 * brio) : 0;
					SalaSuerte.mover(this.publico.get(i), Adorno.forma(0, 1.5F + sube, 0, new Quaternionf().rotateY((float) Math.PI), 1), 5);
				}
			}
		}

		public void sentar() {
			this.publico.forEach(g -> SalaSuerte.mover(g, Adorno.forma(0, 1.5F, 0, new Quaternionf().rotateY((float) Math.PI), 1), 8));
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
			return new Vec3(this.casa, this.y + 1, this.z + this.entre * (this.calles - 1) / 2);
		}

		/** El centro de la grada. */
		public Vec3 enGrada() {
			return new Vec3(61, this.y + 3, this.grada + 2);
		}

		/** Si está mirando la carrera: junto a la pista, en la grada o en el palco, que está en alto y más atrás, encima de las mesas. */
		public boolean mira(ServerPlayer j) {
			return j.getX() > this.meta - (j.getY() > this.y + 8 ? 15 : 8) && j.getX() < this.vuelta + 6 && Math.abs(j.getZ() - this.enMeta().z) < 16;
		}

		public boolean es(int x, int y, int z) {
			return cerca(this.taquilla, x, y, z, 2.2, 1.6, 4);
		}
	}

	/** La etiqueta de los cerdos de la carrera: un clic en ellos abre las apuestas. */
	public static final String CARRERA = "calvoscraft_carrera";
}
