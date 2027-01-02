package gg.calvos.craft.juego;

import gg.calvos.craft.CalvosCraft;
import java.lang.reflect.Method;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

/**
 * Todos entran visibles, también los administradores: el modo invisible dura hasta que se sale.
 * EasyAuth oculta a cada jugador mientras escribe su contraseña; el aviso de que ha entrado espera a que termine, porque si no
 * los jugadores no lo reciben y los administradores leen «(oculto)».
 */
public final class Visible {
	private static final Method ESTA = buscar("vanish", "me.drex.vanish.api.VanishAPI", "isVanished", Entity.class);
	private static final Method PONER = buscar("vanish", "me.drex.vanish.api.VanishAPI", "setVanish", ServerPlayer.class, boolean.class);
	private static final Method TEXTO = buscar("solstice", "me.alexdevs.solstice.modules.styling.formatters.ConnectionActivityFormatter", "onJoin", ServerPlayer.class);
	/** Los que han llegado sin identificarse: aún no se ha avisado de que han entrado. */
	private static final Set<UUID> SIN_AVISAR = new HashSet<>();

	private Visible() {
	}

	private static Method buscar(String mod, String clase, String metodo, Class<?>... datos) {
		if (!FabricLoader.getInstance().isModLoaded(mod)) {
			return null;
		}
		try {
			return Class.forName(clase).getMethod(metodo, datos);
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException("Esta versión de " + mod + " no es compatible con CalvosCraft", e);
		}
	}

	/** Antes de que EasyAuth apunte cómo estaba, y otra vez cuando ya se ha identificado. */
	public static void mostrar(ServerPlayer j) {
		if (PONER == null) {
			return;
		}
		try {
			if ((boolean) ESTA.invoke(null, j)) {
				PONER.invoke(null, j, false);
			}
		} catch (ReflectiveOperationException e) {
			CalvosCraft.LOG.error("No se pudo mostrar a {}", j.getScoreboardName(), e);
		}
	}

	/** Un administrador en modo invisible, o quien aún no se ha identificado. */
	public static boolean oculto(ServerPlayer j) {
		try {
			return ESTA != null && (boolean) ESTA.invoke(null, j);
		} catch (ReflectiveOperationException e) {
			CalvosCraft.LOG.error("No se sabe si {} está oculto", j.getScoreboardName(), e);
			return true;
		}
	}

	public static void alEntrar(ServerPlayer j, Runnable aviso) {
		if (Sesion.iniciada(j)) {
			aviso.run();
		} else {
			SIN_AVISAR.add(j.getUUID());
		}
	}

	static void identificado(ServerPlayer j) {
		mostrar(j);
		if (!SIN_AVISAR.remove(j.getUUID())) {
			return;
		}
		// El de Solstice no se puede guardar para luego: solo sabe quién entra mientras dura la conexión.
		Component aviso = Component.translatable("multiplayer.player.joined", j.getDisplayName()).withStyle(ChatFormatting.YELLOW);
		try {
			aviso = TEXTO == null ? aviso : (Component) TEXTO.invoke(null, j);
		} catch (ReflectiveOperationException e) {
			CalvosCraft.LOG.error("No se pudo escribir el aviso de entrada de {}", j.getScoreboardName(), e);
		}
		CalvosCraft.servidor().getPlayerList().broadcastSystemMessage(aviso, false);
	}

	/** Si se va sin haberse identificado, nadie sabe que ha estado: tampoco se avisa de que se ha ido. */
	public static void alSalir(ServerPlayer j, Runnable aviso) {
		if (!SIN_AVISAR.remove(j.getUUID())) {
			aviso.run();
		}
	}
}
