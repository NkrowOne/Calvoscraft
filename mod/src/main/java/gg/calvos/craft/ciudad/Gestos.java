package gg.calvos.craft.ciudad;

import gg.calvos.craft.red.AdemanPayload;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;

/** Los gestos de {@link Ademan}, hechos por un jugador. Los ve quien tenga el modpack: él mismo, desde fuera, y los que estén cerca. */
public final class Gestos {
	private Gestos() {
	}

	public static void hacer(ServerPlayer j, String cual) {
		AdemanPayload gesto = new AdemanPayload(j.getId(), Ademan.cual(cual));
		mandar(j, gesto);
		PlayerLookup.tracking(j).forEach(otro -> mandar(otro, gesto));
	}

	private static void mandar(ServerPlayer j, AdemanPayload gesto) {
		if (ServerPlayNetworking.canSend(j, AdemanPayload.TYPE)) {
			ServerPlayNetworking.send(j, gesto);
		}
	}
}
