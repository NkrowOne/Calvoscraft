package gg.calvos.craft;

import java.util.Map;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.ARGB;

/**
 * Las letras de los títulos más caros pasan de un color a otro. El segundo se sabe por el primero, en el servidor y en el ordenador de cada jugador:
 * así viaja como cualquier otro color, y quien no lo conozca ve solo el primero.
 */
public final class Matiz {
	private static final Map<Integer, Integer> HASTA = Map.of(0xFFE88A, 0xFFA02E, 0xFF9BE0, 0xA97BFF, 0x8CF0FF, 0x4C97FF, 0xFFD35C, 0xFF62A6);

	private Matiz() {
	}

	public static boolean tiene(int color) {
		return HASTA.containsKey(color & 0xFFFFFF);
	}

	/** El de la letra i de n. */
	public static int de(int color, int i, int n) {
		int desde = color & 0xFFFFFF;
		return ARGB.srgbLerp(n < 2 ? 0 : (float) i / (n - 1), 0xFF000000 | desde, 0xFF000000 | HASTA.getOrDefault(desde, desde));
	}

	public static MutableComponent escribir(String t, int color) {
		if (!tiene(color)) {
			return Component.literal(t).withColor(color);
		}
		MutableComponent c = Component.empty();
		for (int i = 0; i < t.length(); i++) {
			c.append(Component.literal(t.substring(i, i + 1)).withColor(de(color, i, t.length()) & 0xFFFFFF));
		}
		return c;
	}
}
