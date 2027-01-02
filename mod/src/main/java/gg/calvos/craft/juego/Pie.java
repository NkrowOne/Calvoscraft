package gg.calvos.craft.juego;

import com.google.gson.JsonElement;
import gg.calvos.craft.Precio;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.Mth;

/**
 * Lo que comparten todos los menús dibujados para que midan lo mismo: los botones del pie, el rótulo que separa la lista de la ficha y la tarjeta de la ficha.
 * Las medidas y el dibujo salen de herramientas/generar_pie.py.
 */
final class Pie {
	private static final Lamina LAMINA = new Lamina("menu_pie.json", "pie");
	private static final int CLARO = 0xFFFFFF, SUAVE = 0xA5B4D4, TINTA = 0x3E2608;
	/** Dónde empieza cada botón y cuánto mide: a la izquierda, a la derecha, solo o en tercios. */
	static final double IZQUIERDA = 5, DERECHA = 61.5, ULTIMO = 118, CORTO = 53, LARGO = 109.5, SOLO = 166, ALTO = 14.6;
	/** Lo que dice cada color: el principal, el que entrega o confirma, el que no hace nada, el que quita algo y, del color del menú, el que hace otra cosa. */
	static final String ACEPTAR = "aceptar", ENTREGAR = "entregar", DEJAR = "dejar", SEGURO = "seguro", OTRO = "otro";
	/** Lo que se pasa como tono a un botón que no se tiñe. */
	private static final int NINGUNO = MenuMisiones.AZUL;
	/** Lo más vivo que llega a ser el color de un botón que no es el principal, y su luz. */
	private static final float VIVO = .55F, LUZ = .84F;

	private Pie() {
	}

	/**
	 * El de los botones que no son el principal: el mismo del menú, con la luz que llevan en las ventanas (cliente/Tinte.java). Lo más claro es el filo; lo demás lo oscurece el dibujo.
	 * @param color el de la cabecera
	 */
	static int claro(int color) {
		float r = (color >> 16 & 0xFF) / 255F, g = (color >> 8 & 0xFF) / 255F, b = (color & 0xFF) / 255F;
		float alto = Math.max(r, Math.max(g, b)), viveza = alto == 0 ? 0 : 1 - Math.min(r, Math.min(g, b)) / alto;
		if (viveza == 0) {
			return 0xD6D6D6;
		}
		float tono = (alto == r ? (g - b) / (alto * viveza) + 6 : alto == g ? (b - r) / (alto * viveza) + 2 : (r - g) / (alto * viveza) + 4) / 6 % 1;
		return Mth.hsvToRgb(tono, Math.min(viveza, VIVO), LUZ) & 0xFFFFFF;
	}

	/** @param entero si el pie va abajo del todo (Botonera.entero) @param tono el de la cabecera del menú */
	static MutableComponent volver(boolean entero, int tono) {
		return volver(entero, "Volver", tono);
	}

	static MutableComponent volver(boolean entero, String texto, int tono) {
		int n = entero ? 1 : 0;
		return Component.empty().append(dibujo(n, OTRO, 5, 53, tono)).append(LAMINA.en(LAMINA.datos.getAsJsonArray("flecha").get(n).getAsString(), 5, 12, CLARO)).append(LAMINA.centrar("pie_boton" + n, 8, 34.5, texto, CLARO));
	}

	/** En el sitio de «Volver», cuando no se vuelve a ningún menú. */
	static MutableComponent cerrar(boolean entero, int tono) {
		return boton(entero, OTRO, IZQUIERDA, 53, "Cerrar", tono);
	}

	/** @param vuelve si se ha llegado desde otra ventana (Botonera.salir) */
	static MutableComponent salir(boolean entero, boolean vuelve, int tono) {
		return vuelve ? volver(entero, tono) : cerrar(entero, tono);
	}

	/** En el azul de la casa. */
	static MutableComponent cerrar(boolean entero) {
		return cerrar(entero, MenuMisiones.AZUL);
	}

	/** El principal, a la derecha de «Volver». */
	static MutableComponent principal(boolean entero, String color, String texto) {
		return principal(entero, color, texto, NINGUNO);
	}

	/** @param tono el de la cabecera del menú, por si es un {@link #OTRO} */
	static MutableComponent principal(boolean entero, String color, String texto, int tono) {
		return boton(entero, color, 61.5, 110, texto, tono);
	}

	/** Uno solo, de lado a lado. */
	static MutableComponent solo(boolean entero, String color, String texto) {
		return boton(entero, color, IZQUIERDA, 166, texto, NINGUNO);
	}

	/** Uno de los tres. @param cual de 0 a 2 */
	static MutableComponent tercio(boolean entero, int cual, String color, String texto) {
		return tercio(entero, cual, color, texto, NINGUNO);
	}

	/** @param tono el de la cabecera del menú, por si es un {@link #OTRO} */
	static MutableComponent tercio(boolean entero, int cual, String color, String texto, int tono) {
		return boton(entero, color, 5 + 56.5 * cual, cual == 1 ? 54 : 53, texto, tono);
	}

	private static MutableComponent dibujo(int n, String color, int x, int ancho, int tono) {
		return LAMINA.en(LAMINA.datos.getAsJsonArray("botones").get(n).getAsJsonObject().getAsJsonObject(color).get(String.valueOf(ancho)).getAsString(), x, ancho + 1, color.equals(OTRO) ? claro(tono) : CLARO);
	}

	/** @param x los que empiezan en 61,5 se colocan en 61: el medio píxel ya va en su dibujo @param ancho el de su imagen */
	private static MutableComponent boton(boolean entero, String color, double x, int ancho, String texto, int tono) {
		int n = entero ? 1 : 0;
		double alto = 5.6, real = ancho == 110 ? LARGO : ancho == 54 ? CORTO : ancho, medio = real / 2;
		int tinta = color.equals(DEJAR) ? SUAVE : color.equals(SEGURO) || color.equals(OTRO) ? CLARO : TINTA;
		MutableComponent aparte = conPrecio(entero, x, real, texto, tinta);
		if (aparte != null) {
			return Component.empty().append(dibujo(n, color, (int) x, ancho, tono)).append(aparte);
		}
		String letra = "pie_menudo";
		for (Object[] q : List.of(new Object[] {"pie_boton", 8.0}, new Object[] {"pie_chico", 6.4})) {
			if (LAMINA.ancho(texto, (double) q[1]) <= ancho - 8) {
				letra = (String) q[0];
				alto = (double) q[1];
				break;
			}
		}
		return Component.empty().append(dibujo(n, color, (int) x, ancho, tono))
			.append(LAMINA.centrar(letra + n, alto, x + medio, texto, tinta));
	}

	/**
	 * Lo que dice un botón con precio ({@link Precio#boton}): lo que hace, en el medio de lo que queda, y el precio en su hueco oscuro, a la derecha.
	 * @return null si no lleva precio o no cabe en ninguna letra
	 */
	static MutableComponent conPrecio(boolean entero, double x, double ancho, String texto, int tinta) {
		String[] partes = Precio.partes(texto);
		if (partes == null) {
			return null;
		}
		int n = entero ? 1 : 0;
		for (Object[] q : List.of(new Object[] {"pie_boton", 8.0}, new Object[] {"pie_chico", 6.4}, new Object[] {"pie_menudo", 5.6})) {
			double alto = (double) q[1], precio = LAMINA.ancho(partes[1], alto);
			int hueco = 2 * (int) Math.ceil((precio + 8) / 2);
			JsonElement dibujo = LAMINA.datos.getAsJsonArray("huecos").get(n).getAsJsonObject().get(String.valueOf(Math.max(20, hueco)));
			double libre = ancho - 2 - Math.max(20, hueco);
			if (dibujo != null && LAMINA.ancho(partes[0], alto) <= libre - 6) {
				int donde = (int) Math.round(x + libre);
				return Component.empty().append(LAMINA.en(dibujo.getAsString(), donde, Math.max(20, hueco) + 1, CLARO)).append(LAMINA.centrar(q[0].toString() + n, alto, x + libre / 2, partes[0], tinta))
					.append(LAMINA.centrar(q[0].toString() + n, alto, donde + Math.max(20, hueco) / 2D, partes[1], CLARO));
			}
		}
		return null;
	}

	/** La tarjeta de lo elegido, en las tres filas de abajo. */
	static MutableComponent ficha() {
		return LAMINA.pieza(LAMINA.datos.get("ficha").getAsString());
	}

	/** Encima de la ficha, donde va en grande el objeto de lo elegido ({@link Vitrina}), en la casilla Toldo.PEANA. */
	static MutableComponent tarima() {
		return LAMINA.pieza(LAMINA.datos.get("tarima").getAsString());
	}

	/** Lo que se lee entre la lista y la ficha. @param detalle a la derecha, o vacío */
	static MutableComponent rotulo(String texto, String detalle) {
		MutableComponent t = LAMINA.escribir("pie_rotulo", 6.6, 8, texto, CLARO);
		return detalle.isEmpty() ? t : Component.empty().append(t).append(LAMINA.escribir("pie_rotulo", 6.6, 168 - LAMINA.ancho(detalle, 6.6), detalle, 0xFFD66E));
	}
}
