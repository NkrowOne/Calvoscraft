package gg.calvos.craft.juego;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.red.LauncherAccion;
import gg.calvos.craft.red.LauncherAuthPayload;
import gg.calvos.craft.red.LauncherClaveIncorrecta;
import gg.calvos.craft.red.LauncherRechazo;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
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
	/** En la ventana van aparte de la casilla: no cabrían en ella. */
	static final String OCUPADO = "&eEste nombre ya tiene una cuenta. &fSi es tuya, introduce su contraseña. Si no, sal y elige otro nombre en el launcher.";
	private static final String NO_EXISTE = "&eNo existe ninguna cuenta con este nombre. &fSi está mal escrito, sal y corrígelo en el launcher. Si aún no tienes cuenta, créala aquí.";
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
	/** «login» o «register», según lo que haya elegido en el launcher. Un launcher anterior no lo dice. */
	private static final Map<UUID, String> ACCIONES = new HashMap<>();
	/** Quien ha iniciado sesión en el launcher con un nombre sin cuenta: la ventana se lo explica. */
	private static final Set<UUID> SIN_CUENTA = new HashSet<>();
	/** Skin elegida en el launcher: se pone cuando el jugador ya ha entrado. */
	private static final Map<UUID, LauncherAuthPayload> SKINS_PENDIENTES = new HashMap<>();
	/** Quienes han abierto el juego con CalvosCraft Launcher: todas sus versiones se presentan al entrar, también con cuenta oficial. */
	private static final Set<UUID> CON_LAUNCHER = ConcurrentHashMap.newKeySet();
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
				ACCIONES.remove(id);
				if (SIN_CUENTA.remove(id)) {
					claveIncorrecta(j); // La ha creado en la ventana: el launcher no conoce la contraseña.
				}
				if (ABIERTAS.remove(id) != null) {
					j.connection.send(ClientboundClearDialogPacket.INSTANCE);
				}
				if (SKINS_PENDIENTES.containsKey(id) && ahora - ULTIMA_SKIN.getOrDefault(id, -ENTRE_SKINS) >= ENTRE_SKINS) {
					aplicarSkin(j, SKINS_PENDIENTES.remove(id));
				}
			} else if (CLAVES_PENDIENTES.containsKey(id) && j.tickCount >= 5) {
				String clave = CLAVES_PENDIENTES.remove(id);
				if (LauncherAccion.ENTRAR.equals(ACCIONES.get(id)) && !Sesion.registrada(j)) {
					SIN_CUENTA.add(id); // Un nombre mal escrito no debe convertirse en una cuenta nueva.
					rechazar(j, LauncherRechazo.SIN_CUENTA);
					ABIERTAS.remove(id); // Si el equipo es lento, la ventana ya está abierta sin la explicación: se abre de nuevo.
				} else {
					DEL_LAUNCHER.add(id);
					entrar(j, clave, clave);
				}
			} else if (j.level().dimension() != CalvosCraft.LIMBO) {
				Bienvenida.alLimbo(j); // A quien entra por primera vez lo dejan en la plaza; también espera arriba.
				ABIERTAS.remove(id, 0); // Cambiar de mundo cierra la ventana: arriba se abre otra vez.
			} else if (!ABIERTAS.containsKey(id)) {
				if (j.tickCount > 20) {
					abrir(j, null);
				}
			} else if (ABIERTAS.get(id) > 0 && ahora - ABIERTAS.get(id) > ESPERA && !Contrasenas.comprobando(id)) {
				boolean registrada = Sesion.registrada(j);
				boolean ocupado = false;
				if (DEL_LAUNCHER.remove(id) && registrada) {
					ocupado = LauncherAccion.REGISTRAR.equals(ACCIONES.get(id));
					if (ocupado) {
						rechazar(j, LauncherRechazo.OCUPADO);
					} else {
						claveIncorrecta(j);
					}
				}
				abrir(j, ocupado ? OCUPADO : registrada ? "Contraseña incorrecta. Inténtalo de nuevo." : "No se ha podido crear la cuenta.");
			}
		}
	}

	private static void claveIncorrecta(ServerPlayer j) {
		if (ServerPlayNetworking.canSend(j, LauncherClaveIncorrecta.TYPE)) {
			ServerPlayNetworking.send(j, new LauncherClaveIncorrecta());
		}
	}

	private static void rechazar(ServerPlayer j, String motivo) {
		if (ServerPlayNetworking.canSend(j, LauncherRechazo.TYPE)) {
			ServerPlayNetworking.send(j, new LauncherRechazo(motivo));
		}
	}

	public static void recibirAccion(ServerPlayer j, String accion) {
		if (!Sesion.iniciada(j)) {
			ACCIONES.put(j.getUUID(), accion);
		}
	}

	/** Llega de CalvosCraft Launcher, sin cifrar si la cuenta no es oficial, como cualquier contraseña escrita en la ventana. */
	public static void recibirLauncher(ServerPlayer j, LauncherAuthPayload payload) {
		CON_LAUNCHER.add(j.getUUID());
		if (!payload.skinSource().isEmpty() && !"default".equals(payload.skinSource())) {
			SKINS_PENDIENTES.put(j.getUUID(), payload);
		}
		if (!Sesion.iniciada(j) && !payload.password().isEmpty()) {
			CLAVES_PENDIENTES.put(j.getUUID(), payload.password());
		}
	}

	static boolean conLauncher(ServerPlayer j) {
		return CON_LAUNCHER.contains(j.getUUID());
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
		boolean registrada = Sesion.registrada(j);
		String aviso = OCUPADO.equals(error) ? OCUPADO : !registrada && SIN_CUENTA.contains(j.getUUID()) ? NO_EXISTE : null;
		Ventanas.entrar(j, registrada, aviso, OCUPADO.equals(error) ? null : error);
	}

	public static void olvidar(UUID id) {
		ABIERTAS.remove(id);
		CLAVES_PENDIENTES.remove(id);
		DEL_LAUNCHER.remove(id);
		SKINS_PENDIENTES.remove(id);
		CON_LAUNCHER.remove(id);
		ACCIONES.remove(id);
		SIN_CUENTA.remove(id);
		Camino.olvidar(id);
	}

	/** Botones de las ventanas propias. Lo que abran viene de la ventana en la que están. */
	public static void pulsar(ServerPlayer j, Identifier boton, Tag datos) {
		Camino.pulsar(j, boton, datos, () -> atender(j, boton, datos));
	}

	private static void atender(ServerPlayer j, Identifier boton, Tag datos) {
		if (boton.equals(Ventanas.SALIR)) {
			j.connection.disconnect(Component.literal("¡Hasta luego!"));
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
		} else if (boton.equals(Ventanas.MODPACK) && Sesion.iniciada(j)) {
			Ventanas.sinModpack(j, datos instanceof CompoundTag t && t.getBooleanOr("bienvenida", false));
		} else if (boton.equals(Ventanas.BIENVENIDA) && Sesion.iniciada(j) && Seguimiento.estrena(j)) {
			Ventanas.bienvenida(j);
		} else if (boton.equals(Ventanas.CLAVE) && Sesion.iniciada(j) && datos instanceof CompoundTag t) {
			cambiar(j, t.getStringOr("actual", ""), t.getStringOr("nueva", ""), t.getStringOr("otra", ""));
		} else if (boton.equals(Presentacion.BOTON) && Sesion.iniciada(j) && datos instanceof CompoundTag t) {
			Presentacion.pulsar(j, t);
		} else if (boton.equals(VentanaDeMenu.TOCAR) && Sesion.iniciada(j) && datos instanceof CompoundTag t) {
			Botonera.tocar(j, t);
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
