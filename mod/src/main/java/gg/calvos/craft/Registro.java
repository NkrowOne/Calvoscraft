package gg.calvos.craft;

import java.util.Set;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.LoggerContext;
import org.apache.logging.log4j.core.filter.AbstractFilter;

/**
 * Quita del registro los avisos que no señalan ningún fallo, para que los de verdad se vean.
 * Cada uno va con su texto exacto: si el mismo mod avisa de otra cosa, sale.
 */
final class Registro extends AbstractFilter {
	private static final Set<String> SOBRAN = Set.of(
		// Quien entra sin el modpack o desde Bedrock no lleva el mod de los gestos.
		"Client doesn't support emotes, ignoring!",
		// Una coma de más en la traducción al ruso de Brewery.
		"Failed to parse merged object 'assets/brewery/lang/ru_ru.json'!",
		// Esos dos archivos los lee Cristel Lib por su cuenta, y bien.
		"Invalid path in mod resource-pack t_and_t: cristellib:structure_config/t_and_t_P.json, ignoring",
		"Invalid path in mod resource-pack t_and_t: cristellib:structure_config/t_and_t_ED.json, ignoring"
	);

	private Registro() {
	}

	static void limpiar() {
		if (LogManager.getContext(false) instanceof LoggerContext contexto) {
			Registro filtro = new Registro();
			filtro.start();
			contexto.getConfiguration().getRootLogger().addFilter(filtro);
		}
	}

	@Override
	public Result filter(LogEvent e) {
		String texto = e.getMessage().getFormattedMessage();
		return SOBRAN.contains(texto) || sinCuentaOficial(texto, e.getThrown()) ? Result.DENY : Result.NEUTRAL;
	}

	/** El nombre no existe en Mojang: lo normal en Bedrock y en las cuentas de CalvosCraft. Si Mojang no contesta o rechaza la consulta, sí se avisa. */
	private static boolean sinCuentaOficial(String texto, Throwable causa) {
		return texto.startsWith("Failed to fetch skin 'mojang:") && causa instanceof IllegalStateException && "not found".equals(causa.getMessage());
	}
}
