package gg.calvos.craft.cliente;

import com.google.common.cache.Cache;
import gg.calvos.craft.CalvosCraft;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.Util;

/**
 * Lo que necesita cada ventana la primera vez que se abre: sus imágenes, sus letras y sus clases. Sin esto, la primera vez había un tirón de 20 a 70 ms (RELEVO.md, «Rendimiento de las esculturas»).
 * Las imágenes se leen en otros hilos mientras el juego arranca; las letras, unas pocas por tic al entrar.
 */
public final class AdelantoVentanas {
	/** Las carpetas de textures/gui con imágenes sueltas. Las de las máquinas de la suerte ocupan mucho y se ven poco: esperan a que se abran. */
	private static final List<String> CARPETAS = List.of("aura", "boton", "escena", "foto", "guia", "hud", "lista", "mastil", "mochila", "monedas", "recipiente", "recipiente/figura", "titulo", "ventana");
	private static final String[] LETRAS = {"gruesa_13", "fina_12", "gruesa_10", "fina_10", "gruesa_15", "gruesa_18", "gruesa_21", "fina_14"};
	private static final String SIGNOS = "aábcdeéfghiíjklmnñoópqrstuúvwxyzAÁBCDEÉFGHIÍJKLMNÑOÓPQRSTUÚVWXYZ0123456789.,:;()%¿?¡!·-+/«»¤×";
	private static final String VANILLA = "net.minecraft.client.gui.screens.";
	private static final List<String> INVENTARIO = List.of("inventory.ContainerScreen", "recipebook.RecipeBookComponent$TabInfo", "recipebook.RecipeBookPage", "recipebook.RecipeButton", "recipebook.OverlayRecipeComponent", "recipebook.GhostSlots", "recipebook.GhostSlots$GhostSlot", "recipebook.SlotSelectTime", "recipebook.RecipeBookTabButton",
		"inventory.CreativeModeInventoryScreen$ItemPickerMenu", "inventory.CreativeModeInventoryScreen$CustomCreativeSlot", "options.VideoSettingsScreen", "packs.PackSelectionScreen", "telemetry.TelemetryInfoScreen");
	/** La lista de objetos de JEI, que se prepara al abrir el inventario. */
	private static final List<String> JEI = List.of("gui/overlay", "gui/overlay/ingredients", "gui/overlay/bookmarks", "gui/overlay/history", "gui/ghost", "gui/elements", "common/gui/elements", "api/gui/handlers", "api/ingredients/rendering", "gui/input", "gui/util", "common/input", "common/util");
	/** El mapa grande de Xaero, que la primera vez tardaba 42 ms en abrirse. */
	private static final List<String> MAPA = List.of("gui", "controls", "icon", "mods/gui", "radar/tracker", "graphics/renderer/multitexture", "element/render", "entity/util", "misc");
	/** Lo que carga Litematica al cambiar el primer bloque de los alrededores: 25 ms en mitad de la partida. */
	private static final String LITEMATICA = "fi.dy.masa.litematica.schematic.verifier.SchematicVerifier";
	private static final int POR_TIC = 8, ESPERA = 40;
	/** Los tics en los que se ensayan los cubos del teletransporte: con la pantalla de carga delante y otra vez cuando ya ha llegado la skin, que puede traer otro modelo. */
	private static final List<Integer> ENSAYOS = List.of(10, 60);
	/** Los tics en los que se vacía lo que JEI ya da por caducado. */
	private static final List<Integer> LIMPIEZAS = List.of(60, 200, 600);
	private static int tics = -1, escrito;
	/** Los tamaños de letra que se usan en esta pantalla: el de los menús y el de las ventanas con objetos, que muchas veces es el mismo. */
	private static List<Integer> tamanos = List.of();

	private AdelantoVentanas() {
	}

	static void registrar() {
		ClientLifecycleEvents.CLIENT_STARTED.register(mc -> {
			clase(VANILLA + "MenuScreens", true);
			clase(VANILLA + "inventory.InventoryScreen", true);
			clase(VANILLA + "inventory.EffectsInInventory", true);
			Util.nonCriticalIoPool().execute(AdelantoVentanas::clases);
		});
		ResourceLoader.get(PackType.CLIENT_RESOURCES).registerReloadListener(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "letras"), (ResourceManagerReloadListener) r -> {
			Pintor.olvidar();
			escrito = 0;
		});
		ClientPlayConnectionEvents.JOIN.register((conexion, enviar, mc) -> tics = 0);
		CalvosCraftCliente.alSalir(() -> tics = -1);
		ClientTickEvents.END_CLIENT_TICK.register(AdelantoVentanas::tic);
	}

	/** Antes de la primera carga de recursos, que las prepara con las demás: con el juego en marcha, cada una se lee y se descomprime en mitad de un fotograma. */
	public static void imagenes(TextureManager texturas) {
		for (String c : CARPETAS) {
			recorrer(CalvosCraft.ID, "assets/calvoscraft/textures/gui/" + c, ".png", f -> texturas.registerForNextReload(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "textures/gui/" + c + "/" + f)));
		}
	}

	/** Solo cargarlas, sin ponerlas en marcha: eso último, en su hilo. Salvo la de las monedas, que solo lee sus medidas y las de la ciudad. */
	private static void clases() {
		clase("gg.calvos.craft.cliente.Monedas", true);
		INVENTARIO.forEach(c -> clase(VANILLA + c, false));
		paquete(CalvosCraft.ID, "gg/calvos/craft/cliente");
		JEI.forEach(c -> paquete("jei", "mezz/jei/" + c));
		MAPA.forEach(c -> paquete("xaeroworldmap", "xaero/map/" + c));
		clase(LITEMATICA, false);
	}

	private static void paquete(String mod, String carpeta) {
		recorrer(mod, carpeta, ".class", f -> clase(carpeta.replace('/', '.') + "." + f.substring(0, f.length() - 6), false));
	}

	private static void clase(String cual, boolean marcha) {
		try {
			Class.forName(cual, marcha, AdelantoVentanas.class.getClassLoader());
		} catch (ClassNotFoundException | LinkageError e) {
			CalvosCraft.LOG.debug("No se ha podido adelantar {}", cual, e);
		}
	}

	/** Los archivos de un mod que hay en esa carpeta, sin las que tenga dentro. */
	private static void recorrer(String mod, String carpeta, String acaba, Consumer<String> que) {
		Path raiz = FabricLoader.getInstance().getModContainer(mod).flatMap(m -> m.findPath(carpeta)).orElse(null);
		if (raiz == null) {
			return;
		}
		try (Stream<Path> s = Files.list(raiz)) {
			s.map(f -> f.getFileName().toString()).filter(f -> f.endsWith(acaba)).forEach(que);
		} catch (IOException | UncheckedIOException e) {
			CalvosCraft.LOG.warn("No se ha podido preparar {}", carpeta, e);
		}
	}

	private static void tic(Minecraft mc) {
		if (tics < 0 || mc.player == null) {
			return;
		}
		tics++;
		if (LIMPIEZAS.contains(tics) && mc.gui.screen() == null) {
			Util.backgroundExecutor().execute(AdelantoVentanas::limpiarJei);
		}
		if (ENSAYOS.contains(tics)) {
			Cubos.ensayar(mc.player);
		}
		if (tics > ESPERA) {
			letras(mc);
		}
	}

	/** Cada letra se dibuja en la gráfica la primera vez que se mide o se escribe. Con otro tamaño de ventana son otras. */
	private static void letras(Minecraft mc) {
		List<Integer> ahora = Stream.of(Pintor.tamano(mc.getWindow()), Pintor.tamanoEnPuntos(mc.getWindow())).distinct().toList();
		if (!ahora.equals(tamanos)) {
			tamanos = ahora;
			escrito = 0;
		}
		int cada = LETRAS.length * SIGNOS.length();
		if (escrito < tamanos.size() * cada) {
			int desde = escrito % SIGNOS.length(), hasta = Math.min(SIGNOS.length(), desde + POR_TIC);
			mc.font.width(Pintor.letra(LETRAS[escrito % cada / SIGNOS.length()], tamanos.get(escrito / cada), SIGNOS.substring(desde, hasta)));
			escrito += hasta - desde;
		}
	}

	/** JEI guarda un segundo cada objeto de su lista y borra los miles que caducan al volver a mirarla: 45 ms al abrir el inventario por primera vez. Aquí se borran en otro hilo. */
	private static void limpiarJei() {
		try {
			var guardado = Class.forName("mezz.jei.common.ingredients.itemStacks.TypedItemStack").getDeclaredField("CACHE");
			guardado.setAccessible(true);
			((Cache<?, ?>) guardado.get(null)).cleanUp();
		} catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
			// Sin JEI o con otra versión no hay nada que limpiar.
		}
	}
}
