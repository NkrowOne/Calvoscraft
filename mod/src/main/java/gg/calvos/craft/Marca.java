package gg.calvos.craft;

import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/**
 * Lo que el servidor añade a los textos de una ventana para que el modpack la dibuje con su diseño: icono, tono, tabla...
 * Viaja en un hueco del estilo que Minecraft no enseña, así que sin el modpack la misma ventana se ve igual que siempre.
 */
public final class Marca {
	private static final String INICIO = "cc:";
	/** En el título de un menú: a qué altura termina el panel, y si los objetos del jugador quedan ocultos. */
	public static final String CORTE = "corte";
	public static final String SIN_INVENTARIO = "sin_inventario";

	private Marca() {
	}

	/** Pares «clave=valor» separados por punto y coma. Se suman a los que ya tenga. */
	public static MutableComponent poner(MutableComponent c, String datos) {
		String antes = c.getStyle().getInsertion();
		return c.withStyle(s -> s.withInsertion((antes != null && antes.startsWith(INICIO) ? antes + ";" : INICIO) + datos));
	}

	/** Vacío si no lleva ninguna. */
	public static Map<String, String> leer(Component c) {
		String i = c.getStyle().getInsertion();
		Map<String, String> m = new LinkedHashMap<>();
		if (i != null && i.startsWith(INICIO)) {
			for (String par : i.substring(INICIO.length()).split(";")) {
				int k = par.indexOf('=');
				m.put(k < 0 ? par : par.substring(0, k), k < 0 ? "" : par.substring(k + 1));
			}
		}
		return m;
	}
}
