package gg.calvos.craft.juego;

import gg.calvos.craft.CalvosCraft;
import java.lang.reflect.Method;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.level.ServerPlayer;

/** Pregunta a EasyAuth si un jugador ya se ha identificado, sin depender de él para compilar. */
public final class Sesion {
	private static final Method IDENTIFICADO = buscar();

	private Sesion() {
	}

	private static Method buscar() {
		if (!FabricLoader.getInstance().isModLoaded("easyauth")) {
			return null;
		}
		try {
			return Class.forName("xyz.nikitacartes.easyauth.interfaces.PlayerAuth").getMethod("easyAuth$isAuthenticated");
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
}
