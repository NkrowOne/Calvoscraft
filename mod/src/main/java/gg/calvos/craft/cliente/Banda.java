package gg.calvos.craft.cliente;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.juego.Conjunta;
import gg.calvos.craft.juego.Conjunta.Parte;
import gg.calvos.craft.juego.Tema;
import gg.calvos.craft.juego.Timbre;
import gg.calvos.craft.juego.Toques;
import gg.calvos.craft.musica.Coro;
import gg.calvos.craft.musica.Instrumento;
import gg.calvos.craft.red.BandaPayload;
import gg.calvos.craft.red.JuntosPayload;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * Tocar entre varios ({@link Conjunta}). El servidor dice quiénes tocan, qué parte lleva cada uno y cuándo empezó la canción (juego/Juntos); la canción entera la pone aquí este juego.
 * Quien toca la oye dentro de la suya ({@link Curso}); quien solo escucha, donde están los músicos. Lo que toca otra persona sale de la partitura, a compás, y calla mientras falla.
 * Lo que se ve está en {@link Atriles}.
 */
public final class Banda {
	/** A cuántos bloques se puede unir alguien y hasta dónde se oye a una banda desde fuera. */
	private static final int CERCA = 16, ALCANCE = 24;
	/** En milésimas: sin noticias de una banda, se olvida; lo que se espera a que el servidor diga que sí, y lo que tiene que faltar para la frase siguiente. */
	private static final int SE_OLVIDA = 3200, ESPERA = 2500, TIEMPO = 1900;
	/** Cada cuánto se cuenta lo que se lleva acertado, aunque no cambie nada, y lo que se ven los músicos al acabar, en milésimas. */
	private static final int CUENTA = 1000, DESPEDIDA = 4000;
	/** Cuántas milésimas más tarde que siempre puede llegar un mensaje antes de pensar que el reloj ha cambiado. */
	private static final int OTRO_RELOJ = 500;
	/** Lo que tarda en estar a punto quien empieza una canción, en milésimas. */
	private static final int PRONTO = 600;

	/** Uno de los que tocan. */
	static final class Uno {
		final int quien;
		final String nombre, instrumento;
		final Tema tema;
		final Parte parte;
		final int entra;
		boolean bien;
		int tanto;
		/** Si ha fallado algo en esta frase. */
		private boolean falla;

		private Uno(BandaPayload.Uno u, Tema tema, Parte parte, Uno antes) {
			this.quien = u.quien();
			this.nombre = u.nombre();
			this.instrumento = u.instrumento();
			this.tema = tema;
			this.parte = parte;
			this.entra = u.entra();
			this.bien = u.bien();
			this.tanto = u.tanto();
			this.falla = antes != null && antes.falla || !u.bien();
		}
	}

	private static final class Grupo {
		private final int id;
		private final Conjunta cual;
		private List<Uno> musicos = List.of();
		/** Cuándo empezó, en el reloj de aquí, y lo que tarda en llegar un mensaje: el que menos ha tardado es el que mejor lo dice. */
		private double desde = Double.MAX_VALUE;
		private int tarda = Integer.MAX_VALUE, tardios;
		private long visto;
		/** Para oírla desde fuera. */
		private final Reparto fuera = new Reparto();
		private int frase = -1;

		private Grupo(int id, Conjunta cual) {
			this.id = id;
			this.cual = cual;
		}

		private float va() {
			return (float) (milesimas() - this.desde) + this.tarda / 2F;
		}

		private void reloj(int va, int tarda) {
			double d = milesimas() - va;
			this.tarda = Math.min(this.tarda, tarda);
			this.tardios = d > this.desde + OTRO_RELOJ ? this.tardios + 1 : 0;
			if (d < this.desde || this.tardios > 2) {
				this.desde = d;
				this.tardios = 0;
			}
		}

		private Uno de(int quien) {
			return this.musicos.stream().filter(u -> u.quien == quien).findFirst().orElse(null);
		}
	}

	/** Lo que se calla la grabación de una parte antes de su primera nota, cuando la lleva alguien, en milésimas. */
	private static final int ANTES = 60;

	/** Quién hace sonar cada parte en una canción. */
	private static final class Reparto {
		private final Coro coro = new Coro(Parte.values().length);
		private final Map<Parte, String> puestas = new EnumMap<>(Parte.class);

		/** @param yo la parte que lleva uno mismo aquí, o null */
		private void pon(Conjunta c, List<Uno> l, Parte yo, int entra, String instrumento) {
			for (Parte p : Parte.values()) {
				List<Uno> suyos = l.stream().filter(u -> u.parte == p).toList();
				String sello = p == yo ? "yo " + instrumento + " " + entra : suyos.isEmpty() ? "" : suyos.getFirst().quien + " " + suyos.getFirst().instrumento + " " + suyos.getFirst().entra;
				if (!sello.equals(this.puestas.getOrDefault(p, ""))) {
					this.puestas.put(p, sello);
					if (p == yo) {
						Tema t = c.para(p, instrumento);
						// Lo que se canta nota a nota lo pone la canción (Cancion), y lo que no está grabado con ese instrumento, el suyo. Hasta la primera nota suena la grabación.
						this.coro.mia(p.ordinal(), t.parte() == Tema.Parte.RITMO, muestras(Math.max(entra, t.empieza(0) - ANTES)));
					} else if (suyos.isEmpty()) {
						this.coro.libre(p.ordinal());
					} else {
						this.suya(c, p, suyos.getFirst());
					}
				}
				if (p != yo && !suyos.isEmpty()) {
					this.coro.bien(p.ordinal(), suyos.stream().anyMatch(u -> u.bien));
				}
			}
		}

		private void suya(Conjunta c, Parte p, Uno u) {
			Timbre t = Timbre.de(u.instrumento);
			if (t == null || c.grabada(p, u.instrumento)) {
				this.coro.suya(p.ordinal(), muestras(u.entra));
				return;
			}
			Orquesta.abrir(t);
			this.coro.suya(p.ordinal(), Orquesta.nueva(t), Toques.de(u.tema, t), t.manera() == Timbre.Manera.SOPLO || t.manera() == Timbre.Manera.TECLAS, volumen(t), muestras(u.entra));
		}
	}

	private static final Map<Integer, Grupo> GRUPOS = new LinkedHashMap<>();

	// Lo de uno mismo.
	private static Tema mio;
	private static Reparto reparto;
	/** La banda en la que está, o -1 si el servidor aún no lo ha dicho; y desde qué momento lleva su parte. */
	private static int banda = -1, entra;
	private static boolean bien, cambia, anda;
	private static int tanto;
	private static long contado;
	/** A cuál ha pedido unirse, o en cuál ha pedido otra parte, y cuándo. */
	private static int pedida = -1;
	private static long pedido;
	/** Lo último que ha tocado con otros, para despedirse. */
	private static List<Uno> juntos = List.of();
	private static long acabo = Long.MIN_VALUE / 2;
	private static Oferta oferta;

	/** Lo que se puede tocar con quien está cerca. @param quien el que tiene más cerca; @param otros cuántos más hay */
	record Oferta(int banda, Conjunta cual, Tema tema, Parte parte, String quien, int otros) {
	}

	private Banda() {
	}

	static void registrar() {
		PayloadTypeRegistry.serverboundPlay().register(JuntosPayload.TYPE, JuntosPayload.STREAM_CODEC);
		PayloadTypeRegistry.clientboundPlay().register(JuntosPayload.TYPE, JuntosPayload.STREAM_CODEC);
		PayloadTypeRegistry.clientboundPlay().register(BandaPayload.TYPE, BandaPayload.STREAM_CODEC);
		ClientPlayNetworking.registerGlobalReceiver(BandaPayload.TYPE, (p, contexto) -> recibir(p));
		ClientPlayNetworking.registerGlobalReceiver(JuntosPayload.TYPE, (p, contexto) -> recibir(p));
		Atriles.registrar();
	}

	private static double milesimas() {
		return System.nanoTime() / 1e6;
	}

	static int muestras(float ms) {
		return Math.round(ms * Instrumento.HZ / 1000);
	}

	/** Lo que suena el instrumento de otra persona, respecto a la base: que no la tape ni se pierda. */
	private static float volumen(Timbre t) {
		return switch (t.clave()) {
			case "violin", "acordeon" -> .8F;
			case "guitarra" -> .75F;
			default -> .6F;
		};
	}

	// Un piano o un teclado se tocan en su ventana; los demás, sin ninguna.

	private static Timbre timbre() {
		Timbre t = TecladoMusical.timbre();
		return t == null ? Solista.timbre() : t;
	}

	private static boolean enCancion() {
		return TecladoMusical.timbre() == null ? Solista.enCancion() : TecladoMusical.enCancion();
	}

	// ---- Lo que dice el servidor ----

	private static void recibir(BandaPayload p) {
		Conjunta c = Conjunta.de(p.cual());
		if (p.musicos().isEmpty() || c == null) {
			olvidar(GRUPOS.remove(p.banda()));
			return;
		}
		Grupo g = GRUPOS.computeIfAbsent(p.banda(), id -> new Grupo(id, c));
		g.visto = Solista.ahora();
		g.reloj(p.va(), p.tarda());
		List<Uno> antes = g.musicos, l = new ArrayList<>();
		for (BandaPayload.Uno u : p.musicos()) {
			Tema t = Tema.de(u.tema());
			if (Conjunta.de(t) == c) {
				l.add(new Uno(u, t, c.parte(t), antes.stream().filter(x -> x.quien == u.quien() && x.tema == t).findFirst().orElse(null)));
			}
		}
		g.musicos = List.copyOf(l);
		antes.stream().filter(x -> g.de(x.quien) == null).forEach(x -> Orquesta.enBanda(x.quien, false));
		Uno yo = Minecraft.getInstance().player == null ? null : g.de(Minecraft.getInstance().player.getId());
		if (yo == null) {
			if (banda == g.id) {
				// Se ha alejado, o ya no lleva el instrumento.
				banda = -1;
				if (enCancion()) {
					if (TecladoMusical.timbre() == null) {
						Solista.fuera();
					} else {
						TecladoMusical.fuera();
					}
					Minecraft.getInstance().player.sendOverlayMessage(Component.literal("Te has alejado demasiado y has dejado de tocar con los demás."));
				}
			}
			return;
		}
		boolean quiso = pedida == g.id && Solista.ahora() - pedido < ESPERA;
		if (quiso && mio != yo.tema) {
			pedida = -1;
			banda = g.id;
			entra = yo.entra;
			cambia = mio != null;
			mio = yo.tema;
			reparto = cambia ? reparto : new Reparto();
			anda = false;
			if (TecladoMusical.timbre() == null) {
				Solista.entra(mio);
			} else {
				TecladoMusical.entra(mio);
			}
			cambia = false;
		} else if (mio == yo.tema) {
			banda = g.id;
		}
	}

	private static void recibir(JuntosPayload p) {
		Grupo g = GRUPOS.get(p.banda());
		Uno u = g == null || p.que() != JuntosPayload.ACIERTA ? null : g.de(p.quien());
		if (u != null) {
			u.bien = p.bien();
			u.tanto = p.tanto();
			u.falla |= !u.bien;
		}
	}

	private static void olvidar(Grupo g) {
		if (g == null) {
			return;
		}
		g.musicos.forEach(u -> Orquesta.enBanda(u.quien, false));
		Orquesta.deja(g.id, false);
		if (banda == g.id) {
			// Sigue a solas: la canción no se corta.
			banda = -1;
		}
	}

	static void tic(Minecraft mc) {
		long ahora = Solista.ahora();
		if (mc.level == null || mc.player == null) {
			GRUPOS.clear();
			mio = null;
			banda = -1;
			oferta = null;
			return;
		}
		for (Grupo g : List.copyOf(GRUPOS.values())) {
			if (ahora - g.visto > SE_OLVIDA) {
				GRUPOS.remove(g.id);
				olvidar(g);
				continue;
			}
			g.musicos.stream().filter(u -> u.quien != mc.player.getId()).forEach(u -> Orquesta.enBanda(u.quien, true));
			frase(mc, g);
			if (banda == g.id) {
				Orquesta.deja(g.id, true);
				continue;
			}
			Tema todo = g.cual.todo();
			float va = g.va();
			Vec3 donde = centro(mc, g);
			if (donde == null || va >= g.cual.dura() || !TemaAbierto.hay(todo) || donde.distanceTo(mc.player.getEyePosition()) > ALCANCE + 2) {
				Orquesta.deja(g.id, false);
			} else if (va >= 0) {
				g.fuera.pon(g.cual, g.musicos, null, 0, "");
				Orquesta.escucha(g.id, todo, Math.round(va), g.fuera.coro, donde, ALCANCE);
			}
		}
		if (mio != null && reparto != null) {
			Timbre t = timbre();
			reparto.pon(Conjunta.de(mio), otros(mc), Conjunta.de(mio).parte(mio), entra, t == null ? "" : t.clave());
			if (banda >= 0 && ahora - contado > CUENTA) {
				contar();
			}
			if (anda && !enCancion()) {
				acaba(ahora);
			}
		}
		oferta = ofrecer(mc);
	}

	/** Los demás de su banda. */
	private static List<Uno> otros(Minecraft mc) {
		Grupo g = GRUPOS.get(banda);
		return g == null ? List.of() : g.musicos.stream().filter(u -> u.quien != mc.player.getId()).toList();
	}

	/** En medio de los que tocan. @return null si no se ve a ninguno */
	private static Vec3 centro(Minecraft mc, Grupo g) {
		List<Vec3> l = g.musicos.stream().map(u -> mc.level.getEntity(u.quien)).filter(Objects::nonNull).map(Entity::getEyePosition).toList();
		return l.isEmpty() ? null : l.stream().reduce(Vec3.ZERO, Vec3::add).scale(1.0 / l.size());
	}

	/** Al acabar una frase, si nadie de los que tocaban ha fallado nada. */
	private static void frase(Minecraft mc, Grupo g) {
		int va = (int) Math.floor(g.va() / g.cual.frase());
		if (va == g.frase) {
			return;
		}
		int desde = (va - 1) * g.cual.frase();
		List<Uno> tocaban = g.musicos.stream().filter(u -> u.entra <= desde).toList();
		if (g.frase >= 0 && va == g.frase + 1 && tocaban.size() > 1 && tocaban.stream().noneMatch(u -> u.falla)) {
			Atriles.aUna(mc, tocaban);
			if (banda == g.id) {
				Puntuacion.avisar("¡Todos a una!");
				Plano.fuego(22);
			}
		}
		g.frase = va;
		g.musicos.forEach(u -> u.falla = !u.bien);
	}

	// ---- Unirse ----

	/** La primera parte libre de las que puede con ese instrumento. Si no queda ninguna, la misma que otro. @param menos la que ya lleva, o null */
	private static Tema libre(Grupo g, String instrumento, Parte menos) {
		List<Tema> l = g.cual.para(instrumento).stream().filter(t -> g.cual.parte(t) != menos).toList();
		Set<Parte> puestas = new HashSet<>(g.musicos.stream().map(u -> u.parte).toList());
		return l.stream().filter(t -> !puestas.contains(g.cual.parte(t))).findFirst().orElse(menos == null && !l.isEmpty() ? l.getFirst() : null);
	}

	private static boolean queda(Grupo g) {
		return g.cual.queda(Math.round(g.va()) + TIEMPO);
	}

	private static Oferta ofrecer(Minecraft mc) {
		Timbre t = timbre();
		if (t == null || mio != null || (TecladoMusical.timbre() == null ? Solista.ocupado() : enCancion()) || !ClientPlayNetworking.canSend(JuntosPayload.TYPE)) {
			return null;
		}
		return GRUPOS.values().stream().filter(g -> queda(g) && TemaAbierto.hay(g.cual.todo())).map(g -> {
			Uno cerca = g.musicos.stream().filter(u -> mc.level.getEntity(u.quien) != null && mc.level.getEntity(u.quien).distanceTo(mc.player) <= CERCA)
				.min(Comparator.comparingDouble(u -> mc.level.getEntity(u.quien).distanceTo(mc.player))).orElse(null);
			Tema suya = cerca == null ? null : libre(g, t.clave(), null);
			return suya == null ? null : new Oferta(g.id, g.cual, suya, g.cual.parte(suya), cerca.nombre, g.musicos.size() - 1);
		}).filter(Objects::nonNull).findFirst().orElse(null);
	}

	/** Lo que se puede tocar ahora con quien está cerca, o null. */
	static Oferta oferta() {
		return Solista.ahora() - pedido < ESPERA && pedida >= 0 ? null : oferta;
	}

	static void unirse() {
		Oferta o = oferta();
		if (o != null) {
			pedir(o.banda, JuntosPayload.UNIRSE, o.tema);
		}
	}

	private static void pedir(int cual, byte que, Tema tema) {
		pedida = cual;
		pedido = Solista.ahora();
		ClientPlayNetworking.send(new JuntosPayload(que, cual, 0, tema.numero()));
	}

	/** Al empezar una canción que ya está sonando al lado, se une a ella: dos a la vez sería un lío. @return si se une */
	static boolean mejorJuntos(Tema t) {
		Oferta o = oferta();
		if (mio == null && o != null && o.cual == Conjunta.de(t)) {
			unirse();
		}
		return mio == null && pedida >= 0 && Conjunta.de(t) != null && Solista.ahora() - pedido < ESPERA;
	}

	/** La parte a la que puede pasar, o null. */
	static Tema otraParte() {
		Grupo g = GRUPOS.get(banda);
		Timbre t = timbre();
		return g == null || t == null || mio == null || !queda(g) || Solista.ahora() - pedido < ESPERA && pedida >= 0 ? null : libre(g, t.clave(), g.cual.parte(mio));
	}

	static void cambiarDeParte() {
		Tema otra = otraParte();
		if (otra != null) {
			pedir(banda, JuntosPayload.PARTE, otra);
		}
	}

	// ---- La canción de uno mismo ({@link Curso}) ----

	/** Empieza a tocarla. @return por dónde, en milésimas */
	static int empieza(Tema t) {
		if (Conjunta.de(t) == null) {
			return 0;
		}
		if (mio != t || banda < 0) {
			mio = t;
			banda = -1;
			entra = 0;
			reparto = new Reparto();
		}
		bien = anda = true;
		tanto = 100;
		juntos = List.of();
		Grupo g = GRUPOS.get(banda);
		return g == null ? 0 : Math.max(0, Math.round(g.va()));
	}

	/** Las demás partes de la canción que toca, o null si no es de las que se tocan entre varios. */
	static Coro coro(Tema t) {
		return Conjunta.de(t) == null || mio != t || reparto == null ? null : reparto.coro;
	}

	/** Por dónde tiene que ir la suya, en milésimas, o -1 si nadie lo dice. */
	static int momento() {
		Grupo g = GRUPOS.get(banda);
		return g == null ? -1 : Math.max(0, Math.round(g.va()));
	}

	/** Desde qué momento lleva su parte: las notas de antes son de la grabación. */
	static int entra(Tema t) {
		return mio == t && mio != null ? entra : 0;
	}

	/** Desde qué momento se le piden notas: las que suenan nada más empezar la canción no da tiempo a tocarlas, y no cuentan. */
	static int pide(Tema t) {
		return Math.max(PRONTO, entra(t));
	}

	/** Si pasa de una parte a otra: la canción sigue. */
	static boolean cambia() {
		return cambia;
	}

	/** La deja. @return si los demás siguen tocando: entonces la suya se corta ya, porque la de ellos sigue sonando */
	static boolean deja() {
		boolean siguen = !otros(Minecraft.getInstance()).isEmpty();
		anda = false;
		mio = null;
		banda = -1;
		pedida = -1;
		return siguen;
	}

	private static void acaba(long ahora) {
		juntos = musicos();
		acabo = ahora;
		anda = false;
		mio = null;
		banda = -1;
	}

	/** Si lo que toca ahora mismo suena como debe. */
	static void suena(boolean si) {
		if (mio != null && bien != si) {
			bien = si;
			contar();
		}
	}

	private static void contar() {
		contado = Solista.ahora();
		tanto = Puntuacion.porcentaje();
		Uno yo = GRUPOS.get(banda) == null ? null : GRUPOS.get(banda).de(Minecraft.getInstance().player.getId());
		if (yo != null) {
			yo.bien = bien;
			yo.tanto = tanto;
			yo.falla |= !bien;
			ClientPlayNetworking.send(new JuntosPayload(JuntosPayload.ACIERTA, banda, 0, JuntosPayload.acierta(bien, tanto)));
		}
	}

	// ---- Para dibujarlo ----

	/** Si toca con alguien más, o acaba de hacerlo: todos, con uno mismo; si no, ninguno. */
	static List<Uno> musicos() {
		Grupo g = GRUPOS.get(banda);
		return g != null && g.musicos.size() > 1 ? g.musicos : mio == null && Solista.ahora() - acabo < DESPEDIDA ? juntos : List.of();
	}

	/** Si esa persona está tocando la misma canción: entonces no se ve su nombre sobre su cabeza, que ya está arriba con los demás ({@link Atriles}) y los dos se pisaban. */
	public static boolean conmigo(Entity otro) {
		return musicos().stream().anyMatch(u -> u.quien == otro.getId());
	}

	/** Las partes que no lleva nadie. */
	static List<Parte> libres() {
		Grupo g = GRUPOS.get(banda);
		return g == null ? List.of() : Arrays.stream(Parte.values()).filter(p -> g.cual.tiene(p) && g.musicos.stream().noneMatch(u -> u.parte == p)).toList();
	}

	/** Lo que toca entre varios, o null. */
	static Tema mio() {
		return mio;
	}

	/** Lo que falta para que empiece su parte, en milésimas: cero o menos, si ya la lleva. */
	static float falta() {
		Grupo g = GRUPOS.get(banda);
		return g == null || mio == null ? 0 : entra - g.va();
	}
}
