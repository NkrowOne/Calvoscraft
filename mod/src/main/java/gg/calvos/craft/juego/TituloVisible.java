package gg.calvos.craft.juego;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetPlayerTeamPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;

/**
 * El título de cada uno, delante de su nombre, sobre la cabeza. Se hace con equipos que solo conocen los programas de los jugadores:
 * así vale para Java, con modpack y sin él, y para Bedrock, y el título no se cuela en los mensajes que escriben Minecraft y los mods.
 */
public final class TituloVisible {
	private record Puesto(String clave, PlayerTeam equipo) {
	}

	private static final Map<UUID, Puesto> PUESTOS = new HashMap<>();

	private TituloVisible() {
	}

	/** Uno por jugador: dos con el mismo título no son compañeros de nada. */
	private static PlayerTeam equipo(ServerPlayer j, Caprichos.Capricho x) {
		PlayerTeam t = new PlayerTeam(new Scoreboard(), "cc_" + j.getUUID().toString().substring(0, 13));
		t.setPlayerPrefix(Component.empty().append(Component.literal(x.nombre()).withColor(x.color())).append(Component.literal(" · ").withColor(0xFFFFFF)));
		t.setSeeFriendlyInvisibles(false);
		t.getPlayers().add(j.getScoreboardName());
		return t;
	}

	public static void tick(MinecraftServer s) {
		if (s.getTickCount() % 20 != 0) {
			return;
		}
		for (ServerPlayer j : s.getPlayerList().getPlayers()) {
			Caprichos.Capricho x = Caprichos.Clase.TITULO.puesto(j.getUUID());
			Puesto antes = PUESTOS.get(j.getUUID());
			if (x == null ? antes == null : antes != null && antes.clave.equals(x.clave())) {
				continue;
			}
			if (x == null) {
				quitar(s, j.getUUID());
				continue;
			}
			Puesto nuevo = new Puesto(x.clave(), equipo(j, x));
			PUESTOS.put(j.getUUID(), nuevo);
			s.getPlayerList().broadcastAll(ClientboundSetPlayerTeamPacket.createAddOrModifyPacket(nuevo.equipo, antes == null));
		}
	}

	private static void quitar(MinecraftServer s, UUID id) {
		Puesto p = PUESTOS.remove(id);
		if (p != null) {
			s.getPlayerList().broadcastAll(ClientboundSetPlayerTeamPacket.createRemovePacket(p.equipo));
		}
	}

	/** Al entrar, los de quienes ya están. */
	public static void entrar(ServerPlayer j) {
		List.copyOf(PUESTOS.values()).forEach(p -> j.connection.send(ClientboundSetPlayerTeamPacket.createAddOrModifyPacket(p.equipo, true)));
	}

	public static void salir(ServerPlayer j) {
		quitar(j.level().getServer(), j.getUUID());
	}
}
