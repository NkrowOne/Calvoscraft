package gg.calvos.craft.juego;

import eu.pb4.placeholders.api.PlaceholderContext;
import eu.pb4.placeholders.api.PlaceholderResult;
import eu.pb4.placeholders.api.Placeholders;
import gg.calvos.craft.CalvosCraft;
import java.util.function.Function;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

/** El título de cada uno en el chat, como variable %calvoscraft:titulo% de la configuración de Solstice. Aparte para que el mod arranque también sin él. */
public final class Rotulos {
	private Rotulos() {
	}

	public static void registrar() {
		registrar("cara", Chat::cara);
		registrar("nombre", Chat::nombre);
		registrar("admin", Chat::escudo);
		registrar("launcher", Chat::letrero);
		Placeholders.registerServer(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "titulo"), (quien, nada) -> PlaceholderResult.value(quien.hasPlayer() ? Caprichos.titulo(quien.player().getUUID()) : Component.empty()));
	}

	/** Si Solstice da por ausente a este jugador. */
	static boolean ausente(ServerPlayer j) {
		PlaceholderResult r = Placeholders.parseCommonPlaceholder(Identifier.fromNamespaceAndPath("solstice", "afk"), null, PlaceholderContext.of(j));
		return r.isValid() && !r.component().getString().isEmpty();
	}

	private static void registrar(String cual, Function<ServerPlayer, Component> valor) {
		Placeholders.registerServer(Identifier.fromNamespaceAndPath(CalvosCraft.ID, cual), (quien, nada) -> PlaceholderResult.value(quien.player() instanceof ServerPlayer j ? valor.apply(j) : Component.empty()));
	}
}
