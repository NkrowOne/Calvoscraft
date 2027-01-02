package gg.calvos.craft.red;

/** Los textos que Geyser pasa a Bedrock y allí se leen de otra manera. Los llaman BedrockMuerteMixin, BedrockBarraMixin y BedrockDespedidaMixin. */
public final class TextosGeyser {
	/** Lo que cabe en un renglón encima de la barra de objetos, en puntos de la letra de Bedrock. Con más, el juego deja suelta la última palabra. */
	private static final int RENGLON = 188;

	private TextosGeyser() {
	}

	public static String sinColores(String texto) {
		return texto == null ? null : texto.replaceAll("§.", "");
	}

	/** La causa, en la pantalla de muerte: sin el dibujo ni los colores que lleva en el chat. */
	public static String causa(String texto) {
		return sinColores(texto).replaceFirst("^[^\\p{L}\\p{N}_.]+", "");
	}

	/** Un aviso de encima de la barra de objetos que no cabe en un renglón, en dos: se parte por su punto medio o su punto y, si no tiene, por el espacio de la mitad. */
	public static String barra(String texto) {
		int largo = mide(texto);
		if (texto == null || largo <= RENGLON || largo > 2 * RENGLON || texto.indexOf('\n') >= 0) {
			return texto;
		}
		int medio = sinColores(texto).indexOf(" · ");
		int corte = medio < 0 ? -1 : texto.indexOf("· ");
		if (corte > 0 && mide(texto.substring(0, corte)) <= RENGLON && mide(texto.substring(corte + 2)) <= RENGLON) {
			return texto.substring(0, corte).replaceFirst("(?: |§.)+$", "") + "\n" + texto.substring(corte + 2);
		}
		int mejor = -1, diferencia = Integer.MAX_VALUE;
		for (int i = texto.indexOf(' '); i > 0; i = texto.indexOf(' ', i + 1)) {
			int antes = mide(texto.substring(0, i)), despues = largo - antes;
			// Tras un punto o una coma se lee mejor, aunque un renglón quede algo más corto.
			int d = Math.abs(antes - despues) - (".,:".indexOf(texto.charAt(i - 1)) >= 0 ? 90 : 0);
			if (Math.max(antes, despues) <= RENGLON && d < diferencia) {
				diferencia = d;
				mejor = i;
			}
		}
		return mejor < 0 ? texto : texto.substring(0, mejor) + "\n" + colores(texto.substring(0, mejor)) + texto.substring(mejor + 1);
	}

	/** El color que llevaba lo de antes: en Bedrock no pasa de un renglón al siguiente. */
	private static String colores(String antes) {
		int i = antes.lastIndexOf('§');
		return i < 0 || i + 1 >= antes.length() ? "" : antes.substring(i, i + 2);
	}

	private static int mide(String texto) {
		int n = 0;
		for (int i = 0; texto != null && i < texto.length(); i++) {
			char c = texto.charAt(i);
			if (c == '§') {
				i++;
			} else {
				n += "i.,:;'!¡|·".indexOf(c) >= 0 ? 2 : "lí`".indexOf(c) >= 0 ? 3 : " tI[]()".indexOf(c) >= 0 ? 4 : "fk<>".indexOf(c) >= 0 ? 5 : c >= 0xE000 && c < 0xF900 ? 10 : 6;
			}
		}
		return n;
	}
}
