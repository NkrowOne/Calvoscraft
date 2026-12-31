package gg.calvos.craft;

import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;

/**
 * Una cantidad de monedas se escribe «¤100» en cualquier texto del juego: sale con la moneda dibujada y el número en amarillo, sin la palabra.
 * Quien no ve los gráficos del servidor lee «100 monedas». El dibujo de cada letra lo hace herramientas/generar_precios.py.
 */
public final class Precio {
	public static final char MONEDA = '¤';
	/** La clave con la que viaja en los textos de Minecraft. */
	public static final String CLAVE = "calvoscraft.monedas";
	/** El amarillo de los números en los menús. */
	public static final int ORO = 0xFFD66E;
	/** Dónde se puede partir una línea: tras un espacio que no separe millares. */
	public static final String PALABRAS = "(?<= )(?!\\d{3}(?!\\d))";
	private static final Pattern CANTIDAD = Pattern.compile("([+-]?)¤([+-]?(?:\\d{1,3}(?: \\d{3}(?!\\d))+|\\d+))");

	private Precio() {
	}

	/** Reparte un texto: a uno, lo que va entre cantidades; al otro, cada cantidad con su signo y sin la moneda. */
	public static void repartir(String t, Consumer<String> suelto, Consumer<String> cantidad) {
		int van = 0;
		for (Matcher m = CANTIDAD.matcher(t); m.find(); van = m.end()) {
			if (m.start() > van) {
				suelto.accept(t.substring(van, m.start()));
			}
			cantidad.accept(m.group(1) + m.group(2));
		}
		if (van < t.length()) {
			suelto.accept(t.substring(van));
		}
	}

	public static boolean lleva(String t) {
		return t.indexOf(MONEDA) >= 0 && CANTIDAD.matcher(t).find();
	}

	/** El color de la cantidad en un texto de ese color: amarillo, salvo que ya diga algo (rojo si no alcanza) o vaya oscuro sobre un botón dorado. */
	public static int tono(int color) {
		int r = color >> 16 & 0xFF, g = color >> 8 & 0xFF, b = color & 0xFF, claro = Math.max(r, Math.max(g, b)), oscuro = Math.min(r, Math.min(g, b));
		return claro > 0x90 && claro - oscuro < 0x60 ? color & 0xFF000000 | ORO : color;
	}

	/** El tinte de la moneda: ninguno, o bronce si el texto va oscuro, para que no se pierda sobre un botón dorado. */
	public static int moneda(int color) {
		return Math.max(color >> 16 & 0xFF, Math.max(color >> 8 & 0xFF, color & 0xFF)) < 0x70 ? 0xB07A3C : 0xFFFFFF;
	}

	/** Lo que ocupa la moneda delante del número, con su separación, en una letra de ese cuerpo. La misma cuenta que en el generador. */
	public static int ancho(double cuerpo) {
		return (int) Math.floor(cuerpo * 1.08 + 0.5);
	}

	/** Los tramos de un texto de Minecraft, con cada cantidad entera en el suyo («¤100»). */
	public static void recorrer(FormattedText c, BiConsumer<Style, String> que) {
		boolean[] moneda = {false};
		c.visit((estilo, t) -> {
			if (t.equals(String.valueOf(MONEDA))) {
				moneda[0] = true;
			} else if (!t.isEmpty()) {
				que.accept(estilo, moneda[0] ? MONEDA + t : t);
				moneda[0] = false;
			}
			return Optional.empty();
		}, Style.EMPTY);
	}
}
