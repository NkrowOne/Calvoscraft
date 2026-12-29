package gg.calvos.craft.juego;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.red.LauncherAuthPayload;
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

/** Ventana de contraseña y entrada automática desde CalvosCraft Launcher. Quien comprueba y guarda la clave es EasyAuth. */
public final class Acceso {
	private static final int CLAVE_MINIMA = 4;
	private static final int CLAVE_MAXIMA = 64;
	static final String NO_COINCIDEN = "Las contraseñas no coinciden.";
	/** Ticks de margen para que EasyAuth calcule el resumen de la contraseña. */
	private static final int ESPERA = 30;

	/** Tick en que se mandó la última contraseña, o 0 si la ventana está esperando a que se escriba. */
	private static final Map<UUID, Integer> ABIERTAS = new HashMap<>();
	/** Contraseña que ha mandado CalvosCraft Launcher y todavía no se ha comprobado. */
	private static final Map<UUID, String> CLAVES_PENDIENTES = new HashMap<>();
	/** Skin elegida en el launcher: se pone cuando el jugador ya ha entrado. */
	private static final Map<UUID, LauncherAuthPayload> SKINS_PENDIENTES = new HashMap<>();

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
				CLAVES_PENDIENTES.remove(id);
				if (ABIERTAS.remove(id) != null) {
					j.connection.send(ClientboundClearDialogPacket.INSTANCE);
				}
				LauncherAuthPayload skinPendiente = SKINS_PENDIENTES.remove(id);
				if (skinPendiente != null) {
					aplicarSkin(j, skinPendiente);
				}
			} else if (CLAVES_PENDIENTES.containsKey(id) && j.tickCount >= 5) {
				String clave = CLAVES_PENDIENTES.remove(id);
				if (clave != null && !clave.isEmpty()) {
					entrar(j, clave, clave);
				}
			} else if (j.level().dimension() != CalvosCraft.LIMBO) {
				Bienvenida.alLimbo(j); // A quien entra por primera vez lo dejan en la plaza; también espera arriba.
			} else if (!ABIERTAS.containsKey(id)) {
				if (j.tickCount > 20) {
					abrir(j, null);
				}
			} else if (ABIERTAS.get(id) > 0 && ahora - ABIERTAS.get(id) > ESPERA) {
				abrir(j, Sesion.registrada(j) ? "Contraseña incorrecta. Inténtalo de nuevo." : "No se ha podido crear la cuenta.");
			}
		}
	}

	/** Llega de CalvosCraft Launcher, sin cifrar si la cuenta no es oficial, como cualquier contraseña escrita en la ventana. */
	public static void recibirLauncher(ServerPlayer j, LauncherAuthPayload payload) {
		if (!payload.skinSource().isEmpty() && !"default".equals(payload.skinSource())) {
			SKINS_PENDIENTES.put(j.getUUID(), payload);
		}
		if (!Sesion.iniciada(j) && !payload.password().isEmpty()) {
			CLAVES_PENDIENTES.put(j.getUUID(), payload.password());
		} else if (Sesion.iniciada(j)) {
			LauncherAuthPayload pendiente = SKINS_PENDIENTES.remove(j.getUUID());
			if (pendiente != null) {
				aplicarSkin(j, pendiente);
			}
		}
	}

	private static void aplicarSkin(ServerPlayer j, LauncherAuthPayload payload) {
		MinecraftServer server = j.level().getServer();
		if (server == null) {
			return;
		}
		String source = payload.skinSource();
		String variant = "slim".equalsIgnoreCase(payload.skinVariant()) ? "slim" : "classic";
		if ("custom".equals(source) && payload.skinUrl().startsWith("https://")) {
			String urlSegura = payload.skinUrl().replace("\"", "").replace("\\", "");
			String cmd = "skin set web " + variant + " \"" + urlSegura + "\"";
			server.getCommands().performPrefixedCommand(j.createCommandSourceStack().withSuppressedOutput(), cmd);
		} else if ("mojang".equals(source) && payload.skinNick().matches("[A-Za-z0-9_]{3,16}")) {
			String cmd = "skin set mojang " + payload.skinNick();
			server.getCommands().performPrefixedCommand(j.createCommandSourceStack().withSuppressedOutput(), cmd);
		}
	}

	private static void abrir(ServerPlayer j, String error) {
		ABIERTAS.put(j.getUUID(), 0);
		Ventanas.entrar(j, Sesion.registrada(j), error);
	}

	public static void olvidar(UUID id) {
		ABIERTAS.remove(id);
		CLAVES_PENDIENTES.remove(id);
		SKINS_PENDIENTES.remove(id);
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
			abrir(j, "Usa al menos " + CLAVE_MINIMA + " caracteres.");
		} else if (!registrada && !clave.equals(otra)) {
			abrir(j, NO_COINCIDEN);
		} else {
			ABIERTAS.put(j.getUUID(), j.level().getServer().getTickCount());
			String c = '"' + clave.replace("\\", "\\\\").replace("\"", "\\\"") + '"';
			j.level().getServer().getCommands().performPrefixedCommand(j.createCommandSourceStack(), registrada ? "login " + c : "register " + c + " " + c);
		}
	}
}
