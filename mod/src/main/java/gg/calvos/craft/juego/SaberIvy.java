package gg.calvos.craft.juego;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.Reader;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Lo que sabe Ivy, que está en {@code saber_ivy.json}: temas con preguntas de ejemplo y sus respuestas, y un vocabulario que junta
 * las formas de decir lo mismo. Gana el tema cuyos ejemplos comparten con la pregunta las palabras menos corrientes; las erratas de una letra no importan.
 * No usa nada de Minecraft, para poder probarlo solo: ver herramientas/pruebas/ivy.
 */
final class SaberIvy {
	private static final Pattern ORDEN = Pattern.compile("(?<![\\p{L}\\p{N}/.])/([\\p{L}]+)");
	private static final Pattern VALOR = Pattern.compile("\\{(\\w+)}");
	/** A partir de aquí contesta; entre las dos, pregunta si se refería a eso. */
	private static final double SEGURA = 0.60, DUDOSA = 0.42;
	private static final int PALABRAS = 5;

	record Tema(String id, String nombre, boolean cortesia, boolean suyo, List<Set<String>> ejemplos, Set<String> todo, List<String> java, List<String> bedrock) {
	}

	/** @param seguro si es la respuesta, y no solo algo parecido */
	record Hallazgo(Tema tema, double puntos, boolean seguro) {
	}

	/** Cada forma de decir algo, y lo que significa. */
	private final Map<String, String> formas = new HashMap<>();
	/** Comienzos de palabra: «alej*». */
	private final Map<String, String> comienzos = new HashMap<>();
	private final Set<String> vacias = new HashSet<>();
	/** Por sí solas no bastan para saber de qué se habla: «¿dónde está?». */
	private final Set<String> flojas = new HashSet<>();
	/** Palabras que se parecen a otras, pero no son erratas. */
	private final Set<String> corrientes = new HashSet<>();
	/** Así empieza quien le habla a ella de ella o de su vida: «¿sigues siendo…?» no pregunta por las sillas. */
	private final Pattern aElla;
	private final Set<String> conocidas = new HashSet<>();
	private final Map<String, Double> peso = new HashMap<>();
	private final double raro;
	final List<Tema> temas = new ArrayList<>();

	/** @param vale si un comando existe para los jugadores: los temas que nombran otros se quedan fuera */
	SaberIvy(Reader archivo, Map<String, String> valores, Predicate<String> vale) {
		JsonObject o = JsonParser.parseReader(archivo).getAsJsonObject();
		this.vacias.addAll(List.of(o.get("vacias").getAsString().split(" ")));
		this.flojas.addAll(List.of(o.get("flojas").getAsString().split(" ")));
		this.corrientes.addAll(List.of(o.get("corrientes").getAsString().split(" ")));
		this.aElla = Pattern.compile("(?:(?:oye|hola|ivy|ivi|y|pero|tu|q|que) )*?" + o.get("a_ella").getAsString());
		for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("vocabulario").entrySet()) {
			for (String f : e.getValue().getAsString().split(", *")) {
				if (f.endsWith("*")) {
					this.comienzos.put(normalizar(f), e.getKey());
				} else {
					this.formas.put(normalizar(f), e.getKey());
				}
			}
		}
		Map<String, Integer> veces = new HashMap<>();
		for (JsonElement x : o.getAsJsonArray("temas")) {
			JsonObject t = x.getAsJsonObject();
			List<String> java = lista(t.get("respuesta"), valores), bedrock = t.has("bedrock") ? lista(t.get("bedrock"), valores) : java;
			if (!nombra(java, vale) || !nombra(bedrock, vale) || t.has("junto_a") && !vale.test(t.get("junto_a").getAsString().substring(1))) {
				continue;
			}
			List<Set<String>> ejemplos = new ArrayList<>();
			Set<String> todo = new HashSet<>();
			for (JsonElement p : t.getAsJsonArray("preguntas")) {
				Set<String> s = this.entender(p.getAsString(), false);
				ejemplos.add(s);
				todo.addAll(s);
			}
			todo.forEach(c -> veces.merge(c, 1, Integer::sum));
			this.temas.add(new Tema(t.get("id").getAsString(), t.get("tema").getAsString(), t.has("cortesia"), t.has("suyo") || t.has("cortesia"), ejemplos, todo, java, bedrock));
		}
		veces.forEach((c, n) -> this.peso.put(c, Math.log(1 + (double) this.temas.size() / n)));
		this.raro = Math.log(1 + this.temas.size() / 6.0);
	}

	private static List<String> lista(JsonElement e, Map<String, String> valores) {
		JsonArray a = new JsonArray();
		if (e.isJsonArray()) {
			a = e.getAsJsonArray();
		} else {
			a.add(e);
		}
		List<String> l = new ArrayList<>();
		a.forEach(x -> l.add(VALOR.matcher(x.getAsString()).replaceAll(m -> Matcher.quoteReplacement(valores.getOrDefault(m.group(1), m.group())))));
		return List.copyOf(l);
	}

	private static boolean nombra(List<String> frases, Predicate<String> vale) {
		return frases.stream().allMatch(f -> ORDEN.matcher(f).results().allMatch(m -> vale.test(m.group(1))));
	}

	static String normalizar(String texto) {
		return Normalizer.normalize(texto.toLowerCase(Locale.ROOT), Normalizer.Form.NFD).replaceAll("\\p{M}+", "").replaceAll("[^a-z0-9]+", " ").trim();
	}

	/** De qué habla una frase, sin el orden ni las palabras que no dicen nada. Lo que no conoce sale con «?» delante. */
	Set<String> entender(String texto, boolean pregunta) {
		String[] p = normalizar(texto).split(" ");
		Set<String> s = new LinkedHashSet<>();
		int i = 0;
		buscar:
		while (i < p.length) {
			for (int n = Math.min(PALABRAS, p.length - i); n > 1; n--) {
				String que = this.formas.get(String.join(" ", List.of(p).subList(i, i + n)));
				if (que != null) {
					s.add(que);
					i += n;
					continue buscar;
				}
			}
			String que = this.palabra(p[i++], pregunta);
			if (que != null) {
				s.add(que);
			}
		}
		return s;
	}

	private String palabra(String p, boolean pregunta) {
		if (p.isEmpty()) {
			return null;
		}
		String que = this.formas.get(p);
		if (que == null && this.vacias.contains(p)) {
			return null;
		}
		que = this.exacta(p);
		if (que != null) {
			return que;
		}
		String raiz = raiz(p);
		if (!pregunta) {
			this.conocidas.add(raiz);
			return raiz;
		}
		if (this.conocidas.contains(raiz)) {
			return raiz;
		}
		que = this.corrientes.contains(p) ? null : this.conErrata(p, raiz);
		return que != null ? que : "?" + raiz;
	}

	private String exacta(String p) {
		String que = this.formas.get(p);
		for (int n = p.length(); que == null && n > 2; n--) {
			que = this.comienzos.get(p.substring(0, n));
		}
		return que;
	}

	/** «camra», «parsela» o «poper». @return lo que quería decir, o null */
	private String conErrata(String p, String raiz) {
		if (p.length() < 4 || p.chars().anyMatch(Character::isDigit)) {
			return null;
		}
		int menos = p.length() < 9 ? 2 : 3;
		String mejor = null;
		int largoMejor = 0;
		for (Map.Entry<String, String> f : this.formas.entrySet()) {
			if (f.getKey().length() > 3) {
				// Si empatan, la más larga: es más fácil comerse una letra que ponerla de más.
				int n = distancia(p, f.getKey(), menos + (mejor == null ? 0 : 1));
				if (n < menos || n == menos && mejor != null && (f.getKey().length() > largoMejor || f.getKey().length() == largoMejor && f.getValue().compareTo(mejor) < 0)) {
					menos = n;
					mejor = f.getValue();
					largoMejor = f.getKey().length();
				}
			}
		}
		for (Map.Entry<String, String> f : this.comienzos.entrySet()) {
			String c = f.getKey();
			for (int largo = c.length() - 1; c.length() > 3 && p.length() >= c.length() - 1 && largo <= c.length() + 1 && largo <= p.length(); largo++) {
				int n = distancia(p.substring(0, largo), c, Math.min(menos, c.length() < 8 ? 2 : 3));
				if (n < menos && n < (c.length() < 8 ? 2 : 3)) {
					menos = n;
					mejor = f.getValue();
				}
			}
		}
		for (String c : this.conocidas) {
			if (c.length() > 3) {
				int n = distancia(raiz, c, menos);
				if (n < menos) {
					menos = n;
					mejor = c;
				}
			}
		}
		return mejor;
	}

	/** Casi nadie se equivoca en la primera letra, salvo por cómo suena: «kasa», «bolar» o «zilla». */
	private static char inicial(String p) {
		char c = p.charAt(p.charAt(0) == 'h' && p.length() > 1 ? 1 : 0);
		return switch (c) {
			case 'k', 'q' -> 'c';
			case 'v' -> 'b';
			case 'z' -> 's';
			case 'y' -> 'l';
			default -> c;
		};
	}

	/** Letras de diferencia, y dos cambiadas de orden cuentan como una. Deja de contar en {@code tope}. */
	private static int distancia(String a, String b, int tope) {
		if (Math.abs(a.length() - b.length()) >= tope || inicial(a) != inicial(b)) {
			return tope;
		}
		int[][] d = new int[a.length() + 1][b.length() + 1];
		for (int i = 0; i <= a.length(); i++) {
			for (int k = 0; k <= b.length(); k++) {
				if (i == 0 || k == 0) {
					d[i][k] = i + k;
					continue;
				}
				d[i][k] = Math.min(Math.min(d[i - 1][k], d[i][k - 1]) + 1, d[i - 1][k - 1] + (a.charAt(i - 1) == b.charAt(k - 1) ? 0 : 1));
				if (i > 1 && k > 1 && a.charAt(i - 1) == b.charAt(k - 2) && a.charAt(i - 2) == b.charAt(k - 1)) {
					d[i][k] = Math.min(d[i][k], d[i - 2][k - 2] + 1);
				}
			}
		}
		return d[a.length()][b.length()];
	}

	/** Sin plural ni la vocal del final: «parcelas» y «parcela» son lo mismo. */
	private static String raiz(String p) {
		if (p.length() > 4 && p.endsWith("es")) {
			p = p.substring(0, p.length() - 2);
		} else if (p.length() > 3 && p.endsWith("s")) {
			p = p.substring(0, p.length() - 1);
		}
		return p.length() > 3 && "aeo".indexOf(p.charAt(p.length() - 1)) >= 0 ? p.substring(0, p.length() - 1) : p;
	}

	private double suma(Set<String> s) {
		return s.stream().mapToDouble(c -> this.peso.getOrDefault(c, this.raro)).sum();
	}

	/** Los temas más parecidos a la pregunta, del mejor al peor. Los saludos, solo si no hay nada más. */
	List<Hallazgo> buscar(String pregunta, int cuantos) {
		Set<String> q = this.entender(pregunta, true);
		double total = this.suma(q);
		if (q.stream().allMatch(c -> c.startsWith("?") || this.flojas.contains(c))) {
			return List.of();
		}
		List<Hallazgo> l = new ArrayList<>();
		boolean aElla = this.aElla.matcher(normalizar(pregunta)).matches();
		for (Tema t : this.temas) {
			if (aElla && !t.suyo) {
				continue;
			}
			double suyo = q.stream().filter(t.todo::contains).mapToDouble(c -> this.peso.getOrDefault(c, 0.0)).sum();
			double mejor = 0;
			for (Set<String> e : t.ejemplos) {
				double comun = 0;
				for (String c : e) {
					if (q.contains(c)) {
						comun += this.peso.get(c);
					}
				}
				double n = this.suma(e);
				if (n > 0) {
					mejor = Math.max(mejor, 0.5 * comun / n + 0.35 * comun / total + 0.15 * suyo / total);
				}
			}
			if (mejor >= DUDOSA) {
				l.add(new Hallazgo(t, mejor, mejor >= SEGURA));
			}
		}
		l.sort(Comparator.comparing((Hallazgo h) -> h.tema.cortesia).thenComparing(h -> !h.seguro).thenComparing(h -> -h.puntos));
		if (!l.isEmpty() && !l.getFirst().tema.cortesia && !l.getFirst().seguro) {
			// Mejor un «gracias» claro que una duda.
			l.stream().filter(h -> h.tema.cortesia && h.seguro).findFirst().ifPresent(h -> {
				l.remove(h);
				l.addFirst(h);
			});
		}
		return l.size() > cuantos ? l.subList(0, cuantos) : l;
	}

	/** Si la propia pregunta dice con qué juega, manda eso. */
	boolean enBedrock(String pregunta, boolean suyo) {
		Set<String> q = this.entender(pregunta, true);
		return q.contains("bedrock") != q.contains("java") ? q.contains("bedrock") : suyo;
	}
}
