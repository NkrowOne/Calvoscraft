package gg.calvos.craft.ciudad;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import gg.calvos.craft.Bedrock;
import gg.calvos.craft.juego.Combate;
import gg.calvos.craft.juego.Formularios;
import gg.calvos.craft.juego.Misiones;
import gg.calvos.craft.juego.Mostrador;
import gg.calvos.craft.juego.Recorrido;
import gg.calvos.craft.juego.Seguimiento;
import gg.calvos.craft.juego.Sesion;
import gg.calvos.craft.juego.Timbre;
import gg.calvos.craft.red.GestosPayload.Gesto;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** Los vecinos que pasean por la ciudad, y los que atienden un puesto. Quiénes son y qué dicen está en calvoscraft/vecinos.json; su aspecto sale de herramientas/generar_vecinos.py. */
public final class Vecinos {
	private static final int VISTA = 72;
	private static final double SE_PARA = 2.6;
	/** Lo que avanzan cada dos tics, en puntos de la ruta, que están a medio bloque. */
	static final double PASO = 0.34;
	/** Desde dónde atiende a quien se acerca a su puesto. */
	private static final double ATIENDE = 5;
	/** Pasado este tiempo con el menú abierto, ya no dice nada al cerrarlo. */
	private static final int TRAS_MENU = 30 * 20;
	/** En el orden de {@link Misiones#senal}. */
	private static final String[] SENALES = {"&6&l!", "&a&l✔", "&b&l▼"};
	private static final double SE_SENALA = 48;
	/** Lo que hay del tendero a la cara de fuera del mostrador. */
	private static final double MOSTRADOR = 1.53;
	/** Desde dónde saluda a quien se acerca, y lo que tarda en volver a saludar a la misma persona y a otra, en tics. */
	private static final double SALUDA = 4.5;
	private static final int OTRA_VEZ = 5 * 60 * 20, A_OTRO = 6 * 20;
	/** Lo que tarda en olvidar un golpe: el segundo ya no le asusta, le enfada. */
	private static final int SE_LE_PASA = 20 * 20;
	/** Desde dónde oye la música quien atiende un puesto, desde dónde acude o se va quien pasea, y dónde se para el que se va. */
	private static final double OYE = 10, ACUDE = 18, SE_VA = 11;
	/** A qué distancia de quien toca hace corro. Uno de cada tres se acerca más y otro, menos. */
	private static final double CORRO = 3.2;
	/** Cuántas veces más deprisa anda al acudir y al irse. */
	private static final double PRISA = 1.3, HUYE = 1.7;
	/** En tics: lo que tiene que haber durado para que al final aplauda o se lamente, y cuándo acaba bailando hasta el más soso. */
	private static final int LARGA = 100, SE_ANIMA = 20 * 20, UN_RATO = 25 * 20;
	/** Lo que hace con la música: quien la disfruta y quien es más serio («musica» en vecinos.json). */
	private static final List<String> BAILES = List.of("baila", "menea", "palmas", "celebra"), SERIOS = List.of("compas", "palmas", "asiente"),
		PENAS = List.of("pena", "lamenta", "encoge"), QUEJAS = List.of("palma", "niega", "lamenta", "pena"), HARTO = List.of("oidos", "oidos", "enfado");
	/** Lo que hay que quedarse mirándolo para que comente algo, y lo que tarda como poco en volver a hacerlo él u otro; como mucho, el doble. Nada más entrar hay un título en medio de la pantalla. En tics. */
	private static final int SE_QUEDA = 2 * 20, OTRO_COMENTARIO = 20 * 20, AL_ENTRAR = 10 * 20, UN_BUEN_RATO = 15 * 20;
	/** Dos saltos o dos veces agachado en este tiempo, y los vecinos de al lado lo imitan. */
	private static final int SEGUIDOS = 30;
	/** Los bloques que hay que caer para que lo comenten, y los que no se avanzan en dos tics si no es con un teletransporte. */
	private static final double BATACAZO = 4, SALTA_DE_SITIO = 9;

	static final class Vecino {
		final Charla.Repertorio voz;
		/** Por donde pasea ahora, y su ruta de siempre: solo cambian si va de visita (ver Jota). */
		double[][] ruta;
		final double[][] suya;
		/** Sitio fijo (x, y, z y giro) de quien atiende un puesto; null si pasea. */
		final double[] puesto;
		double en;
		double x;
		double y;
		double z;
		float giro;
		/** Con sus gráficos, vestido con ropa normal para quien no los tiene, y el de Bedrock. */
		Adorno.Muneco muneco;
		Adorno.Muneco sencillo;
		FigurasBedrock.Persona deBedrock;
		/** En Bedrock, el nombre y la señal de quien atiende un puesto van en el mostrador. */
		FigurasBedrock.Ancla nombreBedrock;
		FigurasBedrock.Ancla senalBedrock;
		Globo rotulo;
		int quieto;
		final Reaccion reaccion = new Reaccion();
		/** Cuándo saludó a cada uno, y la última vez que lo hizo. */
		final Map<UUID, Integer> saludados = new HashMap<>();
		int saludo = -A_OTRO, golpe = -SE_LE_PASA;
		/** A quién oye tocar, o null; cómo le suena, los tics que lleva sonándole de cada manera, el último gesto que le ha dedicado, cuándo toca el siguiente y si va de camino. */
		Oido oye;
		Oido.Suena siente = Oido.Suena.NADA;
		final int[] oido = new int[Oido.Suena.values().length];
		String gesto = "";
		int otro;
		boolean camina;
		/** Hasta cuándo está hablando con alguien. */
		int habla;
		/** El gesto que va a hacer por algo que ha visto, cuándo, hacia dónde mira, hasta cuándo sigue pendiente, hasta cuándo se aleja y desde cuándo se fija en otra cosa (ver Sucesos). */
		String pendiente;
		/** Lo que va a decir con ese gesto, y a quién; null si otro habla por él. */
		Comentario.Momento dice;
		ServerPlayer aQuien;
		/** El último al que ha oído tocar. */
		ServerPlayer musico;
		Vec3 foco;
		int cuando, atento, aparta, libre;
		/** La última broma que le han gastado, y desde cuándo le vuelve a asustar un arma. */
		int broma = -SE_LE_PASA, valor;
		/** Si le ha pillado la lluvia, el punto de su ruta donde se cobija, -1 si no hay, y hasta cuándo espera allí. */
		boolean lluvia;
		int refugio = -1, escampa;
		/** Quién le pega, cuántos golpes seguidos lleva, cuándo llega su empujón y desde cuándo puede dar otro. */
		UUID pega;
		/** Cuándo explota la pompa que tiene al lado. */
		int pincha;
		int golpes, empuja, descansa;
		/** Lo que lleva encima para cada jugador: que tiene algo que pedir, que espera la entrega o que hay que hablar con él. */
		final Globo[] senales = new Globo[2 * SENALES.length];

		Vecino(Charla.Repertorio voz, double[][] ruta, double en, double[] puesto) {
			this.voz = voz;
			this.ruta = this.suya = ruta;
			this.puesto = puesto;
			this.en = en;
			this.colocar();
		}

		/** Si atiende tras un mostrador con toldo. */
		boolean mostrador() {
			return this.puesto != null && !this.voz.mesa;
		}

		/** Hace ese gesto y, mientras tanto, no anda. */
		void hacer(ServerLevel nivel, String gesto) {
			if (this.muneco != null) {
				int t = nivel.getServer().getTickCount();
				this.quieto = Math.max(this.quieto, t + this.reaccion.empezar(nivel, gesto, this.muneco, this.sencillo, this.deBedrock, t));
			}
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

		/** Un punto fijo del puesto, a esa distancia por delante de quien atiende. */
		Vec3 delante(double lejos, double alto) {
			double a = Math.toRadians(this.puesto[3]);
			return new Vec3(this.puesto[0] - Math.sin(a) * lejos, this.puesto[1] + alto, this.puesto[2] + Math.cos(a) * lejos);
		}

		void delante(Globo g, ServerLevel nivel, double lejos, double alto) {
			Vec3 p = this.delante(lejos, alto);
			g.poner(nivel, p.x, p.y, p.z);
		}

		void sinBedrock() {
			if (this.deBedrock != null) {
				this.deBedrock.discard();
				this.deBedrock = null;
			}
			if (this.nombreBedrock != null) {
				this.nombreBedrock.discard();
				this.senalBedrock.discard();
				this.nombreBedrock = this.senalBedrock = null;
			}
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
			if (this.deBedrock != null) {
				this.deBedrock.setPos(this.x, this.y, this.z);
				this.deBedrock.mirar(this.giro, this.giro, 0);
			}
			for (int i = 1; i < this.senales.length; i += 2) {
				if (this.senales[i] != null && this.puesto == null) {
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
			this.sinBedrock();
			this.muneco = this.sencillo = null;
		}
	}

	static final List<Vecino> VECINOS = new ArrayList<>();
	/** Lo que tiene que decir un vecino cuando se cierre su menú: antes no se vería. */
	private record Luego(Vecino quien, int hasta) {
	}

	private static final Map<UUID, Luego> LUEGO = new HashMap<>();

	private Vecinos() {
	}

	static void preparar(ServerLevel nivel) {
		VECINOS.clear();
		LUEGO.clear();
		Bocadillo.limpiar();
		Oido.limpiar();
		Vacas.limpiar();
		Sucesos.limpiar();
		Jota.limpiar();
		Comentario.preparar();
		Charla.cargar(nivel.getServer());
		Gson gson = new Gson();
		JsonObject datos = Boceto.json("vecinos.json");
		Ivy.voz = gson.fromJson(datos.get("ivy"), Charla.Repertorio.class);
		JsonArray paseos = Boceto.DATOS.getAsJsonArray("paseos");
		for (var e : datos.getAsJsonArray("vecinos")) {
			Charla.Repertorio r = gson.fromJson(e, Charla.Repertorio.class);
			double[] puesto = r.puesto == null ? null : puesto(r.puesto);
			if (puesto == null && r.ruta < 0) {
				continue; // Solo atiende, y la ciudad aún no tiene su puesto.
			}
			double[][] ruta = andable(gson.fromJson(paseos.get(Math.max(0, r.ruta)), double[][].class));
			VECINOS.add(new Vecino(r, ruta, nivel.getRandom().nextInt(ruta.length), puesto));
		}
	}

	/** El sitio de quien atiende ese puesto; null si la ciudad aún no lo tiene. */
	private static double[] puesto(String cual) {
		JsonObject m = MesasCasino.crupier(cual);
		m = m == null ? Boceto.DATOS.getAsJsonObject(cual) : m;
		return m == null ? null : new double[] {m.get("x").getAsDouble(), m.get("y").getAsDouble(), m.get("z").getAsDouble(), m.get("giro").getAsDouble()};
	}

	/** Quién atiende ese puesto, o null si nadie. */
	public static String quienAtiende(String puesto) {
		return VECINOS.stream().filter(v -> puesto.equals(v.voz.puesto)).map(v -> v.voz.id).findFirst().orElse(null);
	}

	/** El puesto que atiende ese vecino, o null si ninguno. */
	public static String puestoDe(String quien) {
		return VECINOS.stream().filter(v -> v.voz.id.equals(quien)).map(v -> v.voz.puesto).findFirst().orElse(null);
	}

	/** El nombre de pila de quien atiende ese puesto, o null si nadie. */
	public static String nombreDe(String puesto) {
		return VECINOS.stream().filter(v -> puesto.equals(v.voz.puesto)).map(v -> v.voz.nombre.split(" ")[0]).findFirst().orElse(null);
	}

	/** Algo corto de quien atiende ese puesto, para la cabecera de su menú. */
	public static String fraseTienda(ServerPlayer j, String puesto) {
		for (Vecino v : VECINOS) {
			if (puesto.equals(v.voz.puesto)) {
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
		if (v.mostrador()) {
			// Por encima del gorro lo taparía el toldo: va en el frente del mostrador.
			v.rotulo = Globo.nombre(nivel, v.voz.nombre, 0xFFFFFF, 0, false).fijo((float) v.puesto[3]);
			v.delante(v.rotulo, nivel, MOSTRADOR, 0.42);
			return;
		}
		// Por encima del gorro.
		v.rotulo = Globo.nombre(nivel, v.voz.nombre, 0xFFFFFF, (float) (v.voz.alto - 0.36 - v.muneco.getBbHeight()), false).encima(nivel, v.muneco);
	}

	private static ItemStack enMano(Vecino v) {
		return new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(v.voz.mano)));
	}

	private static Adorno.Muneco sencillo(ServerLevel nivel, Vecino v, String etiqueta) {
		return new Adorno.Muneco(nivel, v.voz.nombre, etiqueta, "{texture:\"minecraft:entity/player/wide/kai\",model:\"wide\"}", Adorno::sencillo)
			.vestir(v.voz.ropa.stream().mapToInt(Adorno::color).toArray());
	}

	/** Otro igual que él, para una escena: el que ven quienes juegan sin los gráficos del servidor. */
	static Adorno.Muneco sencillo(ServerLevel nivel, String id, String etiqueta) {
		Adorno.Muneco m = sencillo(nivel, de(id), etiqueta);
		m.mirar(180);
		return m;
	}

	private static void crearSencillo(ServerLevel nivel, Vecino v) {
		v.sencillo = sencillo(nivel, v, Vida.VECINO);
		v.sencillo.setItemSlot(EquipmentSlot.MAINHAND, enMano(v));
		v.aplicar();
		Vida.pasajera(nivel, v.sencillo);
	}

	private static void crearDeBedrock(ServerLevel nivel, Vecino v) {
		v.deBedrock = new FigurasBedrock.Persona(nivel, v.voz.id, Vida.VECINO);
		v.deBedrock.setItemSlot(EquipmentSlot.MAINHAND, enMano(v));
		v.aplicar();
		Vida.pasajera(nivel, v.deBedrock);
		if (v.mostrador()) {
			Vec3 p = v.delante(MOSTRADOR, 0.42);
			v.nombreBedrock = new FigurasBedrock.Ancla(nivel, "rotulo").con("cual", FigurasBedrock.rotulo("nombre|" + v.voz.id)).con("giro", (float) v.puesto[3]).poner(p.x, p.y, p.z);
			p = v.delante(1.5, 4.25);
			v.senalBedrock = new FigurasBedrock.Ancla(nivel, "rotulo").con("cual", 0).poner(p.x, p.y, p.z);
		}
	}

	// --- Cada dos tics -------------------------------------------------------------------------------

	static void tick(ServerLevel nivel, int t) {
		nivel.players().forEach(j -> GRACIAS.computeIfAbsent(j.getUUID(), k -> new Gracia(t)).mirar(j, t));
		Bocadillo.tick(t);
		Oido.tick(t);
		if (t % 1200 == 0) {
			Charla.guardar();
		}
		for (Vecino v : VECINOS) {
			if (t % 20 == 0) {
				Jota.vuelve(v, t);
				aparecer(nivel, v);
			}
			if (v.muneco != null) {
				v.reaccion.tick(nivel, v.muneco, v.sencillo, v.deBedrock, t);
				escuchar(nivel, v, t);
				andar(nivel, v, t);
				Bocadillo.sigue(v.voz.id, v.x, v.y, v.z);
			}
		}
		alCerrar(nivel, t);
		Comentario.tick(nivel, t);
		nivel.players().forEach(j -> GRACIAS.get(j.getUUID()).quedarse(nivel, j, t));
	}

	private static void aparecer(ServerLevel nivel, Vecino v) {
		boolean alguien = false;
		boolean sinGraficos = false;
		boolean bedrock = false;
		for (ServerPlayer j : nivel.players()) {
			if (j.distanceToSqr(v.x, v.y, v.z) < VISTA * VISTA) {
				alguien = true;
				sinGraficos |= Adorno.sencillo(j);
				bedrock |= Adorno.esBedrock(j);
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
		if (v.sencillo != null) {
			v.sencillo.nombrar();
		}
		if (v.muneco != null && bedrock && (v.deBedrock == null || v.deBedrock.isRemoved())) {
			v.sinBedrock();
			crearDeBedrock(nivel, v);
		} else if (!bedrock) {
			v.sinBedrock();
		}
		senalar(nivel, v);
	}

	/** Cada señal la ven solo los jugadores a los que les toca, encima del muñeco que ve cada uno. */
	private static void senalar(ServerLevel nivel, Vecino v) {
		if (v.deBedrock != null) {
			for (ServerPlayer j : nivel.players()) {
				if (Adorno.esBedrock(j) && j.distanceToSqr(v.x, v.y, v.z) < VISTA * VISTA) {
					int cual = Misiones.senal(j, v.voz.id);
					if (v.senalBedrock == null) {
						v.deBedrock.para(j, "senal", cual);
					} else {
						v.senalBedrock.para(j, "cual", cual == 0 ? 0 : FigurasBedrock.rotulo("senal|" + cual));
					}
				}
			}
		}
		for (int i = 0; i < v.senales.length; i++) {
			int cual = i / 2 + 1;
			boolean graficos = i % 2 == 0;
			Adorno.Muneco lleva = graficos ? v.muneco : v.sencillo;
			Predicate<ServerPlayer> ve = j -> (graficos ? Adorno.conGraficos(j) : Adorno.sencillo(j)) && Misiones.senal(j, v.voz.id) == cual;
			boolean hace = lleva != null && nivel.players().stream().anyMatch(j -> j.distanceToSqr(v.x, v.y, v.z) < SE_SENALA * SE_SENALA && ve.test(j));
			if (!hace || v.senales[i] != null && v.senales[i].quitado()) {
				v.sinSenal(i);
			}
			if (hace && v.senales[i] == null) {
				float sube = (float) (v.voz.alto + 0.04);
				if (v.mostrador()) {
					// Encima del rótulo del puesto: debajo del toldo no se vería.
					v.senales[i] = Globo.senal(nivel, SENALES[cual - 1], 1.4F, ve, 0);
					v.delante(v.senales[i], nivel, 1.5, 4.25);
				} else if (graficos) {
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
		ServerPlayer cerca = null;
		double menor = v.puesto != null ? ATIENDE * ATIENDE : SE_PARA * SE_PARA;
		for (ServerPlayer j : nivel.players()) {
			double d = j.distanceToSqr(v.x, v.y, v.z);
			if (d < menor && !j.isSpectator()) {
				menor = d;
				cerca = j;
			}
		}
		Sucesos.aMitad(nivel, v, t);
		if (!v.reaccion.ocupada() && v.pendiente == null) {
			reaccionar(nivel, v, t);
		}
		if (v.oye != null && v.habla <= t) {
			v.pendiente = null;
			v.foco = null;
			if (!v.camina) {
				v.mirarA(v.oye.quien.getX(), v.oye.quien.getZ());
				v.aplicar();
			}
			return;
		}
		if (Sucesos.seguir(nivel, v, t)) {
			return;
		}
		if (cerca != null) {
			v.mirarA(cerca.getX(), cerca.getZ());
			v.aplicar();
			return;
		}
		if (v.puesto != null) {
			v.colocar();
			v.aplicar();
			return;
		}
		if (Sucesos.llover(nivel, v, t) || v.quieto > t) {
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

	// --- Sus gestos ----------------------------------------------------------------------------------

	/** Lo que hace un jugador con el cuerpo, para que le imiten. */
	private static final class Gracia {
		private boolean sube, agachado;
		private double y;
		/** Desde dónde cae, y dónde estaba hace dos tics. */
		private double alto;
		private Vec3 antes = Vec3.ZERO;
		private final int[] veces = new int[2], ultima = new int[2];
		/** El gesto con el que le imitan en este tic, o null. */
		String imita;
		/** A quién mira sin apartar la vista, desde cuándo, y hasta cuándo no le dicen nada por mirar. */
		private Vecino mira;
		private int desde, calla;
		/** Cuándo le dice algo quien tenga al lado, aunque no lo mire, si sigue por allí; 0 si no hay nadie. */
		private int rato;

		Gracia(int t) {
			this.calla = t + AL_ENTRAR;
		}

		/** Quien se queda mirando a un vecino, o pasa un buen rato a su lado, le oye un comentario de vez en cuando, sin hacerle clic. En una mesa del Casino no, que se mira la mesa; mientras suena un instrumento, tampoco. */
		void quedarse(ServerLevel nivel, ServerPlayer j, int t) {
			if (j.isSpectator() || Formularios.ocupado(j) || Misiones.enPrueba(j) || Bocadillo.lee(j) || !Sesion.iniciada(j) || Combate.enCombate(j)) {
				this.mira = null;
				return;
			}
			Vecino v = t < this.calla ? null : mirado(j);
			if (v != this.mira) {
				this.mira = v;
				this.desde = t;
			}
			boolean dice = v != null && t - this.desde >= SE_QUEDA;
			if (!dice && t % 10 == 0) {
				if (VECINOS.stream().noneMatch(x -> libre(x, j))) {
					this.rato = 0;
				} else if (this.rato == 0) {
					this.rato = t + UN_BUEN_RATO + nivel.getRandom().nextInt(UN_BUEN_RATO);
				} else if (t >= this.rato && t >= this.calla) {
					v = VECINOS.stream().filter(x -> libre(x, j) && Comentario.aLaVista(j, x)).min(Comparator.comparingDouble(x -> j.distanceToSqr(x.x, x.y, x.z))).orElse(null);
					dice = v != null;
				}
			}
			if (dice) {
				String frase = Charla.conoce(j, v.voz) ? Charla.comentar(j, v.voz) : Charla.responder(j, v.voz);
				decir(nivel, v, frase, j, t);
				Bocadillo.sinEspera(v.voz.id, j);
				this.mira = null;
				this.rato = 0;
				this.calla = t + Bocadillo.duracion(frase) + OTRO_COMENTARIO + nivel.getRandom().nextInt(OTRO_COMENTARIO);
			}
		}

		void mirar(ServerPlayer j, int t) {
			this.imita = null;
			this.caer(j);
			// Sin mirar si ha tocado el suelo: entre dos saltos seguidos lo pisa un solo tic y aquí se mira cada dos.
			boolean sube = !j.onGround() && j.getY() > this.y + 0.05;
			if (sube && !this.sube) {
				this.otra(0, "salta", t);
			}
			if (!this.agachado && j.isShiftKeyDown()) {
				this.otra(1, "imita", t);
			}
			this.sube = sube;
			this.agachado = j.isShiftKeyDown();
			this.y = j.getY();
		}

		/** Si acaba de aterrizar desde alto sin querer: ni volando, ni nadando, ni porque lo hayan llevado a otro sitio. */
		private void caer(ServerPlayer j) {
			Vec3 p = j.position();
			boolean suelta = j.getAbilities().flying || j.isFallFlying() || j.isInWater() || j.isPassenger() || j.onClimbable() || p.distanceToSqr(this.antes) > SALTA_DE_SITIO * SALTA_DE_SITIO;
			this.alto = suelta ? p.y : Math.max(this.alto, p.y);
			this.antes = p;
			if (j.onGround()) {
				if (this.alto - p.y >= BATACAZO) {
					Sucesos.pasa(j, Suceso.CAIDA);
				}
				this.alto = p.y;
			}
		}

		private void otra(int cual, String gesto, int t) {
			this.veces[cual] = t - this.ultima[cual] <= SEGUIDOS ? this.veces[cual] + 1 : 1;
			this.ultima[cual] = t;
			if (this.veces[cual] == 2) {
				this.veces[cual] = 0;
				this.imita = gesto;
			}
		}
	}

	private static final Map<UUID, Gracia> GRACIAS = new HashMap<>();

	/** Si está a la distancia a la que se habla y no atiende una mesa ni está pendiente de otra cosa. */
	private static boolean libre(Vecino v, ServerPlayer j) {
		return !v.voz.mesa && v.oye == null && v.foco == null && v.muneco != null && v.muneco.level() == j.level() && j.distanceToSqr(v.x, v.y, v.z) < ATIENDE * ATIENDE;
	}

	/** El vecino al que tiene en la mira. */
	private static Vecino mirado(ServerPlayer j) {
		Vec3 ojos = j.getEyePosition(), lejos = ojos.add(j.getLookAngle().scale(ATIENDE));
		return VECINOS.stream().filter(v -> libre(v, j) && v.muneco.getBoundingBox().inflate(0.2).clip(ojos, lejos).isPresent() && j.hasLineOfSight(v.muneco))
			.min(Comparator.comparingDouble(v -> j.distanceToSqr(v.x, v.y, v.z))).orElse(null);
	}

	static void olvidar(UUID id) {
		GRACIAS.remove(id);
		Oido.olvidar(id);
		Sucesos.olvidar(id);
		Jota.olvidar(id);
		Comentario.olvidar(id);
	}

	/** Imita a quien salta o se agacha a su lado, y saluda a quien llega. */
	private static void reaccionar(ServerLevel nivel, Vecino v, int t) {
		for (ServerPlayer j : nivel.players()) {
			if (j.isSpectator() || j.distanceToSqr(v.x, v.y, v.z) > SALUDA * SALUDA) {
				continue;
			}
			String gesto = GRACIAS.get(j.getUUID()).imita;
			if (gesto == null) {
				if (v.oye != null || t - v.saludo < A_OTRO || t - v.saludados.getOrDefault(j.getUUID(), -OTRA_VEZ) < OTRA_VEZ || !j.hasLineOfSight(v.muneco)) {
					continue;
				}
				gesto = v.voz.saluda;
				v.saludo = t;
				v.saludados.values().removeIf(q -> t - q > OTRA_VEZ);
				v.saludados.put(j.getUUID(), t);
			}
			v.mirarA(j.getX(), j.getZ());
			v.aplicar();
			v.hacer(nivel, gesto);
			if (GRACIAS.get(j.getUUID()).imita != null) {
				Comentario.de(j, v, gesto.equals("salta") ? Comentario.Momento.SALTA : Comentario.Momento.AGACHA, t);
			}
			return;
		}
	}

	// --- La música ------------------------------------------------------------------------------------

	/** Lo que acaba de tocar un jugador. */
	public static void oyen(ServerPlayer j, Timbre t, List<Gesto> gestos) {
		Oido.oye(j, t, gestos, j.level().getServer().getTickCount());
	}

	/** Cómo le ha salido una nota de una canción. @param vale de 0, fallada, a 100, clavada */
	public static void acierto(ServerPlayer j, int vale) {
		Oido.acierto(j, vale, j.level().getServer().getTickCount());
	}

	/** Se mueve con lo que oye: baila, se compadece o se tapa los oídos. Quien pasea, además, hace corro o se aleja. */
	private static void escuchar(ServerLevel nivel, Vecino v, int t) {
		v.camina = false;
		v.oye = Oido.cerca(nivel, v.x, v.y, v.z, v.puesto == null ? ACUDE : OYE);
		if (v.oye == null) {
			acabar(nivel, v);
			return;
		}
		v.musico = v.oye.quien;
		Oido.Suena antes = v.siente;
		v.siente = v.oye.suena();
		v.oido[v.siente.ordinal()] += 2;
		if (v.habla > t) {
			return;
		}
		boolean jota = Jota.sabe(v) && v.oye.castanuelas();
		if (antes == Oido.Suena.NADA) {
			if (jota) {
				Jota.empieza(nivel, v);
			}
			v.otro = t + nivel.getRandom().nextInt(10); // Que no vayan todos a la vez.
		}
		if (jota && Jota.visita(v)) {
			v.camina = Jota.acercarse(v);
		} else if (v.puesto == null) {
			v.camina = v.siente == Oido.Suena.ESTRIDENTE ? seguir(v, v.oye.quien.position(), SE_VA, true) : v.siente == Oido.Suena.BIEN && !v.reaccion.ocupada() && seguir(v, v.oye.quien.position(), CORRO + VECINOS.indexOf(v) % 3 * 0.8, false);
		}
		boolean deGolpe = v.siente == Oido.Suena.ESTRIDENTE && antes != v.siente;
		if (!deGolpe && (v.reaccion.ocupada() || t < v.otro || v.camina && (jota || v.siente == Oido.Suena.BIEN))) {
			return;
		}
		boolean alegre = v.voz.musica.equals("baila");
		List<String> cuales = switch (v.siente) {
			case BIEN -> jota ? Jota.toca(nivel, v, t) : alegre || v.oido[v.siente.ordinal()] > SE_ANIMA ? BAILES : SERIOS;
			case MAL -> alegre ? PENAS : QUEJAS;
			case ESTRIDENTE -> alegre || deGolpe ? List.of("oidos") : HARTO;
			default -> List.of("compas");
		};
		dedicar(nivel, v, cuales);
		opinar(v, jota, t);
		v.otro = v.quieto + nivel.getRandom().nextInt(6);
	}

	/** Lo que le parece lo que oye. Si lleva un buen rato, habla de eso. */
	private static void opinar(Vecino v, boolean jota, int t) {
		int mal = v.oido[Oido.Suena.MAL.ordinal()] + v.oido[Oido.Suena.ESTRIDENTE.ordinal()], bien = v.oido[Oido.Suena.BIEN.ordinal()];
		Comentario.Momento que = switch (v.siente) {
			case BIEN -> jota ? Comentario.Momento.JOTA : bien > UN_RATO ? Comentario.Momento.MUSICA_RATO_BIEN : Comentario.Momento.MUSICA_BIEN;
			case MAL -> mal > UN_RATO ? Comentario.Momento.MUSICA_RATO_MAL : Comentario.Momento.MUSICA_MAL;
			case ESTRIDENTE -> mal > UN_RATO ? Comentario.Momento.MUSICA_RATO_MAL : Comentario.Momento.MUSICA_ESTRIDENTE;
			default -> null;
		};
		if (que != null) {
			Comentario.de(v.oye.quien, v, que, t);
		}
	}

	/** Uno de esos gestos, a ser posible distinto del anterior. */
	static void dedicar(ServerLevel nivel, Vecino v, List<String> cuales) {
		List<String> otros = cuales.stream().filter(g -> !g.equals(v.gesto) || g.equals("oidos")).toList();
		v.gesto = Charla.una(otros.isEmpty() ? cuales : otros, nivel.getRandom());
		v.hacer(nivel, v.gesto);
	}

	/** Al acabar aplaude, menea la cabeza o da gracias al cielo, según lo que más haya oído. */
	private static void acabar(ServerLevel nivel, Vecino v) {
		if (v.siente == Oido.Suena.NADA || v.reaccion.ocupada()) {
			return;
		}
		int mas = 0, todo = 0;
		for (int i = 0; i < v.oido.length; i++) {
			mas = v.oido[i] > v.oido[mas] ? i : mas;
			todo += v.oido[i];
		}
		if (todo >= LARGA) {
			dedicar(nivel, v, switch (Oido.Suena.values()[mas]) {
				case BIEN -> v.voz.musica.equals("baila") ? List.of("aplaude", "celebra") : List.of("aplaude");
				case MAL -> List.of("niega", "pena");
				case ESTRIDENTE -> List.of("palma");
				default -> List.of("asiente");
			});
			Oido.Suena fue = Oido.Suena.values()[mas];
			if (v.musico != null && !v.musico.isRemoved() && (fue == Oido.Suena.BIEN || fue == Oido.Suena.MAL || fue == Oido.Suena.ESTRIDENTE)) {
				Comentario.de(v.musico, v, fue == Oido.Suena.BIEN ? Comentario.Momento.MUSICA_FIN_BIEN : Comentario.Momento.MUSICA_FIN_MAL, nivel.getServer().getTickCount());
			}
		}
		Arrays.fill(v.oido, 0);
		v.siente = Oido.Suena.NADA;
	}

	/** Da un paso por su ruta hacia allí, o en contra. @param lejos a qué distancia se para @return si lo ha dado */
	static boolean seguir(Vecino v, Vec3 j, double lejos, boolean huye) {
		double d = Math.sqrt(j.distanceToSqr(v.x, v.y, v.z));
		if (huye ? d >= lejos : d <= lejos) {
			return false;
		}
		int n = v.ruta.length, va = 0;
		double mejor = d;
		for (int lado = -1; lado <= 1; lado += 2) {
			// Dos pasos más allá: la ruta hace eses.
			double[] p = v.ruta[Math.floorMod((int) Math.round(v.en) + lado * 4, n)];
			double q = Math.sqrt(j.distanceToSqr(p[0], p[1], p[2]));
			if (huye ? q > mejor + 0.3 : q < mejor - 0.3) {
				mejor = q;
				va = lado;
			}
		}
		if (va == 0) {
			return false;
		}
		v.en = (v.en + PASO * (huye ? HUYE : PRISA) * va + n) % n;
		v.colocar();
		v.giro += va == v.voz.sentido ? 0 : 180;
		v.aplicar();
		return true;
	}

	/** El gesto de ese vecino, si está a la vista de alguien. */
	public static void hacer(ServerPlayer j, String id, String gesto) {
		Vecino v = de(id);
		if (v != null && v.muneco != null && v.muneco.level() == j.level()) {
			v.hacer(j.level(), gesto);
		}
	}

	/** Lo que hace quien atiende al lado de ese jugador. @param mesa si es un crupier; si no, quien lleva una tienda */
	public static void atiende(ServerPlayer j, boolean mesa, String gesto) {
		VECINOS.stream().filter(v -> v.puesto != null && v.voz.mesa == mesa && v.muneco != null && v.muneco.level() == j.level() && j.distanceToSqr(v.x, v.y, v.z) < (ATIENDE + 1) * (ATIENDE + 1))
			.min(Comparator.comparingDouble(v -> j.distanceToSqr(v.x, v.y, v.z))).ifPresent(v -> v.hacer(j.level(), gesto));
	}

	/** Le han dado un golpe (ver Sucesos). */
	public static void golpear(ServerPlayer j, Entity e) {
		ServerLevel nivel = j.level();
		int t = nivel.getServer().getTickCount();
		for (Vecino v : VECINOS) {
			if ((e == v.muneco || e == v.sencillo || e == v.deBedrock) && t - v.golpe > 10) {
				Sucesos.golpe(j, v, t);
				Bocadillo.sonido(j, e, SoundEvents.VILLAGER_NO, 0.4F, 0.85F + VECINOS.indexOf(v) * 0.045F);
				return;
			}
		}
	}

	/** Una frase sobre algo que acaba de pasar, con el gesto que ya está haciendo. No lo detiene: si se aparta o corre, lo que dice va con él. */
	static void comentar(ServerPlayer j, Vecino v, String frase, int t) {
		Bocadillo.decir(j.level(), v.voz, v.x, v.y, v.z, frase, j);
		Bocadillo.sinEspera(v.voz.id, j);
		Gracia g = GRACIAS.get(j.getUUID());
		if (g != null) {
			g.calla = Math.max(g.calla, t + Bocadillo.duracion(frase) + OTRO_COMENTARIO);
		}
	}

	private static void decir(ServerLevel nivel, Vecino v, String frase, ServerPlayer para, int t) {
		decir(nivel, v, frase, para, t, Reaccion.segun(v.voz, frase, nivel.getRandom()));
	}

	private static void decir(ServerLevel nivel, Vecino v, String frase, ServerPlayer para, int t, String gesto) {
		v.hacer(nivel, gesto);
		Bocadillo.decir(nivel, v.voz, v.x, v.y, v.z, frase, para);
		v.habla = t + Bocadillo.duracion(frase);
		v.quieto = Math.max(v.quieto, v.habla);
	}

	/** Un aviso para quien acaba de hacerle clic a alguien: sale debajo de lo que le conteste. */
	public static void pie(ServerPlayer j, Component... lineas) {
		Bocadillo.pie(j, List.of(lineas));
	}

	/** Le contesta algo a un jugador. */
	public static void decir(ServerPlayer j, String id, String frase) {
		decir(j, id, frase, Reaccion.segun(de(id).voz, frase, j.getRandom()));
	}

	/** @param gesto con el que lo dice */
	public static void decir(ServerPlayer j, String id, String frase, String gesto) {
		Bocadillo.callar(id, j);
		decir(j.level(), de(id), frase, j, j.level().getServer().getTickCount(), gesto);
	}

	private static void alCerrar(ServerLevel nivel, int t) {
		LUEGO.entrySet().removeIf(e -> {
			ServerPlayer j = nivel.getServer().getPlayerList().getPlayer(e.getKey());
			Vecino v = e.getValue().quien;
			if (j == null || j.level() != nivel || e.getValue().hasta < t || j.distanceToSqr(v.x, v.y, v.z) > ATIENDE * ATIENDE) {
				return true;
			}
			if (Formularios.ocupado(j) || Misiones.enPrueba(j)) {
				return false;
			}
			decir(nivel, v, Charla.responder(j, v.voz), j, t);
			return true;
		});
	}

	private static Vecino de(String id) {
		return VECINOS.stream().filter(v -> v.voz.id.equals(id)).findFirst().orElse(null);
	}

	/** La figura suya que ve ese jugador, o null si no hay ninguna. */
	public static Entity figura(ServerPlayer j, String id) {
		Vecino v = de(id);
		return v == null ? null : Bedrock.es(j) ? v.deBedrock : Adorno.conGraficos(j) ? v.muneco : v.sencillo;
	}

	/** Dónde está ahora, o null si no existe. */
	public static Vec3 donde(String id) {
		Vecino v = de(id);
		return v == null ? null : new Vec3(v.x, v.y, v.z);
	}

	/** Si tiene un puesto: al hacerle clic se abre su tienda. */
	public static boolean atiende(String id) {
		Vecino v = de(id);
		return v != null && v.puesto != null;
	}

	/** Si es uno de los que pasean. */
	public static boolean pasea(Entity e) {
		return VECINOS.stream().anyMatch(v -> v.puesto == null && (e == v.muneco || e == v.sencillo || e == v.deBedrock));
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
			if (e == v.muneco || e == v.sencillo || e == v.deBedrock) {
				if (Recorrido.toca(j, v.voz.id) || Bocadillo.pulsado(j)) {
					return;
				}
				v.mirarA(j.getX(), j.getZ());
				v.aplicar();
				boolean buscaba = Seguimiento.encontrado(j, v.voz.id);
				// Quien atiende un puesto abre su tienda, salvo que se le busque por su misión.
				if (Recorrido.hablar(j, v.voz.id) || v.puesto != null && (buscaba || Recorrido.buscaMision(j)) && Misiones.ofrecer(j, v.voz.id)) {
					if (!v.reaccion.ocupada()) {
						v.hacer(nivel, "explica");
					}
					Bocadillo.sonido(j, e, SoundEvents.VILLAGER_AMBIENT, 0.35F, 0.85F + VECINOS.indexOf(v) * 0.045F);
					return;
				}
				String mision = Misiones.hablar(j, v.voz.id, v.puesto != null);
				if (mision != null) {
					Bocadillo.callar(v.voz.id, j);
					if (!mision.isEmpty()) {
						decir(nivel, v, Charla.rellenar(mision, j), j, t);
					} else if (Charla.conoce(j, v.voz)) {
						v.hacer(nivel, "explica");
					} else { // Se presenta al cerrar el menú.
						v.hacer(nivel, v.voz.saluda);
						LUEGO.put(j.getUUID(), new Luego(v, t + TRAS_MENU));
					}
				} else if (v.puesto != null) {
					Bocadillo.callar(v.voz.id, j);
					v.hacer(nivel, Charla.conoce(j, v.voz) ? "asiente" : v.voz.saluda);
					Mostrador.abrir(j, v.voz.puesto);
					if (!Bocadillo.espera(v.voz.id, j)) {
						LUEGO.put(j.getUUID(), new Luego(v, t + TRAS_MENU));
					}
				} else if (Bocadillo.espera(v.voz.id, j)) {
					Bocadillo.soltarPie(j);
					return;
				} else {
					decir(nivel, v, Charla.responder(j, v.voz), j, t);
				}
				Bocadillo.soltarPie(j);
				Bocadillo.sonido(j, e, SoundEvents.VILLAGER_AMBIENT, 0.35F, 0.85F + VECINOS.indexOf(v) * 0.045F);
				return;
			}
		}
	}
}
