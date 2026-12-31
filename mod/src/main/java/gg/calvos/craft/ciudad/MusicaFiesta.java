package gg.calvos.craft.ciudad;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.PaqueteRecursos;
import gg.calvos.craft.juego.Musica;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.protocol.game.ClientboundStopSoundPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;

/**
 * La música de la sala de fiestas. Solo la recibe quien está dentro, y es un aviso por tema: el sonido lo pone cada cliente, con los archivos que ya tiene.
 * Todos oyen el mismo tema. Minecraft no sabe empezar un sonido por la mitad: quien llega con uno empezado lo oye desde el principio y se une a los demás en el siguiente.
 * Va en «Bloques musicales», en los ajustes de sonido: cada jugador la sube, la baja o la quita.
 * Los audios no están en el repositorio, que es público (herramientas/preparar_musica_fiesta.py). Si faltan, la sala se queda en silencio.
 */
public final class MusicaFiesta {
	/** Lo que dura cada tema, en tics: 48 compases a 120 pulsaciones, el ritmo de los que bailan (Comercios.COMPAS). Lo mismo que en el guion que los prepara. */
	private static final int DURA = 1920, PULSO = 10;
	/** Si al tema que suena le queda menos de esto, quien entra espera al siguiente. */
	private static final int FINAL = 40;
	private static final float VOLUMEN = 0.6F;
	/** Hasta dónde llega el sonido, desde el centro de la pista. Dentro apenas baja: se nota de qué lado viene. */
	private static final int ALCANCE = 32;
	/** Un disco a esta distancia manda sobre la sala. */
	private static final int DISCO = 24;
	/** La música del juego de Bedrock: allí solo se puede callar por su nombre, porque Geyser entiende «calla la música» como «calla todo». */
	private static final List<String> DE_BEDROCK = List.of("music.game", "music.game.creative");

	/** @param numero cuál de los que van sonando desde que arrancó el servidor; @param desde cuándo empezó a oírlo */
	private record Oye(int numero, int desde) {
	}

	private static final Map<UUID, Oye> OYEN = new HashMap<>();
	private static final List<Holder<SoundEvent>> TEMAS = new ArrayList<>();
	private static double oeste, este, norte, sur, suelo;
	private static boolean preparada, disco;

	private MusicaFiesta() {
	}

	private static void preparar() {
		preparada = true;
		for (JsonElement e : Boceto.DATOS.getAsJsonArray("edificios")) {
			JsonObject o = e.getAsJsonObject();
			if (o.get("n").getAsString().equals("SALA DE FIESTAS")) {
				oeste = o.get("x0").getAsInt();
				este = o.get("x1").getAsInt() + 1;
				norte = o.get("z0").getAsInt();
				sur = o.get("z1").getAsInt() + 1;
				suelo = o.get("y0").getAsInt() + 1;
			}
		}
		ModContainer mod = FabricLoader.getInstance().getModContainer(CalvosCraft.ID).orElseThrow();
		while (este > oeste && mod.findPath("assets/calvoscraft/sounds/fiesta/tema_" + TEMAS.size() + ".ogg").isPresent()) {
			TEMAS.add(Holder.direct(SoundEvent.createFixedRangeEvent(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "fiesta.tema_" + TEMAS.size()), ALCANCE)));
		}
		if (TEMAS.isEmpty()) {
			CalvosCraft.LOG.warn("La sala de fiestas no tiene música: faltan los audios de sounds/fiesta");
		}
	}

	/** Empieza al pasar la puerta, que está hundida dos bloques, y no se corta hasta salir a la calle o subir al piso de arriba: así no va y viene en el umbral. */
	private static boolean dentro(ServerPlayer j, boolean oia) {
		double puerta = oia ? -1.5 : 2, lado = oia ? -1 : 0;
		return j.getX() > oeste + puerta && j.getX() < este - puerta && j.getZ() > norte + lado && j.getZ() < sur - lado && j.getY() > suelo - 1 && j.getY() < suelo + (oia ? 5 : 3.5);
	}

	public static void tick(MinecraftServer s) {
		int t = s.getTickCount();
		if (t % PULSO != 0) {
			return;
		}
		if (!preparada) {
			preparar();
		}
		if (TEMAS.isEmpty()) {
			return;
		}
		OYEN.keySet().removeIf(id -> s.getPlayerList().getPlayer(id) == null);
		ServerLevel nivel = s.overworld();
		int numero = t / DURA;
		boolean mirado = false;
		for (ServerPlayer j : s.getPlayerList().getPlayers()) {
			Oye o = OYEN.get(j.getUUID());
			boolean esta = j.level() == nivel && dentro(j, o != null);
			if (esta && !mirado && (o == null || t % 40 == 0)) {
				disco = hayDisco(nivel);
				mirado = true;
			}
			if (!esta || disco) {
				if (o != null) {
					OYEN.remove(j.getUUID());
					callar(j, o);
				}
				continue;
			}
			if (o == null) {
				// Recién llegado al servidor aún está cargando, y Bedrock perdería el aviso.
				if (t % DURA <= DURA - FINAL && j.tickCount > 60 && (PaqueteRecursos.tiene(j) || Bedrock.es(j))) {
					poner(j, numero, t);
				}
			} else {
				if (o.numero < numero) {
					if (t - o.desde < DURA) {
						callar(j, o); // Lo cogió empezado: se une a los demás. A los otros se les ha terminado, y su final se funde con este.
					}
					poner(j, numero, t);
				}
				if (t % 40 == 0) {
					sinLaDelJuego(j);
				}
			}
		}
	}

	private static Holder<SoundEvent> tema(int numero) {
		return TEMAS.get(numero % TEMAS.size());
	}

	private static void poner(ServerPlayer j, int numero, int t) {
		sinLaDelJuego(j);
		OYEN.put(j.getUUID(), new Oye(numero, t));
		j.connection.send(new ClientboundSoundPacket(tema(numero), SoundSource.RECORDS, (oeste + este) / 2, suelo + 2, (norte + sur) / 2, VOLUMEN, 1, 0));
	}

	private static void callar(ServerPlayer j, Oye o) {
		j.connection.send(new ClientboundStopSoundPacket(tema(o.numero).value().location(), SoundSource.RECORDS));
	}

	private static void sinLaDelJuego(ServerPlayer j) {
		if (Bedrock.es(j)) {
			DE_BEDROCK.forEach(m -> j.connection.send(new ClientboundStopSoundPacket(Identifier.withDefaultNamespace(m), SoundSource.MUSIC)));
		} else {
			j.connection.send(new ClientboundStopSoundPacket(null, SoundSource.MUSIC));
		}
	}

	/** Si suena cerca un tocadiscos o una canción de «/musica». Solo se mira con alguien dentro. */
	private static boolean hayDisco(ServerLevel nivel) {
		BlockPos pista = BlockPos.containing((oeste + este) / 2, suelo + 1, (norte + sur) / 2);
		if (CalvosCraft.MUSICA && Musica.suenaCerca(nivel, Vec3.atCenterOf(pista), DISCO)) {
			return true;
		}
		for (int x = pista.getX() - DISCO >> 4; x <= pista.getX() + DISCO >> 4; x++) {
			for (int z = pista.getZ() - DISCO >> 4; z <= pista.getZ() + DISCO >> 4; z++) {
				LevelChunk c = nivel.getChunkSource().getChunkNow(x, z);
				if (c != null && c.getBlockEntities().values().stream().anyMatch(b -> b instanceof JukeboxBlockEntity m && m.getSongPlayer().isPlaying() && b.getBlockPos().closerThan(pista, DISCO))) {
					return true;
				}
			}
		}
		return false;
	}
}
