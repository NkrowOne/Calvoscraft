package gg.calvos.craft.ciudad;

import com.google.gson.Gson;
import gg.calvos.craft.ciudad.Vecinos.Vecino;
import gg.calvos.craft.juego.Formularios;
import gg.calvos.craft.juego.Misiones;
import gg.calvos.craft.juego.Sesion;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/**
 * Lo que dicen los vecinos cuando reaccionan a algo: lo que oyen, lo que ven y lo que les hacen. Las frases, por momentos y por carácter, en reacciones_vecinos.json.
 * Habla uno solo, solo a quien lo ha provocado, y de vez en cuando: el gesto lo hacen siempre.
 */
final class Comentario {
	/** Lo que se hace con ellos se contesta casi siempre; lo demás, de vez en cuando. */
	enum Momento {
		MUSICA_BIEN(50, 90), MUSICA_MAL(70, 60), MUSICA_ESTRIDENTE(70, 45), MUSICA_RATO_BIEN(100, 90), MUSICA_RATO_MAL(100, 60), MUSICA_FIN_BIEN(70, 60), MUSICA_FIN_MAL(80, 60), JOTA(60, 60),
		PEDO(80, 30), POMPAS(50, 60), POLLO(60, 40), BURLA(70, 30), VUELA(50, 90), FUEGOS(60, 60), PELIGRO(80, 40), BAILE(50, 90), SUSTO(70, 40), GRACIA(50, 60), RUIDO(70, 60), CAIDA(80, 30),
		ESTRENO(60, 90), PREMIO(80, 40), GORDO(100, 20), PIERDE(100, 90),
		PISA_PEDO(100, 30), MOJADO(100, 10), TARTAZO(100, 10), HARTO_BROMA(100, 15), GOLPE(100, 20), GOLPES(100, 10), EMPUJON(100, 0), ARMA(100, 40), ARMA_HARTO(100, 20), ARMA_ALIVIO(70, 20), ARMA_GUSTA(80, 60),
		LLUVIA(60, 120), SALTA(40, 90), AGACHA(40, 90);

		/** De cada cien veces, cuántas lo dice; y lo que tarda ese jugador en volver a oírlo, en tics. */
		final int veces, descanso;

		Momento(int veces, int segundos) {
			this.veces = veces;
			this.descanso = segundos * 20;
		}

		/** Se lo han hecho a él: contesta aunque acabe de hablar otro. */
		boolean directo() {
			return this.ordinal() >= PISA_PEDO.ordinal() && this.ordinal() <= ARMA_HARTO.ordinal();
		}
	}

	private record Textos(Map<String, String> tonos, Map<String, Map<String, List<String>>> momentos) {
	}

	/** Un instrumento, con «tu», con «ese» y con un taco y en diminutivo. */
	private record Nombre(String tuyo, String ese, String puto) {
	}

	private static final Map<String, Nombre> INSTRUMENTOS = Map.ofEntries(
		ella("trompeta", "trompeta", "trompetita"), el("saxofon", "saxofón", "saxofoncito"), el("violin", "violín", "violincito"), ella("gaita", "gaita", "gaitita"), ella("guitarra", "guitarra", "guitarrita"),
		ella("electrica", "guitarra", "guitarrita"), el("piano", "piano", "pianito"), el("keytar", "teclado", "tecladito"), ella("bocina", "bocina", "bocinita"), el("acordeon", "acordeón", "acordeoncito"),
		el("tambor", "tambor", "tamborcito"), ellas("maracas", "maracas", "maraquitas"), ella("pandereta", "pandereta", "panderetita"), el("triangulo", "triángulo", "triangulito"),
		ellas("castanuelas", "castañuelas", "castañuelitas"), el("cencerro", "cencerro", "cencerrito"), el("silbato", "silbato", "silbatito")
	);
	private static final Nombre OTRO = el("", "instrumento", "instrumentito").getValue();

	/** Desde dónde se les entiende. */
	private static final double OYE = 12;
	/** En tics: lo que pasa entre dos comentarios de este tipo, y lo que se guarda uno mientras hay un menú abierto. */
	private static final int ENTRE = 12 * 20, ESPERA = 10 * 20;
	private static final int RECUERDA = 24;

	private record Luego(Vecino quien, Momento que, int hasta) {
	}

	/** Lo que ha oído un jugador. */
	private static final class Oidas {
		final Map<Momento, Integer> cuando = new HashMap<>();
		final Deque<String> frases = new ArrayDeque<>();
		int hasta;
		Luego luego;
	}

	private static final Map<UUID, Oidas> OIDAS = new HashMap<>();
	private static Textos textos;

	private Comentario() {
	}

	private static Map.Entry<String, Nombre> el(String clave, String nombre, String chico) {
		return Map.entry(clave, new Nombre("tu " + nombre, "ese " + nombre, "tu puto " + chico));
	}

	private static Map.Entry<String, Nombre> ella(String clave, String nombre, String chica) {
		return Map.entry(clave, new Nombre("tu " + nombre, "esa " + nombre, "tu puta " + chica));
	}

	private static Map.Entry<String, Nombre> ellas(String clave, String nombre, String chicas) {
		return Map.entry(clave, new Nombre("tus " + nombre, "esas " + nombre, "tus putas " + chicas));
	}

	static void preparar() {
		OIDAS.clear();
		textos = new Gson().fromJson(Boceto.json("reacciones_vecinos.json"), Textos.class);
		for (Momento m : Momento.values()) {
			if (!textos.momentos.containsKey(m.name())) {
				throw new IllegalStateException("Faltan las frases de " + m);
			}
		}
	}

	static void olvidar(UUID id) {
		OIDAS.remove(id);
	}

	/** Si le toca y se va a leer, lo dice. Con un menú delante espera un poco a que lo cierre. @return si lo ha dicho */
	static boolean de(ServerPlayer j, Vecino v, Momento que, int t) {
		Oidas o = OIDAS.computeIfAbsent(j.getUUID(), k -> new Oidas());
		if (t < o.cuando.getOrDefault(que, t) || !que.directo() && t < o.hasta || j.getRandom().nextInt(100) >= que.veces) {
			return false;
		}
		if (Formularios.ocupado(j)) {
			o.luego = new Luego(v, que, t + ESPERA);
			return false;
		}
		return decir(j, v, que, o, t);
	}

	/** Lo mismo, a quien esté más cerca y lo tenga a la vista. */
	static void alDeAlLado(ServerLevel nivel, Vecino v, Momento que, int t) {
		nivel.players().stream().filter(j -> j.distanceToSqr(v.x, v.y, v.z) < 7 * 7 && aLaVista(j, v)).findFirst().ifPresent(j -> de(j, v, que, t));
	}

	/** Lo que se guardó mientras había un menú abierto. */
	static void tick(ServerLevel nivel, int t) {
		for (ServerPlayer j : nivel.players()) {
			Oidas o = OIDAS.get(j.getUUID());
			if (o == null || o.luego == null || Formularios.ocupado(j) && t < o.luego.hasta) {
				continue;
			}
			Luego l = o.luego;
			o.luego = null;
			if (t < l.hasta) {
				decir(j, l.quien, l.que, o, t);
			}
		}
	}

	private static boolean decir(ServerPlayer j, Vecino v, Momento que, Oidas o, int t) {
		if (v.muneco == null || v.muneco.level() != j.level() || j.isSpectator() || !aLaVista(j, v) || !Sesion.iniciada(j) || Misiones.enPrueba(j) || !que.directo() && Bocadillo.lee(j)) {
			return false;
		}
		List<String> todas = textos.momentos.get(que.name()).get(textos.tonos.getOrDefault(v.voz.id, "fino"));
		List<String> nuevas = todas.stream().filter(f -> !o.frases.contains(f)).toList();
		String frase = Charla.una(nuevas.isEmpty() ? todas : nuevas, j.getRandom());
		o.frases.remove(frase);
		o.frases.addLast(frase);
		if (o.frases.size() > RECUERDA) {
			o.frases.removeFirst();
		}
		Nombre n = v.oye == null ? OTRO : INSTRUMENTOS.getOrDefault(v.oye.clave(), OTRO);
		Vecinos.comentar(j, v, frase.replace("{tuyo}", n.tuyo).replace("{ese}", n.ese).replace("{puto}", n.puto), t);
		RandomSource azar = j.getRandom();
		o.cuando.put(que, t + que.descanso + azar.nextInt(200));
		o.hasta = t + ENTRE + azar.nextInt(ENTRE);
		return true;
	}

	/** Si lo tiene bien a la vista, sin que el texto se salga de la pantalla, y a una distancia a la que se lee. */
	static boolean aLaVista(ServerPlayer j, Vecino v) {
		Vec3 va = new Vec3(v.x, v.y + 1.4, v.z).subtract(j.getEyePosition());
		return va.lengthSqr() < OYE * OYE && (va.lengthSqr() < 1 || j.getLookAngle().dot(va.normalize()) > 0.82) && j.hasLineOfSight(v.muneco);
	}
}
