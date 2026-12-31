package gg.calvos.craft.juego;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * El chat de voz, solo para quien ya ha iniciado sesión. El programa del jugador pide su clave una única vez, al entrar,
 * cuando aún está en la sala de espera. La petición se guarda y se contesta al identificarse: sin clave no se oye ni se habla.
 */
public final class Voz {
	/** Lo que se necesita de Simple Voice Chat, sin depender de él para compilar. */
	public interface Centralita {
		void calvoscraft$conectar(ServerPlayer j);

		void calvoscraft$cortar(ServerPlayer j);
	}

	private static final Set<UUID> ESPERAN = new HashSet<>();
	private static final Set<UUID> CONECTADOS = new HashSet<>();
	private static Centralita centralita;

	private Voz() {
	}

	/** Si se le puede dar ya la clave; si no, queda apuntado. */
	public static boolean admitir(Centralita c, ServerPlayer j) {
		centralita = c;
		boolean dentro = Sesion.iniciada(j);
		(dentro ? CONECTADOS : ESPERAN).add(j.getUUID());
		return dentro;
	}

	public static void tick(MinecraftServer servidor) {
		Llamadas.tick(servidor);
		if (centralita == null || servidor.getTickCount() % 5 != 0) {
			return;
		}
		for (ServerPlayer j : servidor.getPlayerList().getPlayers()) {
			UUID id = j.getUUID();
			if (Sesion.iniciada(j)) {
				if (ESPERAN.remove(id)) {
					centralita.calvoscraft$conectar(j);
				}
			} else if (CONECTADOS.remove(id)) { // Ha cerrado la sesión con /logout.
				centralita.calvoscraft$cortar(j);
				ESPERAN.add(id);
			}
		}
	}

	public static void olvidar(UUID id) {
		ESPERAN.remove(id);
		CONECTADOS.remove(id);
	}
}
