package gg.calvos.craft.cliente;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * El dibujo de cada pieza de «Mi colección» (herramientas/generar_menu_coleccion.py). Los títulos tienen el suyo suelto; los demás están en las láminas que usa también el menú del cofre,
 * de ocho en ocho y en el orden de las letras con las que los escribe ese menú.
 */
final class DibujoDePieza {
	private static final int POR_FILA = 8;
	private static final JsonObject DATOS = leer("/calvoscraft/menu_coleccion.json");
	/** La de las piezas solas, y la de la ficha, donde las entradas se ven mejor. */
	private static final Lamina SOLAS = new Lamina("coleccion_mediano", "medianos", 128, 96), FICHAS = new Lamina("coleccion_vista", "vistas", 200, 172);
	/** La entrada de serie no está en el menú del cofre. */
	private static final String SUELTA = "arco";

	private DibujoDePieza() {
	}

	/** Tan grande como quepa ahí, centrado. @param clave la de la pieza, con puntos o con barras. @param entrada si es la de una parcela, que se ve mejor en su ficha */
	static void pintar(Pintor p, String clave, boolean entrada, float cx, float cy, float w, float h, int color) {
		String c = clave.replace('.', '/');
		if (c.startsWith("titulo/")) {
			int lado = Math.round(Math.min(w, h));
			p.imagenDe("emblema/" + c.substring("titulo/".length()), cx - lado / 2F, cy - lado / 2F, lado, color);
			return;
		}
		Lamina l = entrada ? FICHAS : SOLAS;
		float k = Math.min(w / l.ancho, h / l.alto);
		int a = Math.round(l.ancho * k), b = Math.round(l.alto * k);
		if (c.equals(SUELTA)) {
			p.imagenDe("coleccion/" + c, cx - a / 2F, cy - b / 2F, a, b, color);
		} else if (l.sitio.containsKey(c)) {
			int n = l.sitio.get(c), columna = n % POR_FILA, fila = n / POR_FILA;
			// Medio punto por dentro: el borde se mezclaría con el dibujo de al lado.
			float du = .5F / (POR_FILA * l.ancho), dv = .5F / (l.filas * l.alto);
			p.trozo(l.archivo, cx - a / 2F, cy - b / 2F, a, b, (float) columna / POR_FILA + du, (float) fila / l.filas + dv, (columna + 1F) / POR_FILA - du, (fila + 1F) / l.filas - dv, color);
		}
	}

	private static JsonObject leer(String archivo) {
		try (Reader r = new InputStreamReader(DibujoDePieza.class.getResourceAsStream(archivo), StandardCharsets.UTF_8)) {
			return JsonParser.parseReader(r).getAsJsonObject();
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private static final class Lamina {
		private final String archivo;
		private final int ancho, alto, filas;
		private final Map<String, Integer> sitio = new HashMap<>();

		Lamina(String archivo, String cuales, int ancho, int alto) {
			this.archivo = archivo;
			this.ancho = ancho;
			this.alto = alto;
			JsonObject datos = DATOS.getAsJsonObject(cuales);
			datos.entrySet().stream().filter(e -> !e.getKey().startsWith("titulo/")).forEach(e -> this.sitio.put(e.getKey(), (int) letra(e.getValue())));
			int primera = this.sitio.values().stream().mapToInt(n -> n).min().orElse(0), ultima = this.sitio.values().stream().mapToInt(n -> n).max().orElse(0);
			this.sitio.replaceAll((c, n) -> n - primera);
			this.filas = (ultima - primera) / POR_FILA + 1;
		}

		private static char letra(JsonElement e) {
			return (e.isJsonArray() ? e.getAsJsonArray().get(0) : e).getAsString().charAt(0);
		}
	}
}
