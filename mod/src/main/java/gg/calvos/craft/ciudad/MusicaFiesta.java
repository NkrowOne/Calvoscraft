package gg.calvos.craft.ciudad;

import com.google.gson.JsonArray;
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
 * La música de la Sala de Fiestas: cada ambiente tiene la suya (herramientas/ciudad/fiesta.py, «zonas»). Solo la recibe quien está dentro, y es un aviso por tema: el sonido lo pone cada cliente, con los archivos que ya tiene.
 * En un mismo sitio todos oyen el mismo tema. Minecraft no sabe empezar un sonido por la mitad: quien llega con uno empezado lo oye desde el principio y se une a los demás en el siguiente.
 * Va en «Bloques musicales», en los ajustes de sonido: cada jugador la sube, la baja o la quita.
 * Los audios no están sueltos en el repositorio, que es público (herramientas/sonidos_aparte.py). Si faltan, la sala se queda en silencio.
 */
public final class MusicaFiesta {
	/** Lo que dura cada tema, en tics: un número entero de compases a 120, 100 y 80 pulsaciones. Lo mismo que en el guion que los prepara. */
	private static final int DURA = 1920, PULSO = 10;
	/** Si al tema que suena le queda menos de esto, quien entra espera al siguiente. */
	private static final int FINAL = 40;
	/** Hasta dónde llega el sonido, desde su sitio. Dentro apenas baja: se nota de qué lado viene. */
	private static final int ALCANCE = 32;
	/** Un disco a esta distancia manda sobre la sala. */
	private static final int DISCO = 24;
	/** La música del juego de Bedrock: allí solo se puede callar por su nombre, porque Geyser entiende «calla la música» como «calla todo». */
	private static final List<String> DE_BEDROCK = List.of("music.game", "music.game.creative");
	/** La lista en la que se vota. */
	public static final String PISTA = "pista";

	private static final class Lista {
		private final List<String> nombres = new ArrayList<>();
		private final List<Holder<SoundEvent>> temas = new ArrayList<>();
		/** Los votos para el siguiente. */
		private final Map<UUID, Integer> votos = new HashMap<>();
		private int suena, turno = -1;

		/** El más votado; con empate o sin votos, el que toca. */
		private void pasar(int nuevo) {
			if (this.turno >= 0) {
				int[] cuantos = this.recuento();
				int mejor = (this.suena + 1) % this.temas.size();
				for (int i = 0; i < cuantos.length; i++) {
					mejor = cuantos[i] > cuantos[mejor] ? i : mejor;
				}
				this.suena = mejor;
			}
			this.votos.clear();
			this.turno = nuevo;
		}

		private int[] recuento() {
			int[] n = new int[this.temas.size()];
			this.votos.values().forEach(v -> n[v]++);
			return n;
		}
	}

	/** @param x1 hasta aquí, sin incluirlo; igual que y1 y z1 */
	private record Zona(Lista lista, Vec3 fuente, float volumen, double x0, double y0, double z0, double x1, double y1, double z1) {
		private boolean tiene(ServerPlayer j, double margen) {
			return j.getX() > this.x0 - margen && j.getX() < this.x1 + margen && j.getY() > this.y0 - margen && j.getY() < this.y1 + margen && j.getZ() > this.z0 - margen && j.getZ() < this.z1 + margen;
		}

		private boolean igual(Zona otra) {
			return this.lista == otra.lista && this.fuente.equals(otra.fuente);
		}
	}

	/** @param turno cuál de los que van sonando desde que arrancó el servidor; @param desde cuándo empezó a oírlo */
	private record Oye(Zona zona, Holder<SoundEvent> tema, int turno, int desde) {
	}

	private static final Map<UUID, Oye> OYEN = new HashMap<>();
	/** Los que están en una partida y su música, o null si aún no suena. */
	private static final Map<UUID, Holder<SoundEvent>> PROPIA = new HashMap<>();
	private static final Map<String, Lista> LISTAS = new HashMap<>();
	private static final List<Zona> ZONAS = new ArrayList<>();
	private static Vec3 centro;
	private static boolean preparada, disco;

	private MusicaFiesta() {
	}

	private static Holder<SoundEvent> sonido(String tema) {
		boolean esta = FabricLoader.getInstance().getModContainer(CalvosCraft.ID).orElseThrow().findPath("assets/calvoscraft/sounds/fiesta/" + tema + ".ogg").isPresent();
		return esta ? Holder.direct(SoundEvent.createFixedRangeEvent(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "fiesta." + tema), ALCANCE)) : null;
	}

	private static void preparar() {
		preparada = true;
		JsonObject datos = SalaFiestas.datos();
		if (datos == null) {
			return;
		}
		JsonObject nombres = datos.getAsJsonObject("temas");
		datos.getAsJsonObject("listas").entrySet().forEach(e -> {
			Lista l = new Lista();
			for (JsonElement t : e.getValue().getAsJsonArray()) {
				String tema = t.getAsString();
				Holder<SoundEvent> s = sonido(tema);
				if (s != null) {
					l.temas.add(s);
					l.nombres.add(nombres.has(tema) ? nombres.get(tema).getAsString() : tema);
				}
			}
			LISTAS.put(e.getKey(), l);
		});
		for (JsonElement e : datos.getAsJsonArray("zonas")) {
			JsonObject o = e.getAsJsonObject();
			JsonArray c = o.getAsJsonArray("caja"), f = o.getAsJsonArray("fuente");
			Lista l = LISTAS.get(o.get("lista").getAsString());
			if (!l.temas.isEmpty()) {
				ZONAS.add(new Zona(l, new Vec3(f.get(0).getAsDouble(), f.get(1).getAsDouble(), f.get(2).getAsDouble()), o.get("volumen").getAsFloat(),
					c.get(0).getAsDouble(), c.get(1).getAsDouble(), c.get(2).getAsDouble(), c.get(3).getAsDouble(), c.get(4).getAsDouble(), c.get(5).getAsDouble()));
			}
		}
		if (ZONAS.isEmpty()) {
			CalvosCraft.LOG.warn("La Sala de Fiestas no tiene música: faltan los audios de sounds/fiesta");
		} else {
			centro = ZONAS.getFirst().fuente;
		}
	}

	/** En la que está; si ya oía una, no cambia hasta alejarse un bloque, para que no vaya y venga en el umbral. */
	private static Zona donde(ServerPlayer j, Oye o) {
		if (o != null && o.zona.tiene(j, 1)) {
			return o.zona;
		}
		return ZONAS.stream().filter(z -> z.tiene(j, 0)).findFirst().orElse(null);
	}

	public static void tick(MinecraftServer s) {
		int t = s.getTickCount();
		if (t % PULSO != 0) {
			return;
		}
		if (!preparada) {
			preparar();
		}
		if (ZONAS.isEmpty()) {
			return;
		}
		int turno = t / DURA;
		for (Lista l : LISTAS.values()) {
			if (l.turno != turno && !l.temas.isEmpty()) {
				l.pasar(turno);
			}
		}
		OYEN.keySet().removeIf(id -> s.getPlayerList().getPlayer(id) == null);
		PROPIA.keySet().removeIf(id -> s.getPlayerList().getPlayer(id) == null);
		ServerLevel nivel = s.overworld();
		boolean mirado = false;
		for (ServerPlayer j : s.getPlayerList().getPlayers()) {
			Oye o = OYEN.get(j.getUUID());
			Zona z = j.level() == nivel && !PROPIA.containsKey(j.getUUID()) ? donde(j, o) : null;
			if (z != null && !mirado && (o == null || t % 40 == 0)) {
				disco = hayDisco(nivel);
				mirado = true;
			}
			if (o != null && (z == null || disco || !z.igual(o.zona))) {
				OYEN.remove(j.getUUID());
				callar(j, o.tema);
				o = null;
			}
			if (z == null || disco) {
				continue;
			}
			if (o == null) {
				// Recién llegado al servidor aún está cargando, y Bedrock perdería el aviso.
				if (t % DURA <= DURA - FINAL && j.tickCount > 60 && (PaqueteRecursos.tiene(j) || Bedrock.es(j))) {
					poner(j, z, turno, t);
				}
			} else {
				if (o.turno < turno) {
					if (t - o.desde < DURA) {
						callar(j, o.tema); // Lo cogió empezado: se une a los demás. A los otros se les ha terminado, y su final se funde con este.
					}
					poner(j, z, turno, t);
				}
				if (t % 40 == 0) {
					sinLaDelJuego(j);
				}
			}
		}
	}

	private static void poner(ServerPlayer j, Zona z, int turno, int t) {
		sinLaDelJuego(j);
		Holder<SoundEvent> tema = z.lista.temas.get(z.lista.suena);
		OYEN.put(j.getUUID(), new Oye(z, tema, turno, t));
		j.connection.send(new ClientboundSoundPacket(tema, SoundSource.RECORDS, z.fuente.x, z.fuente.y, z.fuente.z, z.volumen, 1, 0));
	}

	private static void callar(ServerPlayer j, Holder<SoundEvent> tema) {
		j.connection.send(new ClientboundStopSoundPacket(tema.value().location(), SoundSource.RECORDS));
	}

	/** Una música solo para él, en vez de la de la sala. */
	public static void propia(ServerPlayer j, String tema) {
		Oye o = OYEN.remove(j.getUUID());
		if (o != null) {
			callar(j, o.tema);
		}
		Holder<SoundEvent> s = sonido(tema);
		PROPIA.put(j.getUUID(), s);
		if (s != null) {
			sinLaDelJuego(j);
			j.connection.send(new ClientboundSoundPacket(s, SoundSource.RECORDS, j.getX(), j.getY() + 1, j.getZ(), 0.8F, 1, 0));
		}
	}

	/** Se queda sin la de la sala mientras espera a que empiece la suya. */
	public static void silencio(ServerPlayer j) {
		Oye o = OYEN.remove(j.getUUID());
		if (o != null) {
			callar(j, o.tema);
		}
		PROPIA.put(j.getUUID(), null);
	}

	/** Vuelve a oír la de la sala. */
	public static void libre(ServerPlayer j) {
		Holder<SoundEvent> s = PROPIA.remove(j.getUUID());
		if (s != null) {
			callar(j, s);
		}
	}

	/** Calla la música de Minecraft, para que no suenen dos a la vez. Hay que repetirlo: el juego la vuelve a poner. */
	static void sinLaDelJuego(ServerPlayer j) {
		if (Bedrock.es(j)) {
			DE_BEDROCK.forEach(m -> j.connection.send(new ClientboundStopSoundPacket(Identifier.withDefaultNamespace(m), SoundSource.MUSIC)));
		} else {
			j.connection.send(new ClientboundStopSoundPacket(null, SoundSource.MUSIC));
		}
	}

	// --- La votación ------------------------------------------------------------------------------------------------

	/** Los nombres de los temas de la pista, o una lista vacía si no hay música. */
	public static List<String> temas() {
		return LISTAS.containsKey(PISTA) ? LISTAS.get(PISTA).nombres : List.of();
	}

	/** Cuál suena ahora mismo en la pista. */
	public static int suena() {
		return LISTAS.get(PISTA).suena;
	}

	public static int[] votos() {
		return LISTAS.get(PISTA).recuento();
	}

	/** El que ha votado para el siguiente, o -1. */
	public static int voto(UUID quien) {
		return LISTAS.get(PISTA).votos.getOrDefault(quien, -1);
	}

	public static void votar(UUID quien, int cual) {
		if (cual >= 0 && cual < temas().size()) {
			LISTAS.get(PISTA).votos.put(quien, cual);
		}
	}

	/** Los segundos que faltan para el siguiente. */
	public static int faltan(MinecraftServer s) {
		return (DURA - s.getTickCount() % DURA) / 20;
	}

	/** Si suena cerca un tocadiscos o una canción de «/musica». Solo se mira con alguien dentro. */
	private static boolean hayDisco(ServerLevel nivel) {
		if (CalvosCraft.MUSICA && Musica.suenaCerca(nivel, centro, DISCO)) {
			return true;
		}
		BlockPos pista = BlockPos.containing(centro);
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
