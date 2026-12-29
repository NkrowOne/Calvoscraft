package gg.calvos.craft.cliente;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import gg.calvos.craft.red.LauncherAuthPayload;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;

/** En el modpack: botón directo a CalvosCraft y enlace con CalvosCraft Launcher (auto-login y skin). */
public final class CalvosCraftCliente implements ClientModInitializer {
	private static final String DIRECCION = System.getProperty("calvoscraft.servidor", "calvos.gg");
	private static LauncherAuthPayload sesionLauncher;

	@Override
	public void onInitializeClient() {
		PayloadTypeRegistry.playC2S().register(LauncherAuthPayload.TYPE, LauncherAuthPayload.STREAM_CODEC);
		cargarSesionLauncher();

		ClientPlayConnectionEvents.JOIN.register((handler, sender, mc) -> {
			if (sesionLauncher != null && ClientPlayNetworking.canSend(LauncherAuthPayload.TYPE)) {
				ClientPlayNetworking.send(sesionLauncher);
			}
		});

		ScreenEvents.AFTER_INIT.register((mc, pantalla, ancho, alto) -> {
			if (!(pantalla instanceof TitleScreen)) {
				return;
			}
			Component texto = Component.literal("⚔ Entrar a CalvosCraft").withColor(0xFFD23F);
			var botones = Screens.getWidgets(pantalla);
			// Ocupa el sitio de «Un jugador», que baja a la fila de Realms.
			int y = alto / 4 + 48;
			botones.add(Button.builder(texto, b -> entrar(mc, pantalla)).bounds(ancho / 2 - 100, y - 24, 200, 20).build());
		});
	}

	private static void cargarSesionLauncher() {
		try {
			Path archivo = Minecraft.getInstance().gameDirectory.toPath()
				.resolve(".calvoscraft-launcher")
				.resolve("launch-session.json");
			if (!Files.isRegularFile(archivo)) {
				return;
			}
			String raw = Files.readString(archivo, StandardCharsets.UTF_8);
			// Borrar al instante para que la contraseña no quede en disco durante la partida.
			Files.deleteIfExists(archivo);
			JsonObject obj = JsonParser.parseString(raw).getAsJsonObject();
			String password = texto(obj, "password");
			String skinSource = texto(obj, "skin_source");
			String skinUrl = texto(obj, "skin_url");
			String skinNick = texto(obj, "skin_nick");
			String skinVariant = texto(obj, "skin_variant");
			sesionLauncher = new LauncherAuthPayload(password, skinSource, skinUrl, skinNick, skinVariant);
		} catch (Exception ignored) {
			sesionLauncher = null;
		}
	}

	private static String texto(JsonObject obj, String clave) {
		if (!obj.has(clave) || obj.get(clave).isJsonNull()) {
			return "";
		}
		return obj.get(clave).getAsString();
	}

	private static void entrar(Minecraft mc, net.minecraft.client.gui.screens.Screen pantalla) {
		ServerData datos = new ServerData("CalvosCraft", DIRECCION, ServerData.Type.OTHER);
		datos.setResourcePackStatus(ServerData.ServerPackStatus.ENABLED);
		ConnectScreen.startConnecting(pantalla, mc, ServerAddress.parseString(DIRECCION), datos, false, null);
	}
}
