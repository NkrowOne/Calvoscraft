package gg.calvos.craft.cliente;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.Modpack;
import gg.calvos.craft.ciudad.CalvosEnlaces;
import java.net.URI;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerStatusPinger;
import net.minecraft.network.chat.Component;
import net.minecraft.server.network.EventLoopGroupHolder;
import net.minecraft.util.Util;

/**
 * Sin el launcher, el modpack se actualiza a mano: el menú principal avisa de que hay otro antes de entrar.
 * La versión se lee en el estado del servidor, el mismo que enseña la lista multijugador (MinecraftServerMixin).
 */
final class AvisoVersion {
	/** Se vuelve a mirar al regresar al menú, pero no en cada visita. */
	private static final long ENTRE_CONSULTAS = 5 * 60 * 1000;
	private static final int ANCHO = 230;
	private static final ServerStatusPinger SONDA = new ServerStatusPinger();
	private static long consultado = -ENTRE_CONSULTAS;
	private static boolean hayNueva;
	private static Button boton;

	private AvisoVersion() {
	}

	static void registrar() {
		ClientTickEvents.END_CLIENT_TICK.register(mc -> SONDA.tick());
		ScreenEvents.AFTER_INIT.register((mc, pantalla, ancho, alto) -> {
			if (!(pantalla instanceof TitleScreen)) {
				return;
			}
			// Encima del logotipo, donde no hay nada más.
			boton = Button.builder(Component.literal("Nueva versión del modpack: ").append(Component.literal("Descargar").withColor(0xFFD23F)), ConfirmLinkScreen.confirmLink(pantalla, URI.create(CalvosEnlaces.OTROS_LANZADORES), true))
				.bounds((ancho - ANCHO) / 2, 5, ANCHO, 20).build();
			boton.visible = hayNueva;
			Screens.getWidgets(pantalla).add(boton);
			if (Util.getMillis() - consultado >= ENTRE_CONSULTAS) {
				consultado = Util.getMillis();
				consultar(mc);
			}
		});
	}

	/** En otro hilo, como la lista multijugador: buscar la dirección puede tardar. */
	private static void consultar(Minecraft mc) {
		ServerData datos = new ServerData("CalvosCraft", CalvosCraftCliente.DIRECCION, ServerData.Type.OTHER);
		EventLoopGroupHolder red = EventLoopGroupHolder.remote(mc.options.useNativeTransport());
		Util.nonCriticalIoPool().execute(() -> {
			// Ese hilo puede venir de otro mod y no encontrar las clases del juego: sin esto, a veces se cerraba al llegar al menú principal.
			Thread.currentThread().setContextClassLoader(AvisoVersion.class.getClassLoader());
			try {
				SONDA.pingServer(datos, () -> {}, () -> mc.execute(() -> comparar(datos.motd)), red);
			} catch (Exception e) {
				CalvosCraft.LOG.info("No se ha podido consultar la versión del modpack: {}", e.getClass().getSimpleName());
			}
		});
	}

	private static void comparar(Component descripcion) {
		String version = descripcion == null ? null : descripcion.getStyle().getInsertion(); // «modpack/juego»
		if (version != null && version.contains("/")) {
			hayNueva = !version.substring(0, version.indexOf('/')).equals(Modpack.VERSION);
			boton.visible = hayNueva;
		}
	}
}
