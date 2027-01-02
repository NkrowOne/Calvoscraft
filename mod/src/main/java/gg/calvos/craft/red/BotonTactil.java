package gg.calvos.craft.red;

import java.util.Set;
import org.cloudburstmc.nbt.NbtMap;

/**
 * El botón «Usar» que sale en la pantalla de un móvil con Bedrock al llevar en la mano un instrumento o un juguete. Sin él solo se
 * usan manteniendo el dedo en la pantalla, y nada lo dice. Con ratón o con mando no sale. Geyser no lo sabe enviar: se añade
 * a la descripción de cada objeto, que recibe quien entra.
 */
public final class BotonTactil {
	private static final String NUESTROS = "calvoscraft:arma_";
	/** Lo que lleva detrás el nombre de un juguete que está fuera de la mano: con otro toque se recoge. */
	private static final String FUERA = "_1";
	private static final Set<String> INSTRUMENTOS = Set.of("trompeta", "castanuelas", "cencerro", "silbato", "tambor", "guitarra", "gaita", "maracas", "pandereta", "triangulo",
		"acordeon", "violin", "saxofon", "keytar", "piano", "electrica", "bocina");
	private static final Set<String> JUGUETES = Set.of("matasuegras", "pompero", "confeti", "pistola", "pollo_goma", "dado", "traca", "bola_cristal", "bola_nieve", "lampara",
		"avion", "cojin", "balon", "caja_sorpresa", "tarta_nata", "cometa_tiburon", "platillo", "bola_disco", "dragon_papel", "disfraz_dino", "tiovivo", "detonador");
	/** La misma palabra en todos: al pasar de un objeto con botón a otro, Bedrock no la cambia. */
	private static final String DICE = "Usar";

	private BotonTactil() {
	}

	/** La descripción del objeto, con su botón si es uno de los nuestros que se usan; si no, la misma. */
	public static NbtMap en(NbtMap datos) {
		NbtMap componentes = datos.getCompound("components", null);
		if (componentes == null || !seUsa(datos.getString("name", "")) || componentes.containsKey("minecraft:interact_button")) {
			return datos;
		}
		NbtMap boton = NbtMap.builder().putString("interact_text", DICE).putBoolean("requires_interact", true).build();
		return datos.toBuilder().putCompound("components", componentes.toBuilder().putCompound("minecraft:interact_button", boton).build()).build();
	}

	private static boolean seUsa(String nombre) {
		if (!nombre.startsWith(NUESTROS)) {
			return false;
		}
		String clave = nombre.substring(NUESTROS.length());
		return INSTRUMENTOS.contains(clave) || JUGUETES.contains(clave.endsWith(FUERA) ? clave.substring(0, clave.length() - FUERA.length()) : clave);
	}
}
