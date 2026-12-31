package gg.calvos.craft.juego;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.red.AmigosPayload;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * Los amigos en los mapas de Xaero de quien lleva el modpack. Solo se ven quienes se han añadido el uno al otro: añadir a alguien
 * no basta para saber dónde está. Las posiciones salen de aquí ya filtradas; el cliente no recibe las que no puede enseñar.
 */
public final class Amigos {
	private static final int CADA = 10;
	private static final AmigosPayload NADIE = new AmigosPayload(List.of());
	/** Lo último que recibió cada uno: solo se manda si cambia algo. */
	private static final Map<UUID, AmigosPayload> ENVIADO = new HashMap<>();

	private Amigos() {
	}

	public static void olvidar(UUID id) {
		ENVIADO.remove(id);
	}

	public static boolean mutuos(UUID uno, UUID otro) {
		return Parcelas.esAmigo(uno, otro) && Parcelas.esAmigo(otro, uno);
	}

	/** Lleva el modpack con esta función: a los demás no hay que hablarles de un minimapa que no tienen. */
	static boolean conMapa(ServerPlayer j) {
		return ServerPlayNetworking.canSend(j, AmigosPayload.TYPE);
	}

	/** Quien se oculta tampoco ve a los demás. */
	static void ocultar(ServerPlayer j, boolean oculto) {
		Parcelas.cambiar(j.getUUID(), c -> c.ocultoEnMapa = oculto);
	}

	static boolean oculto(ServerPlayer j) {
		return Parcelas.cuenta(j.getUUID()).ocultoEnMapa;
	}

	public static void tick(MinecraftServer servidor) {
		if (servidor.getTickCount() % CADA != 0 || servidor.getPlayerCount() == 0) {
			return;
		}
		List<ServerPlayer> todos = servidor.getPlayerList().getPlayers();
		Map<UUID, Set<UUID>> anadidos = todos.stream().filter(j -> Sesion.iniciada(j) && !oculto(j)).collect(Collectors.toMap(ServerPlayer::getUUID, j -> Parcelas.idsDeAmigos(j.getUUID())));
		for (ServerPlayer j : todos) {
			if (!conMapa(j)) {
				continue;
			}
			List<AmigosPayload.Amigo> ve = new ArrayList<>();
			for (UUID id : anadidos.getOrDefault(j.getUUID(), Set.of())) {
				ServerPlayer amigo = servidor.getPlayerList().getPlayer(id);
				if (amigo != null && amigo != j && anadidos.getOrDefault(id, Set.of()).contains(j.getUUID()) && localizable(amigo, j)) {
					ve.add(new AmigosPayload.Amigo(id, amigo.level().dimension(), amigo.getBlockX(), amigo.getBlockY(), amigo.getBlockZ()));
				}
			}
			AmigosPayload p = ve.isEmpty() ? NADIE : new AmigosPayload(ve);
			AmigosPayload antes = ENVIADO.put(j.getUUID(), p);
			if (!p.equals(antes == null ? NADIE : antes)) {
				ServerPlayNetworking.send(j, p);
			}
		}
	}

	/** Ni en un combate, ni en una partida, ni a quien no se deja ver: administradores ocultos, espectadores y pociones de invisibilidad. */
	private static boolean localizable(ServerPlayer amigo, ServerPlayer para) {
		return amigo.isAlive() && !amigo.isSpectator() && !amigo.isInvisible() && amigo.broadcastToPlayer(para)
			&& amigo.level().dimension() != CalvosCraft.LIMBO && !Juegos.juega(amigo) && !Combate.enCombate(amigo);
	}
}
