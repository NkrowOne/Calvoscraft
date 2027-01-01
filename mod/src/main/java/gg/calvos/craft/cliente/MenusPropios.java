package gg.calvos.craft.cliente;

import gg.calvos.craft.CalvosCraft;
import java.util.Optional;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;

/** Los menús del servidor (vecinos, Ivy, mercado...) son cofres tapados con un dibujo, y ese dibujo va en el título con letras propias: así se distinguen de un cofre de verdad. */
public final class MenusPropios {
	/** Lo que sobresale el marco del cofre, y por arriba el toldo de los puestos (herramientas/puesto.py). */
	static final int MARCO = 4, TOLDO = 17;

	private MenusPropios() {
	}

	/** Los muebles de los mods llevan también un dibujo en el título, pero con el modpack los dibuja Recipiente, como un cofre: guardan objetos de verdad. */
	public static boolean es(Screen pantalla) {
		return !Recipiente.lleva(pantalla) && pantalla instanceof AbstractContainerScreen<?> && pantalla.getTitle().visit((estilo, texto) -> propia(estilo) ? Optional.of(true) : Optional.empty(), Style.EMPTY).isPresent();
	}

	/** Dónde empieza el cofre: en el centro o, si no cabe con lo que sobresale, lo justo para que se vea entero. Así la cabecera de todos cae a la misma altura. */
	public static int arriba(Screen pantalla, int cofre) {
		int sobre = lleva(pantalla, "puesto") ? TOLDO : MARCO, abajo = pantalla.height - cofre - MARCO;
		return Math.max(Math.min((pantalla.height - cofre) / 2, abajo), Math.min(sobre, (abajo + sobre) / 2));
	}

	/** Uno que guarda objetos de verdad: sus huecos vacíos también se eligen. */
	static boolean almacen(Screen pantalla) {
		return lleva(pantalla, "baul");
	}

	static boolean lleva(Screen pantalla, String letra) {
		return pantalla.getTitle().visit((estilo, texto) -> propia(estilo) && ((FontDescription.Resource) estilo.getFont()).id().getPath().equals(letra) ? Optional.of(true) : Optional.empty(), Style.EMPTY).isPresent();
	}

	private static boolean propia(Style estilo) {
		return estilo.getFont() instanceof FontDescription.Resource r && r.id().getNamespace().equals(CalvosCraft.ID);
	}
}
