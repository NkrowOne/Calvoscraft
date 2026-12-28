package gg.calvos.craft;

import eu.pb4.polymer.resourcepack.api.PolymerResourcePackUtils;

/** Aparte para que el mod arranque también sin Polymer. */
final class PaqueteRecursos {
	private PaqueteRecursos() {
	}

	static void registrar() {
		PolymerResourcePackUtils.addModAssets(CalvosCraft.ID);
	}
}
