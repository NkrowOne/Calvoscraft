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

	/** Si esta cuenta ya tiene contraseña. */
	public static boolean registrada(ServerPlayer j) {
		try {
			Object ficha = FICHA == null ? null : FICHA.invoke(j);
			String clave = ficha == null ? null : (String) ficha.getClass().getField("password").get(ficha);
			return clave != null && !clave.isEmpty();
		} catch (ReflectiveOperationException e) {
			CalvosCraft.LOG.error("No se pudo consultar EasyAuth", e);
			return true;
		}
	}
}
