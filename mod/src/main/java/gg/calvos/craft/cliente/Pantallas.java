package gg.calvos.craft.cliente;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.red.DesdePayload;
import gg.calvos.craft.red.PantallaPayload;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.protocol.common.ServerboundCustomClickActionPacket;
import net.minecraft.resources.Identifier;

/**
 * Las pantallas del propio juego que abren ventanas del servidor. Con cada orden se le dice desde cuál se pide: él recuerda el camino (juego/Camino.java),
 * y el «Volver» de la primera ventana regresa a esa pantalla.
 */
final class Pantallas {
	/** El número de cada una, su orden aquí, viaja en DesdePayload y en PantallaPayload. */
	enum Cual {
		INVENTARIO, PAUSA, AJUSTES, MAPA
	}

	private static final Identifier IR = Identifier.fromNamespaceAndPath(CalvosCraft.ID, "ir"), VOLVER = Identifier.fromNamespaceAndPath(CalvosCraft.ID, "volver");
	/** La última de cada una, para enseñarla como estaba. */
	private static final Map<Cual, Screen> DEJADAS = new EnumMap<>(Cual.class);

	private Pantallas() {
	}

	static void registrar() {
		PayloadTypeRegistry.clientboundPlay().register(PantallaPayload.TYPE, PantallaPayload.STREAM_CODEC);
		PayloadTypeRegistry.serverboundPlay().register(DesdePayload.TYPE, DesdePayload.STREAM_CODEC);
		ClientPlayNetworking.registerGlobalReceiver(PantallaPayload.TYPE, (m, contexto) -> regresar(m.cual()));
		ClientPlayConnectionEvents.DISCONNECT.register((conexion, mc) -> DEJADAS.clear());
	}

	private static void regresar(int cual) {
		Minecraft mc = Minecraft.getInstance();
		Cual c = cual >= 0 && cual < Cual.values().length ? Cual.values()[cual] : null;
		// El inventario se abre de nuevo: en modo creativo es otro, y sus casillas han podido cambiar.
		mc.gui.setScreen(c == Cual.INVENTARIO && mc.player != null ? new InventoryScreen(mc.player) : c == null ? null : DEJADAS.get(c));
	}

	/** Manda una orden desde la pantalla que se está viendo. */
	static void orden(Cual desde, String orden) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.getConnection() == null) {
			return;
		}
		if (ClientPlayNetworking.canSend(DesdePayload.TYPE)) {
			if (mc.gui.screen() != null) {
				DEJADAS.put(desde, mc.gui.screen());
			}
			ClientPlayNetworking.send(new DesdePayload(desde.ordinal(), orden));
		} else {
			mc.getConnection().sendCommand(orden);
		}
	}

	// ---- Desde una ventana del servidor ----

	/** @param ventana el número que le ha dado el servidor */
	static void orden(int ventana, String orden) {
		mandar(IR, datos(ventana, orden));
	}

	static void volver(int ventana) {
		mandar(VOLVER, datos(ventana, null));
	}

	/** Lo que hace un botón que no ha venido con la ventana, sino después. @param ventana su número, o null si es de un servidor que no los pone */
	static ClickEvent alPulsar(String ventana, String orden) {
		return ventana == null ? new ClickEvent.RunCommand(orden) : new ClickEvent.Custom(IR, Optional.of(datos(Integer.parseInt(ventana), orden)));
	}

	private static CompoundTag datos(int ventana, String orden) {
		CompoundTag t = new CompoundTag();
		t.putInt("_n", ventana);
		if (orden != null) {
			t.putString("_o", orden);
		}
		return t;
	}

	private static void mandar(Identifier que, CompoundTag datos) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.getConnection() != null) {
			mc.getConnection().send(new ServerboundCustomClickActionPacket(que, Optional.of(datos)));
		}
	}
}
