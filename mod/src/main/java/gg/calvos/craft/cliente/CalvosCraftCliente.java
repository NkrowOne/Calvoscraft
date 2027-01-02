package gg.calvos.craft.cliente;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.InputConstants;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.Modpack;
import gg.calvos.craft.red.AmigosPayload;
import gg.calvos.craft.red.BuscarPayload;
import gg.calvos.craft.red.EspaldaPayload;
import gg.calvos.craft.red.GestoPuestoPayload;
import gg.calvos.craft.red.HalladosPayload;
import gg.calvos.craft.red.LauncherAccion;
import gg.calvos.craft.red.LauncherAuthPayload;
import gg.calvos.craft.red.LauncherClaveIncorrecta;
import gg.calvos.craft.red.LauncherRechazo;
import gg.calvos.craft.red.ListaPayload;
import gg.calvos.craft.red.LugaresPayload;
import gg.calvos.craft.red.LuzPropia;
import gg.calvos.craft.red.TumbasPayload;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/** En el modpack: el menú principal entra directamente al servidor. Con CalvosCraft Launcher, además, sin escribir la contraseña y con la skin elegida. */
public final class CalvosCraftCliente implements ClientModInitializer {
	/** La misma carpeta que usa el launcher para la sesión. */
	private static final Path CARPETA_LAUNCHER = FabricLoader.getInstance().getGameDir().resolve(".calvoscraft-launcher");
	public static final String DIRECCION = System.getProperty("calvoscraft.servidor", "minecraft.calvos.gg");
	/** El apartado de Opciones > Controles. */
	static final KeyMapping.Category TECLAS = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("calvoscraft", "calvoscraft"));
	/** Abre «Mi perfil». Se cambia en Opciones > Controles. */
	private static final KeyMapping PERFIL = new KeyMapping("key.calvoscraft.perfil", InputConstants.KEY_C, TECLAS);
	private static LauncherAuthPayload sesionLauncher;
	private static boolean reabre;
	/** Si el jugador ha iniciado sesión o se ha registrado en el launcher. Vacío con un launcher anterior. */
	private static String accionLauncher = "";
	/** Si el último servidor en el que se ha entrado, o se ha intentado, es CalvosCraft. */
	private static boolean aqui;

	/** Con «Mi perfil» abierto, la misma tecla lo cierra. */
	static boolean esPerfil(KeyEvent e) {
		return PERFIL.matches(e);
	}

	@Override
	public void onInitializeClient() {
		Fijas.registrar();
		Figuras.registrar();
		Esqueletos.registrar();
		Suaves.registrar();
		Adelantos.registrar();
		AdelantoVentanas.registrar();
		PayloadTypeRegistry.clientboundPlay().register(Modpack.CANAL, Modpack.CODEC);
		ClientPlayNetworking.registerGlobalReceiver(Modpack.CANAL, (nada, contexto) -> {});
		PayloadTypeRegistry.serverboundPlay().register(LauncherAuthPayload.TYPE, LauncherAuthPayload.STREAM_CODEC);
		PayloadTypeRegistry.clientboundPlay().register(LauncherClaveIncorrecta.TYPE, LauncherClaveIncorrecta.STREAM_CODEC);
		ClientPlayNetworking.registerGlobalReceiver(LauncherClaveIncorrecta.TYPE, (nada, contexto) -> anotarRechazo("wrong_password", contexto.client().getUser().getName()));
		PayloadTypeRegistry.serverboundPlay().register(LauncherAccion.TYPE, LauncherAccion.STREAM_CODEC);
		PayloadTypeRegistry.clientboundPlay().register(LauncherRechazo.TYPE, LauncherRechazo.STREAM_CODEC);
		ClientPlayNetworking.registerGlobalReceiver(LauncherRechazo.TYPE, (rechazo, contexto) -> anotarRechazo(rechazo.motivo(), contexto.client().getUser().getName()));
		Solista.registrar();
		Partitura.registrar();
		Salida.registrar();
		Cordaje.registrar();
		Mastil.registrar();
		Vaiven.registrar();
		TecladoMusical.registrar();
		Tambaleo.registrar();
		PestanasPropias.registrar();
		Ademanes.registrar();
		Cubos.registrar();
		PayloadTypeRegistry.clientboundPlay().register(TumbasPayload.TYPE, TumbasPayload.STREAM_CODEC);
		ClientPlayNetworking.registerGlobalReceiver(TumbasPayload.TYPE, (tumbas, contexto) -> TumbasPropias.recibir(tumbas.tumbas()));
		PayloadTypeRegistry.clientboundPlay().register(ListaPayload.TYPE, ListaPayload.STREAM_CODEC);
		ClientPlayNetworking.registerGlobalReceiver(ListaPayload.TYPE, (lista, contexto) -> ListaJugadores.recibir(lista));
		PayloadTypeRegistry.clientboundPlay().register(AmigosPayload.TYPE, AmigosPayload.STREAM_CODEC);
		ClientPlayNetworking.registerGlobalReceiver(AmigosPayload.TYPE, (quienes, contexto) -> AmigosEnElMapa.recibir(quienes));
		ClientTickEvents.END_CLIENT_TICK.register(AmigosEnElMapa::tic);
		PayloadTypeRegistry.serverboundPlay().register(BuscarPayload.TYPE, BuscarPayload.STREAM_CODEC);
		PayloadTypeRegistry.clientboundPlay().register(HalladosPayload.TYPE, HalladosPayload.STREAM_CODEC);
		ClientPlayNetworking.registerGlobalReceiver(HalladosPayload.TYPE, (quienes, contexto) -> BusquedaPropia.recibir(quienes));
		GentePropia.registrar();
		Pantallas.registrar();
		PayloadTypeRegistry.clientboundPlay().register(LugaresPayload.TYPE, LugaresPayload.STREAM_CODEC);
		ClientPlayNetworking.registerGlobalReceiver(LugaresPayload.TYPE, (cuales, contexto) -> LugaresPropios.recibir(cuales));
		if (FabricLoader.getInstance().isModLoaded("xaeroworldmap") && FabricLoader.getInstance().isModLoaded("xaerominimap")) {
			MapaPropio.registrar();
		}
		if (FabricLoader.getInstance().isModLoaded("voicechat")) {
			CarasVoz.registrar();
		}
		PayloadTypeRegistry.clientboundPlay().register(EspaldaPayload.TYPE, EspaldaPayload.STREAM_CODEC);
		ClientPlayNetworking.registerGlobalReceiver(EspaldaPayload.TYPE, (quienes, contexto) -> CapaEspalda.recibir(quienes.puestas()));
		PayloadTypeRegistry.clientboundPlay().register(GestoPuestoPayload.TYPE, GestoPuestoPayload.STREAM_CODEC);
		ClientPlayNetworking.registerGlobalReceiver(GestoPuestoPayload.TYPE, (g, contexto) -> CapaEspalda.gesto(g.quien(), g.modelo(), g.gesto()));
		CapaEspalda.registrar();
		PanelMochila.registrar();
		PanelVestidor.registrar();
		RuletaPropia.registrar();
		Contenedores.registrar();
		if (FabricLoader.getInstance().isModLoaded("lambdynlights")) {
			PayloadTypeRegistry.clientboundPlay().register(LuzPropia.TYPE, LuzPropia.STREAM_CODEC);
			ClientPlayNetworking.registerGlobalReceiver(LuzPropia.TYPE, (nada, contexto) -> {});
		}
		sesionLauncher = leerSesion();
		LlaveAmigos.registrar(sesionLauncher == null ? null : CARPETA_LAUNCHER.resolve("friends-key.json"));
		KeyMappingHelper.registerKeyMapping(PERFIL);
		Tarjetas.registrar();
		Rotulos.registrar();
		TarjetaMenu.registrar(PERFIL);
		TarjetaBase.registrar();
		GuiaMapa.registrar();
		TeclaNovedades.registrar();
		AvisoVersion.registrar(sesionLauncher != null);
		InicioPropio.registrar();
		ClientTickEvents.END_CLIENT_TICK.register(ListaJugadores::tic);
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			while (PERFIL.consumeClick()) {
				// En otro servidor no existe: la tecla no hace nada.
				if (mc.getConnection() != null && mc.getConnection().getCommands().getRoot().getChild("perfil") != null) {
					mc.getConnection().sendCommand("perfil");
				}
			}
		});
		ClientPlayConnectionEvents.JOIN.register((conexion, enviar, mc) -> {
			if (sesionLauncher != null && oficial(conexion.getServerData()) && ClientPlayNetworking.canSend(LauncherAuthPayload.TYPE)) {
				if (!accionLauncher.isEmpty() && ClientPlayNetworking.canSend(LauncherAccion.TYPE)) {
					ClientPlayNetworking.send(new LauncherAccion(accionLauncher));
				}
				ClientPlayNetworking.send(sesionLauncher);
			}
		});
		Recientes recientes = new Recientes(CARPETA_LAUNCHER.resolve("recent-players.json"));
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (oficial(mc.getCurrentServer())) {
				recientes.mirar(mc);
			}
		});
		ClientPlayConnectionEvents.JOIN.register((conexion, enviar, mc) -> aqui = oficial(mc.getCurrentServer()));
		ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> recientes.guardar());
		ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> AjustesPropios.guardar());
		alSalir(() -> {
			recientes.guardar();
			ListaJugadores.recibir(null);
			TumbasPropias.recibir(List.of());
			AmigosEnElMapa.recibir(null);
			GentePropia.olvidar();
			LugaresPropios.recibir(null);
			CapaEspalda.recibir(List.of());
			PanelMochila.olvidar();
			PanelVestidor.olvidar();
			Tarjetas.vaciar();
			Rotulos.vaciar();
			TarjetaMenu.vaciar();
			BaseAtacada.vaciar();
			GuiaMapa.vaciar();
		});
	}

	/** Al dejar un servidor. El aviso llega por el hilo de la red, a veces en mitad de un fotograma: lo que usa el dibujo se vacía al terminarlo. */
	static void alSalir(Runnable que) {
		ClientPlayConnectionEvents.DISCONNECT.register((conexion, mc) -> mc.execute(que));
	}

	/** La contraseña solo se envía a CalvosCraft: cualquier otro servidor podría decir que entiende el mismo canal. */
	static boolean oficial(ServerData datos) {
		return datos != null && ServerAddress.parseString(datos.ip).getHost().equalsIgnoreCase(ServerAddress.parseString(DIRECCION).getHost());
	}

	static boolean desdeCalvosCraft() {
		return aqui;
	}

	/** Repetirla en cada entrada gastaría los intentos del jugador. El launcher lee el aviso cuando se cierra el juego y pide otra, o explica qué ocurre con la cuenta. */
	private static void anotarRechazo(String motivo, String nombre) {
		if (sesionLauncher == null) {
			return;
		}
		sesionLauncher = sesionLauncher.sinClave();
		JsonObject aviso = new JsonObject();
		aviso.addProperty(motivo, nombre);
		try {
			Files.createDirectories(CARPETA_LAUNCHER);
			Files.writeString(CARPETA_LAUNCHER.resolve("launch-result.json"), aviso.toString());
		} catch (IOException e) {
			CalvosCraft.LOG.warn("No se ha podido avisar al launcher de que la cuenta no se ha aceptado", e);
		}
	}

	static boolean conLauncher() {
		return sesionLauncher != null;
	}

	/** Si el launcher vuelve al cerrar el juego y sabe instalar lo nuevo y abrirlo otra vez. */
	static boolean launcherReabre() {
		return reabre;
	}

	/** Cierra el juego para que el launcher instale el modpack nuevo. Le deja una nota para que abra el juego otra vez, y otra para entrar al abrirse. */
	static void actualizar(Minecraft mc) {
		try {
			Files.createDirectories(CARPETA_LAUNCHER);
			for (String nota : reabre ? List.of("reopen", "rejoin") : List.of("rejoin")) {
				Files.writeString(CARPETA_LAUNCHER.resolve(nota), "");
			}
		} catch (IOException e) {
			CalvosCraft.LOG.warn("No se ha podido pedir al launcher que abra el juego otra vez", e);
		}
		mc.stop();
	}

	/** Al ver el menú principal por primera vez: si se cerró para actualizar hace poco, se entra directamente. */
	static boolean tocaVolver() {
		Path nota = CARPETA_LAUNCHER.resolve("rejoin");
		try {
			boolean reciente = Files.isRegularFile(nota) && System.currentTimeMillis() - Files.getLastModifiedTime(nota).toMillis() < 15 * 60_000;
			Files.deleteIfExists(nota);
			return reciente && sesionLauncher != null && !aqui; // Con la entrada automática del launcher ya se ha entrado
		} catch (IOException e) {
			return false;
		}
	}

	private static LauncherAuthPayload leerSesion() {
		Path archivo = CARPETA_LAUNCHER.resolve("launch-session.json");
		try {
			if (!Files.isRegularFile(archivo)) {
				return null;
			}
			String texto = Files.readString(archivo);
			Files.delete(archivo); // Lleva la contraseña: no se queda en el disco durante la partida.
			JsonObject o = JsonParser.parseString(texto).getAsJsonObject();
			accionLauncher = campo(o, "account_action");
			reabre = o.has("reopens") && o.get("reopens").getAsBoolean();
			return new LauncherAuthPayload(campo(o, "password"), campo(o, "skin_source"), campo(o, "skin_url"), campo(o, "skin_nick"), campo(o, "skin_variant"));
		} catch (Exception e) {
			CalvosCraft.LOG.warn("No se ha podido leer la sesión del launcher: {}", e.getClass().getSimpleName()); // Sin el mensaje: podría llevar parte del archivo.
			return null;
		}
	}

	private static String campo(JsonObject o, String clave) {
		return o.has(clave) && !o.get(clave).isJsonNull() ? o.get(clave).getAsString() : "";
	}

	static void entrar(Minecraft mc, net.minecraft.client.gui.screens.Screen pantalla) {
		ServerData datos = new ServerData("CalvosCraft", DIRECCION, ServerData.Type.OTHER);
		datos.setResourcePackStatus(ServerData.ServerPackStatus.ENABLED);
		aqui = true;
		ConnectScreen.startConnecting(pantalla, mc, ServerAddress.parseString(DIRECCION), datos, false, null);
	}
}
