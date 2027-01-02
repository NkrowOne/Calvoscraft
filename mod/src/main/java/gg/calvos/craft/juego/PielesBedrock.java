package gg.calvos.craft.juego;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.red.PielPayload;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Function;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;

/**
 * La skin de quien juega en Bedrock, para quien juega en Java con el modpack. Minecraft solo admite en Java las que están en sus propios servidores, y la de Bedrock llega directamente a este:
 * Geyser la sube a un servicio suyo, que a veces no la devuelve, y entonces se ve una de serie. Aquí se pasa a la forma de Java ({@link Horma}), se guarda y se envía sin depender de nadie.
 * Quien se ha puesto otra con «/skin», o juega con su cuenta de Java y allí tiene una, conserva esa.
 */
public final class PielesBedrock {
	/** Lo que ha mandado su juego al entrar, o null. Lo pone red/ExtensionGeyser; se pregunta desde otro hilo. */
	public static volatile Function<UUID, Horma.Original> original = j -> null;

	private static final int CADA = 20, MAXIMO = 200_000;
	private static final Horma.Hecha NINGUNA = new Horma.Hecha(new byte[0], false);
	/** De una en una: una skin rara puede dar trabajo, y el juego no debe notarlo. */
	private static final ExecutorService TALLER = Executors.newSingleThreadExecutor(Thread.ofPlatform().daemon().name("CalvosCraft-skins").priority(Thread.MIN_PRIORITY).factory());
	/** La de cada uno, también la de quien ya no está, leída del mundo; NINGUNA si no se le conoce. */
	private static final Map<UUID, Horma.Hecha> HECHAS = new HashMap<>();
	/** Quién ha elegido otra, y la ficha de su perfil cuando se miró: solo se vuelve a mirar si cambia. */
	private static final Map<UUID, Elegida> ELEGIDAS = new HashMap<>();
	/** Lo que tiene ya cada jugador de Java: no se le manda dos veces. */
	private static final Map<UUID, Map<UUID, Horma.Hecha>> ENVIADAS = new HashMap<>();

	/** Las que ha mirado el propio servidor, para el fotomatón y los cubos del teletransporte. */
	private static final Map<Horma.Hecha, Fotomaton.Skin> LEIDAS = new WeakHashMap<>();

	private record Elegida(String perfil, boolean otra) {
	}

	private PielesBedrock() {
	}

	public static void entrar(ServerPlayer j) {
		MinecraftServer s = j.level().getServer();
		UUID id = j.getUUID();
		if (!Bedrock.es(j)) {
			s.getPlayerList().getPlayers().forEach(q -> enviar(j, q.getUUID()));
			return;
		}
		ELEGIDAS.put(id, mirar(j));
		repartir(s, id); // La de la última vez, mientras se prepara la de hoy.
		TALLER.execute(() -> {
			Horma.Hecha h = null;
			try {
				Horma.Original o = original.apply(id);
				h = o == null ? null : Horma.de(o);
				if (o != null && h == null) {
					CalvosCraft.LOG.info("La skin de Bedrock de {} no tiene una forma conocida: {} × {}", j.getScoreboardName(), o.ancho(), o.alto());
				}
			} catch (RuntimeException | StackOverflowError e) { // La escribe su juego, y podría traer cualquier cosa.
				CalvosCraft.LOG.warn("No se entiende la skin de Bedrock de {}", j.getScoreboardName(), e);
			}
			if (h != null && h.png().length <= MAXIMO) {
				Horma.Hecha hecha = h;
				s.execute(() -> poner(s, id, hecha));
			}
		});
	}

	public static void salir(UUID id) {
		ENVIADAS.remove(id);
		ELEGIDAS.remove(id);
	}

	/** Quien cambia de skin con «/skin» se ve con la nueva al momento, y con la suya si la quita. */
	public static void tick(MinecraftServer s) {
		if (s.getTickCount() % CADA != 0) {
			return;
		}
		for (ServerPlayer j : s.getPlayerList().getPlayers()) {
			Elegida antes = ELEGIDAS.get(j.getUUID());
			if (antes != null && !antes.perfil.equals(perfil(j))) {
				Elegida ahora = mirar(j);
				ELEGIDAS.put(j.getUUID(), ahora);
				if (ahora.otra != antes.otra) {
					repartir(s, j.getUUID());
				}
			}
		}
	}

	private static void poner(MinecraftServer s, UUID id, Horma.Hecha h) {
		if (!igual(de(id), h)) {
			HECHAS.put(id, h);
			Path carpeta = carpeta(s);
			TALLER.execute(() -> guardar(carpeta, id, h));
		}
		repartir(s, id);
	}

	private static void repartir(MinecraftServer s, UUID de) {
		s.getPlayerList().getPlayers().forEach(q -> enviar(q, de));
	}

	/** Las de quienes salen en un menú, que pueden no estar en línea. */
	static void enviar(ServerPlayer a, Collection<UUID> de) {
		Map<UUID, Horma.Hecha> tiene = ENVIADAS.getOrDefault(a.getUUID(), Map.of());
		de.stream().filter(id -> !tiene.containsKey(id)).forEach(id -> enviar(a, id)); // Los cambios se reparten al momento: ver repartir.
	}

	private static void enviar(ServerPlayer a, UUID de) {
		if (Bedrock.es(a) || !ServerPlayNetworking.canSend(a, PielPayload.TYPE)) {
			return;
		}
		Horma.Hecha h = suya(de);
		Map<UUID, Horma.Hecha> tiene = ENVIADAS.computeIfAbsent(a.getUUID(), x -> new HashMap<>());
		if (!igual(tiene.getOrDefault(de, NINGUNA), h)) {
			tiene.put(de, h);
			ServerPlayNetworking.send(a, new PielPayload(de, h.fina(), h.png()));
		}
	}

	/** La que hay que enseñar, o NINGUNA si no juega en Bedrock o ha elegido otra. */
	private static Horma.Hecha suya(UUID id) {
		Elegida e = ELEGIDAS.get(id);
		return e != null ? e.otra ? NINGUNA : de(id) : id.getMostSignificantBits() != 0 || elegida(id) ? NINGUNA : de(id);
	}

	/** La skin de quien está en línea y juega en Bedrock con la suya, o null. */
	static Fotomaton.Skin puesta(ServerPlayer j) {
		Horma.Hecha h = ELEGIDAS.containsKey(j.getUUID()) ? suya(j.getUUID()) : NINGUNA;
		return h.png().length == 0 ? null : LEIDAS.computeIfAbsent(h, x -> Fotomaton.leer(x.png(), x.fina()));
	}

	// --- La elegida --------------------------------------------------------------------------------------------------

	private static Elegida mirar(ServerPlayer j) {
		// Con la cuenta unida a la de Java, la de su perfil es la de Java: Floodgate no se la cambia.
		return new Elegida(perfil(j), j.getUUID().getMostSignificantBits() != 0 ? !perfil(j).isEmpty() : elegida(j.getUUID()));
	}

	private static String perfil(ServerPlayer j) {
		return j.getGameProfile().properties().get("textures").stream().findFirst().map(t -> t.value()).orElse("");
	}

	/** Si se ha puesto una con «/skin»: la guarda SkinRestorer. */
	public static boolean elegida(UUID id) {
		Path ficha = CalvosCraft.servidor().getWorldPath(LevelResource.ROOT).resolve("skinrestorer/" + id + ".json");
		try {
			return Files.isRegularFile(ficha) && JsonParser.parseString(Files.readString(ficha)) instanceof JsonObject o && o.has("value") && o.get("value").isJsonObject();
		} catch (IOException | RuntimeException e) {
			return false;
		}
	}

	// --- Lo guardado -------------------------------------------------------------------------------------------------

	private static Path carpeta(MinecraftServer s) {
		return s.getWorldPath(LevelResource.ROOT).resolve(CalvosCraft.ID).resolve("pieles");
	}

	private static Horma.Hecha de(UUID id) {
		return HECHAS.computeIfAbsent(id, x -> {
			for (boolean fina : new boolean[] {false, true}) {
				Path p = archivo(carpeta(CalvosCraft.servidor()), id, fina);
				try {
					if (Files.isRegularFile(p) && Files.size(p) <= MAXIMO) {
						return new Horma.Hecha(Files.readAllBytes(p), fina);
					}
				} catch (IOException e) {
					CalvosCraft.LOG.warn("No se ha podido leer {}", p, e);
				}
			}
			return NINGUNA;
		});
	}

	private static Path archivo(Path carpeta, UUID id, boolean fina) {
		return carpeta.resolve(id + (fina ? "-fina.png" : ".png"));
	}

	private static void guardar(Path carpeta, UUID id, Horma.Hecha h) {
		try {
			Files.createDirectories(carpeta);
			Files.write(archivo(carpeta, id, h.fina()), h.png());
			Files.deleteIfExists(archivo(carpeta, id, !h.fina()));
		} catch (IOException e) {
			CalvosCraft.LOG.warn("No se ha podido guardar la skin de {}", id, e);
		}
	}

	private static boolean igual(Horma.Hecha a, Horma.Hecha b) {
		return a == b || a.fina() == b.fina() && Arrays.equals(a.png(), b.png());
	}
}
