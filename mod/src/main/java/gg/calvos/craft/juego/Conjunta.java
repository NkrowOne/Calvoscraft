package gg.calvos.craft.juego;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import gg.calvos.craft.musica.Guitarra;
import gg.calvos.craft.musica.Percusion;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * Una canción para tocarla entre varios. Va a velocidad fija y suena siempre entera: cada parte sale de su grabación mientras nadie la toca, y de quien la toca cuando alguien se une.
 * Las notas están en calvoscraft/juntos/CLAVE.json y el sonido, en assets/calvoscraft/temas/CLAVE_PISTA.ogg: lo prepara todo herramientas/preparar_juntos.py.
 * Cada parte es una canción de {@link Tema}, al final de su lista, o varias, si no todos sus instrumentos llegan a las mismas notas. Así se elige, se dibuja y se puntúa como las demás.
 */
public final class Conjunta {
	/** En el orden en que se reparten. */
	public enum Parte {
		MELODIA("Melodía", "la melodía"), ACORDES("Acordes", "los acordes"), BAJO("Bajo", "el bajo"), RITMO("Ritmo", "el ritmo"), SEGUNDA("Segunda voz", "la segunda voz");

		/** Cómo se llama, y cómo se le dice a quien la va a tocar. */
		public final String nombre, suya;

		Parte(String nombre, String suya) {
			this.nombre = nombre;
			this.suya = suya;
		}

		/** Cómo se llama su pista. */
		public String pista() {
			return this.name().toLowerCase(Locale.ROOT);
		}
	}

	/** El orden viaja por la red: las nuevas, siempre al final. */
	private static final List<String> CUALES = List.of("manoamano", "vueltaacasa", "helado");
	/** Los compases de una frase: se entra y se cambia de parte al principio de una. */
	private static final int FRASE = 4;
	private static final List<String> VOCES = List.of("trompeta", "violin", "acordeon", "saxofon", "bocina"), TECLAS = List.of("piano", "keytar"), GOLPES = List.of("tambor", "castanuelas", "pandereta", "maracas", "cencerro", "triangulo");
	/** Lo más grave y lo más agudo de la gaita, que no tiene sostenidos ni bemoles. */
	private static final int GAITA = 71, GAITA_ALTA = 84;
	private static final Set<Integer> NATURALES = Set.of(0, 2, 4, 5, 7, 9, 11);
	/** Lo que dura un golpe suelto, en milésimas, y la tecla desde la que se ponen los acordes en un piano. */
	private static final int GOLPE = 90, TECLA = 55;

	/** Aparte, porque la lista de {@link Tema} acaba con las de aquí: la suya se prepara siempre antes. */
	private static final class Lista {
		private static final List<Conjunta> TODAS = CUALES.stream().map(Conjunta::new).toList();
	}

	private static List<Conjunta> todas() {
		return Tema.TODOS.isEmpty() ? List.of() : Lista.TODAS;
	}

	public final String clave, titulo, estilo;
	/** Lo que dura un compás, en milésimas; cuatro son un número entero de tics. Y los pulsos que lleva, y cuántos hay. */
	public final double compas;
	public final int pulsos, compases;
	/** Las partes que tienen su grabación, y con qué instrumento. */
	private final Map<String, String> pistas = new HashMap<>();
	private final Acompanamiento acordes;
	/** Las canciones de cada parte: una por cada grupo de instrumentos. */
	private final Map<Parte, List<Tema>> partes = new EnumMap<>(Parte.class);

	private Conjunta(String clave) {
		JsonObject o = leer(clave);
		this.clave = clave;
		this.titulo = o.get("titulo").getAsString();
		this.estilo = o.get("estilo").getAsString();
		this.compas = o.get("compas").getAsDouble();
		this.pulsos = o.get("pulsos").getAsInt();
		this.compases = o.get("compases").getAsInt();
		o.getAsJsonObject("pistas").entrySet().forEach(e -> this.pistas.put(e.getKey(), e.getValue().getAsString()));
		this.acordes = o.has("acordes") ? new Acompanamiento(0, (float) this.compas, this.pulsos, "todo", con("todo " + o.get("acordes").getAsString(), o.getAsJsonArray("dibujos_acordes"))) : null;
		int[] melodia = notas(o, "melodia"), segunda = notas(o, "segunda"), bajo = notas(o, "bajo"), cantada = notas(o, "cantada");
		String canta = cantada.length == 0 ? "" : this.pistas.get(Parte.MELODIA.pista());
		if (cantada.length > 0) {
			// Con el instrumento que la grabó se toca la grabación, nota a nota.
			this.partes.computeIfAbsent(Parte.MELODIA, p -> new ArrayList<>()).add(new Tema(Tema.Parte.MELODIA, List.of(canta), this.clave, this.titulo, this.dura(), notas(o, "curvas"), cantada));
		}
		this.voces(Parte.MELODIA, melodia, canta);
		if (this.acordes != null) {
			int[] enTeclas = o.has("teclas") ? notas(o, "teclas") : this.enTeclas();
			this.parte(Parte.ACORDES, List.of("guitarra"), Tema.Parte.ACORDES, melodia);
			for (String t : TECLAS) {
				this.parte(Parte.ACORDES, List.of(t), this.grabada(Parte.ACORDES, t) ? Tema.Parte.RITMO : Tema.Parte.INSTRUMENTO, enTeclas);
			}
		}
		if (bajo.length > 0) {
			this.parte(Parte.BAJO, List.of("electrica"), Tema.Parte.RITMO, bajo);
		}
		if (o.has("ritmo")) {
			this.parte(Parte.RITMO, GOLPES, Tema.Parte.GOLPES, this.golpes(o.get("ritmo").getAsString().split(" "), con("", o.getAsJsonArray("dibujos_ritmo"))));
		}
		this.voces(Parte.SEGUNDA, segunda, "");
	}

	private static JsonObject leer(String clave) {
		try (InputStreamReader in = new InputStreamReader(Objects.requireNonNull(Conjunta.class.getResourceAsStream("/calvoscraft/juntos/" + clave + ".json"), clave), StandardCharsets.UTF_8)) {
			return JsonParser.parseReader(in).getAsJsonObject();
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private static String[] con(String primero, JsonArray dibujos) {
		return Stream.concat(Stream.of(primero), dibujos.asList().stream().map(JsonElement::getAsString)).toArray(String[]::new);
	}

	private static int[] notas(JsonObject o, String cuales) {
		return !o.has(cuales) ? new int[0] : o.getAsJsonArray(cuales).asList().stream().mapToInt(e -> (int) Math.round(e.getAsDouble())).toArray();
	}

	/** @param canta el instrumento que la toca con su propia grabación, o nada */
	private void voces(Parte parte, int[] notas, String canta) {
		if (notas.length > 0) {
			this.parte(parte, VOCES.stream().filter(i -> !i.equals(canta)).toList(), Tema.Parte.INSTRUMENTO, notas);
			if (IntStream.range(0, notas.length / 3).allMatch(i -> NATURALES.contains(notas[3 * i + 2] % 12))) {
				this.parte(parte, List.of("gaita"), Tema.Parte.INSTRUMENTO, entre(notas, GAITA, GAITA_ALTA));
			}
			this.parte(parte, TECLAS, Tema.Parte.INSTRUMENTO, notas);
		}
	}

	private void parte(Parte parte, List<String> instrumentos, Tema.Parte como, int[] notas) {
		this.partes.computeIfAbsent(parte, p -> new ArrayList<>()).add(new Tema(this.clave, this.titulo, instrumentos, this.dura(), como, notas));
	}

	/** Las mismas notas, cada una en la octava más cercana que cabe ahí. */
	private static int[] entre(int[] notas, int grave, int aguda) {
		int[] l = notas.clone();
		for (int i = 2; i < l.length; i += 3) {
			while (l[i] < grave) {
				l[i] += 12;
			}
			while (l[i] > aguda) {
				l[i] -= 12;
			}
		}
		return l;
	}

	/** Los acordes, para un piano: uno por cada medio compás, con sus tres notas a la vez. */
	private int[] enTeclas() {
		List<Integer> l = new ArrayList<>();
		double medio = this.compas / 2;
		List<Acompanamiento.Golpe> golpes = this.acordes.golpes();
		for (int i = 0; i < 2 * this.compases; i++) {
			double desde = i * medio;
			if (golpes.stream().anyMatch(g -> g.cuando() >= desde - 20 && g.cuando() < desde + medio - 20)) {
				alturas(this.acordes.acorde((float) desde + 20)).forEach(n -> l.addAll(List.of((int) Math.round(desde), (int) (medio * .9), n)));
			}
		}
		return l.stream().mapToInt(Integer::intValue).toArray();
	}

	/** Las notas distintas de un acorde, todas dentro de una octava. */
	private static IntStream alturas(Cuerdas.Acorde a) {
		return IntStream.range(0, a.trastes().length).filter(i -> a.trastes()[i] >= 0).map(i -> TECLA + Math.floorMod(Guitarra.AIRE[i] + a.trastes()[i] - TECLA, 12)).distinct().sorted();
	}

	/** El dibujo del ritmo, golpe a golpe y con las dos manos por turnos. X, con acento; x, sin él; R, un redoble hasta la letra siguiente. */
	private int[] golpes(String[] orden, String[] dibujos) {
		List<Integer> l = new ArrayList<>();
		for (int c = 0; c < orden.length; c++) {
			String clave = orden[c] + " ", d = Arrays.stream(dibujos).filter(x -> x.startsWith(clave)).map(x -> x.substring(clave.length())).findFirst().orElse("");
			int mano = 0;
			for (int i = 0; i < d.length(); i++) {
				if (d.charAt(i) == '.') {
					continue;
				}
				int hasta = i + 1;
				while (hasta < d.length() && d.charAt(hasta) == '.') {
					hasta++;
				}
				double parte = this.compas / d.length();
				boolean redoble = d.charAt(i) == 'R';
				l.addAll(List.of((int) Math.round(c * this.compas + i * parte), redoble ? (int) ((hasta - i) * parte * .9) : GOLPE, redoble ? Percusion.REDOBLE : mano % 2 + (d.charAt(i) == 'x' ? 0 : Tema.FUERTE)));
				mano++;
			}
		}
		return l.stream().mapToInt(Integer::intValue).toArray();
	}

	/** Las de todas, para la lista de {@link Tema}. */
	static Stream<Tema> temas() {
		return Lista.TODAS.stream().flatMap(c -> Arrays.stream(Parte.values()).flatMap(p -> c.partes.getOrDefault(p, List.of()).stream()));
	}

	/** Cómo viaja por la red. */
	public int numero() {
		return todas().indexOf(this);
	}

	/** @return null si no hay ninguna con ese número */
	public static Conjunta de(int numero) {
		return numero >= 0 && numero < todas().size() ? todas().get(numero) : null;
	}

	/** @return null si esa no se toca entre varios */
	public static Conjunta de(Tema t) {
		return t == null ? null : todas().stream().filter(c -> c.clave.equals(t.clave())).findFirst().orElse(null);
	}

	static Acompanamiento acordes(String clave) {
		return todas().stream().filter(c -> c.clave.equals(clave)).findFirst().map(c -> c.acordes).orElse(null);
	}

	/** Su parte en la canción. */
	public Parte parte(Tema t) {
		return this.partes.entrySet().stream().filter(e -> e.getValue().contains(t)).map(Map.Entry::getKey).findFirst().orElseThrow();
	}

	/** Esa parte, para ese instrumento, o null si no puede con ella. */
	public Tema para(Parte p, String instrumento) {
		return this.partes.getOrDefault(p, List.of()).stream().filter(t -> t.instrumentos().contains(instrumento)).findFirst().orElse(null);
	}

	/** La primera de las suyas: vale por todas donde solo importa la canción. */
	public Tema todo() {
		return this.partes.get(Parte.MELODIA).getFirst();
	}

	/** Las que puede tocar ese instrumento, empezando por la que mejor le va. */
	public List<Tema> para(String instrumento) {
		return Arrays.stream(Parte.values()).map(p -> this.para(p, instrumento)).filter(Objects::nonNull).toList();
	}

	/** Si tiene esa parte. */
	public boolean tiene(Parte p) {
		return this.partes.containsKey(p);
	}

	/** Si esa parte tiene su grabación. */
	public boolean grabada(Parte p) {
		return this.pistas.containsKey(p.pista());
	}

	/** Si su grabación es de ese mismo instrumento: entonces vale también para quien lo toca. El bajo, para la guitarra eléctrica. */
	public boolean grabada(Parte p, String instrumento) {
		return this.grabada(p) && (p == Parte.BAJO ? instrumento.equals("electrica") : instrumento.equals(this.pistas.get(p.pista())));
	}

	public int dura() {
		return (int) Math.round(this.compas * this.compases);
	}

	/** Lo que dura una frase, en milésimas: un número entero de tics. */
	public int frase() {
		return (int) Math.round(FRASE * this.compas);
	}

	public int frases() {
		return Math.ceilDiv(this.compases, FRASE);
	}

	/** El principio de la frase que empieza a partir de ese momento. */
	public int siguiente(int ms) {
		return Math.ceilDiv(Math.max(0, ms), this.frase()) * this.frase();
	}

	/** Si a quien entre en esa frase le queda una entera por tocar. */
	public boolean queda(int ms) {
		return this.siguiente(ms) + this.frase() <= this.dura();
	}
}
