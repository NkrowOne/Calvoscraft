package gg.calvos.craft.juego;

import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/**
 * Lo que comparten todos los menús dibujados para que midan lo mismo: los botones del pie, el rótulo que separa la lista de la ficha y la tarjeta de la ficha.
 * Las medidas y el dibujo salen de herramientas/generar_pie.py.
 */
final class Pie {
	private static final Lamina LAMINA = new Lamina("menu_pie.json", "pie");
	private static final int CLARO = 0xFFFFFF, SUAVE = 0xA5B4D4, TINTA = 0x3E2608;
	/** Dónde empieza cada botón y cuánto mide: a la izquierda, a la derecha, solo o en tercios. */
	static final double IZQUIERDA = 5, DERECHA = 61.5, ULTIMO = 118, CORTO = 53, LARGO = 109.5, SOLO = 166, ALTO = 14.6;
	/** Lo que dice cada color: el principal, el que entrega o confirma, el que no hace nada, el que quita algo y el que hace otra cosa. */
	static final String ACEPTAR = "aceptar", ENTREGAR = "entregar", DEJAR = "dejar", SEGURO = "seguro", OTRO = "otro";

	private Pie() {
	}

	/** @param entero si el pie va abajo del todo (Botonera.entero) */
	static MutableComponent volver(boolean entero) {
		return volver(entero, "Volver");
	}

	static MutableComponent volver(boolean entero, String texto) {
		int n = entero ? 1 : 0;
		return Component.empty().append(LAMINA.en(LAMINA.datos.getAsJsonArray("volver").get(n).getAsString(), 5, 54, CLARO)).append(LAMINA.centrar("pie_boton" + n, 8, 34.5, texto, CLARO));
	}

	/** En el sitio de «Volver», cuando no se vuelve a ningún menú. */
	static MutableComponent cerrar(boolean entero) {
		int n = entero ? 1 : 0;
		return Component.empty().append(LAMINA.en(LAMINA.datos.getAsJsonArray("botones").get(n).getAsJsonObject().getAsJsonObject(DEJAR).get("53").getAsString(), 5, 54, CLARO)).append(LAMINA.centrar("pie_boton" + n, 8, 31.5, "Cerrar", CLARO));
	}

	/** El principal, a la derecha de «Volver». */
	static MutableComponent principal(boolean entero, String color, String texto) {
		return boton(entero, color, 61.5, 110, texto);
	}

	/** Uno solo, de lado a lado. */
	static MutableComponent solo(boolean entero, String color, String texto) {
		return boton(entero, color, IZQUIERDA, 166, texto);
	}

	/** Uno de los tres. @param cual de 0 a 2 */
	static MutableComponent tercio(boolean entero, int cual, String color, String texto) {
		return boton(entero, color, 5 + 56.5 * cual, 53, texto);
	}

	/** @param x el principal empieza en 61,5: se coloca en 61 y el medio píxel ya va en su dibujo */
	private static MutableComponent boton(boolean entero, String color, double x, int ancho, String texto) {
		int n = entero ? 1 : 0;
		String letra = "pie_menudo";
		double alto = 5.6;
		for (Object[] q : List.of(new Object[] {"pie_boton", 8.0}, new Object[] {"pie_chico", 6.4})) {
			if (LAMINA.ancho(texto, (double) q[1]) <= ancho - 8) {
				letra = (String) q[0];
				alto = (double) q[1];
				break;
			}
		}
		return Component.empty().append(LAMINA.en(LAMINA.datos.getAsJsonArray("botones").get(n).getAsJsonObject().getAsJsonObject(color.equals(OTRO) ? DEJAR : color).get(String.valueOf(ancho)).getAsString(), (int) x, ancho + 1, CLARO))
			.append(LAMINA.centrar(letra + n, alto, x + ancho / 2.0, texto, color.equals(DEJAR) ? SUAVE : color.equals(SEGURO) || color.equals(OTRO) ? CLARO : TINTA));
	}

	/** La tarjeta de lo elegido, en las tres filas de abajo. */
	static MutableComponent ficha() {
		return LAMINA.pieza(LAMINA.datos.get("ficha").getAsString());
	}

	/** Lo que se lee entre la lista y la ficha. @param detalle a la derecha, o vacío */
	static MutableComponent rotulo(String texto, String detalle) {
		MutableComponent t = LAMINA.escribir("pie_rotulo", 6.6, 8, texto, CLARO);
		return detalle.isEmpty() ? t : Component.empty().append(t).append(LAMINA.escribir("pie_rotulo", 6.6, 168 - LAMINA.ancho(detalle, 6.6), detalle, 0xFFD66E));
	}
}
