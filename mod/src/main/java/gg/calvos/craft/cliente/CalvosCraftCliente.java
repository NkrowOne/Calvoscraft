package gg.calvos.craft.cliente;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.InputConstants;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.Modpack;
import gg.calvos.craft.ciudad.CalvosEnlaces;
import gg.calvos.craft.mixin.TitleScreenAccessor;
import gg.calvos.craft.red.AmigosPayload;
import gg.calvos.craft.red.BuscarPayload;
import gg.calvos.craft.red.EspaldaPayload;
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
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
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
	/** En una ventana más baja que esto, la frase amarilla del menú taparía el botón. */
	private static final int SIN_FRASE = 290;
	/** El apartado de Opciones > Controles. */
	static final KeyMapping.Category TECLAS = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("calvoscraft", "calvoscraft"));
	/** Abre «Mi perfil». Se cambia en Opciones > Controles. */
	private static final KeyMapping PERFIL = new KeyMapping("key.calvoscraft.perfil", InputConstants.KEY_C, TECLAS);
	private static LauncherAuthPayload sesionLauncher;
	/** Si el jugador ha iniciado sesión o se ha registrado en el launcher. Vacío con un launcher anterior. */
	private static String accionLauncher = "";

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
		Cordaje.registrar();
		Vaiven.registrar();
		TecladoMusical.registrar();
		Tambaleo.registrar();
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
		CapaEspalda.registrar();
		PanelMochila.registrar();
		Contenedores.registrar();
		Pausa.registrar();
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
		if (sesionLauncher == null) {
			AvisoVersion.registrar(); // El launcher actualiza el modpack antes de abrir el juego.
		}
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
		ClientPlayConnectionEvents.DISCONNECT.register((conexion, mc) -> {
			recientes.guardar();
			ListaJugadores.recibir(null);
			TumbasPropias.recibir(List.of());
			AmigosEnElMapa.recibir(null);
			GentePropia.olvidar();
			LugaresPropios.recibir(null);
			CapaEspalda.recibir(List.of());
			PanelMochila.olvidar();
			Tarjetas.vaciar();
			Rotulos.vaciar();
			TarjetaMenu.vaciar();
			BaseAtacada.vaciar();
			GuiaMapa.vaciar();
		});
		ScreenEvents.AFTER_INIT.register((mc, pantalla, ancho, alto) -> {
			if (!(pantalla instanceof TitleScreen)) {
				return;
			}
			Component texto = Component.literal("⚔ Entrar a CalvosCraft").withColor(0xFFD23F);
			var botones = Screens.getWidgets(pantalla);
			// Ocupa el sitio de «Un jugador», que baja a la fila de Realms.
			int y = alto / 4 + 48;
			if (alto < SIN_FRASE) {
				((TitleScreenAccessor) pantalla).calvoscraft$setSplash(null);
			}
			botones.add(Button.builder(texto, b -> entrar(mc, pantalla)).bounds(ancho / 2 - 100, y - 24, 200, 20).build());
			// Discord ocupa el sitio de Realms, que no se usa aquí. Sus avisos (noticias, invitaciones, prueba gratuita) se dibujan aparte, encima de esa fila: se retiran también.
			((TitleScreenAccessor) pantalla).calvoscraft$setRealmsNotificationsScreen(null);
			botones.stream().filter(b -> b.getMessage().equals(Component.translatable("menu.online"))).findFirst().ifPresent(realms ->
				botones.set(botones.indexOf(realms), Button.builder(Component.literal("\ue00b Discord"), ConfirmLinkScreen.confirmLink(pantalla, URI.create(CalvosEnlaces.DISCORD), true)).bounds(realms.getX(), realms.getY(), realms.getWidth(), realms.getHeight()).build()));
		});
	}

	/** La contraseña solo se envía a CalvosCraft: cualquier otro servidor podría decir que entiende el mismo canal. */
	static boolean oficial(ServerData datos) {
		return datos != null && ServerAddress.parseString(datos.ip).getHost().equalsIgnoreCase(ServerAddress.parseString(DIRECCION).getHost());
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
			return new LauncherAuthPayload(campo(o, "password"), campo(o, "skin_source"), campo(o, "skin_url"), campo(o, "skin_nick"), campo(o, "skin_variant"));
		} catch (Exception e) {
			CalvosCraft.LOG.warn("No se ha podido leer la sesión del launcher: {}", e.getClass().getSimpleName()); // Sin el mensaje: podría llevar parte del archivo.
			return null;
		}
	}

	private static String campo(JsonObject o, String clave) {
		return o.has(clave) && !o.get(clave).isJsonNull() ? o.get(clave).getAsString() : "";
	}

	private static void entrar(Minecraft mc, net.minecraft.client.gui.screens.Screen pantalla) {
		ServerData datos = new ServerData("CalvosCraft", DIRECCION, ServerData.Type.OTHER);
		datos.setResourcePackStatus(ServerData.ServerPackStatus.ENABLED);
		ConnectScreen.startConnecting(pantalla, mc, ServerAddress.parseString(DIRECCION), datos, false, null);
	}
}
