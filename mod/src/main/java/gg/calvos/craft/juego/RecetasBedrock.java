package gg.calvos.craft.juego;

import java.util.List;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.level.ServerPlayer;

/** Lo que cambia en las recetas de Bedrock: el buscador de Polydex es un yunque, incómodo con el dedo, así que se escribe en una casilla. Lo demás son las listas de {@link MenuRecetas}. */
final class RecetasBedrock {
	static final String TITULO = "Buscar una receta";

	private RecetasBedrock() {
	}

	static boolean usa(ServerPlayer j) {
		return j != null && Formularios.usa(j);
	}

	/** Vuelve a abrir la casilla, sin pasar por los temas. @param frase por qué */
	static void otra(ServerPlayer j, String frase) {
		Ventanas.abrir(
			j, TITULO, true, DialogAction.CLOSE, List.of(Ventanas.texto(frase)), List.of(Ventanas.campo("objeto", "Nombre del objeto", 40)),
			List.of(Ventanas.principal(Ventanas.boton("spyglass", "&lBuscar", null, 220, Ventanas.plantilla("recetas $(objeto)")))), Ventanas.boton("Cerrar", null, 100, null), 1
		);
	}
}
