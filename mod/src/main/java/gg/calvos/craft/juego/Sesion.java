package gg.calvos.craft.juego;

import gg.calvos.craft.CalvosCraft;
import java.lang.reflect.Method;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.level.ServerPlayer;

/** Pregunta a EasyAuth si un jugador ya se ha identificado, sin depender de él para compilar. */
public final class Sesion {
	private static final Method IDENTIFICADO = buscar("easyAuth$isAuthenticated");
	private static final Method FICHA = buscar("easyAuth$getPlayerEntryV1");

	private Sesion() {
	}

	private static Method buscar(String metodo) {
		if (!FabricLoader.getInstance().isModLoaded("easyauth")) {
			return null;
		}
		try {
			return Class.forName("xyz.nikitacartes.easyauth.interfaces.PlayerAuth").getMethod(metodo);
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException("Esta versión de EasyAuth no es compatible con CalvosCraft", e);
		}
	}

	public static boolean iniciada(ServerPlayer j) {
		if (IDENTIFICADO == null) {
			return true;
		}
		try {
			return (boolean) IDENTIFICADO.invoke(j);
		} catch (ReflectiveOperationException e) {
			CalvosCraft.LOG.error("No se pudo consultar EasyAuth", e);
			return false;
		}
	}

	/** Si la cuenta con este nombre entra con contraseña, aunque no esté conectada. Las oficiales y las de Bedrock no tienen. */
	static boolean conClave(String nombre) {
		String clave = guardada(nombre);
		return clave != null && !clave.isEmpty();
	}

	/** El resumen de su contraseña, que cambia con ella; vacío si no tiene, y null si no se puede consultar. No enviarlo nunca a nadie. */
	static String guardada(String nombre) {
		if (IDENTIFICADO == null) {
			return "";
		}
		try {
			Object base = Class.forName("xyz.nikitacartes.easyauth.EasyAuth").getField("DB").get(null);
			return clave(Class.forName("xyz.nikitacartes.easyauth.storage.database.DbApi").getMethod("getUserData", String.class).invoke(base, nombre));
		} catch (ReflectiveOperationException e) {
			CalvosCraft.LOG.error("No se pudo consultar EasyAuth", e);
			return null;
		}
	}

	/** Lo mismo, de alguien conectado: sin leer el disco. */
	static String guardada(ServerPlayer j) {
		try {
			return FICHA == null ? "" : clave(FICHA.invoke(j));
		} catch (ReflectiveOperationException e) {
			CalvosCraft.LOG.error("No se pudo consultar EasyAuth", e);
			return null;
		}
	}

	private static String clave(Object ficha) throws ReflectiveOperationException {
		String clave = ficha == null ? null : (String) ficha.getClass().getField("password").get(ficha);
		return clave == null ? "" : clave;
	}

	/** Si esta cuenta ya tiene contraseña. */
	public static boolean registrada(ServerPlayer j) {
		String clave = guardada(j);
		return clave == null || !clave.isEmpty();
	}

	/** La contraseña cifrada de esta cuenta, o {@code null} si no tiene o no se puede consultar. */
	static String cifrada(ServerPlayer j) {
		try {
			Object ficha = FICHA == null ? null : FICHA.invoke(j);
			return ficha == null ? null : (String) ficha.getClass().getField("password").get(ficha);
		} catch (ReflectiveOperationException e) {
			CalvosCraft.LOG.error("No se pudo consultar EasyAuth", e);
			return null;
		}
	}

	/** Las contraseñas erróneas seguidas que EasyAuth lleva contadas; al llegar al límite cierra la entrada y vuelve a cero. */
	static long fallos(ServerPlayer j) {
		try {
			Object ficha = FICHA == null ? null : FICHA.invoke(j);
			return ficha == null ? 0 : ficha.getClass().getField("loginTries").getLong(ficha);
		} catch (ReflectiveOperationException e) {
			CalvosCraft.LOG.error("No se pudo consultar EasyAuth", e);
			return 0;
		}
	}

	static void fallos(ServerPlayer j, long cuantos) {
		try {
			Object ficha = FICHA == null ? null : FICHA.invoke(j);
			if (ficha != null) {
				ficha.getClass().getField("loginTries").setLong(ficha, cuantos);
			}
		} catch (ReflectiveOperationException e) {
			CalvosCraft.LOG.error("No se pudo consultar EasyAuth", e);
		}
	}

	/** Lento a propósito: no llamar desde el hilo del juego. */
	static boolean coincide(String clave, String cifrada) {
		try {
			return (boolean) Class.forName("xyz.nikitacartes.easyauth.utils.hashing.HasherBCrypt")
				.getMethod("verify", char[].class, String.class).invoke(null, clave.toCharArray(), cifrada);
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}
}
