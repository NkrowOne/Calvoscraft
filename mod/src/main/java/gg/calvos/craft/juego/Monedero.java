package gg.calvos.craft.juego;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import gg.calvos.craft.ciudad.Boceto;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/** Las monedas de un jugador en los cofres dibujados: una moneda y las cifras de oro (herramientas/generar_monedas.py). */
final class Monedero {
	private static final JsonObject DATOS = Boceto.json("monedas_oro.json");
	/** Dónde acaba el número en la cabecera. */
	static final int DERECHA = 172;
	/** Lo que se montan sus contornos, lo que lo separa de la moneda y el espacio de los millares. */
	private static final int JUNTAS = 1, SEPARA = 2, HUECO = 2;

	private Monedero() {
	}

	/** En la cabecera, a la derecha. Deja el cursor donde estaba, al principio del título. */
	static MutableComponent cabecera(int monedas) {
		return en(DERECHA, 8, monedas);
	}

	private static String texto(int monedas) {
		return monedas > 999_999 ? monedas / 1_000_000 + " M" : Texto.numero(monedas);
	}

	private static JsonObject cifras(String t) {
		return DATOS.getAsJsonObject(t.length() < 4 ? "cifras" : "cifras_chicas");
	}

	/** @return su letra y lo que mide */
	private static JsonArray moneda(String t) {
		return DATOS.getAsJsonArray(t.length() < 4 ? "moneda" : "moneda_chicas");
	}

	static int ancho(int monedas) {
		String t = texto(monedas);
		JsonObject cifras = cifras(t);
		return moneda(t).get(1).getAsInt() + SEPARA + JUNTAS + t.chars().map(c -> c == ' ' ? HUECO : cifras.getAsJsonArray(Character.toString(c)).get(1).getAsInt() - JUNTAS).sum();
	}

	/** @param cursor dónde está, y donde lo deja */
	static MutableComponent en(int derecha, int cursor, int monedas) {
		String t = texto(monedas);
		JsonObject cifras = cifras(t);
		int x = derecha - ancho(monedas);
		JsonArray moneda = moneda(t);
		StringBuilder s = new StringBuilder(Lamina.mover(x - cursor)).append(moneda.get(0).getAsString()).append(Lamina.mover(SEPARA - 1));
		x += moneda.get(1).getAsInt() + SEPARA;
		for (char c : t.toCharArray()) {
			if (c == ' ') {
				s.append(Lamina.mover(HUECO));
				x += HUECO;
				continue;
			}
			JsonArray letra = cifras.getAsJsonArray(String.valueOf(c));
			s.append(letra.get(0).getAsString()).append(Lamina.mover(-1 - JUNTAS));
			x += letra.get(1).getAsInt() - JUNTAS;
		}
		return Component.literal(s + Lamina.mover(cursor - x)).withStyle(e -> e.withFont(Lamina.letra("oro")).withColor(0xFFFFFF));
	}
}
