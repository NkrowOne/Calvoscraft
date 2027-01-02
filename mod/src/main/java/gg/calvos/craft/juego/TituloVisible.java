package gg.calvos.craft.juego;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.Matiz;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetPlayerTeamPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.Team;

/**
 * El título de cada uno, delante de su nombre, sobre la cabeza. Se hace con equipos que solo conocen los programas de los jugadores:
 * así vale para Java, con modpack y sin él, y para Bedrock, y el título no se cuela en los mensajes que escriben Minecraft y los mods.
 */
public final class TituloVisible {
	private record Puesto(String clave, PlayerTeam equipo) {
	}

	private static final Map<UUID, Puesto> PUESTOS = new HashMap<>();
	/** A los que ahora no se les ve el nombre sobre la cabeza, porque juegan con máscara. */
	private static Set<UUID> ocultos = Set.of();

	private TituloVisible() {
	}

	/** Uno por jugador: dos con el mismo título no son compañeros de nada. @param x su título, o null si no lleva */
	private static PlayerTeam equipo(ServerPlayer j, Caprichos.Capricho x) {
		PlayerTeam t = new PlayerTeam(new Scoreboard(), "cc_" + j.getUUID().toString().substring(0, 13));
		if (x != null) {
			t.setPlayerPrefix(Component.empty().append(Matiz.escribir(x.nombre(), x.color())).append(Component.literal(" · ").withColor(0xFFFFFF)));
		}
		if (ocultos.contains(j.getUUID())) {
			t.setNameTagVisibility(Team.Visibility.NEVER);
		}
		t.setSeeFriendlyInvisibles(false);
		t.getPlayers().add(j.getScoreboardName());
		return t;
	}

	/** Solo a estos se les deja de ver el nombre: los de antes lo recuperan. */
	static void ocultar(List<UUID> quienes) {
		if (!ocultos.equals(Set.copyOf(quienes))) {
			ocultos = Set.copyOf(quienes);
			poner(CalvosCraft.servidor());
		}
	}

	public static void tick(MinecraftServer s) {
		if (s.getTickCount() % 20 == 0) {
			poner(s);
		}
	}

	private static void poner(MinecraftServer s) {
		for (ServerPlayer j : s.getPlayerList().getPlayers()) {
			Caprichos.Capricho x = Caprichos.Clase.TITULO.puesto(j.getUUID());
			Puesto antes = PUESTOS.get(j.getUUID());
			String clave = x == null && !ocultos.contains(j.getUUID()) ? null : (x == null ? "" : x.clave()) + (ocultos.contains(j.getUUID()) ? "|oculto" : "");
			if (clave == null ? antes == null : antes != null && antes.clave.equals(clave)) {
				continue;
			}
			if (clave == null) {
				quitar(s, j.getUUID());
				continue;
			}
			Puesto nuevo = new Puesto(clave, equipo(j, x));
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
