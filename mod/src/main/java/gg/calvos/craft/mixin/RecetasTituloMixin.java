package gg.calvos.craft.mixin;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.PaqueteRecursos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** El título de /recetas, en blanco y con la letra de los menús: su cabecera es azul (ver PaqueteRecursos). Sin nuestros gráficos se queda como estaba. */
@Pseudo
@Mixin(targets = "eu.pb4.polydex.impl.book.ui.ExtendedGui")
abstract class RecetasTituloMixin {
	@ModifyVariable(method = "formatTexturedText", at = @At("HEAD"), argsOnly = true, ordinal = 2)
	private static Component calvoscraft$titulo(Component titulo, ServerPlayer j) {
		return calvoscraft$blanco(titulo, j);
	}

	/** Al buscar, la ventana es un yunque y lleva el texto un puesto antes. */
	@ModifyVariable(method = "formatTexturedTextAnvil", at = @At("HEAD"), argsOnly = true, ordinal = 1)
	private static Component calvoscraft$tituloAlBuscar(Component titulo, ServerPlayer j) {
		return calvoscraft$blanco(titulo, j);
	}

	/** Detrás de una página va la ventana sin sus casillas, para que no la tapen (herramientas/generar_recetas.py). */
	@ModifyVariable(method = "formatTexturedText", at = @At("HEAD"), argsOnly = true, ordinal = 1)
	private static Component calvoscraft$fondo(Component fondo, ServerPlayer j, Component pagina) {
		return fondo != null && pagina != null && fondo.getString().equals("e") ? Component.literal("p") : fondo;
	}

	@Unique
	private static Component calvoscraft$blanco(Component titulo, ServerPlayer j) {
		return titulo == null || !PaqueteRecursos.tiene(j) ? titulo
			: Component.empty().withStyle(s -> s.withColor(0xFFFFFF).withFont(new FontDescription.Resource(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "chat_nombre")))).append(titulo);
	}
}
