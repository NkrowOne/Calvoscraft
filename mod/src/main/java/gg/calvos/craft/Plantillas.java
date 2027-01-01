package gg.calvos.craft;

import com.google.common.collect.MapMaker;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.io.BufferedOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.DigestOutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Collections;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.util.Util;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import org.apache.commons.io.file.PathUtils;

/**
 * Los planos de las estructuras de los mods son de versiones anteriores del juego, que los pone al día cada vez que los
 * lee: son miles, y poner uno al día cuesta más que construirlo. Aquí se guardan ya puestos al día.
 */
public final class Plantillas {
	private static final Path RAIZ = FabricLoader.getInstance().getGameDir().resolve("cache/plantillas");
	private static final Map<String, String> ESPANOL = espanol();
	/** Cada cuántos tics se sueltan los planos que no se han pedido desde la vez anterior: diez minutos. */
	private static final int SIN_USO = 12000;
	private static Path carpeta;

	private Plantillas() {
	}

	/** Una carpeta por versión del juego: las de antes no valen. */
	private static synchronized Path carpeta() throws IOException {
		if (carpeta == null) {
			String version = Integer.toString(actual());
			Files.createDirectories(RAIZ.resolve(version));
			try (Stream<Path> hay = Files.list(RAIZ)) {
				for (Path otra : hay.filter(c -> !c.getFileName().toString().equals(version)).toList()) {
					PathUtils.delete(otra);
				}
			}
			carpeta = RAIZ.resolve(version);
		}
		return carpeta;
	}

	/**
	 * La primera vez con unos mods, se ponen al día todas sin prisa, en otro hilo. Si no, se haría con cada una cuando el mapa
	 * la necesita y, al volver a una zona a medio crear, el juego las lee en su propio hilo: varios segundos para todos.
	 */
	static void registrar() {
		ServerLifecycleEvents.SERVER_STARTED.register(s -> {
			if (s.isDedicatedServer()) {
				Thread.ofPlatform().daemon().name("Plantillas").priority(Thread.MIN_PRIORITY).start(() -> preparar(s));
			}
		});
		ServerTickEvents.END_SERVER_TICK.register(s -> {
			if (s.getTickCount() % SIN_USO == 0 && s.getStructureTemplateManager() instanceof Sueltas planos) {
				planos.calvoscraft$soltar();
			}
		});
	}

	/** Sin nadie no se crea terreno: fuera los planos que se puedan volver a leer. Vale desde cualquier hilo. */
	static void soltarTodas(MinecraftServer s) {
		if (s.getStructureTemplateManager() instanceof Sueltas planos) {
			planos.calvoscraft$soltar();
			planos.calvoscraft$soltar();
		}
	}

	/** Los planos que el juego tiene en memoria y lleva un rato sin pedir (PlantillasSinUsoMixin). */
	public interface Sueltas {
		/** @return cuántos ha soltado */
		int calvoscraft$soltar();
	}

	/** Qué planos se han pedido desde la última vez y cuáles se han leído de un archivo. */
	public static final class Uso {
		private final Set<Identifier> pedidos = ConcurrentHashMap.newKeySet();
		private final Set<StructureTemplate> leidos = Collections.newSetFromMap(new MapMaker().weakKeys().makeMap());

		public void pedida(Identifier id) {
			this.pedidos.add(id);
		}

		public void leida(StructureTemplate plano) {
			this.leidos.add(plano);
		}

		/** Suelta los que no se han pedido desde la vez anterior. Los que alguien ha rellenado en el juego se conservan. */
		public int soltar(Map<Identifier, Optional<StructureTemplate>> planos) {
			int antes = planos.size();
			planos.entrySet().removeIf(e -> !this.pedidos.contains(e.getKey()) && this.comoEnElArchivo(e.getValue()));
			this.pedidos.clear();
			return antes - planos.size();
		}

		/** El bloque de estructuras firma lo que guarda; lo leído de un archivo no lleva firma. */
		private boolean comoEnElArchivo(Optional<StructureTemplate> plano) {
			return plano.isEmpty() || this.leidos.contains(plano.get()) && "?".equals(plano.get().getAuthor());
		}
	}

	private static void preparar(MinecraftServer s) {
		try {
			String mods = FabricLoader.getInstance().getAllMods().stream().map(m -> m.getMetadata().getId() + " " + m.getMetadata().getVersion().getFriendlyString())
				.sorted().collect(Collectors.joining("\n", System.getProperty("calvoscraft.version", "") + "\n", ""));
			Path hechas = carpeta().resolve("mods.txt");
			if (Files.exists(hechas) && Files.readString(hechas).equals(mods)) {
				return;
			}
			int cuantas = 0;
			for (Resource r : new FileToIdConverter("structure", ".nbt").listMatchingResources(s.getResourceManager()).values()) {
				if (!s.isRunning()) {
					return;
				}
				long inicio = System.nanoTime();
				try (InputStream e = r.open()) {
					CompoundTag plano = NbtIo.readCompressed(e, NbtAccounter.unlimitedHeap());
					int version = NbtUtils.getDataVersion(plano, 500);
					if (version != actual() && !Files.exists(archivo(plano))) {
						guardar(archivo(plano), DataFixTypes.STRUCTURE.updateToCurrentVersion(s.getFixerUpper(), plano, version));
						cuantas++;
					}
				} catch (IOException | RuntimeException e) {
					CalvosCraft.LOG.warn("No se puede preparar una estructura: {}", e.toString());
				}
				if (s.getPlayerCount() > 0) {
					Thread.sleep((System.nanoTime() - inicio) / 1_000_000 * 2); // Con gente dentro, sin ocupar un núcleo entero.
				}
			}
			Archivos.escribir(hechas, mods);
			CalvosCraft.LOG.info("Estructuras de los mods al día: {} nuevas", cuantas);
		} catch (IOException e) {
			CalvosCraft.LOG.warn("No se pueden preparar las estructuras", e);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}

	private static int actual() {
		return SharedConstants.getCurrentVersion().dataVersion().version();
	}

	private static Path archivo(CompoundTag plano) throws IOException {
		return carpeta().resolve(huella(plano) + ".nbt");
	}

	/** @param plano tal como viene en el mod @param alDia lo pone al día; se llama solo si no se había hecho ya */
	public static CompoundTag leer(CompoundTag plano, int version, Supplier<CompoundTag> alDia) {
		CompoundTag hecho = puestaAlDia(plano, version, alDia);
		traducir(hecho.get("entities"));
		for (Tag bloque : hecho.getListOrEmpty("blocks")) {
			if (bloque instanceof CompoundTag b) {
				traducir(b.get("nbt"));
			}
		}
		return hecho;
	}

	/** Los nombres de las criaturas y de sus armas, y los libros, van escritos en inglés dentro de cada estructura: aquí se cambian por los de estructuras_es.json. */
	private static void traducir(Tag t) {
		if (t instanceof CompoundTag c) {
			for (String clave : List.copyOf(c.keySet())) {
				Tag dentro = c.get(clave);
				if (dentro instanceof StringTag(String texto)) {
					String nuestro = ESPANOL.get(texto);
					if (nuestro != null) {
						c.putString(clave, nuestro);
					}
				} else {
					traducir(dentro);
				}
			}
		} else if (t instanceof ListTag l) {
			for (int i = 0; i < l.size(); i++) {
				if (l.get(i) instanceof StringTag(String texto)) {
					String nuestro = ESPANOL.get(texto);
					if (nuestro != null) {
						l.set(i, StringTag.valueOf(nuestro));
					}
				} else {
					traducir(l.get(i));
				}
			}
		}
	}

	private static Map<String, String> espanol() {
		try (InputStream e = Plantillas.class.getResourceAsStream("/calvoscraft/estructuras_es.json")) {
			return Map.copyOf(new Gson().fromJson(new InputStreamReader(e, StandardCharsets.UTF_8), new TypeToken<Map<String, String>>() { }));
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private static CompoundTag puestaAlDia(CompoundTag plano, int version, Supplier<CompoundTag> alDia) {
		if (version == actual()) {
			return alDia.get();
		}
		Path archivo;
		try {
			archivo = archivo(plano);
			if (Files.exists(archivo)) {
				try (var e = Files.newInputStream(archivo)) {
					return NbtIo.readCompressed(e, NbtAccounter.unlimitedHeap());
				}
			}
		} catch (IOException | RuntimeException e) {
			CalvosCraft.LOG.warn("No se puede usar la copia de una estructura", e);
			return alDia.get();
		}
		CompoundTag nuevo = alDia.get();
		CompoundTag copia = nuevo.copy();
		Util.ioPool().execute(() -> guardar(archivo, copia));
		return nuevo;
	}

	private static String huella(CompoundTag plano) throws IOException {
		try {
			MessageDigest cuenta = MessageDigest.getInstance("SHA-256");
			try (DataOutputStream s = new DataOutputStream(new BufferedOutputStream(new DigestOutputStream(OutputStream.nullOutputStream(), cuenta)))) {
				NbtIo.write(plano, s);
			}
			return HexFormat.of().formatHex(cuenta.digest(), 0, 16);
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}

	private static void guardar(Path archivo, CompoundTag plano) {
		try {
			Path nuevo = Files.createTempFile(archivo.getParent(), "", ".parte");
			try (OutputStream s = Files.newOutputStream(nuevo)) {
				NbtIo.writeCompressed(plano, s);
			}
			Files.move(nuevo, archivo, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
		} catch (IOException e) {
			CalvosCraft.LOG.warn("No se puede guardar la copia de una estructura", e);
		}
	}
}
