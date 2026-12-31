package gg.calvos.craft.juego;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import gg.calvos.craft.ciudad.Boceto;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/** Las monedas de un jugador en los cofres dibujados: cifras de oro junto a un montón que crece con ellas (herramientas/generar_monedas.py). */
final class Monedero {
	private static final JsonObject DATOS = Boceto.json("monedas_oro.json");
	/** Desde cuántas toca cada montón; los mismos que en cliente/Monedas.java. */
	private static final int[] MONTONES = {200, 1000, 5000, 20_000};
	/** Dónde acaba el número en la cabecera, lo que se montan sus contornos y lo que tapa del montón. */
	private static final int DERECHA = 172, JUNTAS = 1, TAPA = 3, HUECO = 2;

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
		return DATOS.getAsJsonObject(t.length() < 5 ? "cifras" : "cifras_chicas");
	}

	static int ancho(int monedas) {
		String t = texto(monedas);
		JsonObject cifras = cifras(t);
		return DATOS.get("monton").getAsInt() - TAPA + JUNTAS + t.chars().map(c -> c == ' ' ? HUECO : cifras.getAsJsonArray(Character.toString(c)).get(1).getAsInt() - JUNTAS).sum();
	}

	/** @param cursor dónde está, y donde lo deja */
	static MutableComponent en(int derecha, int cursor, int monedas) {
		String t = texto(monedas);
		JsonObject cifras = cifras(t);
		int nivel = 0, x = derecha - ancho(monedas), monton = DATOS.get("monton").getAsInt();
		while (nivel < MONTONES.length && monedas >= MONTONES[nivel]) {
			nivel++;
		}
		StringBuilder s = new StringBuilder(Lamina.mover(x - cursor)).append(DATOS.getAsJsonArray("montones").get(nivel).getAsString()).append(Lamina.mover(-1 - TAPA));
		x += monton - TAPA;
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
