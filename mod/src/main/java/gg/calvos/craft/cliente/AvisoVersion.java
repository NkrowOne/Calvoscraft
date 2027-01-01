package gg.calvos.craft.cliente;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.Modpack;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerStatusPinger;
import net.minecraft.network.chat.Component;
import net.minecraft.server.network.EventLoopGroupHolder;
import net.minecraft.util.Util;

/**
 * Lo que el servidor cuenta de sí mismo al menú principal: cuánta gente hay y, sin el launcher, si hay otra versión del modpack, que entonces se actualiza a mano.
 * Se lee en el estado del servidor, el mismo que enseña la lista multijugador; la versión la pone MinecraftServerMixin.
 */
final class AvisoVersion {
	/** Se vuelve a mirar al regresar al menú, pero no en cada visita. */
	private static final long ENTRE_CONSULTAS = 60 * 1000;
	private static final ServerStatusPinger SONDA = new ServerStatusPinger();
	private static long consultado = -ENTRE_CONSULTAS;
	private static boolean hayNueva, sinLauncher;
	private static int gente;
	private static BotonPropio boton;

	private AvisoVersion() {
	}

	/** @param conLauncher el launcher actualiza el modpack antes de abrir el juego */
	static void registrar(boolean conLauncher) {
		sinLauncher = !conLauncher;
		ClientTickEvents.END_CLIENT_TICK.register(mc -> SONDA.tick());
	}

	/** Al abrir el menú principal. @param aviso el que sale si hay otra versión */
	static void avisar(Minecraft mc, BotonPropio aviso) {
		boton = aviso;
		boton.visible = hayNueva;
		if (Util.getMillis() - consultado >= ENTRE_CONSULTAS) {
			consultado = Util.getMillis();
			consultar(mc);
		}
	}

	/** Vacío si no hay nadie o si el servidor no ha contestado. */
	static String conectados() {
		return gente == 0 ? "" : gente == 1 ? "1 jugador conectado" : gente + " jugadores conectados";
	}

	/** En otro hilo, como la lista multijugador: buscar la dirección puede tardar. */
	private static void consultar(Minecraft mc) {
		ServerData datos = new ServerData("CalvosCraft", CalvosCraftCliente.DIRECCION, ServerData.Type.OTHER);
		EventLoopGroupHolder red = EventLoopGroupHolder.remote(mc.options.useNativeTransport());
		Util.nonCriticalIoPool().execute(() -> {
			// Ese hilo puede venir de otro mod y no encontrar las clases del juego: sin esto, a veces se cerraba al llegar al menú principal.
			Thread.currentThread().setContextClassLoader(AvisoVersion.class.getClassLoader());
			try {
				SONDA.pingServer(datos, () -> {}, () -> mc.execute(() -> {
					gente = datos.players == null ? 0 : datos.players.online();
					comparar(datos.motd);
				}), red);
			} catch (Exception e) {
				CalvosCraft.LOG.info("No se ha podido consultar la versión del modpack: {}", e.getClass().getSimpleName());
			}
		});
	}

	private static void comparar(Component descripcion) {
		String version = descripcion == null ? null : descripcion.getStyle().getInsertion(); // «modpack/juego»
		if (sinLauncher && version != null && version.contains("/")) {
			hayNueva = !version.substring(0, version.indexOf('/')).equals(Modpack.VERSION);
			boton.visible = hayNueva;
		}
	}
}
