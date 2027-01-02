package gg.calvos.craft.juego;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.Vecinos;
import gg.calvos.craft.musica.Instrumento;
import gg.calvos.craft.musica.Percusion;
import gg.calvos.craft.red.GestosPayload.Gesto;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/**
 * Las teclas de quien toca con los dedos en la pantalla, en Bedrock: ocho notas, ocho acordes o los golpes de cada instrumento, a lo ancho y en el sitio de la barra de objetos.
 * Salen con el primer toque y se van al agacharse; mientras tanto se puede andar, saltar y mirar alrededor. Con una canción, se ilumina la tecla que toca: cada una da su nota y lo que
 * la acompaña hasta la siguiente, así que el ritmo lo lleva quien toca.
 * Las dibuja el paquete de Bedrock (herramientas/generar_teclas_bedrock.py, que lee de aquí los rótulos y los campos) y los toques llegan por {@link gg.calvos.craft.red.TeclasGeyser}.
 */
public final class Teclas {
	/** Lo pone {@link gg.calvos.craft.red.ExtensionGeyser}: aquí no se puede nombrar a Geyser, que puede faltar. */
	public interface Tablero {
		/** Si juega con los dedos en la pantalla: con un mando o un teclado, las teclas no sirven. */
		boolean tactil(UUID jugador);

		/** Quita de la vista la barra de objetos y deja sus huecos para las teclas. También, cuando ha cambiado lo que lleva. */
		void pon(UUID jugador);

		void escribe(UUID jugador, String texto);

		/** Devuelve la barra de objetos. */
		void quita(UUID jugador);
	}

	public static volatile Tablero tablero;

	private static final String PREFIJO = "teclas:", NADA = PREFIJO + "_";
	/** El de la ventana en la que se elige una. */
	static final String TITULO = "Canciones";

	/** Los campos del texto, en orden, y los bytes que ocupa cada uno, entre todas las teclas. Detrás del último va el nombre de la canción. */
	private enum Campo {
		REPARTO(1), LUZ(8), AGUDA(8), ROTULO(208);

		final int mide;

		Campo(int mide) {
			this.mide = mide;
		}
	}

	/** Lo que pone en las teclas. Cada rótulo es un dibujo del paquete de Bedrock, con su número; los doce primeros, las notas desde el do. */
	private static final List<String> ROTULOS = List.of(
		"Do", "Do♯", "Re", "Mi♭", "Mi", "Fa", "Fa♯", "Sol", "La♭", "La", "Si♭", "Si", "Rem", "Mim", "Lam",
		"Izquierda", "Derecha", "Las dos", "Aro", "Redoble", "Abajo", "Arriba", "Palmada", "Suave", "Fuerte", "Corto", "Largo"
	);
	/** Desde qué número son los de los golpes, que van en teclas más anchas. */
	static final int ANCHOS = 15;
	private static final int CUANTAS = 8, OCTAVA = 12;
	/** Cómo está cada tecla: como siempre, apagada porque toca otra, apagada pero la próxima, o encendida. */
	private static final char NORMAL = 'n', APAGADA = 't', PROXIMA = 's', TOCA = 'l';
	/** En tics: cada cuánto se repite el texto aunque no cambie, por si otro lo ha pisado, y lo que tarda en repetirse después de un cambio. Las tarjetas de {@link AvisosBedrock} usan el mismo canal cada cinco. */
	private static final int REPITE = 12, INSISTE = 3, TARJETAS = 5;
	/** En una canción, los tics que hay como poco entre dos toques: las notas más seguidas salen con el anterior. */
	private static final int SEGUIDAS = 6;
	/** En tics: lo que suenan un redoble y los dos pitidos del silbato, lo que se queda el «¡Muy bien!» y cuánto se esperan las teclas sin que nadie las toque. */
	private static final int REDOBLA = 16, CORTO = 5, LARGO = 24, FIESTA = 60, PACIENCIA = 60 * 20;
	/** Los toques por segundo que se atienden. */
	private static final int CUOTA = 24;
	private static final int FUERZA = 80;
	/** Los acordes de cada guitarra. Caben más que en una de sus series: así salen también las canciones que no están en do. */
	private static final Map<String, List<Cuerdas.Acorde>> ACORDES = Map.of(
		"guitarra", Cuerdas.serie("", "Do .32010 Re ..0232 Rem ..0231 Mi 022100 Mim 022000 Fa 133211 Sol 320003 Lam .02210").acordes(),
		"electrica", Cuerdas.serie("", "Mi 022400 Fa 133.11 Sol 3.0033 La .02255 Si .24477 Do .3.013 Re ..0235 Mi .79900").acordes()
	);

	/** @param aguda si es la misma nota que otra de las que hay, una octava más arriba; @param n la nota, el número del acorde o el golpe; @param dura los tics que se mantiene un golpe, o cero si es seco */
	private record Tecla(int rotulo, boolean aguda, int n, int fuerza, int dura) {
	}

	/** Uno de los toques de una canción. @param tic cuándo le toca; @param tecla cuál; @param teclas las que hay en ese trozo de la canción */
	private record Toque(int tic, int tecla, List<Tecla> teclas) {
	}

	/** @param pieza lo que sabe tocar {@link Concierto}: una melodía, una pieza de guitarra o un ritmo */
	private record Cancion(String nombre, Object pieza, List<Toque> toques) {
	}

	/**
	 * Una canción de {@link Tema} que se sostiene sin su base.
	 *
	 * @param desde por qué corchea se empieza aquí, y {@code cuantas} se tocan
	 * @param dura la primera corchea, en milésimas
	 * @param tics lo que dura aquí cada una
	 */
	private record Suelta(String clave, int desde, int cuantas, double dura, int tics) {
	}

	/** De la polca, dos vueltas; del cancán, desde lo que todo el mundo conoce hasta el final. */
	private static final List<Suelta> SUELTAS = List.of(new Suelta("puerro", 0, 128, 272.7, 5), new Suelta("cancan", 24 * 8, 24 * 8, 205.5, 4));

	private static final class Puestas {
		final String clave;
		final ServerLevel donde;
		final List<Tecla> libres;
		Cancion cancion;
		/** En una canción, el toque que viene. Y lo que suena por su cuenta hasta él: qué es, por qué tic va y hasta cuál puede seguir. */
		int va, tic, hasta;
		Object suena;
		/** Las notas de un teclado que hay que soltar, y cuándo. */
		final Map<Integer, Integer> sueltan = new HashMap<>();
		/** Los tics que le quedan al «¡Muy bien!». */
		int fiesta;
		/** Si tiene delante la lista de canciones, y desde cuándo. */
		boolean elige;
		int desde, toco, segundo, toques, lleva;
		/** Cuándo hay que volver a enseñar el instrumento en los huecos: acaba de recibirlo o ha cambiado lo que lleva, y antes aún puede llegarle lo que hay de verdad. */
		int repasa = ahora() + 2;
		String dicho = "";
		int cuando;

		Puestas(ServerPlayer j, String clave) {
			this.clave = clave;
			this.donde = j.level();
			this.libres = libres(Timbre.de(clave));
			this.toco = ahora();
			this.lleva = j.getInventory().getTimesChanged();
		}

		List<Tecla> teclas() {
			return this.cancion == null ? this.libres : this.cancion.toques.get(Math.min(this.va, this.cancion.toques.size() - 1)).teclas;
		}

		/** La tecla que toca, contando desde el próximo toque, o -1. */
		int toca(int mas) {
			return this.cancion != null && this.va + mas < this.cancion.toques.size() && this.cancion.toques.get(this.va + mas).teclas == this.teclas() ? this.cancion.toques.get(this.va + mas).tecla : -1;
		}
	}

	private static final Map<UUID, Puestas> PUESTAS = new HashMap<>();
	/** Quienes ya han tocado alguna. */
	private static final Set<UUID> SABEN = new HashSet<>();
	/** A quiénes se les acaban de quitar, y hasta cuándo se les repite que ya no hay: si se perdiera, se quedarían en la pantalla. */
	private static final Map<UUID, Integer> QUITADAS = new HashMap<>();

	private Teclas() {
	}

	private static int ahora() {
		return CalvosCraft.servidor().getTickCount();
	}

	/** Si las tiene en la pantalla. */
	static boolean puestas(ServerPlayer j) {
		return PUESTAS.containsKey(j.getUUID());
	}

	/** Si toca con ellas: entonces, tocar fuera no suena. Hasta la primera, sigue sonando como sin teclas. */
	static boolean toca(ServerPlayer j) {
		return puestas(j) && SABEN.contains(j.getUUID());
	}

	// --- Ponerlas y quitarlas -----------------------------------------------------------------------------------

	/** Las pone si juega con los dedos. Si ya estaban, no cambia nada. */
	static void abrir(ServerPlayer j, String clave) {
		Tablero t = tablero;
		if (t != null && !puestas(j) && t.tactil(j.getUUID())) {
			PUESTAS.put(j.getUUID(), new Puestas(j, clave));
			t.pon(j.getUUID());
		}
	}

	/** Sin lo del mando y el ratón, a quien juega con los dedos. */
	static String corto(ServerPlayer j, String como) {
		return tablero != null && tablero.tactil(j.getUUID()) ? como.replaceFirst("\\. Con mando o ratón, [^.]*", "") : como;
	}

	static void cerrar(ServerPlayer j) {
		if (PUESTAS.remove(j.getUUID()) != null) {
			if (j.isAlive()) { // Si no, está desafinando.
				Concierto.salir(j);
			}
			tablero.escribe(j.getUUID(), NADA);
			tablero.quita(j.getUUID());
			QUITADAS.put(j.getUUID(), ahora() + 2 * REPITE);
		}
	}

	static void salir(UUID id) {
		SABEN.remove(id);
		QUITADAS.remove(id);
		if (PUESTAS.remove(id) != null) {
			tablero.quita(id);
		}
	}

	/** Si ya no está para tocar: se ha agachado, ha cambiado de objeto o de mundo, tiene otra ventana delante, le atacan o lleva un rato sin tocar. */
	private static boolean sobra(ServerPlayer j, Puestas p) {
		if (Formularios.ocupado(j)) {
			return !p.elige;
		}
		p.elige &= ahora() - p.desde < 20; // La lista tarda un poco en salir.
		return !j.isAlive() || j.isSpectator() || j.isShiftKeyDown() || j.level() != p.donde || !Feria.enMano(j, p.clave) || ahora() - p.toco > PACIENCIA
			|| j.getLastHurtByMob() != null && j.tickCount - j.getLastHurtByMobTimestamp() < 5;
	}

	// --- Las teclas que hay -------------------------------------------------------------------------------------

	private static Tecla nota(int n, boolean aguda) {
		return new Tecla(Math.floorMod(n, OCTAVA), aguda, n, 0, 0);
	}

	private static Tecla golpe(String rotulo, int cual, int fuerza, int dura) {
		return new Tecla(ROTULOS.indexOf(rotulo), false, cual, fuerza, dura);
	}

	/** Las de tocar lo que uno quiera. En las notas, de un do al siguiente. */
	private static List<Tecla> libres(Timbre t) {
		return switch (t.manera()) {
			case CUERDAS -> {
				List<Cuerdas.Acorde> l = ACORDES.get(t.clave());
				yield IntStream.range(0, l.size()).mapToObj(i -> new Tecla(ROTULOS.indexOf(l.get(i).nombre()), l.subList(0, i).stream().anyMatch(a -> a.nombre().equals(l.get(i).nombre())), i, 0, 0)).toList();
			}
			case GOLPES -> golpes(t.clave());
			default -> {
				int desde = t.desde() < t.grave() ? t.desde() + OCTAVA : t.desde();
				yield Arrays.stream(Timbre.Escala.MAYOR.entre(desde, desde + OCTAVA)).mapToObj(n -> nota(n, n == desde + OCTAVA)).toList();
			}
		};
	}

	private static List<Tecla> golpes(String clave) {
		Tecla redoble = golpe("Redoble", Percusion.REDOBLE, FUERZA, REDOBLA);
		return switch (clave) {
			case "tambor" -> List.of(golpe("Izquierda", Percusion.ARRIBA, FUERZA, 0), golpe("Derecha", Percusion.ABAJO, FUERZA, 0), golpe("Aro", Percusion.AMBOS, FUERZA, 0), redoble);
			case "pandereta" -> List.of(golpe("Abajo", Percusion.ABAJO, FUERZA, 0), golpe("Arriba", Percusion.ARRIBA, FUERZA, 0), golpe("Palmada", Percusion.AMBOS, FUERZA, 0), redoble);
			case "castanuelas" -> List.of(golpe("Izquierda", Percusion.ABAJO, FUERZA, 0), golpe("Derecha", Percusion.ARRIBA, FUERZA, 0), golpe("Las dos", Percusion.AMBOS, FUERZA, 0), redoble);
			case "maracas" -> List.of(golpe("Izquierda", Percusion.ARRIBA, FUERZA, 0), golpe("Derecha", Percusion.ABAJO, FUERZA, 0));
			case "silbato" -> List.of(golpe("Corto", Percusion.ABAJO, FUERZA, CORTO), golpe("Largo", Percusion.ABAJO, FUERZA, LARGO));
			default -> List.of(golpe("Suave", Percusion.ARRIBA, FUERZA * 5 / 8, 0), golpe("Fuerte", Percusion.ABAJO, FUERZA * 5 / 4, 0));
		};
	}

	/** Con cuál de las teclas de percusión se da ese golpe de un ritmo. */
	private static int conCual(String clave, List<Tecla> teclas, Compas.Golpe g) {
		if (teclas.getFirst().rotulo == ROTULOS.indexOf("Suave")) {
			return g.fuerte() ? 1 : 0;
		}
		if (clave.equals("silbato")) {
			return g.suena() > 2 * CORTO ? 1 : 0;
		}
		return Math.max(0, teclas.stream().map(Tecla::n).toList().indexOf((int) g.que()));
	}

	// --- Las canciones ------------------------------------------------------------------------------------------

	/** Las que se pueden tocar con ese instrumento. */
	private static List<?> piezas(String clave) {
		List<?> suyas = Cuerdas.de(clave) != null ? Cuerdas.de(clave).piezas() : Compas.de(clave) != null ? Compas.de(clave) : Timbre.de(clave).melodias();
		return Stream.concat(SUELTAS.stream().flatMap(s -> Tema.de(clave).stream().filter(t -> t.clave().equals(s.clave) && !t.acordes()).map(t -> suelta(s, t, Timbre.de(clave).desde() + t.baja(Timbre.de(clave).aguda())))), suyas.stream())
			.sorted(Comparator.comparing(p -> Repertorio.de(nombre(p)), Repertorio.ORDEN)).toList();
	}

	/** Esa parte de la canción, como una melodía. Lo que dura una corchea se sigue de nota en nota, porque hay canciones que se aceleran. @param desde qué nota es el cero */
	private static Timbre.Melodia suelta(Suelta s, Tema t, int desde) {
		List<Integer> pasos = new ArrayList<>();
		double corchea = s.dura;
		for (int i = 0, va = 0; i < t.cuantas(); i++) {
			int hay = i + 1 < t.cuantas() ? t.empieza(i + 1) - t.empieza(i) : t.acaba(i) - t.empieza(i);
			int cuantas = (int) Math.max(1, Math.round(hay / corchea)), suena = (int) Math.clamp(Math.round((t.acaba(i) - t.empieza(i)) / corchea), 1, cuantas);
			if (va >= s.desde && va < s.desde + s.cuantas) {
				pasos.addAll(List.of(t.nota(i) - desde, suena * s.tics));
				if (suena < cuantas) {
					pasos.addAll(List.of(Timbre.SILENCIO, (cuantas - suena) * s.tics));
				}
			}
			va += cuantas;
			corchea += ((double) hay / cuantas - corchea) * 0.15;
		}
		return new Timbre.Melodia(t.nombre(), "", pasos.stream().mapToInt(Integer::intValue).toArray(), new int[0], null);
	}

	private static String nombre(Object pieza) {
		return switch (pieza) {
			case Timbre.Melodia m -> m.nombre();
			case Cuerdas.Pieza p -> p.nombre();
			case Compas.Ritmo r -> r.nombre();
			default -> "";
		};
	}

	/** Reparte sus notas entre las teclas. Lo que va muy seguido no es otro toque. */
	private static Cancion cancion(String clave, Object pieza) {
		List<Tecla> golpes = Compas.de(clave) == null ? List.of() : golpes(clave);
		List<int[]> notas = new ArrayList<>(); // El tic y la nota o, en la percusión, la tecla.
		int t = 0;
		if (pieza instanceof Timbre.Melodia m) {
			for (int i = 0; i < m.pasos().length; t += m.pasos()[i + 1], i += 2) {
				if (m.pasos()[i] != Timbre.SILENCIO) {
					notas.add(new int[] {t, Timbre.de(clave).desde() + m.pasos()[i]});
				}
			}
		} else if (pieza instanceof Cuerdas.Pieza p) {
			for (Cuerdas.Paso x : p.pasos()) {
				int[] suenan = IntStream.range(0, x.trastes().length).filter(c -> x.trastes()[c] != Cuerdas.MUDA).map(c -> Cuerdas.nota(c, x.trastes()[c])).toArray();
				if (suenan.length > 0) {
					notas.add(new int[] {t, Arrays.stream(suenan).max().getAsInt()}); // La melodía es lo más agudo.
				}
				t += x.dura();
			}
		} else if (pieza instanceof Compas.Ritmo r) {
			for (Compas.Golpe g : r.golpes()) {
				notas.add(new int[] {t, conCual(clave, golpes, g)});
				t += g.dura();
			}
		}
		for (int i = 1; i < notas.size();) {
			if (notas.get(i)[0] - notas.get(i - 1)[0] < SEGUIDAS) {
				notas.remove(i);
			} else {
				i++;
			}
		}
		if (!notas.isEmpty()) {
			notas.getFirst()[0] = 0; // Con el primer toque empieza también lo que la acompaña.
		}
		return new Cancion(nombre(pieza), pieza, golpes.isEmpty() ? repartir(clave, notas) : notas.stream().map(n -> new Toque(n[0], n[1], golpes)).toList());
	}

	/** De ocho en ocho notas distintas: cuando una canción lleva más, a mitad cambian las teclas. */
	private static List<Toque> repartir(String clave, List<int[]> notas) {
		Timbre.Escala escala = new Timbre.Melodia("", "", notas.stream().flatMapToInt(n -> IntStream.of(n[1], 1)).toArray(), new int[0], null).escala();
		List<Toque> l = new ArrayList<>();
		for (int i = 0; i < notas.size();) {
			TreeSet<Integer> suenan = new TreeSet<>();
			int fin = i;
			while (fin < notas.size() && (suenan.size() < CUANTAS || suenan.contains(notas.get(fin)[1]))) {
				suenan.add(notas.get(fin++)[1]);
			}
			// Las que sobran, con las notas de alrededor: primero las de en medio, después hacia arriba y, si no caben, hacia abajo.
			int grave = suenan.first(), aguda = suenan.last(), tope = Timbre.de(clave).aguda();
			int[] otras = IntStream.concat(Arrays.stream(escala.entre(grave, tope)), IntStream.iterate(grave - 1, n -> n >= grave - 2 * OCTAVA, n -> n - 1).filter(n -> escala.entre(n, n).length > 0)).toArray();
			for (int k = 0; k < otras.length && suenan.size() < CUANTAS; k++) {
				suenan.add(otras[k]);
			}
			List<Integer> todas = List.copyOf(suenan);
			List<Tecla> teclas = todas.stream().map(n -> nota(n, suenan.contains(n - OCTAVA))).toList();
			for (; i < fin; i++) {
				l.add(new Toque(notas.get(i)[0], todas.indexOf(notas.get(i)[1]), teclas));
			}
		}
		return l;
	}

	/** Ha pedido la lista de canciones. Llega por el hilo de Geyser. */
	public static void pide(UUID id) {
		CalvosCraft.servidor().execute(() -> {
			ServerPlayer j = CalvosCraft.servidor().getPlayerList().getPlayer(id);
			if (j != null && puestas(j) && !Formularios.ocupado(j)) {
				lista(j, PUESTAS.get(id));
			}
		});
	}

	private static void lista(ServerPlayer j, Puestas p) {
		List<?> piezas = piezas(p.clave);
		List<ActionButton> botones = new ArrayList<>();
		botones.add(Ventanas.boton("note_block", "&fTocar libre", "&7Las notas que tú quieras", 220, Ventanas.orden("/instrumentos cancion 0")));
		for (int i = 0; i < piezas.size(); i++) {
			String titulo = nombre(piezas.get(i));
			botones.add(Ventanas.boton("music_disc_13", "&f" + titulo, "&7" + Repertorio.de(titulo).autor(), 220, Ventanas.orden("/instrumentos cancion " + (i + 1))));
		}
		botones.add(Ventanas.discreto(Ventanas.boton("arrow", "&fDejar de tocar", "&7Vuelve tu barra de objetos", 220, Ventanas.orden("/instrumentos cancion -1"))));
		p.elige = true;
		p.desde = ahora();
		Ventanas.abrir(j, "&6&l" + TITULO, true, DialogAction.CLOSE, List.of(Ventanas.texto("Toca la tecla que se ilumine. El ritmo lo marcas tú.")), List.of(), botones, Ventanas.boton("Cerrar", null, 120, null), 1);
	}

	/** La orden de los botones de esa lista: el número de la canción, cero para tocar sin ella o -1 para dejar de tocar. */
	static ArgumentBuilder<CommandSourceStack, ?> orden() {
		return Commands.literal("cancion").then(Commands.argument("numero", IntegerArgumentType.integer(-1, 99)).executes(c -> {
			ServerPlayer j = c.getSource().getPlayer();
			Puestas p = j == null ? null : PUESTAS.get(j.getUUID());
			int n = IntegerArgumentType.getInteger(c, "numero");
			if (p == null) {
				return 0;
			}
			if (n < 0) {
				cerrar(j);
				return 1;
			}
			List<?> piezas = piezas(p.clave);
			Concierto.salir(j);
			p.cancion = n > 0 && n <= piezas.size() ? cancion(p.clave, piezas.get(n - 1)) : null;
			p.suena = null;
			p.va = p.fiesta = 0;
			p.toco = ahora();
			decir(j, p);
			return 1;
		}));
	}

	// --- Tocar --------------------------------------------------------------------------------------------------

	/** Ha tocado una tecla. Llega por el hilo de Geyser. */
	public static void toque(UUID id, int cual) {
		CalvosCraft.servidor().execute(() -> {
			ServerPlayer j = CalvosCraft.servidor().getPlayerList().getPlayer(id);
			Puestas p = PUESTAS.get(id);
			if (j == null || p == null || sobra(j, p) || cual < 0 || cual >= p.teclas().size()) {
				return;
			}
			int ahora = ahora();
			p.toques = ahora / 20 == p.segundo ? p.toques + 1 : 1;
			p.segundo = ahora / 20;
			if (p.toques > CUOTA) {
				return;
			}
			p.toco = ahora;
			SABEN.add(id);
			Concierto.cuenta(j, p.clave);
			if (p.cancion != null) {
				Vecinos.acierto(j, p.toca(0) == cual ? 100 : 0);
			}
			if (p.toca(0) == cual) {
				sigue(j, p);
			} else {
				suelta(j, p, p.teclas().get(cual));
			}
		});
	}

	/** Una tecla que no sigue ninguna canción. */
	private static void suelta(ServerPlayer j, Puestas p, Tecla t) {
		Timbre timbre = Timbre.de(p.clave);
		if (timbre.manera() == Timbre.Manera.GOLPES) {
			if (p.cancion == null && (p.suena != null || t.dura > 0)) {
				Concierto.salir(j); // Un redoble a medias se corta.
				p.suena = null;
			}
			if (p.cancion == null && t.dura > 0) {
				// Suena un rato por su cuenta, como en un ritmo.
				p.suena = new Compas.Ritmo("", List.of(new Compas.Golpe((byte) t.n, false, t.dura, t.dura + 1)), null);
				p.tic = 0;
				p.hasta = t.dura + 1;
				avanza(j, p);
			} else if (!p.clave.equals("silbato")) {
				Concierto.tecla(j, p.clave, List.of(new Gesto(0, Instrumento.NOTA, (byte) (t.dura > 0 ? Percusion.ABAJO : t.n), (byte) t.fuerza, (byte) 0)));
			}
			return;
		}
		if (timbre.manera() == Timbre.Manera.CUERDAS && p.cancion == null) {
			Concierto.tecla(j, p.clave, Concierto.rasgueo(ACORDES.get(p.clave).get(t.n).trastes()));
			return;
		}
		if (timbre.manera() == Timbre.Manera.CUERDAS) {
			Concierto.tecla(j, p.clave, List.of(Concierto.cuerda(t.n)));
			return;
		}
		if (timbre.manera() == Timbre.Manera.TECLAS) {
			p.sueltan.put(t.n, ahora() + 2 * SEGUIDAS);
		}
		Concierto.tecla(j, p.clave, List.of(Concierto.nota(t.n)));
	}

	/** El toque que esperaba la canción: su nota y lo que la acompaña. Quien va más deprisa que ella se salta lo que quedaba del anterior. */
	private static void sigue(ServerPlayer j, Puestas p) {
		List<Toque> l = p.cancion.toques;
		Toque t = l.get(p.va);
		if (p.suena == p.cancion.pieza && p.tic < t.tic && p.cancion.pieza instanceof Timbre.Melodia m) {
			Concierto.salta(j, p.clave, m, p.tic, t.tic);
		}
		p.sueltan.keySet().forEach(n -> Concierto.suelta(j, p.clave, n));
		p.sueltan.clear();
		p.suena = p.cancion.pieza;
		p.tic = t.tic;
		p.va++;
		p.hasta = p.va < l.size() ? l.get(p.va).tic : Integer.MAX_VALUE;
		avanza(j, p);
		decir(j, p);
	}

	/** Un tic de lo que suena por su cuenta. */
	private static void avanza(ServerPlayer j, Puestas p) {
		boolean acaba = switch (p.suena) {
			case Timbre.Melodia m -> Concierto.sola(j, p.clave, m, p.tic++, null);
			case Cuerdas.Pieza x -> Concierto.sola(j, p.clave, x, p.tic++, null);
			case Compas.Ritmo r -> Concierto.sola(j, p.clave, r, p.tic++, null);
			default -> true;
		};
		if (acaba) {
			if (p.cancion != null) {
				p.cancion = null;
				p.va = 0;
				p.fiesta = FIESTA;
			}
			p.suena = null;
		} else if (p.tic >= p.hasta) {
			// A la espera del siguiente toque, lo que se pulsa o se golpea sigue sonando.
			Concierto.resuena(j);
			p.suena = p.cancion == null ? null : p.suena;
		}
	}

	static void tick(MinecraftServer s) {
		QUITADAS.entrySet().removeIf(x -> ahora() > x.getValue() || PUESTAS.containsKey(x.getKey()));
		if (ahora() % TARJETAS == 2) {
			QUITADAS.keySet().forEach(id -> tablero.escribe(id, NADA));
		}
		for (UUID id : PUESTAS.keySet().toArray(UUID[]::new)) {
			ServerPlayer j = s.getPlayerList().getPlayer(id);
			Puestas p = PUESTAS.get(id);
			if (j == null) {
				salir(id);
				continue;
			}
			if (sobra(j, p)) {
				cerrar(j);
				continue;
			}
			if (p.suena != null && p.tic < p.hasta) {
				avanza(j, p);
			}
			p.sueltan.entrySet().removeIf(x -> {
				boolean ya = ahora() >= x.getValue();
				if (ya) {
					Concierto.suelta(j, p.clave, x.getKey());
				}
				return ya;
			});
			p.fiesta = Math.max(0, p.fiesta - 1);
			int lleva = j.getInventory().getTimesChanged();
			if (lleva != p.lleva) {
				p.lleva = lleva;
				p.repasa = ahora() + 2;
			}
			if (ahora() >= p.repasa) {
				p.repasa = Integer.MAX_VALUE;
				tablero.pon(id);
			}
			if (ahora() % TARJETAS != 0 && (ahora() - p.cuando >= REPITE || !texto(p).equals(p.dicho))) {
				decir(j, p);
			}
		}
	}

	/** Lo que se ve, ya: cuanto antes se ilumine la siguiente, mejor. Y se repite enseguida, por si otro texto lo ha pisado. */
	private static void decir(ServerPlayer j, Puestas p) {
		String t = texto(p);
		p.cuando = t.equals(p.dicho) ? ahora() : ahora() - REPITE + INSISTE;
		p.dicho = t;
		tablero.escribe(j.getUUID(), t);
	}

	private static String texto(Puestas p) {
		List<Tecla> teclas = p.teclas();
		int toca = p.toca(0), luego = p.toca(1);
		StringBuilder luz = new StringBuilder(), aguda = new StringBuilder(), rotulo = new StringBuilder();
		for (int i = 0; i < CUANTAS; i++) {
			boolean hay = i < teclas.size();
			luz.append(p.cancion == null ? NORMAL : i == toca ? TOCA : i == luego ? PROXIMA : APAGADA);
			aguda.append(hay && teclas.get(i).aguda ? 's' : 'n');
			rotulo.append("textures/ui/calvos/nota_").append(String.format("%02d", hay ? teclas.get(i).rotulo : 0));
		}
		return PREFIJO + campo(Campo.REPARTO, teclas.size() > 4 ? "o" : teclas.size() > 2 ? "c" : "d") + campo(Campo.LUZ, luz.toString()) + campo(Campo.AGUDA, aguda.toString())
			+ campo(Campo.ROTULO, rotulo.toString()) + (p.fiesta > 0 ? "¡Muy bien!" : p.cancion == null ? " " : p.cancion.nombre);
	}

	private static String campo(Campo c, String s) {
		if (s.getBytes(StandardCharsets.UTF_8).length != c.mide) {
			throw new IllegalStateException(c + ": " + s);
		}
		return s;
	}
}
