package gg.calvos.craft.juego;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.red.LauncherAuthPayload;
import gg.calvos.craft.red.LauncherClaveIncorrecta;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSource;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.network.protocol.common.ClientboundClearDialogPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;

/** Ventana de contraseña y entrada automática desde CalvosCraft Launcher. Quien comprueba y guarda la clave es EasyAuth. */
public final class Acceso {
	private static final int CLAVE_MINIMA = 4;
	private static final int CLAVE_MAXIMA = 64;
	static final String NO_COINCIDEN = "Las contraseñas no coinciden.";
	/** Ticks de margen para que EasyAuth calcule el resumen de la contraseña. */
	private static final int ESPERA = 30;
	/** Ticks entre dos skins del mismo jugador: cada una es una consulta a un servicio ajeno. */
	private static final int ENTRE_SKINS = 30 * 20;
	/** Las skins de verdad están todas aquí. Con otra dirección, cualquiera podría pedir que se descargase lo que quisiera. */
	private static final Pattern TEXTURA = Pattern.compile("https?://textures\\.minecraft\\.net/texture/([0-9a-f]{32,64})");

	/** Tick en que se mandó la última contraseña, o 0 si la ventana está esperando a que se escriba. */
	private static final Map<UUID, Integer> ABIERTAS = new HashMap<>();
	/** Contraseña que ha mandado CalvosCraft Launcher y todavía no se ha comprobado. */
	private static final Map<UUID, String> CLAVES_PENDIENTES = new HashMap<>();
	/** Quien ha entrado con la contraseña del launcher, mientras se comprueba. */
	private static final Set<UUID> DEL_LAUNCHER = new HashSet<>();
	/** Skin elegida en el launcher: se pone cuando el jugador ya ha entrado. */
	private static final Map<UUID, LauncherAuthPayload> SKINS_PENDIENTES = new HashMap<>();
	/** Tick de la última skin de cada jugador. Se conserva aunque salga: si no, bastaría con volver a entrar para pedir otra. */
	private static final Map<UUID, Integer> ULTIMA_SKIN = new HashMap<>();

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
				DEL_LAUNCHER.remove(id);
				if (ABIERTAS.remove(id) != null) {
					j.connection.send(ClientboundClearDialogPacket.INSTANCE);
				}
				if (SKINS_PENDIENTES.containsKey(id) && ahora - ULTIMA_SKIN.getOrDefault(id, -ENTRE_SKINS) >= ENTRE_SKINS) {
					aplicarSkin(j, SKINS_PENDIENTES.remove(id));
				}
			} else if (CLAVES_PENDIENTES.containsKey(id) && j.tickCount >= 5) {
				String clave = CLAVES_PENDIENTES.remove(id);
				DEL_LAUNCHER.add(id);
				entrar(j, clave, clave);
			} else if (j.level().dimension() != CalvosCraft.LIMBO) {
				Bienvenida.alLimbo(j); // A quien entra por primera vez lo dejan en la plaza; también espera arriba.
			} else if (!ABIERTAS.containsKey(id)) {
				if (j.tickCount > 20) {
					abrir(j, null);
				}
			} else if (ABIERTAS.get(id) > 0 && ahora - ABIERTAS.get(id) > ESPERA) {
				boolean registrada = Sesion.registrada(j);
				if (DEL_LAUNCHER.remove(id) && registrada && ServerPlayNetworking.canSend(j, LauncherClaveIncorrecta.TYPE)) {
					ServerPlayNetworking.send(j, new LauncherClaveIncorrecta());
				}
				abrir(j, registrada ? "Contraseña incorrecta. Inténtalo de nuevo." : "No se ha podido crear la cuenta.");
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
		}
	}

	private static void aplicarSkin(ServerPlayer j, LauncherAuthPayload skin) {
		String orden = ordenSkin(skin, skinPuesta(j));
		if (orden == null) {
			return;
		}
		MinecraftServer servidor = j.level().getServer();
		int ahora = servidor.getTickCount();
		ULTIMA_SKIN.values().removeIf(t -> ahora - t >= ENTRE_SKINS);
		ULTIMA_SKIN.put(j.getUUID(), ahora);
		// En nombre del servidor: si la pidiera el jugador, SkinRestorer le escribiría «Cargando skin…» en el chat.
		String destino = " @a[limit=1,name=\"" + j.getScoreboardName() + "\"]";
		servidor.getCommands().performPrefixedCommand(servidor.createCommandSourceStack().withSource(new SoloFallos(j)), orden + destino);
	}

	/** La orden de SkinRestorer que deja al jugador con esa skin, o null si no hay nada que cambiar. */
	private static String ordenSkin(LauncherAuthPayload skin, JsonObject puesta) {
		Matcher textura = TEXTURA.matcher(skin.skinUrl());
		String variante = "slim".equalsIgnoreCase(skin.skinVariant()) ? "slim" : "classic";
		if ("custom".equals(skin.skinSource()) && textura.matches()) {
			String url = "https://textures.minecraft.net/texture/" + textura.group(1);
			return es(puesta, "provider", "web") && es(puesta, "argument", url) && es(puesta, "variant", variante) ? null : "skin set web " + variante + " \"" + url + "\"";
		}
		if ("mojang".equals(skin.skinSource()) && skin.skinNick().matches("[A-Za-z0-9_]{3,16}")) {
			return es(puesta, "provider", "mojang") && es(puesta, "argument", skin.skinNick()) ? null : "skin set mojang " + skin.skinNick();
		}
		return "none".equals(skin.skinSource()) && puesta != null ? "skin reset" : null; // Sin skin elegida: vuelve la de su cuenta.
	}

	private static boolean es(JsonObject puesta, String campo, String valor) {
		return puesta != null && puesta.has(campo) && puesta.get(campo).isJsonPrimitive() && puesta.get(campo).getAsString().equalsIgnoreCase(valor);
	}

	/** Lo que SkinRestorer tiene guardado de este jugador, o null si nunca ha cambiado de skin. */
	private static JsonObject skinPuesta(ServerPlayer j) {
		Path ficha = j.level().getServer().getWorldPath(LevelResource.ROOT).resolve("skinrestorer/" + j.getUUID() + ".json");
		try {
			return Files.isRegularFile(ficha) ? JsonParser.parseString(Files.readString(ficha)).getAsJsonObject() : null;
		} catch (Exception e) {
			CalvosCraft.LOG.warn("No se ha podido leer la skin de {}", j.getScoreboardName(), e);
			return null;
		}
	}

	/** De lo que contesta SkinRestorer, al jugador solo le importa si ha fallado. Los fallos llegan en rojo. */
	private record SoloFallos(ServerPlayer j) implements CommandSource {
		@Override
		public void sendSystemMessage(Component mensaje) {
			if (TextColor.fromLegacyFormat(ChatFormatting.RED).equals(mensaje.getStyle().getColor())) {
				CalvosCraft.LOG.warn("No se ha podido poner la skin de {}: {}", j.getScoreboardName(), mensaje.getString());
				j.sendSystemMessage(Texto.aviso("&cNo se ha podido poner la skin que elegiste en el launcher. &7Se intentará de nuevo la próxima vez que entres."));
			}
		}

		@Override
		public boolean acceptsSuccess() {
			return false;
		}

		@Override
		public boolean acceptsFailure() {
			return true;
		}

		@Override
		public boolean shouldInformAdmins() {
			return false;
		}
	}

	private static void abrir(ServerPlayer j, String error) {
		ABIERTAS.put(j.getUUID(), 0);
		Ventanas.entrar(j, Sesion.registrada(j), error);
	}

	public static void olvidar(UUID id) {
		ABIERTAS.remove(id);
		CLAVES_PENDIENTES.remove(id);
		DEL_LAUNCHER.remove(id);
		SKINS_PENDIENTES.remove(id);
	}

	/** Botones de las ventanas propias. */
	public static void pulsar(ServerPlayer j, Identifier boton, Tag datos) {
		if (boton.equals(Ventanas.SALIR)) {
			j.connection.disconnect(Component.literal("¡Hasta luego!"));
		} else if (boton.equals(Ventanas.AMIGO) && Sesion.iniciada(j)) {
			Ventanas.amigo(j);
		} else if (boton.equals(Ventanas.BAUL) && Sesion.iniciada(j) && Viajes.enCasa(j)) {
			if (Obra.activa(j)) {
				Obra.alternar(j);
			}
			Baul.abrir(j);
		} else if (boton.equals(Ventanas.IVY) && Sesion.iniciada(j)) {
			String pregunta = datos instanceof CompoundTag t ? t.getStringOr("pregunta", "").trim() : "";
			if (pregunta.isEmpty()) {
				Ventanas.ivy(j);
			} else {
				IvyChat.preguntar(j, pregunta);
			}
		} else if (boton.equals(Ventanas.CLAVE) && Sesion.iniciada(j) && datos instanceof CompoundTag t) {
			cambiar(j, t.getStringOr("actual", ""), t.getStringOr("nueva", ""), t.getStringOr("otra", ""));
		} else if (boton.equals(Administracion.BOTON) && Sesion.iniciada(j) && datos instanceof CompoundTag t) {
			Administracion.pulsar(j, t);
		} else if (boton.equals(Ventanas.ENTRAR) && !Sesion.iniciada(j) && datos instanceof CompoundTag t) {
			entrar(j, t.getStringOr("clave", ""), t.getStringOr("otra", ""));
		}
	}

	private static void cambiar(ServerPlayer j, String actual, String nueva, String otra) {
		if (actual.isEmpty()) {
			Ventanas.contrasena(j, "Escribe tu contraseña actual.");
		} else if (nueva.length() < CLAVE_MINIMA) {
			Ventanas.contrasena(j, "Usa al menos " + CLAVE_MINIMA + " caracteres en la nueva.");
		} else if (nueva.length() > CLAVE_MAXIMA) {
			Ventanas.contrasena(j, "La contraseña es demasiado larga.");
		} else if (!nueva.equals(otra)) {
			Ventanas.contrasena(j, NO_COINCIDEN);
		} else {
			Nombres.hacer(j, "account changePassword " + entrecomillada(actual) + " " + entrecomillada(nueva));
		}
	}

	private static String entrecomillada(String clave) {
		return '"' + clave.replace("\\", "\\\\").replace("\"", "\\\"") + '"';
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
			String c = entrecomillada(clave);
			j.level().getServer().getCommands().performPrefixedCommand(j.createCommandSourceStack(), registrada ? "login " + c : "register " + c + " " + c);
		}
	}
}
