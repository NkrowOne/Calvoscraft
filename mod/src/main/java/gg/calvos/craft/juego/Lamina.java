package gg.calvos.craft.juego;

import com.google.gson.JsonObject;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.Boceto;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;

/** El dibujo que tapa un cofre: va en el título, con letras propias colocadas a mano (herramientas/generar_menu_*.py). */
final class Lamina {
	private static final int BORDE_TITULO = 8;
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
		return Component.literal(texto).withStyle(s -> s.withFont(letra(this.fuente)).withColor(0xFFFFFF));
	}

	/** Espacio en blanco de n píxeles, también hacia atrás. */
	private static String mover(int n) {
		StringBuilder s = new StringBuilder();
		for (int i = 0; i < 9; i++) {
			if ((Math.abs(n) >> i & 1) == 1) {
				s.append((char) ((n >= 0 ? 0xE100 : 0xE110) + i));
			}
		}
		return s.toString();
	}

	double ancho(String texto, double alto) {
		JsonObject anchos = this.datos.getAsJsonObject("anchos");
		return texto.chars().mapToObj(Character::toString).mapToDouble(c -> anchos.has(c) ? anchos.get(c).getAsInt() : 500).sum() * alto / 1000;
	}

	/** Escribe a partir de x y vuelve al principio del título. */
	MutableComponent escribir(String letra, double alto, double x, String texto, int color) {
		int ida = (int) Math.round(x) - BORDE_TITULO;
		int vuelta = -ida - (int) Math.round(this.ancho(texto, alto));
		return Component.literal(mover(ida) + texto + mover(vuelta)).withStyle(s -> s.withFont(letra(letra)).withColor(color));
	}

	MutableComponent centrar(String letra, double alto, double x, String texto, int color) {
		return this.escribir(letra, alto, x - this.ancho(texto, alto) / 2, texto, color);
	}
}
