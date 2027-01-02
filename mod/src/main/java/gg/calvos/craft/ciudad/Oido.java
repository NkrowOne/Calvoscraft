package gg.calvos.craft.ciudad;

import gg.calvos.craft.juego.Timbre;
import gg.calvos.craft.musica.Instrumento;
import gg.calvos.craft.musica.Percusion;
import gg.calvos.craft.red.GestosPayload.Gesto;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/**
 * Cómo suena lo que toca un jugador, para los vecinos que lo oyen ({@link Vecinos}).
 * En una canción mandan los aciertos: los cuenta el juego de quien toca o, con las teclas de Bedrock, el servidor. Al tocar libre se juzga lo que se oye: si chirría, si las notas
 * pegan entre sí y si van a saltos.
 */
final class Oido {
	enum Suena {
		/** Nada, o aún es pronto para saberlo. */
		NADA,
		/** Las primeras notas. */
		EMPIEZA, BIEN, MAL, ESTRIDENTE
	}

	/** En tics: lo que se espera en silencio antes de darlo por acabado, al tocar libre y en una canción, que tiene pausas; y hasta cuándo cuenta un acierto. */
	private static final int SILENCIO = 40, PAUSA = 100, VALE = 120;
	/** Notas y aciertos que se recuerdan, los que hacen falta para opinar y las notas distintas que tiene una melodía. */
	private static final int RECUERDA = 16, ACIERTOS = 8, POCAS = 3, BASTAN = 8, DISTINTAS = 3;
	/** La media de aciertos con la que una canción empieza a gustar y con la que deja de gustar: entre las dos, sigue como estaba. */
	private static final int GUSTA = 52, DISGUSTA = 42;
	/** En tics: las notas recientes, y lo que aguanta el oído una muy aguda. */
	private static final int RECIENTE = 60, AGUANTA = 14;
	/** Un salto que no canta nadie, en semitonos, y las notas que tienen que caber en la misma escala, de cada cien. */
	private static final int SALTO = 9, EN_ESCALA = 78;
	/** Fuerzas, de 0 a 127: la de tocar fuerte y la de aporrear. */
	private static final int FUERTE = 98, APORREA = 114;
	private static final int ESCALA = IntStream.of(0, 2, 4, 5, 7, 9, 11).map(n -> 1 << n).sum();

	private record Nota(int tic, int n, boolean chirria) {
	}

	private static final Map<UUID, Oido> TOCAN = new HashMap<>();

	final ServerPlayer quien;
	private Timbre timbre;
	private final Deque<Nota> notas = new ArrayDeque<>();
	private final Deque<Integer> aciertos = new ArrayDeque<>();
	/** La que se mantiene, o null. */
	private Nota sigue;
	private int ultima, acierto = -VALE;
	private boolean gusta;
	private Suena suena = Suena.NADA;

	private Oido(ServerPlayer quien) {
		this.quien = quien;
	}

	/** La clave de lo que toca. */
	String clave() {
		return this.timbre.clave();
	}

	static void olvidar(UUID id) {
		TOCAN.remove(id);
	}

	static void limpiar() {
		TOCAN.clear();
	}

	static void oye(ServerPlayer j, Timbre t, List<Gesto> gestos, int tic) {
		Oido o = TOCAN.get(j.getUUID());
		if (o == null || o.quien != j || o.timbre != t) {
			o = new Oido(j);
			o.timbre = t;
			TOCAN.put(j.getUUID(), o);
		}
		for (Gesto g : gestos) {
			o.gesto(g, tic);
		}
	}

	static void acierto(ServerPlayer j, int vale, int tic) {
		Oido o = TOCAN.get(j.getUUID());
		if (o == null || o.notas.isEmpty()) {
			return;
		}
		o.aciertos.addLast(Math.clamp(vale, 0, 100));
		if (o.aciertos.size() > ACIERTOS) {
			o.aciertos.removeFirst();
		}
		o.acierto = o.ultima = tic;
	}

	/** Una vez por vuelta, antes de preguntar a los vecinos. */
	static void tick(int tic) {
		TOCAN.values().removeIf(o -> o.quien.isRemoved() || tic - o.ultima > (o.aciertos.isEmpty() ? SILENCIO : PAUSA));
		TOCAN.values().forEach(o -> o.suena = o.juzga(tic));
	}

	/** Si alguien toca, en cualquier mundo. */
	static boolean suenan() {
		return !TOCAN.isEmpty();
	}

	/** Lo que toca ese jugador, o null si no suena nada. */
	static Oido de(ServerPlayer j) {
		Oido o = TOCAN.get(j.getUUID());
		return o == null || o.suena == Suena.NADA ? null : o;
	}

	/** El que suena más cerca de ese sitio, o null. */
	static Oido cerca(ServerLevel nivel, double x, double y, double z, double lejos) {
		Oido el = null;
		double menor = lejos * lejos;
		for (Oido o : TOCAN.values()) {
			double d = o.quien.distanceToSqr(x, y, z);
			if (o.suena != Suena.NADA && o.quien.level() == nivel && d < menor) {
				menor = d;
				el = o;
			}
		}
		return el;
	}

	boolean castanuelas() {
		return this.timbre.clave().equals("castanuelas");
	}

	Suena suena() {
		return this.suena;
	}

	private void gesto(Gesto g, int tic) {
		boolean cuerda = g.que() >= Instrumento.CUERDA && g.que() < Instrumento.TAPA;
		if (g.que() == Instrumento.CALLA || g.que() == Instrumento.SUELTA) {
			this.sigue = null;
			return;
		}
		Timbre.Manera m = this.timbre.manera();
		if (!cuerda && g.que() != Instrumento.NOTA || cuerda && m == Timbre.Manera.GOLPES || m != Timbre.Manera.GOLPES && this.timbre.izquierda(g.n())) {
			return;
		}
		this.ultima = tic;
		boolean dura = m == Timbre.Manera.SOPLO || m == Timbre.Manera.GOLPES && (g.n() == Percusion.REDOBLE || this.timbre.clave().equals("silbato"));
		if (dura && this.sigue != null && this.sigue.n == g.n()) {
			return; // La misma, que sigue.
		}
		Nota nota = new Nota(tic, g.n(), this.chirria(g, tic));
		this.notas.addLast(nota);
		if (this.notas.size() > RECUERDA) {
			this.notas.removeFirst();
		}
		this.sigue = dura ? nota : null;
	}

	/** Si esa nota, sola, ya molesta: demasiado aguda, aporreada o con la tecla de al lado. */
	private boolean chirria(Gesto g, int tic) {
		int falta = this.timbre.aguda() - g.n(), fuerza = g.fuerza();
		Nota antes = this.notas.peekLast();
		return switch (this.timbre.manera()) {
			case SOPLO -> switch (this.timbre.clave()) {
				case "bocina" -> true;
				case "saxofon", "acordeon" -> falta <= 2 && fuerza >= FUERTE;
				default -> falta <= 3 || falta <= 8 && fuerza >= FUERTE;
			};
			case TECLAS -> this.notas.stream().anyMatch(x -> tic - x.tic <= 1 && Math.abs(x.n - g.n()) == 1);
			case CUERDAS -> this.timbre.clave().equals("electrica") && falta <= 12 && fuerza >= APORREA;
			case GOLPES -> this.timbre.clave().equals("silbato") || fuerza >= APORREA && antes != null && tic - antes.tic <= 4;
		};
	}

	private Suena juzga(int tic) {
		boolean cancion = this.aciertos.size() >= POCAS && tic - this.acierto < VALE;
		if (cancion) {
			double media = this.aciertos.stream().mapToInt(Integer::intValue).average().orElse(0);
			this.gusta = media >= (this.gusta ? DISGUSTA : GUSTA);
			if (this.gusta) {
				return Suena.BIEN;
			}
		}
		if (this.molesta(tic)) {
			return Suena.ESTRIDENTE;
		}
		if (cancion) {
			return Suena.MAL;
		}
		if (tic - this.acierto >= VALE) {
			this.aciertos.clear(); // Ha dejado la canción y sigue tocando por su cuenta.
			this.gusta = false;
		}
		if (this.notas.size() < POCAS) {
			return Suena.NADA;
		}
		if (this.notas.size() < BASTAN || !this.aciertos.isEmpty()) {
			return Suena.EMPIEZA;
		}
		boolean alturas = this.timbre.manera() == Timbre.Manera.SOPLO || this.timbre.manera() == Timbre.Manera.TECLAS;
		if (alturas && this.notas.stream().mapToInt(Nota::n).distinct().count() < DISTINTAS) {
			return Suena.EMPIEZA; // La misma todo el rato: todavía no es música.
		}
		return alturas && (this.saltos() || !this.afina()) ? Suena.MAL : Suena.BIEN;
	}

	private boolean molesta(int tic) {
		if (this.sigue != null && this.sigue.chirria && tic - this.sigue.tic >= AGUANTA) {
			return true;
		}
		int todas = 0, malas = 0;
		for (Nota x : this.notas) {
			if (tic - x.tic <= RECIENTE) {
				todas++;
				malas += x.chirria ? 1 : 0;
			}
		}
		return malas >= 2 && malas * 2 >= todas;
	}

	/** Si va de una punta a otra, sin melodía. Las que se dan a la vez son un acorde. */
	private boolean saltos() {
		int pasos = 0, saltos = 0;
		Nota antes = null;
		for (Nota x : this.notas) {
			if (antes != null && x.tic - antes.tic > 1) {
				pasos++;
				saltos += Math.abs(x.n - antes.n) > SALTO ? 1 : 0;
			}
			antes = x;
		}
		return pasos >= 4 && saltos * 100 >= pasos * 45;
	}

	/** Si casi todas las notas caben en una misma escala. */
	private boolean afina() {
		return IntStream.range(0, 12).anyMatch(tono -> this.notas.stream().filter(x -> (ESCALA >> Math.floorMod(x.n - tono, 12) & 1) == 1).count() * 100 >= (long) this.notas.size() * EN_ESCALA);
	}
}
