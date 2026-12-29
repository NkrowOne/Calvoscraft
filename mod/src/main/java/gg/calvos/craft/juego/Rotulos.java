package gg.calvos.craft.juego;

import eu.pb4.placeholders.api.PlaceholderResult;
import eu.pb4.placeholders.api.Placeholders;
import gg.calvos.craft.CalvosCraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/** El título de cada uno en el chat, como variable %calvoscraft:titulo% de la configuración de Solstice. Aparte para que el mod arranque también sin él. */
public final class Rotulos {
	private Rotulos() {
	}

	public static void registrar() {
		Placeholders.registerServer(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "titulo"), (quien, nada) -> PlaceholderResult.value(quien.hasPlayer() ? Caprichos.titulo(quien.player().getUUID()) : Component.empty()));
	}
}
