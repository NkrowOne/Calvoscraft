package gg.calvos.craft.ciudad;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import gg.calvos.craft.juego.Formularios;
import gg.calvos.craft.juego.Misiones;
import gg.calvos.craft.juego.Mostrador;
import gg.calvos.craft.juego.Recorrido;
import gg.calvos.craft.juego.Seguimiento;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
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

/** Los vecinos que pasean por la ciudad, y los que atienden un puesto. Quiénes son y qué dicen está en calvoscraft/vecinos.json; su aspecto sale de herramientas/generar_vecinos.py. */
public final class Vecinos {
	private static final int VISTA = 72;
	private static final double SE_PARA = 2.6;
	/** Lo que avanzan cada dos tics, en puntos de la ruta, que están a medio bloque. */
	private static final double PASO = 0.34;
	/** Desde dónde atiende a quien se acerca a su puesto. */
	private static final double ATIENDE = 5;
	/** Pasado este tiempo con el menú abierto, ya no dice nada al cerrarlo. */
	private static final int TRAS_MENU = 30 * 20;
	/** En el orden de {@link Misiones#senal}. */
	private static final String[] SENALES = {"&6&l!", "&a&l✔", "&b&l▼"};
	private static final double SE_SENALA = 48;
	/** Lo que hay del tendero a la cara de fuera del mostrador. */
	private static final double MOSTRADOR = 1.53;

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
		/** Con sus gráficos, vestido con ropa normal para quien no los tiene, y el de Bedrock. */
		Adorno.Muneco muneco;
		Adorno.Muneco sencillo;
		FigurasBedrock.Persona deBedrock;
		/** En Bedrock, el nombre y la señal de quien atiende un puesto van en el mostrador. */
		FigurasBedrock.Ancla nombreBedrock;
		FigurasBedrock.Ancla senalBedrock;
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

		/** Si atiende tras un mostrador con toldo. */
		boolean mostrador() {
			return this.puesto != null && !this.voz.mesa;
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

	private static final List<Vecino> VECINOS = new ArrayList<>();
	/** Lo que tiene que decir quien atiende un puesto, cuando se cierre su menú: antes no se vería. */
	private record Luego(Vecino quien, int hasta) {
	}

	private static final Map<UUID, Luego> LUEGO = new HashMap<>();

	private Vecinos() {
	}

	static void preparar(ServerLevel nivel) {
		VECINOS.clear();
		LUEGO.clear();
		Bocadillo.limpiar();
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
		Bocadillo.tick(t);
		if (t % 1200 == 0) {
			Charla.guardar();
		}
		for (Vecino v : VECINOS) {
			if (t % 20 == 0) {
				aparecer(nivel, v);
			}
			if (v.muneco != null) {
				andar(nivel, v, t);
			}
		}
		alCerrar(nivel, t);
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

	private static void decir(ServerLevel nivel, Vecino v, String frase, ServerPlayer para, int t) {
		Bocadillo.decir(nivel, v.voz, v.x, v.y, v.z, frase, para);
		v.quieto = t + Bocadillo.duracion(frase);
	}

	/** Le contesta algo a un jugador. */
	public static void decir(ServerPlayer j, String id, String frase) {
		Vecino v = de(id);
		Bocadillo.callar(id, j);
		decir(j.level(), v, frase, j, j.level().getServer().getTickCount());
	}

	private static void alCerrar(ServerLevel nivel, int t) {
		LUEGO.entrySet().removeIf(e -> {
			ServerPlayer j = nivel.getServer().getPlayerList().getPlayer(e.getKey());
			Vecino v = e.getValue().quien;
			if (j == null || j.level() != nivel || e.getValue().hasta < t || j.distanceToSqr(v.x, v.y, v.z) > ATIENDE * ATIENDE) {
				return true;
			}
			if (Formularios.ocupado(j)) {
				return false;
			}
			decir(nivel, v, Charla.responder(j, v.voz), j, t);
			return true;
		});
	}

	private static Vecino de(String id) {
		return VECINOS.stream().filter(v -> v.voz.id.equals(id)).findFirst().orElse(null);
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
					Bocadillo.sonido(j, e, SoundEvents.VILLAGER_AMBIENT, 0.35F, 0.85F + VECINOS.indexOf(v) * 0.045F);
					return;
				}
				String mision = Misiones.hablar(j, v.voz.id, Charla.conoce(j, v.voz), v.puesto != null);
				if (mision != null) {
					Bocadillo.callar(v.voz.id, j);
					if (!mision.isEmpty()) {
						decir(nivel, v, Charla.rellenar(mision, j), j, t);
					}
				} else if (v.puesto != null) {
					Bocadillo.callar(v.voz.id, j);
					Mostrador.abrir(j, v.voz.puesto);
					if (!Bocadillo.espera(v.voz.id, j)) {
						LUEGO.put(j.getUUID(), new Luego(v, t + TRAS_MENU));
					}
				} else if (Bocadillo.espera(v.voz.id, j)) {
					return;
				} else {
					decir(nivel, v, Charla.responder(j, v.voz), j, t);
				}
				Bocadillo.sonido(j, e, SoundEvents.VILLAGER_AMBIENT, 0.35F, 0.85F + VECINOS.indexOf(v) * 0.045F);
				return;
			}
		}
	}
}
