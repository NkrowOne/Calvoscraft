package gg.calvos.craft.red;

import java.util.Map;
import java.util.Set;
import org.cloudburstmc.nbt.NbtMap;

/**
 * El botón que sale en la pantalla de un móvil con Bedrock al llevar en la mano un instrumento o un juguete. Sin él solo se
 * usan manteniendo el dedo en la pantalla, y nada lo dice. Con ratón o con mando no sale. Geyser no lo sabe enviar: se añade
 * a la descripción de cada objeto, que recibe quien entra.
 */
public final class BotonTactil {
	private static final String NUESTROS = "calvoscraft:arma_";
	/** Lo que lleva detrás el nombre de un juguete que está fuera de la mano: con otro toque se recoge. */
	private static final String FUERA = "_1";
	private static final Set<String> INSTRUMENTOS = Set.of("trompeta", "castanuelas", "cencerro", "silbato", "tambor", "guitarra", "gaita", "maracas", "pandereta", "triangulo",
		"acordeon", "violin", "saxofon", "keytar", "piano", "electrica", "bocina");
	private static final Map<String, String> JUGUETES = Map.ofEntries(
		Map.entry("matasuegras", "Soplar"), Map.entry("pompero", "Soplar"), Map.entry("confeti", "Disparar"), Map.entry("pistola", "Disparar"),
		Map.entry("pollo_goma", "Apretar"), Map.entry("dado", "Lanzar"), Map.entry("traca", "Encender"), Map.entry("bola_cristal", "Preguntar"),
		Map.entry("bola_nieve", "Agitar"), Map.entry("lampara", "Frotar"), Map.entry("avion", "Lanzar"), Map.entry("cojin", "Colocar"),
		Map.entry("balon", "Sacar"), Map.entry("caja_sorpresa", "Abrir"), Map.entry("tarta_nata", "Lanzar"), Map.entry("cometa_tiburon", "Echar a volar"),
		Map.entry("platillo", "Echar a volar"), Map.entry("bola_disco", "Encender"), Map.entry("dragon_papel", "Echar a volar"), Map.entry("disfraz_dino", "Ponerse"),
		Map.entry("tiovivo", "Colocar"), Map.entry("detonador", "Detonar"));

	private BotonTactil() {
	}

	/** La descripción del objeto, con su botón si es uno de los nuestros que se usan; si no, la misma. */
	public static NbtMap en(NbtMap datos) {
		String texto = texto(datos.getString("name", ""));
		NbtMap componentes = datos.getCompound("components", null);
		if (texto == null || componentes == null || componentes.containsKey("minecraft:interact_button")) {
			return datos;
		}
		NbtMap boton = NbtMap.builder().putString("interact_text", texto).putBoolean("requires_interact", true).build();
		return datos.toBuilder().putCompound("components", componentes.toBuilder().putCompound("minecraft:interact_button", boton).build()).build();
	}

	static String texto(String nombre) {
		if (!nombre.startsWith(NUESTROS)) {
			return null;
		}
		String clave = nombre.substring(NUESTROS.length());
		if (INSTRUMENTOS.contains(clave)) {
			return "Tocar";
		}
		return clave.endsWith(FUERA) && JUGUETES.containsKey(clave.substring(0, clave.length() - FUERA.length())) ? "Recoger" : JUGUETES.get(clave);
	}
}
