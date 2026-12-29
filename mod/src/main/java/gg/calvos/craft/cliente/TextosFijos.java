package gg.calvos.craft.cliente;

import java.util.Map;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/**
 * Textos que algunos mods llevan escritos en inglés dentro de su código, donde los archivos de idioma no llegan.
 * El resto de las traducciones está en {@code assets/<mod>/lang/es_es.json}.
 */
public final class TextosFijos {
	private static final Map<String, String> TEXTOS = Map.ofEntries(
		// Iris
		Map.entry("Download Shaders", "Descargar sombreadores"),
		Map.entry("There was an error reading your shaderpacks directory", "No se ha podido leer la carpeta de sombreadores"),
		Map.entry("Check your logs for more information.", "Consulta el registro del juego para ver los detalles."),
		Map.entry("Please file an issue report including a log file.", "Informa del error e incluye el archivo del registro."),
		Map.entry("If you are able to identify the file causing this, please include it in your report as well.", "Si sabes qué archivo lo causa, inclúyelo también."),
		Map.entry("Note that this might be an issue with folder permissions; ensure those are correct first.", "Comprueba antes los permisos de la carpeta."),
		Map.entry("New update available!", "Hay una versión nueva"),
		Map.entry(" (outdated)", " (sin actualizar)"),
		Map.entry("Shader debug mode toggle", "Modo de depuración de los sombreadores"),
		Map.entry("Debug mode helps investigate problems and shows shader errors. Would you like to enable it?", "Ayuda a investigar problemas y muestra los errores de los sombreadores. ¿Quieres activarlo?"),
		Map.entry("Yes", "Sí"),
		Map.entry("Unknown shader toggle", "Sombreadores desconocidos"),
		Map.entry("This allows unknown shaders to load in.", "Permite cargar sombreadores desconocidos."),
		Map.entry("Enable", "Activar"),
		Map.entry("Disable", "Desactivar"),
		Map.entry(" (RGSS is not usable with shaders on.)", " (RGSS no se puede usar con los sombreadores activados.)"),
		Map.entry("This option is not relevant when a shader pack is active.", "Esta opción no tiene efecto con los sombreadores activados."),
		Map.entry("Settings", "Ajustes"),
		Map.entry("Packs", "Abre la lista de paquetes de sombreadores."),
		Map.entry("None", "Ninguna"),
		Map.entry("No cheating; wireframe only in singleplayer!", "La malla de alambre solo se puede usar en un jugador."),
		Map.entry("Failed to compile shaders", "No se han podido preparar los sombreadores"),
		Map.entry("Copy Info", "Copiar la información"),
		// Sodium
		Map.entry("Prefer Vulkan", "Preferir Vulkan"),
		Map.entry("Go back", "Volver"),
		// Mouse Tweaks
		Map.entry("Mouse Tweaks Options", "Ajustes de Mouse Tweaks"),
		Map.entry("RMB Tweak", "Repartir con clic dcho."),
		Map.entry("Wheel Tweak", "Mover con la rueda"),
		Map.entry("LMB Tweak With Item", "Clic izdo. con objeto"),
		Map.entry("LMB Tweak Without Item", "Clic izdo. sin objeto"),
		Map.entry("Wheel Tweak Search Order", "Orden al buscar con la rueda"),
		Map.entry("First to Last", "De la primera casilla a la última"),
		Map.entry("Last to First", "De la última casilla a la primera"),
		Map.entry("Scroll Direction", "Sentido de la rueda"),
		Map.entry("Down to Push, Up to Pull", "Abajo para dejar, arriba para coger"),
		Map.entry("Up to Push, Down to Pull", "Arriba para dejar, abajo para coger"),
		Map.entry("Inventory Position Aware", "Según la posición del inventario"),
		Map.entry("Inventory Position Aware, Inverted", "Según la posición, invertido"),
		Map.entry("Scroll Scaling", "Paso de la rueda"),
		Map.entry("Multiple Wheel Clicks Move Multiple Items", "Un objeto por cada paso"),
		Map.entry("Always Move One Item (macOS Compatibility)", "Siempre un objeto (para macOS)"),
		Map.entry("Debug Mode", "Modo de depuración")
	);

	private TextosFijos() {
	}

	/** Se usa con textos recién creados, que aún no tienen formato. */
	public static MutableComponent traducir(MutableComponent original) {
		String texto = TEXTOS.get(original.getString());
		return texto == null ? original : Component.literal(texto);
	}

	/** Los mapas de Xaero escriben el identificador de la dimensión, sin nombre. */
	public static String dimension(String id) {
		String fin = id.endsWith(" (auto)") ? " (auto)" : "";
		return switch (id.substring(0, id.length() - fin.length())) {
			case "overworld" -> "Mundo superior" + fin;
			case "the_nether" -> "El Nether" + fin;
			case "the_end" -> "El End" + fin;
			case "calvoscraft:limbo" -> "Entrada" + fin;
			default -> id;
		};
	}
}
