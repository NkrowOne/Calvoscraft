package gg.calvos.craft.cliente;

import gg.calvos.craft.Modpack;
import net.fabricmc.api.ClientModInitializer;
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

/** En el modpack: el menú principal entra directamente al servidor. */
public final class CalvosCraftCliente implements ClientModInitializer {
	private static final String DIRECCION = System.getProperty("calvoscraft.servidor", "minecraft.calvos.gg");

	@Override
	public void onInitializeClient() {
		PayloadTypeRegistry.clientboundPlay().register(Modpack.CANAL, Modpack.CODEC);
		ClientPlayNetworking.registerGlobalReceiver(Modpack.CANAL, (nada, contexto) -> {});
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

	private static void entrar(Minecraft mc, net.minecraft.client.gui.screens.Screen pantalla) {
		ServerData datos = new ServerData("CalvosCraft", DIRECCION, ServerData.Type.OTHER);
		datos.setResourcePackStatus(ServerData.ServerPackStatus.ENABLED);
		ConnectScreen.startConnecting(pantalla, mc, ServerAddress.parseString(DIRECCION), datos, false, null);
	}
}
