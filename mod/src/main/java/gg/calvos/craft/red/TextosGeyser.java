package gg.calvos.craft.red;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Los textos que Geyser pasa a Bedrock y allí se leen de otra manera. Los llaman BedrockMuerteMixin, BedrockBarraMixin, BedrockCartelMixin y BedrockDespedidaMixin. */
public final class TextosGeyser {
	/** Lo que cabe en un renglón encima de la barra de objetos, en puntos de la letra de Bedrock. Con más, el juego deja suelta la última palabra. */
	private static final int RENGLON = 188;
	/** Lo que cabe en un renglón de los carteles de arriba sin llegar al plano pequeño, también en una pantalla estrecha, y lo más que puede medir cada uno de los dos. */
	private static final int CARTEL = 196, CARTEL_MAYOR = 250;
	/** Lo que separa el título de lo demás, con los colores que lleve alrededor: el punto medio o el guion que lo sustituye (Bedrock.tactil). */
	private static final Pattern SEPARA = Pattern.compile("(?:§.)* (?:§.)*[·-](?:§.)* ");

	private TextosGeyser() {
	}

	public static String sinColores(String texto) {
		return texto == null ? null : texto.replaceAll("§.", "");
	}

	/** La causa, en la pantalla de muerte: sin el dibujo ni los colores que lleva en el chat. */
	public static String causa(String texto) {
		return sinColores(texto).replaceFirst("^[^\\p{L}\\p{N}_.]+", "");
	}

	/** Un cartel de arriba (misión, juego, jefe) largo, en dos renglones: el título y debajo lo que hay que hacer. En uno solo se metía debajo del plano pequeño. */
	public static String cartel(String texto) {
		if (texto == null || mide(texto) <= CARTEL || texto.indexOf('\n') >= 0) {
			return texto;
		}
		Matcher m = SEPARA.matcher(texto);
		if (m.find() && mide(texto.substring(m.end())) <= CARTEL_MAYOR) {
			return texto.substring(0, m.start()) + "\n" + colores(texto.substring(0, m.end())) + texto.substring(m.end());
		}
		return partir(texto, Math.max(CARTEL_MAYOR, mide(texto) / 2 + 40));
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
		return partir(texto, RENGLON);
	}

	/** Por el espacio que deja los dos renglones más parecidos, sin que ninguno pase de eso. */
	private static String partir(String texto, int renglon) {
		int largo = mide(texto);
		int mejor = -1, diferencia = Integer.MAX_VALUE;
		for (int i = texto.indexOf(' '); i > 0; i = texto.indexOf(' ', i + 1)) {
			int antes = mide(texto.substring(0, i)), despues = largo - antes;
			// Tras un punto o una coma se lee mejor, aunque un renglón quede algo más corto.
			int d = Math.abs(antes - despues) - (".,:".indexOf(texto.charAt(i - 1)) >= 0 ? 90 : 0);
			if (Math.max(antes, despues) <= renglon && d < diferencia) {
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
