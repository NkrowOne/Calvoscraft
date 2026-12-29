package gg.calvos.craft;

import eu.pb4.polymer.resourcepack.api.PolymerResourcePackUtils;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.level.ServerPlayer;

/** Los gráficos propios, que reparte Polymer. Aparte para que el mod arranque también sin él. */
public final class PaqueteRecursos {
	private PaqueteRecursos() {
	}

	static void registrar() {
		PolymerResourcePackUtils.addModAssets(CalvosCraft.ID);
	}

	/** Si este jugador los ha cargado. Los de Bedrock no los ven nunca. */
	public static boolean tiene(ServerPlayer j) {
		return FabricLoader.getInstance().isModLoaded("polymer-resource-pack") && Polymer.tiene(j);
	}

	private static final class Polymer {
		static boolean tiene(ServerPlayer j) {
			return PolymerResourcePackUtils.hasMainPack(j.connection);
		}
	}
}
