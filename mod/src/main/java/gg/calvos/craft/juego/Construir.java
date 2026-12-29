package gg.calvos.craft.juego;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.player.Player;

/** La orden /construir: un administrador construye y rompe en cualquier lugar mientras la tiene activada. Se apaga al salir del servidor. */
public final class Construir {
	/** Quien la tiene activada, con el texto que se lo recuerda. */
	private static final Map<UUID, ServerBossEvent> ACTIVOS = new HashMap<>();

	private Construir() {
	}

	/** Se apaga sola si quien la tenía deja de ser administrador. */
	static boolean activo(Player j) {
		if (!ACTIVOS.containsKey(j.getUUID())) {
			return false;
		}
		if (j instanceof ServerPlayer s && !Administracion.puede(s)) {
			apagar(s);
			return false;
		}
		return true;
	}

	static void alternar(ServerPlayer j) {
		if (activo(j)) {
			apagar(j);
			j.sendSystemMessage(Texto.de("&fYa no puedes construir ni romper en la zona protegida"), true);
			return;
		}
		if (Obra.activa(j)) {
			Obra.alternar(j); // Lo creado en la parcela no sale de ella: primero recupera su inventario.
		}
		Component aviso = Texto.de("&6Construcción libre activada");
		// La barra azul es transparente en el paquete de recursos: solo se ve el texto.
		ServerBossEvent barra = new ServerBossEvent(UUID.randomUUID(), aviso, BossEvent.BossBarColor.BLUE, BossEvent.BossBarOverlay.PROGRESS);
		barra.addPlayer(j);
		ACTIVOS.put(j.getUUID(), barra);
		j.sendSystemMessage(Texto.de("&aPuedes construir y romper en cualquier lugar"), true);
	}

	public static void apagar(ServerPlayer j) {
		ServerBossEvent barra = ACTIVOS.remove(j.getUUID());
		if (barra != null) {
			barra.removeAllPlayers();
		}
	}
}
