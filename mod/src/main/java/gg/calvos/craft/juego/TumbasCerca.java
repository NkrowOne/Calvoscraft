package gg.calvos.craft.juego;

import eu.pb4.graves.grave.Grave;
import eu.pb4.graves.grave.GraveManager;
import gg.calvos.craft.red.TumbasPayload;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** Le dice al juego de cada jugador dónde están sus tumbas, para que las señale al pasar cerca (cliente/UltimaMuerte). Bedrock y quien no lleva el modpack no las reciben. */
public final class TumbasCerca {
	/** Con más, la pantalla se llena: las más antiguas no se señalan. */
	private static final int MAXIMO = 5;
	/** Las que quedan a menos de estos bloques de otra más reciente comparten su marca. */
	private static final int JUNTAS = 24;
	private static final int UN_DIA = 86400;

	private static final Map<UUID, List<TumbasPayload.Tumba>> enviadas = new HashMap<>();

	private TumbasCerca() {
	}

	public static void tick(MinecraftServer s) {
		if (s.getTickCount() % 20 != 7 || GraveManager.INSTANCE == null) {
			return;
		}
		enviadas.keySet().removeIf(id -> s.getPlayerList().getPlayer(id) == null);
		for (ServerPlayer j : s.getPlayerList().getPlayers()) {
			if (!ServerPlayNetworking.canSend(j, TumbasPayload.TYPE)) {
				continue;
			}
			List<TumbasPayload.Tumba> ahora = de(j);
			if (!ahora.equals(enviadas.getOrDefault(j.getUUID(), List.of()))) {
				enviadas.put(j.getUUID(), ahora);
				ServerPlayNetworking.send(j, new TumbasPayload(ahora));
			}
		}
	}

	private static List<TumbasPayload.Tumba> de(ServerPlayer j) {
		List<TumbasPayload.Tumba> sitios = new ArrayList<>();
		List.copyOf(GraveManager.INSTANCE.getByUuid(j.getUUID())).stream()
			.filter(t -> !t.isRemoved() && MuertesSeguidas.hace(t, UN_DIA))
			.sorted(Comparator.comparingLong(Grave::getId).reversed())
			.forEach(t -> {
				GlobalPos sitio = t.getLocation().asGlobalPos();
				if (sitios.size() < MAXIMO && sitios.stream().map(TumbasPayload.Tumba::sitio).noneMatch(otro -> otro.dimension() == sitio.dimension() && otro.pos().closerThan(sitio.pos(), JUNTAS))) {
					sitios.add(new TumbasPayload.Tumba(sitio, !t.isProtected()));
				}
			});
		return sitios;
	}
}
