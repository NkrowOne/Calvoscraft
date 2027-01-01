package gg.calvos.craft.juego;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

/** Hace a Ivy las preguntas de preguntas.tsv y las de ejemplo de cada tema. Con argumentos detrás de la carpeta, enseña qué contestaría a cada uno. */
public final class PruebaIvy {
	public static void main(String[] a) throws Exception {
		Path repo = Path.of(a[0]), codigo = repo.resolve("mod/src/main/java/gg/calvos/craft/juego");
		String ordenes = Files.readString(codigo.resolve("Ordenes.java"));
		Set<String> visibles = new TreeSet<>();
		String lista = ordenes.substring(ordenes.indexOf("for (String nombre : new String[] {"), ordenes.indexOf("costumbre(\"ciudad\""));
		Pattern.compile("\"([^\"]+)\"").matcher(lista.replaceAll("Set\\.of\\([^)]*\\)", "")).results().forEach(m -> visibles.add(SaberIvy.normalizar(m.group(1))));
		// Cada fiesta del año tiene el suyo.
		com.google.gson.JsonParser.parseString(Files.readString(repo.resolve("mod/src/main/resources/calvoscraft/fiestas.json"))).getAsJsonObject().getAsJsonArray("fiestas")
			.forEach(f -> visibles.add(SaberIvy.normalizar(f.getAsJsonObject().get("clave").getAsString())));
		Map<String, String> valores = new HashMap<>();
		for (String v : List.of("encargo", "tirada", "dias", "horas", "mediana", "grande")) {
			valores.put(v, "1");
		}
		Set<String> faltan = new TreeSet<>();
		SaberIvy saber;
		try (var r = Files.newBufferedReader(repo.resolve("mod/src/main/resources/calvoscraft/saber_ivy.json"))) {
			saber = new SaberIvy(r, valores, o -> {
				if (!visibles.contains(SaberIvy.normalizar(o))) {
					faltan.add(o);
				}
				return true;
			});
		}
		if (a.length > 1) {
			for (int i = 1; i < a.length; i++) {
				System.out.println(a[i] + "  " + saber.entender(a[i], true));
				saber.buscar(a[i], 4).forEach(h -> System.out.printf("  %.2f %s %s%n", h.puntos(), h.tema().id(), h.seguro() ? h.tema().java().getFirst() : "(dudosa)"));
			}
			return;
		}
		int total = 0, mal = 0;
		for (String l : Files.readAllLines(repo.resolve("herramientas/pruebas/ivy/preguntas.tsv"))) {
			if (!l.isBlank() && !l.startsWith("#")) {
				String[] p = l.split("\t");
				total++;
				mal += probar(saber, p[1], Set.of(p[0].split("\\|")));
			}
		}
		var json = com.google.gson.JsonParser.parseString(Files.readString(repo.resolve("mod/src/main/resources/calvoscraft/saber_ivy.json"))).getAsJsonObject();
		for (var t : json.getAsJsonArray("temas")) {
			for (var p : t.getAsJsonObject().getAsJsonArray("preguntas")) {
				total++;
				mal += probar(saber, p.getAsString(), Set.of(t.getAsJsonObject().get("id").getAsString()));
			}
		}
		for (SaberIvy.Tema t : saber.temas) {
			for (List<String> l : List.of(t.java(), t.bedrock())) {
				for (String f : l) {
					if (f.length() > 240 || f.replace("{nombre}", "").contains("{")) {
						System.out.println("MAL " + t.id() + ": demasiado larga o con un valor sin poner: " + f);
						mal++;
					}
				}
			}
		}
		System.out.println("Comandos que nombra y los jugadores aún no tienen: " + faltan);
		System.out.println(total - mal + " de " + total + " bien");
		System.exit(mal == 0 ? 0 : 1);
	}

	/** «-» es que no debe contestar con seguridad. */
	private static int probar(SaberIvy saber, String pregunta, Set<String> espera) {
		var l = saber.buscar(pregunta, 3);
		String sale = l.isEmpty() || !l.getFirst().seguro() ? "-" : l.getFirst().tema().id();
		if (espera.contains(sale)) {
			return 0;
		}
		StringBuilder s = new StringBuilder();
		l.forEach(h -> s.append(String.format(" %s %.2f", h.tema().id(), h.puntos())));
		System.out.println("MAL " + espera + " «" + pregunta + "» " + saber.entender(pregunta, true) + s);
		return 1;
	}
}
