package gg.calvos.craft.juego;

import static gg.calvos.craft.juego.Ventanas.boton;
import static gg.calvos.craft.juego.Ventanas.orden;
import static gg.calvos.craft.juego.Ventanas.texto;

import com.zigythebird.playeranimcore.animation.Animation;
import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.Modpack;
import gg.calvos.craft.ciudad.SalaFiestas;
import io.github.kosmx.emotes.api.events.server.ServerEmoteAPI;
import io.github.kosmx.emotes.api.events.server.ServerEmoteEvents;
import io.github.kosmx.emotes.server.serializer.UniversalEmoteSerializer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

/**
 * El menú de /gestos, con los que trae Emotecraft. Es la única forma de usarlos en Bedrock, donde los mueve el paquete de recursos:
 * {@link GestosBedrock}. En Java, con el modpack, también está el menú rápido de la tecla B.
 */
public final class Gestos {
	/** Los nombres son los mismos que en el menú de Java (assets/emotecraft/lang/es_es.json). */
	enum Gesto {
		SALUDAR(Tema.SENAS, 50, "feather", "Saludar", "Saluda con la mano", "33b912f8-0aa0-45e6-a2d4-9b5677e6f35c"),
		APLAUDIR(Tema.SENAS, 50, "bell", "Aplaudir", "Da unas palmadas", "96506a5e-a69c-4a18-9add-d43dfd272fa6"),
		SENALAR(Tema.SENAS, 87, "arrow", "Señalar", "Señala hacia delante", "931b2bda-a25e-4e55-957a-88c46f5e9a7b"),
		AQUI(Tema.SENAS, 82, "spyglass", "¡Estoy aquí!", "Agita los brazos para que te vean", "3045b335-12ca-4ddb-aca5-0aef450a5e4c"),
		VERGUENZA(Tema.EMOCIONES, 48, "slime_ball", "Vergüenza ajena", "Llévate la mano a la cara", "0de63fbe-2f20-44e0-8969-479b76ceeb6b"),
		LLORAR(Tema.EMOCIONES, 108, "ghast_tear", "Llorar", "Llora sin consuelo", "a2969c42-520f-4c5c-a024-a7d0a2b7b4d1"),
		VOLTERETA(Tema.EMOCIONES, 85, "rabbit_foot", "Voltereta", "Da una voltereta hacia atrás", "ebfb1e69-330a-4970-8bca-f5625c90681a"),
		PERDEDOR(Tema.EMOCIONES, 0, "target", "Perdedor", "Búrlate de quien ha perdido", "2130a91a-da37-499f-a62c-196f17bb3603"),
		CARAMELL(Tema.INTERNET, 0, "sunflower", "Caramelldansen", "El baile de las manos en la cabeza", "d877a4b8-3046-4d41-8324-a58e230f4a60"),
		PINGUINO(Tema.INTERNET, 0, "ink_sac", "Club Penguin", "El baile del pingüino", "ffdcfa49-0000-0000-0000-000000000000"),
		COSACO(Tema.BAILES, 0, "leather_boots", "Baile cosaco", "Baila en cuclillas, dando patadas", "01a53a42-2fd2-418c-8e46-e4ee1ff9ee6a"),
		POCION(Tema.INTERNET, 0, "potion", "Baile de la poción", "El baile de la poción de Roblox", "f9f6669d-f1b3-4170-8bc5-475a9a600439"),
		GROOVE(Tema.BAILES, 0, "note_block", "Let's Groove", "Baila al ritmo de la música", "01a0d4e6-fe9d-7e96-ac6d-fd99a1c3605c"),
		TWERK(Tema.BAILES, 0, "honey_bottle", "Twerk", "Mueve las caderas", "87e8adf4-0000-0000-0000-000000000000");

		private final Tema tema;
		/** Lo que dura, en tics, o 0 si sigue hasta que lo para quien lo hace: lo mismo que en herramientas/gestos_bedrock.py. */
		final int dura;
		private final String icono, nombre, ayuda;
		private final UUID id;

		Gesto(Tema tema, int dura, String icono, String nombre, String ayuda, String id) {
			this.tema = tema;
			this.dura = dura;
			this.icono = icono;
			this.nombre = nombre;
			this.ayuda = ayuda;
			this.id = UUID.fromString(id);
		}

		static @Nullable Gesto de(UUID id) {
			for (Gesto g : values()) {
				if (g.id.equals(id)) {
					return g;
				}
			}
			return null;
		}

		String clave() {
			return this.name().toLowerCase();
		}

		private Animation animacion() {
			return UniversalEmoteSerializer.getEmote(this.id);
		}
	}

	private enum Tema {
		SENAS("Saludos y señas"), EMOCIONES("Emociones"), BAILES("Bailes"), INTERNET("Bailes de internet");

		private final String nombre;

		Tema(String nombre) {
			this.nombre = nombre;
		}
	}

	private Gestos() {
	}

	public static void registrar() {
		GestosBedrock.registrar();
	}

	static void abrir(ServerPlayer j) {
		if (Necesita.antes(j, Necesita.Experiencia.GESTOS, "/gestos")) {
			return;
		}
		List<ActionButton> botones = new ArrayList<>();
		if (ServerEmoteAPI.getPlayedEmote(j.getUUID()) != null) {
			botones.add(boton("barrier", "&cDejar de hacer el gesto", null, 150, orden("/gestos parar")));
		}
		for (Tema t : Tema.values()) {
			botones.addAll(Ventanas.grupo(t.nombre, Arrays.stream(Gesto.values()).filter(g -> g.tema == t && g.animacion() != null)
				.map(g -> boton(g.icono, "&e" + g.nombre, "&7" + g.ayuda, 150, orden("/gestos " + g.clave()))).toList()));
		}
		String nota = Bedrock.es(j) ? "Mientras dura el gesto, la cámara se pone delante para que te veas. Termina en cuanto te mueves."
			: Modpack.de(j) == Modpack.Estado.NO ? "Para ver los gestos necesitas el CalvosCraft Launcher. Quienes ya lo tienen y quienes juegan en Bedrock ven los tuyos."
			: "Pulsa F5 para verte. Con la tecla B tienes tus gestos favoritos.";
		Ventanas.abrir(
			j, "&e&lGestos", true, DialogAction.CLOSE, List.of(texto("&7" + nota)), List.of(), botones,
			boton("Cerrar", null, 100, null), 2
		);
	}

	static void hacer(ServerPlayer j, Gesto g) {
		if (g.animacion() == null) {
			j.sendSystemMessage(Texto.aviso("&cEse gesto no está disponible. ").append(Texto.boton("&e[Elegir otro]", "/gestos", "&7Abre los gestos")));
		} else if (j.isPassenger() || j.isSleeping() || j.isSwimming() || j.isFallFlying()) {
			j.sendSystemMessage(Texto.aviso("&fPara hacer un gesto tienes que estar de pie."));
		} else {
			ServerEmoteAPI.setPlayerPlayingEmote(j.getUUID(), g.animacion());
			Necesita.avisar(j, Necesita.Experiencia.GESTOS);
		}
	}

	/** Cuando alguien hace uno, desde el menú o con la tecla, en la pista del Party Club Sahur. */
	static void alBailar(Consumer<ServerPlayer> que) {
		ServerEmoteEvents.EMOTE_PLAY.register((animacion, tic, quien) -> CalvosCraft.servidor().execute(() -> {
			ServerPlayer j = CalvosCraft.servidor().getPlayerList().getPlayer(quien);
			if (j != null && SalaFiestas.dentro(j)) {
				que.accept(j);
			}
		}));
	}

	static void parar(ServerPlayer j) {
		ServerEmoteAPI.setPlayerPlayingEmote(j.getUUID(), null);
	}
}
