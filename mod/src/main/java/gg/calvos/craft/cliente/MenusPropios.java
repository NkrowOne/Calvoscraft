package gg.calvos.craft.cliente;

import gg.calvos.craft.CalvosCraft;
import java.util.Optional;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;

/** Los menús del servidor (vecinos, Ivy, mercado...) son cofres tapados con un dibujo, y ese dibujo va en el título con letras propias: así se distinguen de un cofre de verdad. */
public final class MenusPropios {
	private MenusPropios() {
	}

	public static boolean es(Screen pantalla) {
		return pantalla instanceof AbstractContainerScreen<?> && pantalla.getTitle().visit((estilo, texto) -> propia(estilo) ? Optional.of(true) : Optional.empty(), Style.EMPTY).isPresent();
	}

	/** Uno que guarda objetos de verdad: sus huecos vacíos también se eligen. */
	static boolean almacen(Screen pantalla) {
		return pantalla.getTitle().visit((estilo, texto) -> propia(estilo) && ((FontDescription.Resource) estilo.getFont()).id().getPath().equals("baul") ? Optional.of(true) : Optional.empty(), Style.EMPTY).isPresent();
	}

	private static boolean propia(Style estilo) {
		return estilo.getFont() instanceof FontDescription.Resource r && r.id().getNamespace().equals(CalvosCraft.ID);
	}
}
