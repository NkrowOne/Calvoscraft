package gg.calvos.craft.ciudad;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import gg.calvos.craft.juego.Mercado;
import gg.calvos.craft.juego.Misiones;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** Los vecinos que pasean por la ciudad, y Candela, que atiende el mercado. Quiénes son y qué dicen está en calvoscraft/vecinos.json; su aspecto sale de herramientas/generar_vecinos.py. */
public final class Vecinos {
	private static final int VISTA = 72;
	private static final double SE_PARA = 2.6;
	/** Lo que avanzan cada dos tics, en puntos de la ruta, que están a medio bloque. */
	private static final double PASO = 0.34;
	private static final String TENDERA = "candela";
	/** Desde dónde atiende a quien se acerca a su puesto. */
	private static final double ATIENDE = 5;
	private static final double PECHO = 1.02;
	private static final int ENTRE_CHARLAS = 4 * 60 * 20;
	private static final double SE_OYE = 9;
	/** En el orden de {@link Misiones#senal}. */
	private static final String[] SENALES = {"&6&l!", "&a&l✔", "&b&l▼"};
	private static final double SE_SENALA = 48;

	private record Frase(Vecino quien, String texto) {
	}

	private static final class Vecino {
		final Charla.Repertorio voz;
		final double[][] ruta;
		/** Sitio fijo (x, y, z y giro) de quien atiende un puesto; null si pasea. */
		final double[] puesto;
		double en;
		double x;
		double y;
		double z;
		float giro;
		/** Con sus gráficos, y vestido con ropa normal para quien no los tiene. */
		Adorno.Muneco muneco;
		Adorno.Muneco sencillo;
		Globo rotulo;
		int quieto;
		/** Lo que lleva encima para cada jugador: que tiene algo que pedir, que espera la entrega o que hay que hablar con él. */
		final Globo[] senales = new Globo[2 * SENALES.length];

		Vecino(Charla.Repertorio voz, double[][] ruta, double en, double[] puesto) {
			this.voz = voz;
			this.ruta = ruta;
			this.puesto = puesto;
			this.en = en;
			this.colocar();
		}

		void colocar() {
			if (this.puesto != null) {
				this.x = this.puesto[0];
				this.y = this.puesto[1];
				this.z = this.puesto[2];
				this.giro = (float) this.puesto[3];
				return;
			}
			int i = (int) this.en;
			double[] a = this.ruta[i];
			double[] b = this.ruta[(i + 1) % this.ruta.length];
			double f = this.en - i;
			this.x = a[0] + (b[0] - a[0]) * f;
			this.y = f < 0.5 ? a[1] : b[1];
			this.z = a[2] + (b[2] - a[2]) * f;
			this.giro = (float) Math.toDegrees(Math.atan2(a[0] - b[0], b[2] - a[2])) + (this.voz.sentido < 0 ? 180 : 0);
		}

		void sinSenal(int i) {
			if (this.senales[i] != null) {
				this.senales[i].quitar();
				this.senales[i] = null;
			}
		}

		void mirarA(double px, double pz) {
			this.giro = (float) Math.toDegrees(Math.atan2(this.x - px, pz - this.z));
		}

		void aplicar() {
			for (Adorno.Muneco m : new Adorno.Muneco[] {this.muneco, this.sencillo}) {
				if (m != null) {
					m.setPos(this.x, this.y, this.z);
					m.mirar(this.giro);
				}
			}
			for (int i = 1; i < this.senales.length; i += 2) {
				if (this.senales[i] != null) {
					this.senales[i].mover(this.x, this.y, this.z);
				}
			}
		}

		void quitar() {
			for (int i = 0; i < this.senales.length; i++) {
				this.sinSenal(i);
			}
			if (this.muneco != null) {
				this.rotulo.quitar();
				this.muneco.discard();
			}
			if (this.sencillo != null) {
				this.sencillo.discard();
			}
			this.muneco = this.sencillo = null;
		}
	}

	private static final class Conversacion {
		final List<Frase> frases;
		int siguiente;
		int cuando;

		Conversacion(List<Frase> frases, int cuando) {
			this.frases = frases;
			this.cuando = cuando;
		}

		boolean participa(Vecino v) {
			return this.frases.stream().anyMatch(f -> f.quien == v);
		}
	}

	private static final List<Vecino> VECINOS = new ArrayList<>();
	/** Charlas posibles de cada pareja, y cuándo pueden volver a hablar. */
	private static final Map<String, List<List<Frase>>> CHARLAS = new HashMap<>();
	private static final Map<String, Integer> DESCANSO = new HashMap<>();
	private static final List<Conversacion> EN_MARCHA = new ArrayList<>();
	/** Cuándo le habló por última vez cada vecino a cada jugador sin que se lo pidiera. */
	private static final Map<String, Integer> SALUDOS = new HashMap<>();

	private Vecinos() {
	}

	static void preparar(ServerLevel nivel) {
		VECINOS.clear();
		CHARLAS.clear();
		DESCANSO.clear();
		EN_MARCHA.clear();
		SALUDOS.clear();
		Bocadillo.limpiar();
		Charla.cargar(nivel.getServer());
		Gson gson = new Gson();
		JsonObject datos = Boceto.json("vecinos.json");
		Ivy.voz = gson.fromJson(datos.get("ivy"), Charla.Repertorio.class);
		JsonArray paseos = Boceto.DATOS.getAsJsonArray("paseos");
		Map<String, Vecino> porId = new HashMap<>();
		for (var e : datos.getAsJsonArray("vecinos")) {
			Charla.Repertorio r = gson.fromJson(e, Charla.Repertorio.class);
			double[][] ruta = andable(gson.fromJson(paseos.get(r.ruta), double[][].class));
			Vecino v = new Vecino(r, ruta, nivel.getRandom().nextInt(ruta.length), r.id.equals(TENDERA) ? puesto() : null);
			VECINOS.add(v);
			porId.put(r.id, v);
		}
		for (var e : datos.getAsJsonArray("charlas")) {
			List<Frase> l = new ArrayList<>();
			for (var f : e.getAsJsonArray()) {
				l.add(new Frase(porId.get(f.getAsJsonArray().get(0).getAsString()), f.getAsJsonArray().get(1).getAsString()));
			}
			CHARLAS.computeIfAbsent(pareja(l.get(0).quien, l.get(1).quien), k -> new ArrayList<>()).add(l);
		}
	}

	/** El sitio de Candela en el mercado; null si la ciudad aún no lo tiene. */
	private static double[] puesto() {
		JsonObject m = Boceto.DATOS.getAsJsonObject("mercado");
		return m == null ? null : new double[] {m.get("x").getAsDouble(), m.get("y").getAsDouble(), m.get("z").getAsDouble(), m.get("giro").getAsDouble()};
	}

	/** Algo corto de Candela, para la cabecera del menú del mercado. */
	public static String fraseTienda(ServerPlayer j) {
		for (Vecino v : VECINOS) {
			if (v.voz.tienda != null) {
				return Charla.una(v.voz.tienda, j.getRandom());
			}
		}
		return "";
	}

	/** Algunas rutas trepan de golpe a la fuente o a un bordillo alto: de esas se usa el trozo llano más largo, de ida y vuelta. */
	private static double[][] andable(double[][] ruta) {
		int n = ruta.length;
		double tope = 0.6;
		int desde = 0;
		int largo = 0;
		// Primero sin escalones; si queda poco trecho, se admiten los de un bloque.
		while (largo < n * 0.4 && tope < 1.1) {
			for (int i = 0; i < n; i++) {
				int k = 1;
				while (k < n && Math.abs(ruta[(i + k) % n][1] - ruta[(i + k - 1) % n][1]) <= tope) {
					k++;
				}
				if (k > largo) {
					desde = i;
					largo = k;
				}
			}
			tope += 0.45;
		}
		if (largo == n) {
			return ruta;
		}
		double[][] camino = new double[2 * largo - 2][];
		for (int i = 0; i < camino.length; i++) {
			camino[i] = ruta[(desde + (i < largo ? i : 2 * largo - 2 - i)) % n];
		}
		return camino;
	}

	private static String pareja(Vecino a, Vecino b) {
		return a.voz.id.compareTo(b.voz.id) < 0 ? a.voz.id + "+" + b.voz.id : b.voz.id + "+" + a.voz.id;
	}

	private static void crear(ServerLevel nivel, Vecino v) {
		String id = v.voz.id;
		v.muneco = new Adorno.Muneco(nivel, null, Vida.VECINO, "{texture:\"calvoscraft:entity/vecino_" + id + "\",model:\"wide\"}", Adorno::conGraficos);
		ItemStack cabeza = new ItemStack(Items.PAPER);
		cabeza.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath("calvoscraft", "vecinos/" + id));
		v.muneco.setItemSlot(EquipmentSlot.HEAD, cabeza);
		v.muneco.setItemSlot(EquipmentSlot.MAINHAND, enMano(v));
		v.colocar();
		v.aplicar();
		Vida.pasajera(nivel, v.muneco);
		// Por encima del gorro y por debajo de lo que diga en voz alta.
		v.rotulo = Globo.nombre(nivel, v.voz.nombre, 0xFFFFFF, (float) (v.voz.alto - 0.36 - v.muneco.getBbHeight()), false).encima(nivel, v.muneco);
	}

	private static ItemStack enMano(Vecino v) {
		return new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(v.voz.mano)));
	}

	private static void crearSencillo(ServerLevel nivel, Vecino v) {
		v.sencillo = new Adorno.Muneco(nivel, v.voz.nombre, Vida.VECINO, "{texture:\"minecraft:entity/player/wide/kai\",model:\"wide\"}", j -> !Adorno.conGraficos(j))
			.vestir(v.voz.ropa.stream().mapToInt(Adorno::color).toArray());
		v.sencillo.setItemSlot(EquipmentSlot.MAINHAND, enMano(v));
		v.aplicar();
		Vida.pasajera(nivel, v.sencillo);
	}

	// --- Cada dos tics -------------------------------------------------------------------------------

	static void tick(ServerLevel nivel, int t) {
		Bocadillo.tick(t);
		if (t % 1200 == 0) {
			Charla.guardar();
		}
		conversar(nivel, t);
		for (Vecino v : VECINOS) {
			if (t % 20 == 0) {
				aparecer(nivel, v);
			}
			if (v.muneco != null) {
				andar(nivel, v, t);
			}
		}
		if (t % 10 == 0) {
			encontrarse(nivel, t);
		}
	}

	private static void aparecer(ServerLevel nivel, Vecino v) {
		boolean alguien = false;
		boolean sinGraficos = false;
		for (ServerPlayer j : nivel.players()) {
			if (j.distanceToSqr(v.x, v.y, v.z) < VISTA * VISTA) {
				alguien = true;
				sinGraficos |= !Adorno.conGraficos(j);
			}
		}
		if (!alguien || v.muneco != null && v.muneco.isRemoved()) {
			v.quitar();
		}
		if (alguien && v.muneco == null && nivel.isPositionEntityTicking(BlockPos.containing(v.x, v.y, v.z))) {
			crear(nivel, v);
		}
		if (v.muneco != null && sinGraficos && (v.sencillo == null || v.sencillo.isRemoved())) {
			crearSencillo(nivel, v);
		} else if (!sinGraficos && v.sencillo != null) {
			v.sencillo.discard();
			v.sencillo = null;
		}
		senalar(nivel, v);
	}

	/** Cada señal la ven solo los jugadores a los que les toca, encima del muñeco que ve cada uno. */
	private static void senalar(ServerLevel nivel, Vecino v) {
		for (int i = 0; i < v.senales.length; i++) {
			int cual = i / 2 + 1;
			boolean graficos = i % 2 == 0;
			Adorno.Muneco lleva = graficos ? v.muneco : v.sencillo;
			Predicate<ServerPlayer> ve = j -> Adorno.conGraficos(j) == graficos && Misiones.senal(j, v.voz.id) == cual;
			boolean hace = lleva != null && nivel.players().stream().anyMatch(j -> j.distanceToSqr(v.x, v.y, v.z) < SE_SENALA * SE_SENALA && ve.test(j));
			if (!hace || v.senales[i] != null && v.senales[i].quitado()) {
				v.sinSenal(i);
			}
			if (hace && v.senales[i] == null) {
				float sube = (float) (v.voz.alto + 0.04);
				if (graficos) {
					v.senales[i] = Globo.senal(nivel, SENALES[cual - 1], 0.9F, ve, sube - lleva.getBbHeight()).encima(nivel, lleva);
				} else {
					// Sin montarla: el juego esconde el nombre de quien lleva a alguien encima.
					v.senales[i] = Globo.senal(nivel, SENALES[cual - 1], 0.9F, ve, sube).poner(nivel, v.x, v.y, v.z);
					v.senales[i].suavizar(3);
				}
			}
		}
	}

	private static void andar(ServerLevel nivel, Vecino v, int t) {
		if (EN_MARCHA.stream().anyMatch(c -> c.participa(v))) {
			return;
		}
		ServerPlayer cerca = null;
		double menor = v.puesto != null ? ATIENDE * ATIENDE : SE_PARA * SE_PARA;
		for (ServerPlayer j : nivel.players()) {
			double d = j.distanceToSqr(v.x, v.y, v.z);
			if (d < menor && !j.isSpectator()) {
				menor = d;
				cerca = j;
			}
		}
		if (cerca != null) {
			v.mirarA(cerca.getX(), cerca.getZ());
			v.aplicar();
			if (t % 20 == 0 && v.quieto <= t) {
				saludar(nivel, v, cerca, t);
			}
			return;
		}
		if (v.puesto != null) {
			v.colocar();
			v.aplicar();
			return;
		}
		if (v.quieto > t) {
			return;
		}
		if (nivel.getRandom().nextInt(400) == 0) {
			v.quieto = t + 40 + nivel.getRandom().nextInt(120);
			return;
		}
		v.en = (v.en + PASO * v.voz.sentido + v.ruta.length) % v.ruta.length;
		v.colocar();
		v.aplicar();
	}

	/** De vez en cuando arrancan ellos, pero no más de una vez cada pocos minutos. */
	private static void saludar(ServerLevel nivel, Vecino v, ServerPlayer j, int t) {
		String clave = v.voz.id + j.getUUID();
		if (t - SALUDOS.getOrDefault(clave, -ENTRE_CHARLAS) < ENTRE_CHARLAS) {
			return;
		}
		if (v.puesto != null) {
			// Al hacerle clic abre la tienda, así que su historia la cuenta al llegar.
			if (j.containerMenu == j.inventoryMenu) {
				SALUDOS.put(clave, t);
				decir(nivel, v, Charla.responder(j, v.voz), j, t);
			}
			return;
		}
		SALUDOS.put(clave, t);
		if (nivel.getRandom().nextInt(3) > 0) {
			decir(nivel, v, Charla.conoce(j, v.voz) ? Charla.comentar(j, v.voz) : Charla.rellenar(v.voz.hola, j), j, t);
		}
	}

	private static void decir(ServerLevel nivel, Vecino v, String frase, ServerPlayer para, int t) {
		if (para != null) {
			// Delante y por debajo de la cara: tan de cerca, encima de la cabeza se saldría de la pantalla o lo taparía un toldo.
			double a = Math.toRadians(v.giro);
			// Pasado el mostrador o la caña, que si no tapan las letras.
			double delante = v.puesto != null ? 1.55 : v.voz.mano.equals("fishing_rod") ? 1.2 : 0.75;
			Bocadillo.decir(nivel, v.voz, v.x - delante * Math.sin(a), v.y + PECHO - v.voz.alto, v.z + delante * Math.cos(a), frase, para);
		} else {
			Bocadillo.decir(nivel, v.voz, v.x, v.y, v.z, frase, para);
		}
		v.quieto = t + Bocadillo.duracion(frase);
	}

	private static Vecino de(String id) {
		return VECINOS.stream().filter(v -> v.voz.id.equals(id)).findFirst().orElse(null);
	}

	/** Dónde está ahora, o null si no existe. */
	public static Vec3 donde(String id) {
		Vecino v = de(id);
		return v == null ? null : new Vec3(v.x, v.y, v.z);
	}

	public static String nombre(String id) {
		return de(id).voz.nombre;
	}

	/** Lo que cuenta al completar ese capítulo. */
	public static String historia(ServerPlayer j, String id, int capitulo) {
		return Charla.rellenar(de(id).voz.historia.get(capitulo), j);
	}

	/** Clic sobre un vecino. */
	public static void hablar(ServerPlayer j, Entity e) {
		if (Nube.acariciar(j, e)) {
			Misiones.acariciar(j);
			return;
		}
		ServerLevel nivel = j.level();
		int t = nivel.getServer().getTickCount();
		for (Vecino v : VECINOS) {
			if (e == v.muneco || e == v.sencillo) {
				EN_MARCHA.removeIf(c -> c.participa(v));
				v.mirarA(j.getX(), j.getZ());
				v.aplicar();
				String mision = Misiones.hablar(j, v.voz.id, Charla.conoce(j, v.voz), v.puesto != null);
				if (mision != null) {
					SALUDOS.put(v.voz.id + j.getUUID(), t);
					Bocadillo.callar(v.voz.id, j);
					if (!mision.isEmpty()) {
						decir(nivel, v, Charla.rellenar(mision, j), j, t);
					}
				} else if (v.puesto != null) {
					Bocadillo.callar(v.voz.id, j);
					Mercado.abrir(j);
				} else {
					SALUDOS.put(v.voz.id + j.getUUID(), t);
					decir(nivel, v, Charla.responder(j, v.voz), j, t);
				}
				Bocadillo.sonido(j, e, SoundEvents.VILLAGER_AMBIENT, 0.35F, 0.85F + VECINOS.indexOf(v) * 0.045F);
				return;
			}
		}
	}

	// --- Entre ellos -----------------------------------------------------------------------------------

	private static boolean hayOyente(ServerLevel nivel, Vecino v) {
		return nivel.players().stream().anyMatch(j -> !j.isSpectator() && j.distanceToSqr(v.x, v.y, v.z) < SE_OYE * SE_OYE);
	}

	private static void encontrarse(ServerLevel nivel, int t) {
		for (int i = 0; i < VECINOS.size(); i++) {
			Vecino a = VECINOS.get(i);
			if (a.muneco == null || a.quieto > t) {
				continue;
			}
			for (int k = i + 1; k < VECINOS.size(); k++) {
				Vecino b = VECINOS.get(k);
				double dx = a.x - b.x, dz = a.z - b.z, d = dx * dx + dz * dz;
				if (b.muneco == null || b.quieto > t || d > 9 || d < 1) {
					continue;
				}
				List<List<Frase>> charlas = CHARLAS.get(pareja(a, b));
				if (charlas == null || DESCANSO.getOrDefault(pareja(a, b), 0) > t || EN_MARCHA.stream().anyMatch(c -> c.participa(a) || c.participa(b)) || !hayOyente(nivel, a)) {
					continue;
				}
				DESCANSO.put(pareja(a, b), t + ENTRE_CHARLAS);
				a.mirarA(b.x, b.z);
				b.mirarA(a.x, a.z);
				a.aplicar();
				b.aplicar();
				EN_MARCHA.add(new Conversacion(charlas.get(nivel.getRandom().nextInt(charlas.size())), t));
			}
		}
	}

	private static void conversar(ServerLevel nivel, int t) {
		EN_MARCHA.removeIf(c -> {
			if (c.cuando > t) {
				return false;
			}
			if (c.siguiente >= c.frases.size() || c.frases.get(c.siguiente).quien.muneco == null) {
				return true;
			}
			Frase f = c.frases.get(c.siguiente++);
			decir(nivel, f.quien, f.texto, null, t);
			c.cuando = t + Bocadillo.duracion(f.texto) - 10;
			return false;
		});
	}
}
