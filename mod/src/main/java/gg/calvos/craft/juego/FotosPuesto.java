package gg.calvos.craft.juego;

import java.util.List;
import net.minecraft.network.chat.MutableComponent;

/** Las fotos que ocupan los huecos vacíos de las tiendas, fundidas por la izquierda. Las dibuja herramientas/generar_fotos_puestos.py. */
final class FotosPuesto {
	private static final Lamina LAMINA = new Lamina("menu_fotopuesto.json", "fotopuesto");
	/** Con menos huecos seguidos que estos no hay foto: estorbaría. */
	private static final int HUECOS = 3;
	private static final int CLARO = 0xF4F7FF, SUAVE = 0xB9CBE6;

	private FotosPuesto() {
	}

	/** Al final de un estante, por detrás de sus precios. @param cosas las que lleva, sin contar su rótulo */
	static void estante(MutableComponent t, String cual, int fila, int cosas) {
		if (8 - cosas >= HUECOS) {
			t.append(LAMINA.en(LAMINA.datos.getAsJsonObject("estantes").getAsJsonObject(cual).get(String.valueOf(fila)).getAsString(), 79, 92, 0xFFFFFF));
		}
	}

	/** En la segunda fila del escaparate; los puestos sin foto no llevan nada. @param cosas las que hay entre las dos filas */
	static void tira(MutableComponent t, String puesto, int cosas) {
		if (18 - cosas >= 6 && LAMINA.datos.getAsJsonObject("tiras").has(puesto)) {
			boolean entera = cosas <= 9;
			int ancho = entera ? 166 : 112;
			t.append(LAMINA.en(LAMINA.datos.getAsJsonObject("tiras").getAsJsonArray(puesto).get(entera ? 1 : 0).getAsString(), 171 - ancho, ancho, 0xFFFFFF));
		}
	}

	/** En los dos estantes de abajo del mercado, si ningún jugador vende nada. */
	static void sinVentas(MutableComponent t, String nota) {
		t.append(LAMINA.en(LAMINA.datos.get("carta").getAsString(), 5, 166, 0xFFFFFF)).append(LAMINA.en(LAMINA.datos.get("sin_ventas").getAsString(), 51, 120, 0xFFFFFF))
			.append(LAMINA.escribir("fotopuesto_titulo", 8, 13, "Estantes libres", CLARO));
		List<String> l = LAMINA.partir(nota, 6.4, 74);
		for (int k = 0; k < Math.min(3, l.size()); k++) {
			t.append(LAMINA.escribir("fotopuesto_linea" + k, 6.4, 13, l.get(k), SUAVE));
		}
	}
}
