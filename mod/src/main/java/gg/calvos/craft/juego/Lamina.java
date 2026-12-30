package gg.calvos.craft.juego;

import com.google.gson.JsonObject;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.Boceto;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;

/** El dibujo que tapa un cofre: va en el título, con letras propias colocadas a mano (herramientas/generar_menu_*.py). */
final class Lamina {
	private static final int BORDE_TITULO = 8;
	/** En cuántas partes de píxel mide el juego las letras propias. */
	private static final int FINO = 6;
	final JsonObject datos;
	private final String fuente;

	Lamina(String archivo, String fuente) {
		this.datos = Boceto.json(archivo);
		this.fuente = fuente;
	}

	private static FontDescription letra(String nombre) {
		return new FontDescription.Resource(Identifier.fromNamespaceAndPath(CalvosCraft.ID, nombre));
	}

	MutableComponent pieza(String texto) {
		return this.pieza(texto, 0xFFFFFF);
	}

	/** Un dibujo en gris, teñido de ese color. */
	MutableComponent pieza(String texto, int color) {
		return Component.literal(texto).withStyle(s -> s.withFont(letra(this.fuente)).withColor(color));
	}

	/** Un dibujo suelto de ese ancho, en ese sitio, y vuelve al principio del título. */
	MutableComponent en(String dibujo, int x, int ancho, int color) {
		return this.pieza(mover(x - BORDE_TITULO) + dibujo + mover(BORDE_TITULO - x - ancho - 1), color);
	}

	/** Reparte una frase en líneas de ese ancho como mucho. */
	List<String> partir(String frase, double alto, double ancho) {
		List<String> lineas = new ArrayList<>();
		String linea = "";
		for (String palabra : frase.split(" ")) {
			String larga = linea.isEmpty() ? palabra : linea + " " + palabra;
			if (!linea.isEmpty() && this.ancho(larga + " ", alto) > ancho) {
				lineas.add(linea);
				larga = palabra;
			}
			linea = larga;
		}
		lineas.add(linea);
		return lineas;
	}

	/** Espacio en blanco de n píxeles, también hacia atrás. */
	static String mover(int n) {
		StringBuilder s = new StringBuilder();
		for (int i = 0; i < 9; i++) {
			if ((Math.abs(n) >> i & 1) == 1) {
				s.append((char) ((n >= 0 ? 0xE100 : 0xE110) + i));
			}
		}
		return s.toString();
	}

	double ancho(String texto, double alto) {
		if (this.datos.has("medidas")) {
			JsonObject letras = this.datos.getAsJsonObject("medidas").getAsJsonObject(Double.toString(alto));
			return texto.chars().mapToObj(Character::toString).mapToInt(c -> letras.has(c) ? letras.get(c).getAsInt() : (int) (3 * alto)).sum() / (double) FINO;
		}
		JsonObject anchos = this.datos.getAsJsonObject("anchos");
		return texto.chars().mapToObj(Character::toString).mapToDouble(c -> anchos.has(c) ? anchos.get(c).getAsInt() : 500).sum() * alto / 1000;
	}

	/** Escribe a partir de x y vuelve al principio del título. */
	MutableComponent escribir(String letra, double alto, double x, String texto, int color) {
		int ida = (int) Math.round(x) - BORDE_TITULO;
		double ancho = this.ancho(texto, alto);
		String vuelta = mover(-ida - (int) Math.round(ancho));
		if (this.datos.has("medidas")) {
			// Exacto, con espacios de un sexto de píxel: si no, el error de cada texto se suma al siguiente.
			int resto = (int) Math.round((Math.ceil(ancho) - ancho) * FINO);
			vuelta = mover(-ida - (int) Math.ceil(ancho)) + (resto > 0 ? Character.toString(0xE120 + resto) : "");
		}
		return Component.literal(mover(ida) + texto + vuelta).withStyle(s -> s.withFont(letra(letra)).withColor(color));
	}

	/** Las monedas que lleva, en el monedero de la cabecera. Con cinco cifras o más, en pequeño: si no, tapan la moneda. */
	MutableComponent saldo(String letra, double x, int monedas) {
		String t = monedas > 999_999 ? monedas / 1_000_000 + " M" : String.valueOf(monedas);
		return t.length() < 5 ? this.centrar(letra, 8, x, t, MenuMisiones.ORO) : this.centrar(letra + "_chicas", 6.2, x + 1, t, MenuMisiones.ORO);
	}

	MutableComponent centrar(String letra, double alto, double x, String texto, int color) {
		return this.escribir(letra, alto, x - this.ancho(texto, alto) / 2, texto, color);
	}
}
