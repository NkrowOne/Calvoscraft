package gg.calvos.craft.ciudad;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.PaqueteRecursos;
import gg.calvos.craft.juego.Musica;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.IntStream;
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
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;

/**
 * La música del Party Club Sahur: cada ambiente tiene la suya (herramientas/ciudad/fiesta.py, «zonas»). Solo la recibe quien está dentro: el sonido lo pone cada cliente, con los archivos que ya tiene.
 * La de la pista se oye apagada desde la puerta y se abre al bajar. Minecraft no sabe filtrar un sonido, así que cada tema está partido en graves, medios y agudos que suenan a la vez (herramientas/preparar_musica_fiesta.py):
 * arriba solo se oyen los graves, flojos; al bajar suben y entran los medios y, al final, los agudos. En Java los mueve {@link Altavoz}; en Bedrock, la distancia a un foco que está debajo de la pista.
 * En un mismo sitio todos oyen el mismo tema. Minecraft no sabe empezar un sonido por la mitad: quien llega con uno empezado lo oye desde el principio y se une a los demás en el siguiente.
 * Va en «Bloques musicales», en los ajustes de sonido: cada jugador la sube, la baja o la quita.
 * Los audios no están sueltos en el repositorio, que es público (herramientas/sonidos_aparte.py). Si faltan, la sala se queda en silencio.
 */
public final class MusicaFiesta {
	/** Lo que dura cada tema, en tics: un número entero de compases a 120, 100 y 80 pulsaciones. Lo mismo que en el guion que los prepara. */
	private static final int DURA = 1920, PULSO = 10;
	/** Si al tema que suena le queda menos de esto, quien entra espera al siguiente. */
	private static final int FINAL = 40;
	/** La «attenuation_distance» de sounds.json. La de las partes de los temas de la pista es mucho mayor, para que abajo suenen al 100 %. */
	private static final int ALCANCE = 32, ALCANCE_PARTES = 256;
	/** Al entrar en la calle de la puerta empieza a oírse; en la puerta ya está a su volumen. */
	private static final double CALLE = -66.5, PUERTA = -73.5, FONDO = -77;
	/** Lo que suenan los graves en el vestíbulo, de 0 a 1. En la pista, 1. */
	private static final float ENTRADA = 0.29F;
	/** La altura de los pies en el vestíbulo y casi en la pista. */
	private static final double ARRIBA = 75, ABAJO = 61.5;
	/** Bedrock no llega a poner un sonido que nace fuera de su alcance: se espera a que los ojos del jugador estén a menos de la menor «max_distance» de las tres partes (sound_definitions.json). */
	private static final double ALCANCE_BEDROCK = 25.8;
	/** Lo que tarda en irse la de un sitio al pasar a otro, en tics, y lo que se solapan dos temas seguidos. */
	private static final int FUNDE = 30, COLA = 40;
	private static final String[] PARTES = {"_graves", "_medios", "_agudos"};
	/** Un disco a esta distancia manda sobre la sala. */
	private static final int DISCO = 24;
	/** La música del juego de Bedrock: allí solo se puede callar por su nombre, porque Geyser entiende «calla la música» como «calla todo». */
	private static final List<String> DE_BEDROCK = List.of("music.game", "music.game.creative");
	/** La lista en la que se vota. */
	public static final String PISTA = "pista";

	/** Un tema entero o sus tres partes, de los graves a los agudos. */
	private record Tema(List<Holder<SoundEvent>> partes) {
		private int alcance() {
			return this.partes.size() == 1 ? ALCANCE : ALCANCE_PARTES;
		}
	}

	private static final class Lista {
		private final List<String> nombres = new ArrayList<>();
		private final List<Tema> temas = new ArrayList<>();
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

	/** @param abre si la música se abre al bajar; @param fuente de dónde sale en Bedrock; @param x1 hasta aquí, sin incluirlo; igual que y1 y z1 */
	private record Zona(Lista lista, Vec3 fuente, float volumen, boolean abre, double x0, double y0, double z0, double x1, double y1, double z1) {
		private boolean tiene(ServerPlayer j, double margen) {
			return j.getX() > this.x0 - margen && j.getX() < this.x1 + margen && j.getY() > this.y0 - margen && j.getY() < this.y1 + margen && j.getZ() > this.z0 - margen && j.getZ() < this.z1 + margen;
		}

		private boolean igual(Zona otra) {
			return this.lista == otra.lista && this.fuente.equals(otra.fuente);
		}

		/** El volumen de una parte del tema para quien está ahí, de 0 a 1. */
		private float abierta(ServerPlayer j, int parte) {
			if (!this.abre) {
				return 1;
			}
			float baja = (float) Mth.clamp((ARRIBA - j.getY()) / (ARRIBA - ABAJO), 0, 1);
			float puerta = j.getY() < ARRIBA - 1 ? 1 : Altavoz.subida(j.getX(), CALLE, PUERTA) * (0.6F + 0.4F * Altavoz.subida(j.getX(), PUERTA, FONDO));
			return puerta * switch (parte) {
				case 0 -> ENTRADA * (float) Math.pow(1 / ENTRADA, baja); // Los mismos decibelios en cada escalón.
				case 1 -> 0.03F + 0.97F * baja * baja;
				default -> (float) Math.pow(Mth.clamp((baja - 0.2F) / 0.8F, 0, 1), 2);
			};
		}
	}

	/** @param altavoces solo en Java; @param turno cuál de los que van sonando desde que arrancó el servidor; @param desde cuándo empezó a oírlo */
	private record Oye(Zona zona, Tema tema, List<Altavoz> altavoces, int turno, int desde) {
	}

	private static final Map<UUID, Oye> OYEN = new HashMap<>();
	/** Los que están en una partida y su música, o null si aún no suena. */
	private static final Map<UUID, Holder<SoundEvent>> PROPIA = new HashMap<>();
	private static final Map<String, Lista> LISTAS = new HashMap<>();
	private static final List<Zona> ZONAS = new ArrayList<>();
	/** Lo que manda quien pincha sobre cada parte del tema, lo que tarda en notarse y hasta cuándo va así de deprisa. */
	private static final float[] MEZCLA = {1, 1, 1};
	private static int tarda = Altavoz.TARDA, vuelve;
	private static Vec3 centro;
	private static boolean preparada, disco;

	private MusicaFiesta() {
	}

	private static Holder<SoundEvent> sonido(String tema) {
		boolean esta = FabricLoader.getInstance().getModContainer(CalvosCraft.ID).orElseThrow().findPath("assets/calvoscraft/sounds/fiesta/" + tema + ".ogg").isPresent();
		return esta ? Holder.direct(SoundEvent.createFixedRangeEvent(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "fiesta." + tema), ALCANCE)) : null;
	}

	private static Tema tema(String nombre) {
		List<Holder<SoundEvent>> partes = Arrays.stream(PARTES).map(p -> sonido(nombre + p)).filter(Objects::nonNull).toList();
		if (partes.size() == PARTES.length) {
			return new Tema(partes);
		}
		Holder<SoundEvent> entero = sonido(nombre);
		return entero == null ? null : new Tema(List.of(entero));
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
				Tema s = tema(tema);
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
				ZONAS.add(new Zona(l, new Vec3(f.get(0).getAsDouble(), f.get(1).getAsDouble(), f.get(2).getAsDouble()), o.get("volumen").getAsFloat(), o.has("abre"),
					c.get(0).getAsDouble(), c.get(1).getAsDouble(), c.get(2).getAsDouble(), c.get(3).getAsDouble(), c.get(4).getAsDouble(), c.get(5).getAsDouble()));
			}
		}
		if (ZONAS.isEmpty()) {
			CalvosCraft.LOG.warn("El Party Club Sahur no tiene música: faltan los audios de sounds/fiesta");
		} else {
			Zona z = ZONAS.getFirst();
			centro = new Vec3((z.x0 + z.x1) / 2, (z.y0 + z.y1) / 2, (z.z0 + z.z1) / 2);
		}
	}

	/** En la que está; si ya oía una, no cambia hasta alejarse un bloque, para que no vaya y venga en el umbral. */
	private static Zona donde(ServerPlayer j, Oye o) {
		if (o != null && o.zona.tiene(j, 1)) {
			return o.zona;
		}
		boolean bedrock = Bedrock.es(j);
		Zona nueva = ZONAS.stream().filter(z -> z.tiene(j, 0) && (!bedrock || !z.abre || j.getEyePosition().closerThan(z.fuente, ALCANCE_BEDROCK))).findFirst().orElse(null);
		// En Bedrock no se puede fundir: se corta cuando, de lejos, ya no se oye.
		return nueva == null && o != null && o.zona.abre && bedrock && o.zona.tiene(j, 9) ? o.zona : nueva;
	}

	public static void tick(MinecraftServer s) {
		int t = s.getTickCount();
		if (t >= vuelve) {
			tarda = Altavoz.TARDA;
		}
		if (t % PULSO != 0) {
			if (t % 2 == 0) {
				OYEN.forEach((id, o) -> {
					ServerPlayer j = s.getPlayerList().getPlayer(id);
					if (j != null) {
						ajustar(j, o);
					}
				});
			}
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
				callar(j, o, FUNDE);
				o = null;
			}
			if (z == null || disco) {
				continue;
			}
			if (o == null) {
				// Recién llegado al servidor aún está cargando, y Bedrock perdería el aviso.
				if (t % DURA <= DURA - FINAL && j.tickCount > 60 && (PaqueteRecursos.tiene(j) || Bedrock.es(j))) {
					poner(j, z, turno, t, null);
				}
			} else {
				if (o.turno < turno) {
					if (t - o.desde < DURA) {
						callar(j, o, FUNDE); // Lo cogió empezado: se une a los demás. A los otros se les ha terminado, y su final se funde con este.
					} else {
						o.altavoces.forEach(a -> a.acabar(COLA));
					}
					poner(j, z, turno, t, o);
				} else if (z != o.zona) {
					OYEN.put(j.getUUID(), new Oye(z, o.tema, o.altavoces, o.turno, o.desde));
				}
				if (t % 40 == 0 && SalaFiestas.dentro(j)) {
					sinLaDelJuego(j);
				}
			}
		}
	}

	/** @param antes lo que oía hasta ahora, si es el siguiente tema del mismo sitio: empieza al mismo volumen */
	private static void poner(ServerPlayer j, Zona z, int turno, int t, Oye antes) {
		if (SalaFiestas.dentro(j)) {
			sinLaDelJuego(j);
		}
		Tema tema = z.lista.temas.get(z.lista.suena);
		List<Altavoz> altavoces = List.of();
		if (Bedrock.es(j)) {
			tema.partes.forEach(p -> j.connection.send(new ClientboundSoundPacket(p, SoundSource.RECORDS, z.fuente.x, z.fuente.y, z.fuente.z, z.volumen, 1, 0)));
		} else {
			boolean sigue = antes != null && antes.altavoces.size() == tema.partes.size();
			altavoces = Altavoz.poner(j, SoundSource.RECORDS, IntStream.range(0, tema.partes.size()).mapToObj(i -> new Altavoz.Voz(tema.partes.get(i), tema.alcance(), z.volumen, sigue ? antes.altavoces.get(i).volumen() : 0)).toList());
		}
		Oye o = new Oye(z, tema, altavoces, turno, t);
		OYEN.put(j.getUUID(), o);
		ajustar(j, o);
	}

	private static void ajustar(ServerPlayer j, Oye o) {
		for (int i = 0; i < o.altavoces.size(); i++) {
			float suyo = o.zona.abierta(j, i);
			if (o.zona.abre && o.altavoces.size() == PARTES.length) {
				o.altavoces.get(i).volumen(suyo * MEZCLA[i], tarda);
			} else {
				o.altavoces.get(i).volumen(suyo);
			}
		}
	}

	private static void callar(ServerPlayer j, Oye o, int tics) {
		if (Bedrock.es(j)) {
			o.tema.partes.forEach(p -> callar(j, p));
		} else {
			o.altavoces.forEach(a -> a.callar(tics));
		}
	}

	private static void callar(ServerPlayer j, Holder<SoundEvent> tema) {
		j.connection.send(new ClientboundStopSoundPacket(tema.value().location(), SoundSource.RECORDS));
	}

	// --- Lo que hace quien pincha ------------------------------------------------------------------------------------

	/** Cambia a la vez, para todos los que oyen la pista, el volumen de cada parte del tema, de 0 a 1. En Bedrock no se puede. @param tics lo que tarda, para que un corte se note y no se confunda con bajar la escalera */
	public static void mezclar(float graves, float medios, float agudos, int tics) {
		MEZCLA[0] = graves;
		MEZCLA[1] = medios;
		MEZCLA[2] = agudos;
		tarda = tics;
		vuelve = CalvosCraft.servidor().getTickCount() + tics + 4;
	}

	/** El centro de la pista de baile, a la altura del suelo. */
	public static Vec3 pista() {
		return new Vec3(-77.5, 61, -15);
	}

	public static void enLaPista(Consumer<ServerPlayer> que) {
		for (ServerPlayer j : CalvosCraft.servidor().overworld().players()) {
			if (SalaFiestas.dentro(j) && SalaFiestas.honda(j.getY())) {
				que.accept(j);
			}
		}
	}

	/** Un sonido corto para todos los que están en la pista. */
	public static void efecto(String cual, Vec3 desde, float volumen) {
		Holder<SoundEvent> s = sonido(cual);
		if (s != null) {
			enLaPista(j -> j.connection.send(new ClientboundSoundPacket(s, SoundSource.RECORDS, desde.x, desde.y, desde.z, volumen, 1, 0)));
		}
	}

	/** Un sonido corto para quien esté cerca. */
	public static void efecto(ServerLevel nivel, String cual, Vec3 desde, float volumen) {
		Holder<SoundEvent> s = sonido(cual);
		if (s != null) {
			nivel.playSound(null, desde.x, desde.y, desde.z, s, SoundSource.PLAYERS, volumen, 1);
		}
	}

	/** Una música solo para él, en vez de la de la sala. */
	public static void propia(ServerPlayer j, String tema) {
		Oye o = OYEN.remove(j.getUUID());
		if (o != null) {
			callar(j, o, FUNDE / 2);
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
			callar(j, o, FUNDE / 2);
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
