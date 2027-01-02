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
import java.util.LinkedHashMap;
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
 * Las teclas de quien toca en Bedrock: ocho notas, ocho acordes o los golpes de cada instrumento, a lo ancho y en el sitio de la barra de objetos.
 * Con los dedos se tocan en la pantalla; con un teclado, son los números; y con un mando, los dos botones que cambian de objeto van a la nota de arriba y a la de abajo. Sin dedos, además, el botón de
 * usar da la nota a la que se mira o, en una canción, la que toca.
 * Salen con el primer toque y se van al agacharse; mientras tanto se puede andar, saltar y mirar alrededor. Con una canción, se ilumina la tecla que toca. Si su base es una grabación, el tiempo lo
 * lleva ella ({@link Pulso}), y así se puede tocar también con otras personas ({@link Juntos}). Si no, cada tecla da su nota y lo que la acompaña hasta la siguiente, y el ritmo lo lleva quien toca.
 * Las dibuja el paquete de Bedrock (herramientas/generar_teclas_bedrock.py, que lee de aquí los rótulos y los campos) y los toques llegan por {@link gg.calvos.craft.red.TeclasGeyser}.
 */
public final class Teclas {
	/** Con qué se juega en Bedrock. */
	public enum Juega {
		DEDOS, TECLADO, MANDO
	}

	/** Lo pone {@link gg.calvos.craft.red.ExtensionGeyser}: aquí no se puede nombrar a Geyser, que puede faltar. */
	public interface Tablero {
		/** Con qué está jugando ahora, o null si aún no se sabe o no es de Bedrock. */
		Juega con(UUID jugador);

		/** Quita de la vista la barra de objetos y deja sus huecos para las teclas. También, cuando ha cambiado lo que lleva. */
		void pon(UUID jugador);

		void escribe(UUID jugador, String texto);

		/** Devuelve la barra de objetos. */
		void quita(UUID jugador);

		/** Lo que tarda un mensaje en ir y volver por su conexión, en milésimas. */
		int ping(UUID jugador);
	}

	public static volatile Tablero tablero;

	private static final String PREFIJO = "teclas:", NADA = PREFIJO + "_", DIBUJO = "textures/ui/calvos/";
	private static final int UNIRSE = -2;
	/** La tecla que toca, sea cual sea: lo que pulsa quien no tiene un botón para cada una. */
	private static final int ESA = -1;
	/** El de la ventana en la que se elige una. */
	static final String TITULO = "Canciones";

	/** Los campos del texto, en orden, y los bytes que ocupa cada uno, entre todas las teclas. Detrás del último va el nombre de la canción. */
	private enum Campo {
		REPARTO(1), LUZ(8), AGUDA(8), ROTULO(208), DEDOS(1), CUENTA(27), ELOGIO(27), PERLAS(27);

		final int mide;

		Campo(int mide) {
			this.mide = mide;
		}
	}

	/** Lo que pone en las teclas. Cada rótulo es un dibujo del paquete de Bedrock, con su número; los doce primeros, las notas desde el do. */
	private static final List<String> ROTULOS = List.of(
		"Do", "Do♯", "Re", "Mi♭", "Mi", "Fa", "Fa♯", "Sol", "La♭", "La", "Si♭", "Si", "Rem", "Mim", "Lam", "Solm", "Dom",
		"Izquierda", "Derecha", "Las dos", "Aro", "Redoble", "Abajo", "Arriba", "Palmada", "Suave", "Fuerte", "Corto", "Largo"
	);
	/** Desde qué número son los de los golpes, que van en teclas más anchas. */
	static final int ANCHOS = 17;
	private static final int CUANTAS = 8, OCTAVA = 12;
	/** Cómo está cada tecla: como siempre, apagada porque toca otra, apagada pero la próxima, o encendida. */
	private static final char NORMAL = 'n', APAGADA = 't', PROXIMA = 's', TOCA = 'l';
	/** En tics: cada cuánto se repite el texto aunque no cambie, por si otro lo ha pisado, y lo que tarda en repetirse después de un cambio. Las tarjetas de {@link AvisosBedrock} usan el mismo canal cada cinco. */
	private static final int REPITE = 12, INSISTE = 3, TARJETAS = 5;
	/** En una canción, los tics que hay como poco entre dos toques: las notas más seguidas salen con el anterior. */
	private static final int SEGUIDAS = 6;
	/** En una con su base, lo mismo, en milésimas: aquí no se puede ir más despacio. Y el silencio que hace que una nota se eche de menos, desde cuánto una nota ya es larga y hasta cuánto van a la vez dos. */
	private static final int TRECHO = 450, SILENCIO = 250, LARGA = 800, JUNTAS = 30;
	/** En tics: lo que suenan un redoble y los dos pitidos del silbato, lo que se queda la puntuación, cuánto se esperan las teclas sin que nadie las toque y cada cuánto se mira si alguien está tocando cerca. */
	private static final int REDOBLA = 16, CORTO = 5, LARGO = 24, FIESTA = 100, PACIENCIA = 60 * 20, MIRA = 10;
	/** En tics, para quien no toca con los dedos: lo que se queda encendida la tecla que ha sonado y lo que se explica cómo se toca. */
	private static final int BRILLA = 8, EXPLICA = 200;
	/** Los toques por segundo que se atienden. */
	private static final int CUOTA = 24;
	private static final int FUERZA = 80;
	/** En milésimas: lo más que se cuenta de lo que tarda la red, y lo que se tarda en levantar el dedo, porque Bedrock no avisa hasta entonces. */
	private static final int RED = 400, DEDO = 100;
	/** Los acordes de cada guitarra. Caben más que en una de sus series: así salen también las canciones que no están en do. */
	private static final Map<String, List<Cuerdas.Acorde>> ACORDES = Map.of(
		"guitarra", Cuerdas.serie("", "Do .32010 Re ..0232 Rem ..0231 Mi 022100 Mim 022000 Fa 133211 Sol 320003 Lam .02210").acordes(),
		"electrica", Cuerdas.serie("", "Mi 022400 Fa 133.11 Sol 3.0033 La .02255 Si .24477 Do .3.013 Re ..0235 Mi .79900").acordes()
	);

	/** @param aguda si es la misma nota que otra de las que hay, una octava más arriba; @param n la nota o el golpe; @param dura los tics que se mantiene un golpe, o cero si es seco; @param acorde el que da, o null */
	private record Tecla(int rotulo, boolean aguda, int n, int fuerza, int dura, Cuerdas.Acorde acorde) {
	}

	/** Uno de los toques de una canción. @param tic cuándo le toca o, en una con su base, en qué milésima; @param tecla cuál; @param teclas las que hay en ese trozo de la canción */
	private record Toque(int tic, int tecla, List<Tecla> teclas) {
	}

	/** @param pieza lo que sabe tocar {@link Concierto}, que es una melodía, una pieza de guitarra o un ritmo, o una canción de {@link Tema}, con su base */
	private record Cancion(String nombre, Object pieza, List<Toque> toques) {
	}

	/** Lo que sale al acabar una canción, en tres dibujos: lo que se ha acertado de cada cien, el {@link Elogio} y una fila de luces encendidas hasta ahí. */
	private record Logro(String tanto, String elogio, String perlas) {
		/** El dibujo que no se ve, y el de las canciones que esperan a quien toca: se acaban enteras. */
		static final Logro NADA = new Logro("cuenta_0", "cuenta_0", "cuenta_0"), ENTERA = new Logro("logro_si", "cuenta_0", "perlas20");

		static Logro de(int tanto) {
			return new Logro(tanto >= 100 ? "logro100" : String.format("logro_%02d", tanto), "elogio_" + Elogio.de(tanto).ordinal(), String.format("perlas%02d", Math.round(tanto / 5F)));
		}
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
		/** En una canción con su base, lo que lleva el tiempo. */
		Pulso pulso;
		/** En una canción, el toque que viene. Y lo que suena por su cuenta hasta él: qué es, por qué tic va y hasta cuál puede seguir. */
		int va, tic, hasta;
		Object suena;
		/** Las notas de un teclado que hay que soltar, y cuándo. */
		final Map<Integer, Integer> sueltan = new HashMap<>();
		/** Al acabar una canción, lo que pone arriba y lo que se ha acertado, y los tics que les quedan. */
		String bravo = "";
		Logro logro = Logro.NADA;
		int fiesta;
		/** Quién está tocando cerca una canción a la que se puede unir, o null. */
		Juntos.Oferta cerca;
		/** Si tiene delante la lista de canciones, y desde cuándo. */
		boolean elige;
		int desde, toco, segundo, toques, lleva;
		/** La última tecla que ha sonado, y cuándo se usó el instrumento por última vez sin tocar ninguna. */
		int ultima = -1, uso = -Concierto.SEGUIDO - 1;
		/** Hasta cuándo se queda encendida esa tecla, y cuándo salieron. */
		int brilla;
		final int salieron = ahora();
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

	/** Si toca con ellas. */
	static boolean toca(ServerPlayer j) {
		return puestas(j) && SABEN.contains(j.getUUID());
	}

	/**
	 * Ha usado el instrumento sin tocar ninguna tecla. Con los dedos, desde la primera tecla eso ya no suena. Con un mando o un ratón es una manera más de tocar: en una canción, la tecla que toca; sin
	 * ella, la nota a la que se mira.
	 *
	 * @return si ya está atendido
	 */
	static boolean usa(ServerPlayer j) {
		Puestas p = PUESTAS.get(j.getUUID());
		if (p == null || tablero.con(j.getUUID()) == Juega.DEDOS) {
			return toca(j);
		}
		p.toco = ahora();
		if (p.cancion == null) {
			return false;
		}
		// Mientras no se suelta el botón, Bedrock lo repite.
		boolean sigue = ahora() - p.uso <= Concierto.SEGUIDO;
		p.uso = ahora();
		if (!sigue) {
			toque(j.getUUID(), ESA);
		}
		return true;
	}

	// --- Ponerlas y quitarlas -----------------------------------------------------------------------------------

	/** Las pone, en Bedrock. Si ya estaban, no cambia nada. */
	static void abrir(ServerPlayer j, String clave) {
		Tablero t = tablero;
		if (t != null && !puestas(j) && t.con(j.getUUID()) != null) {
			PUESTAS.put(j.getUUID(), new Puestas(j, clave));
			t.pon(j.getUUID());
		}
	}

	/** Cómo se usa un instrumento en Bedrock, con lo que tiene cada uno para jugar. */
	static String corto(ServerPlayer j, String como) {
		Juega con = tablero == null ? null : tablero.con(j.getUUID());
		if (con == Juega.DEDOS) {
			return como.replaceFirst("\\. Con mando o ratón, [^.]*", "");
		}
		if (con == null) {
			return como;
		}
		String usa = "ulsa el botón " + (con == Juega.TECLADO ? "derecho" : "de usar");
		return como.replace("Toca la pantalla", "P" + usa).replace("toca la pantalla", "p" + usa).replace(". Con mando o ratón, m", ". M");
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
		return new Tecla(Math.floorMod(n, OCTAVA), aguda, n, 0, 0, null);
	}

	private static Tecla acorde(Cuerdas.Acorde a, boolean aguda) {
		return new Tecla(ROTULOS.indexOf(a.nombre()), aguda, 0, 0, 0, a);
	}

	private static Tecla golpe(String rotulo, int cual, int fuerza, int dura) {
		return new Tecla(ROTULOS.indexOf(rotulo), false, cual, fuerza, dura, null);
	}

	/** Las de tocar lo que uno quiera. En las notas, de un do al siguiente. */
	private static List<Tecla> libres(Timbre t) {
		return switch (t.manera()) {
			case CUERDAS -> {
				List<Cuerdas.Acorde> l = ACORDES.get(t.clave());
				yield IntStream.range(0, l.size()).mapToObj(i -> acorde(l.get(i), l.subList(0, i).stream().anyMatch(a -> a.nombre().equals(l.get(i).nombre())))).toList();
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

	/** Las que se pueden tocar con ese instrumento: las que tienen su base en Bedrock y las que toca el propio juego. */
	private static List<?> piezas(String clave) {
		List<Tema> conBase = new ArrayList<>();
		for (Tema t : Tema.de(clave)) {
			Conjunta c = Conjunta.de(t);
			if (c == null ? !Tramos.hay(t) : Tramos.de(c, "base") == null) {
				continue;
			}
			// De cada canción, una manera de tocarla: en la guitarra, los acordes.
			int ya = IntStream.range(0, conBase.size()).filter(i -> conBase.get(i).clave().equals(t.clave())).findFirst().orElse(-1);
			if (ya < 0) {
				conBase.add(t);
			} else if (c == null ? t.acordes() : c.para(clave).getFirst() == t) {
				conBase.set(ya, t);
			}
		}
		Stream<?> sueltas = SUELTAS.stream().filter(s -> conBase.stream().noneMatch(t -> t.clave().equals(s.clave)))
			.flatMap(s -> Tema.de(clave).stream().filter(t -> t.clave().equals(s.clave) && !t.acordes()).map(t -> suelta(s, t, Timbre.de(clave).desde() + t.baja(Timbre.de(clave).aguda()))));
		List<?> suyas = Cuerdas.de(clave) != null ? Cuerdas.de(clave).piezas() : Compas.de(clave) != null ? Compas.de(clave) : Timbre.de(clave).melodias();
		return Stream.of(conBase.stream(), sueltas, suyas.stream()).flatMap(l -> l).sorted(Comparator.comparing(Teclas::ficha, Repertorio.ORDEN)).toList();
	}

	private static Repertorio.Ficha ficha(Object pieza) {
		return pieza instanceof Tema t ? Repertorio.de(t) : Repertorio.de(nombre(pieza));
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
			case Tema t -> Repertorio.de(t).titulo();
			default -> "";
		};
	}

	/** Reparte sus notas entre las teclas. Lo que va muy seguido no es otro toque. */
	private static Cancion cancion(String clave, Object pieza) {
		if (pieza instanceof Tema t) {
			return new Cancion(nombre(t), t, conBase(clave, t));
		}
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

	/** Una nota de una canción con su base. @param ms cuándo empieza; @param n la nota o, en los golpes y en los acordes, la tecla; @param dura lo que suena; @param pesa lo que se echaría de menos */
	private record Suya(int ms, int n, int dura, double pesa) {
	}

	/** Los toques de una canción con su base: de lo que lleva esa parte, lo que más se oye. */
	private static List<Toque> conBase(String clave, Tema t) {
		Timbre timbre = Timbre.de(clave);
		List<Suya> notas = new ArrayList<>();
		if (t.acordes()) {
			List<Acompanamiento.Golpe> todos = Acompanamiento.de(t).golpes();
			List<Tecla> teclas = acordes(clave, todos);
			for (int i = 0; i < todos.size(); i++) {
				Acompanamiento.Golpe g = todos.get(i);
				boolean cambia = i == 0 || !todos.get(i - 1).acorde().nombre().equals(g.acorde().nombre());
				notas.add(new Suya(Math.round(g.cuando()), teclas.stream().map(x -> x.acorde.nombre()).toList().indexOf(g.acorde().nombre()), 0, (cambia ? 2 : 0) + (g.fuerte() ? 1 : 0)));
			}
			return elige(notas).stream().map(x -> new Toque(x.ms, x.n, teclas)).toList();
		}
		if (timbre.manera() == Timbre.Manera.GOLPES) {
			List<Tecla> teclas = golpes(clave);
			for (int i = 0; i < t.cuantas(); i++) {
				boolean fuerte = t.nota(i) >= Tema.FUERTE;
				int dura = t.acaba(i) - t.empieza(i);
				notas.add(new Suya(t.empieza(i), conCual(clave, teclas, new Compas.Golpe((byte) (t.nota(i) & Tema.FUERTE - 1), fuerte, dura / 50, dura / 50)), dura, fuerte ? 1 : 0));
			}
			return elige(notas).stream().map(x -> new Toque(x.ms, x.n, teclas)).toList();
		}
		int baja = timbre.manera() == Timbre.Manera.SOPLO ? t.baja(timbre.aguda()) : 0;
		int[] l = t.atacadas();
		for (int i = 0; i < l.length; i += 3) {
			Suya n = new Suya(l[i], l[i + 2] - baja, l[i + 1], 0);
			// De las que suenan a la vez, la más aguda, que es la que se oye.
			if (notas.isEmpty() || n.ms - notas.getLast().ms > JUNTAS) {
				notas.add(n);
			} else if (n.n > notas.getLast().n) {
				notas.set(notas.size() - 1, new Suya(notas.getLast().ms, n.n, Math.max(n.dura, notas.getLast().dura), 0));
			}
		}
		return repartir(clave, elige(notas).stream().map(x -> new int[] {x.ms, x.n}).toList());
	}

	/** Las teclas de los acordes de una canción: los suyos y, hasta llenar la fila, otros que pegan. */
	private static List<Tecla> acordes(String clave, List<Acompanamiento.Golpe> golpes) {
		Map<String, Cuerdas.Acorde> l = new LinkedHashMap<>();
		golpes.forEach(g -> l.putIfAbsent(g.acorde().nombre(), g.acorde()));
		ACORDES.get(clave).stream().filter(a -> l.size() < CUANTAS).forEach(a -> l.putIfAbsent(a.nombre(), a));
		return l.values().stream().sorted(Comparator.comparingInt(a -> 2 * ROTULOS.indexOf(a.nombre().replaceFirst("m$", "")) + (a.nombre().endsWith("m") ? 1 : 0))).map(a -> acorde(a, false)).toList();
	}

	/** Las que se tocan con el dedo: con tiempo entre una y la siguiente, las que más suman. Las demás suenan solas mientras se acierta. Una larga y la primera después de un silencio valen más. */
	private static List<Suya> elige(List<Suya> notas) {
		int n = notas.size();
		double[] suma = new double[n + 1];
		int[] desde = new int[n];
		for (int i = 0; i < n; i++) {
			Suya x = notas.get(i);
			int k = i;
			while (k > 0 && x.ms - notas.get(k - 1).ms < TRECHO) {
				k--;
			}
			desde[i] = k;
			boolean sola = i == 0 || x.ms - notas.get(i - 1).ms - notas.get(i - 1).dura > SILENCIO;
			suma[i + 1] = Math.max(suma[i], suma[k] + 1 + 2.0 * Math.min(x.dura, LARGA) / LARGA + (sola ? 1.5 : 0) + x.pesa);
		}
		List<Suya> l = new ArrayList<>();
		for (int i = n; i > 0;) {
			if (suma[i] == suma[i - 1]) {
				i--;
			} else {
				l.addFirst(notas.get(i - 1));
				i = desde[i - 1];
			}
		}
		return l;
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
		Juntos.Oferta cerca = Juntos.cerca(j, p.clave);
		if (cerca != null) {
			botones.add(Ventanas.deJugador(cerca.quien(), "&aTocar con " + cerca.quien(), "&f«" + cerca.cual().titulo + "» &7· Tu parte: " + cerca.cual().parte(cerca.parte()).suya, 220, Ventanas.orden("/instrumentos cancion " + UNIRSE)));
		}
		botones.add(Ventanas.boton("note_block", "&fTocar libre", "&7Las notas que tú quieras", 220, Ventanas.orden("/instrumentos cancion 0")));
		for (int i = 0; i < piezas.size(); i++) {
			Repertorio.Ficha f = ficha(piezas.get(i));
			botones.add(Ventanas.boton("music_disc_13", "&f" + f.titulo(), "&7" + f.autor() + " · " + Repertorio.ritmo(piezas.get(i)).nombre, 220, Ventanas.orden("/instrumentos cancion " + (i + 1))));
		}
		botones.add(Ventanas.discreto(Ventanas.boton("arrow", "&fDejar de tocar", "&7Vuelve tu barra de objetos", 220, Ventanas.orden("/instrumentos cancion -1"))));
		p.elige = true;
		p.desde = ahora();
		Ventanas.abrir(j, "&6&l" + TITULO, true, DialogAction.CLOSE, List.of(Ventanas.texto(sigue(tablero.con(j.getUUID())) + " En las de «" + Repertorio.Ritmo.SUYO.nombre + "», la canción lleva el tiempo; en las de «" + Repertorio.Ritmo.TUYO.nombre + "», lo llevas tú.")), List.of(), botones, Ventanas.boton("Cerrar", null, 120, null), 1);
	}

	/** La orden de los botones de esa lista: el número de la canción, cero para tocar sin ella, -1 para dejar de tocar o -2 para unirse a quien está tocando cerca. */
	static ArgumentBuilder<CommandSourceStack, ?> orden() {
		return Commands.literal("cancion").then(Commands.argument("numero", IntegerArgumentType.integer(UNIRSE, 99)).executes(c -> {
			ServerPlayer j = c.getSource().getPlayer();
			Puestas p = j == null ? null : PUESTAS.get(j.getUUID());
			int n = IntegerArgumentType.getInteger(c, "numero");
			if (p == null) {
				return 0;
			}
			if (n == -1) {
				cerrar(j);
				return 1;
			}
			List<?> piezas = piezas(p.clave);
			Juntos.Oferta cerca = n == UNIRSE ? Juntos.cerca(j, p.clave) : null;
			Concierto.salir(j);
			if (cerca != null) {
				Juntos.unirse(j, cerca.banda(), cerca.parte());
			}
			Object pieza = n == UNIRSE ? Juntos.parte(j) : n > 0 && n <= piezas.size() ? piezas.get(n - 1) : null;
			if (n == UNIRSE && pieza == null) {
				j.sendSystemMessage(Texto.de("&7No has podido unirte: la canción ha terminado o te has alejado."));
			}
			p.cancion = pieza == null ? null : cancion(p.clave, pieza);
			p.pulso = pieza instanceof Tema t ? new Pulso(j, p.clave, t, p.cancion.toques.stream().mapToInt(Toque::tic).toArray(), p.cancion.toques.stream().mapToInt(Toque::tecla).toArray()) : null;
			p.suena = null;
			p.va = p.pulso == null ? 0 : p.pulso.va();
			p.fiesta = 0;
			p.toco = ahora();
			decir(j, p);
			return 1;
		}));
	}

	// --- Tocar --------------------------------------------------------------------------------------------------

	/** De los huecos de la barra de objetos a las teclas: un mando solo puede ir al de después y al de antes, que desde el último son el primero y el penúltimo. */
	private static int tecla(Puestas p, int hueco, Juega con) {
		int cuantas = p.teclas().size();
		if (hueco == ESA || con == Juega.MANDO && p.cancion != null) {
			return p.toca(0);
		}
		if (con != Juega.MANDO) {
			return hueco < cuantas ? hueco : -1;
		}
		boolean sube = hueco == 0;
		return p.ultima < 0 ? sube ? 0 : cuantas - 1 : Math.floorMod(p.ultima + (sube ? 1 : -1), cuantas);
	}

	/** La nota o el acorde que ha elegido con la vista: si es una de las teclas, se enciende. */
	static void mira(ServerPlayer j, int n, String nombre) {
		Puestas p = PUESTAS.get(j.getUUID());
		if (p != null && p.cancion == null) {
			enciende(j, p, IntStream.range(0, p.libres.size()).filter(i -> p.libres.get(i).acorde == null ? p.libres.get(i).n == n : p.libres.get(i).acorde.nombre().equals(nombre)).findFirst().orElse(-1));
		}
	}

	private static void enciende(ServerPlayer j, Puestas p, int cual) {
		p.ultima = cual;
		if (p.cancion == null && tablero.con(j.getUUID()) != Juega.DEDOS) {
			p.brilla = ahora() + BRILLA;
			decir(j, p);
		}
	}

	/** Ha elegido un hueco de la barra, que aquí es una tecla. Llega por el hilo de Geyser. */
	public static void toque(UUID id, int hueco) {
		CalvosCraft.servidor().execute(() -> {
			ServerPlayer j = CalvosCraft.servidor().getPlayerList().getPlayer(id);
			Puestas p = PUESTAS.get(id);
			if (j == null || p == null || sobra(j, p)) {
				return;
			}
			int cual = tecla(p, hueco, tablero.con(id));
			if (cual < 0) {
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
			enciende(j, p, cual);
			if (p.pulso != null) {
				Tecla t = p.teclas().get(cual);
				Pulso.Juicio como = p.pulso.toque(j, cual);
				if (como != Pulso.Juicio.NADA) {
					Vecinos.acierto(j, como == Pulso.Juicio.ACIERTO ? 100 : 0);
				}
				if (como == Pulso.Juicio.FALLO) {
					suelta(j, p, t);
				}
				p.va = p.pulso.va();
				decir(j, p);
				return;
			}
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

	/** Lo que se tarda en saber que ha tocado una tecla, en milésimas. */
	private static int tarda(UUID id) {
		return Math.clamp(tablero.ping(id), 0, RED) + (tablero.con(id) == Juega.DEDOS ? DEDO : 0);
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
		if (timbre.manera() == Timbre.Manera.CUERDAS) {
			Concierto.tecla(j, p.clave, t.acorde != null ? Concierto.rasgueo(t.acorde.trastes()) : List.of(Concierto.cuerda(t.n)));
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
				acaba(p, p.cancion.nombre, Logro.ENTERA);
			}
			p.suena = null;
		} else if (p.tic >= p.hasta) {
			// A la espera del siguiente toque, lo que se pulsa o se golpea sigue sonando.
			Concierto.resuena(j);
			p.suena = p.cancion == null ? null : p.suena;
		}
	}

	private static void acaba(Puestas p, String bravo, Logro logro) {
		p.cancion = null;
		p.pulso = null;
		p.va = 0;
		p.bravo = bravo;
		p.logro = logro;
		p.fiesta = FIESTA;
	}

	/** Un tic de una canción con su base. */
	private static void late(ServerPlayer j, Puestas p) {
		boolean sigue = p.pulso.tic(j, tarda(j.getUUID()));
		p.va = p.pulso.va();
		if (!sigue) {
			if (p.pulso.sigue(j)) {
				int juntos = Juntos.tanto(j);
				acaba(p, p.cancion.nombre + (juntos < 0 ? "" : "\nJuntos: " + juntos + " %"), Logro.de(p.pulso.tanto()));
			} else {
				acaba(p, "Te has alejado demasiado y has dejado de tocar con los demás.", Logro.NADA);
			}
			Concierto.salir(j);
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
			if (p.pulso != null) {
				late(j, p);
			} else if (p.suena != null && p.tic < p.hasta) {
				avanza(j, p);
			}
			if (ahora() % MIRA == 0) {
				p.cerca = p.cancion == null ? Juntos.cerca(j, p.clave) : null;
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
			if (ahora() % TARJETAS != 0 && (ahora() - p.cuando >= REPITE || !texto(j, p).equals(p.dicho))) {
				decir(j, p);
			}
		}
	}

	/** Lo que se ve, ya: cuanto antes se ilumine la siguiente, mejor. Y se repite enseguida, por si otro texto lo ha pisado. */
	private static void decir(ServerPlayer j, Puestas p) {
		String t = texto(j, p);
		p.cuando = t.equals(p.dicho) ? ahora() : ahora() - REPITE + INSISTE;
		p.dicho = t;
		tablero.escribe(j.getUUID(), t);
	}

	private static String texto(ServerPlayer j, Puestas p) {
		List<Tecla> teclas = p.teclas();
		int toca = p.toca(0), luego = p.toca(1);
		if (p.pulso != null && !p.pulso.luce(j, tarda(j.getUUID()))) {
			// Todavía no: se ve cuál es, pero no se enciende.
			luego = toca;
			toca = -1;
		}
		Logro logro = p.fiesta > 0 ? p.logro : Logro.NADA;
		StringBuilder luz = new StringBuilder(), aguda = new StringBuilder(), rotulo = new StringBuilder();
		for (int i = 0; i < CUANTAS; i++) {
			boolean hay = i < teclas.size();
			luz.append(p.cancion == null ? i == p.ultima && ahora() < p.brilla ? TOCA : NORMAL : i == toca ? TOCA : i == luego ? PROXIMA : APAGADA);
			aguda.append(hay && teclas.get(i).aguda ? 's' : 'n');
			rotulo.append(DIBUJO).append("nota_").append(String.format("%02d", hay ? teclas.get(i).rotulo : 0));
		}
		return PREFIJO + campo(Campo.REPARTO, teclas.size() > 4 ? "o" : teclas.size() > 2 ? "c" : "d") + campo(Campo.LUZ, luz.toString()) + campo(Campo.AGUDA, aguda.toString())
			+ campo(Campo.ROTULO, rotulo.toString()) + campo(Campo.DEDOS, tablero.con(j.getUUID()) == Juega.DEDOS ? "s" : "n")
			+ campo(Campo.CUENTA, DIBUJO + (p.pulso == null ? logro.tanto : "cuenta_" + p.pulso.cuenta(j))) + campo(Campo.ELOGIO, DIBUJO + logro.elogio) + campo(Campo.PERLAS, DIBUJO + logro.perlas) + titulo(j, p);
	}

	/** Lo que pone arriba. */
	private static String titulo(ServerPlayer j, Puestas p) {
		if (p.cancion != null) {
			return p.cancion.nombre;
		}
		if (p.fiesta > 0) {
			return p.bravo;
		}
		Juega con = tablero.con(j.getUUID());
		boolean dedos = con == null || con == Juega.DEDOS;
		if (p.cerca != null) {
			return p.cerca.quien() + " toca «" + p.cerca.cual().titulo + "»\n" + (dedos ? "Únete desde «Canciones»" : "Abre el inventario para unirte");
		}
		return dedos ? " " : (ahora() - p.salieron > EXPLICA ? "" : como(p, con) + "\n") + "Abre el inventario para elegir una canción";
	}

	/** Cómo toca quien no lo hace con los dedos. */
	private static String como(Puestas p, Juega con) {
		if (con == Juega.TECLADO) {
			return "Toca con los números, del 1 al " + p.libres.size();
		}
		return switch (Timbre.de(p.clave).manera()) {
			case GOLPES -> "Toca con los botones de cambiar de objeto";
			case CUERDAS -> "Mira más arriba o más abajo para cambiar de acorde";
			default -> "Mira más arriba o más abajo para cambiar de nota";
		};
	}

	/** Y cómo sigue una canción. */
	private static String sigue(Juega con) {
		return con == Juega.TECLADO ? "Pulsa el número de la tecla que se ilumine o el botón derecho." : con == Juega.MANDO ? "Pulsa el botón de usar cada vez que se ilumine una tecla." : "Toca la tecla que se ilumine, con toques cortos: la nota suena al levantar el dedo.";
	}

	private static String campo(Campo c, String s) {
		if (s.getBytes(StandardCharsets.UTF_8).length != c.mide) {
			throw new IllegalStateException(c + ": " + s);
		}
		return s;
	}
}
