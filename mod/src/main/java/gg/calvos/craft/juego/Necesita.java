package gg.calvos.craft.juego;

import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.Modpack;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;

/**
 * Lo que solo se disfruta con nuestros mods. Cuando alguien lo usa sin ellos, una ventana le enseña qué es y le ofrece el launcher o el modpack: una sola vez con cada cosa.
 * En Bedrock no se pueden instalar: una línea en el chat, sin descarga, y solo si allí tampoco existe.
 *
 * Para avisar desde cualquier función basta una línea, {@link #avisar}; si la ventana tapa un menú, {@link #antes}, que lo abre después.
 * Una experiencia nueva es una más en {@link Experiencia} y su foto en herramientas/generar_experiencias.py.
 */
public final class Necesita {
	enum Experiencia {
		VOZ("voicechat", "amigos", "Chat de voz", "Habla con quien tengas cerca y llama a tus amigos a cualquier distancia.", "El chat de voz está en la versión de Java, con CalvosCraft Launcher."),
		MAPA("xaerominimap", "descubre", "Mapa y minimapa", "Consulta la ciudad y el mundo, guarda sitios y mira dónde están tus amigos.", "El mapa está en la versión de Java, con CalvosCraft Launcher."),
		GESTOS("emotecraft", "gestos", "Gestos y bailes", "Mira cómo saludas, bailas y das volteretas, y los gestos de los demás.", null),
		MUSICA("voicechat", "musica", "Canciones en tus discos", "Escucha las canciones que tú y otros jugadores grabáis en los discos.", null),
		INSTRUMENTOS(null, "instrumentos", "Instrumentos de verdad", "Toca nota a nota con el ratón, y el piano, con sus teclas.", "En la versión de Java, con CalvosCraft Launcher, los instrumentos se tocan nota a nota.");

		/** El mod que la trae, por el nombre de su canal: hay quien lo lleva por su cuenta. Si es nuestra, null. */
		private final String canal;
		final String figura, titulo;
		private final String trae;
		/** Lo que se dice en Bedrock; null si allí funciona. */
		final String bedrock;

		Experiencia(String canal, String figura, String titulo, String trae, String bedrock) {
			this.canal = canal;
			this.figura = figura;
			this.titulo = titulo;
			this.trae = trae;
			this.bedrock = bedrock;
		}

		String clave() {
			return this.name().toLowerCase(Locale.ROOT);
		}
	}

	/** Lo que pasa como poco entre una ventana y otra, en tics: quien prueba varias cosas seguidas no recibe una detrás de otra. */
	private static final int CALMA = 10 * 60 * 20;
	private static final Map<UUID, Integer> ULTIMA = new HashMap<>();

	private Necesita() {
	}

	/** Si no puede disfrutarla con lo que lleva. Con un modpack viejo, ya se le pide que lo actualice (ver Bienvenida). */
	static boolean falta(ServerPlayer j, Experiencia e) {
		return switch (Modpack.de(j)) {
			case NO_PUEDE -> e.bedrock != null;
			case NO -> e.canal == null || ServerPlayNetworking.getSendable(j).stream().noneMatch(c -> c.getNamespace().equals(e.canal));
			default -> false;
		};
	}

	/** Al usarla. @return si se lo acaba de contar */
	static boolean avisar(ServerPlayer j, Experiencia e) {
		return antes(j, e, null);
	}

	/** @param orden lo que hace «Continuar», o null si no hay nada detrás. Solo si devuelve false tiene que hacerlo quien llama */
	static boolean antes(ServerPlayer j, Experiencia e, String orden) {
		int ahora = CalvosCraft.servidor().getTickCount();
		if (!falta(j, e) || Parcelas.cuenta(j.getUUID()).necesita.contains(e.clave()) || !Notificaciones.quiere(j, Notificaciones.Tipo.ENTRADA)) {
			return false;
		}
		if (Bedrock.es(j)) {
			apuntar(j, e);
			j.sendSystemMessage(Texto.aviso("&f" + e.bedrock));
			return false; // Una línea no tapa nada: lo que iba a hacer sigue.
		}
		if (Bienvenida.entrando(j) || ahora < ULTIMA.getOrDefault(j.getUUID(), 0) || Combate.enCombate(j) || Juegos.juega(j)) {
			return false;
		}
		apuntar(j, e);
		Bienvenida.anotarModpack(j); // El recordatorio del chat, dentro de una semana.
		Ventanas.necesita(j, e, e.trae, orden);
		return true;
	}

	/** Acaba de ver una ventana que ofrece el modpack. */
	static void ofrecido(ServerPlayer j) {
		ULTIMA.put(j.getUUID(), CalvosCraft.servidor().getTickCount() + CALMA);
	}

	public static void olvidar(UUID id) {
		ULTIMA.remove(id);
	}

	/** La figura de su ventana según el título, o null si no es una de estas. */
	static String figura(String titulo) {
		return Arrays.stream(Experiencia.values()).filter(e -> e.titulo.equals(titulo)).map(e -> e.figura).findFirst().orElse(null);
	}

	private static void apuntar(ServerPlayer j, Experiencia e) {
		Parcelas.cambiar(j.getUUID(), c -> c.necesita.add(e.clave()));
	}
}
