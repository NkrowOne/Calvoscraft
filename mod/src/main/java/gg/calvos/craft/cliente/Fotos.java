package gg.calvos.craft.cliente;

import gg.calvos.craft.CalvosCraft;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

/**
 * Las fotos del juego que asoman al fondo de una tarjeta, fundidas con su color (herramientas/generar_fondos.py).
 * Una tarjeta la lleva si hay una con el nombre de su figura, o con el que diga su marca «fondo».
 */
final class Fotos {
	private static final Map<String, Boolean> HAY = new HashMap<>();

	/** Las figuras que comparten foto. */
	private static final Map<String, String> IGUALES = Map.of("regalo", "ivy", "registro", "fortaleza", "parcela_mediana", "parcela", "parcela_grande", "parcela");

	private Fotos() {
	}

	static Identifier archivo(String cual) {
		return Identifier.fromNamespaceAndPath(CalvosCraft.ID, "textures/gui/foto/" + cual + ".png");
	}

	static boolean hay(String cual) {
		return HAY.computeIfAbsent(cual, c -> Minecraft.getInstance().getResourceManager().getResource(archivo(c)).isPresent());
	}

	/** @return el nombre de la suya, o null */
	private static String de(Map<String, String> marcas) {
		String cual = marcas.getOrDefault("fondo", marcas.get("figura"));
		cual = cual == null ? null : IGUALES.getOrDefault(cual, cual);
		return cual != null && hay(cual) ? cual : null;
	}

	static boolean tiene(Map<String, String> marcas) {
		return de(marcas) != null;
	}

	/** Llena el hueco entero, con el centro de la foto en medio. */
	static void entera(Pintor p, Map<String, String> marcas, float x, float y, float w, float h, float opaco) {
		String cual = de(marcas);
		if (cual != null) {
			p.foto(cual, x, y, w, h, 9, x + 9, x + w / 2, opaco);
		}
	}

	/**
	 * Empieza a verse donde acaban los textos. Se dibuja después del fondo de la tarjeta y antes que lo demás.
	 * @param desde dónde acaba el texto más largo, y hasta, dónde empieza lo que vaya a la derecha (un botón, una cifra): entre los dos queda lo que importa de la foto
	 * @return si tenía foto
	 */
	static boolean lado(Pintor p, Map<String, String> marcas, float x, float y, float w, float h, float desde, float hasta, float opaco) {
		String cual = de(marcas);
		if (cual == null) {
			return false;
		}
		float fin = x + w, libre = Math.max(30, fin - desde), mitad = h * Pintor.FOTO / 2;
		// Lo que importa, a medio camino entre el texto y lo de la derecha. La foto se ve siempre entera de alto: si no llega al borde, también se funde por ese lado.
		float centro = Math.min(Math.max((desde + hasta) / 2, fin - w * .34F), fin - 8);
		// Con poco sitio se mete menos debajo del texto, que si no cuesta leerlo.
		float mete = Math.min(26 + libre * .10F, libre * libre / 430);
		float acaba = Math.min(fin, centro + mitad), empieza = Math.max(Math.max(x + w * .16F, desde - mete), acaba - 2 * mitad);
		p.foto(cual, empieza, y, acaba - empieza, h, acaba < fin ? 0 : 9, Math.max(empieza + 40, Math.min(acaba, desde + Math.min(libre * .5F, 90))), centro, opaco);
		return true;
	}
}
