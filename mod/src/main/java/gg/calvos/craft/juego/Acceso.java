package gg.calvos.craft.juego;

import gg.calvos.craft.CalvosCraft;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.ClientboundClearDialogPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** Ventana de contraseña para quien juega sin cuenta oficial. Quien comprueba y guarda la clave es EasyAuth. */
public final class Acceso {
	private static final int CLAVE_MINIMA = 4;
	private static final int CLAVE_MAXIMA = 64;
	static final String NO_COINCIDEN = "Las contraseñas no coinciden.";
	/** Ticks de margen para que EasyAuth calcule el resumen de la contraseña. */
	private static final int ESPERA = 30;

	/** Tick en que se mandó la última contraseña, o 0 si la ventana está esperando a que se escriba. */
	private static final Map<UUID, Integer> ABIERTAS = new HashMap<>();

	private Acceso() {
	}

	public static void tick(MinecraftServer servidor) {
		int ahora = servidor.getTickCount();
		if (ahora % 5 != 0) {
			return;
		}
		for (ServerPlayer j : servidor.getPlayerList().getPlayers()) {
			UUID id = j.getUUID();
			if (Sesion.iniciada(j)) {
				if (ABIERTAS.remove(id) != null) {
					j.connection.send(ClientboundClearDialogPacket.INSTANCE);
				}
			} else if (j.level().dimension() != CalvosCraft.LIMBO) {
				Bienvenida.alLimbo(j); // A quien entra por primera vez lo dejan en la plaza; también espera arriba.
			} else if (!ABIERTAS.containsKey(id)) {
				if (j.tickCount > 10) {
					abrir(j, null);
				}
			} else if (ABIERTAS.get(id) > 0 && ahora - ABIERTAS.get(id) > ESPERA) {
				abrir(j, Sesion.registrada(j) ? "Contraseña incorrecta. Inténtalo de nuevo." : "No se ha podido crear la cuenta. Inténtalo de nuevo.");
			}
		}
	}

	private static void abrir(ServerPlayer j, String error) {
		ABIERTAS.put(j.getUUID(), 0);
		Ventanas.entrar(j, Sesion.registrada(j), error);
	}

	public static void olvidar(UUID id) {
		ABIERTAS.remove(id);
	}

	/** Botones de las ventanas propias. */
	public static void pulsar(ServerPlayer j, Identifier boton, Tag datos) {
		if (boton.equals(Ventanas.SALIR)) {
			j.connection.disconnect(Component.literal("¡Hasta luego!"));
		} else if (boton.equals(Ventanas.AMIGO) && Sesion.iniciada(j)) {
			Ventanas.amigo(j);
		} else if (boton.equals(Ventanas.ENTRAR) && !Sesion.iniciada(j) && datos instanceof CompoundTag t) {
			entrar(j, t.getStringOr("clave", ""), t.getStringOr("otra", ""));
		}
	}

	private static void entrar(ServerPlayer j, String clave, String otra) {
		if (ABIERTAS.getOrDefault(j.getUUID(), 0) > 0) {
			return; // Ya hay una contraseña comprobándose.
		}
		boolean registrada = Sesion.registrada(j);
		if (clave.isEmpty()) {
			abrir(j, "Escribe tu contraseña.");
		} else if (clave.length() > CLAVE_MAXIMA) {
			abrir(j, "La contraseña es demasiado larga.");
		} else if (!registrada && clave.length() < CLAVE_MINIMA) {
			abrir(j, "Demasiado corta: usa al menos " + CLAVE_MINIMA + " caracteres.");
		} else if (!registrada && !clave.equals(otra)) {
			abrir(j, NO_COINCIDEN);
		} else {
			ABIERTAS.put(j.getUUID(), j.level().getServer().getTickCount());
			String c = '"' + clave.replace("\\", "\\\\").replace("\"", "\\\"") + '"';
			j.level().getServer().getCommands().performPrefixedCommand(j.createCommandSourceStack(), registrada ? "login " + c : "register " + c + " " + c);
		}
	}
}
