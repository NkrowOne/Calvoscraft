package gg.calvos.craft.cliente;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.Marca;
import java.util.Optional;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;

/** Los menús del servidor (vecinos, Ivy, mercado...) son cofres tapados con un dibujo, y ese dibujo va en el título con letras propias: así se distinguen de un cofre de verdad. */
public final class MenusPropios {
	/** Lo que un panel sin inventario conserva del final del dibujo: su borde de abajo. */
	public static final int FONDO = 6;
	/** Lo que sobresale el marco del cofre, y por arriba el toldo de los puestos (herramientas/puesto.py). */
	static final int CORTO = 126, MARCO = 4, TOLDO = 17;

	private MenusPropios() {
	}

	public static boolean es(Screen pantalla) {
		return pantalla instanceof AbstractContainerScreen<?> && pantalla.getTitle().visit((estilo, texto) -> propia(estilo) ? Optional.of(true) : Optional.empty(), Style.EMPTY).isPresent();
	}

	/** Si el panel termina antes que su cofre: ver Botonera.corte. */
	public static boolean corto(Screen pantalla) {
		return pantalla instanceof AbstractContainerScreen<?> && Marca.leer(pantalla.getTitle()).containsKey(Marca.CORTE);
	}

	/** Si no enseña los objetos del jugador: ver Botonera.inventario. */
	public static boolean sinInventario(Screen pantalla) {
		return pantalla instanceof AbstractContainerScreen<?> && Marca.leer(pantalla.getTitle()).containsKey(Marca.SIN_INVENTARIO);
	}

	/** Dónde termina lo que se ve de un panel corto. */
	public static int corte(Screen pantalla) {
		return Integer.parseInt(Marca.leer(pantalla.getTitle()).get(Marca.CORTE));
	}

	/** Lo que mide hacia abajo, desde la esquina del cofre. */
	public static int alto(Screen pantalla, int cofre) {
		return corto(pantalla) ? corte(pantalla) + FONDO : cofre;
	}

	/** Dónde empieza el cofre. La cabecera cae siempre a la misma altura: el panel más corto queda en el centro y el inventario de los demás se abre por debajo. Si no cabe, sube lo justo. */
	public static int arriba(Screen pantalla, int cofre) {
		int sobre = lleva(pantalla, "puesto") ? TOLDO : MARCO;
		int centro = (pantalla.height - CORTO - FONDO) / 2, abajo = pantalla.height - alto(pantalla, cofre) - 2 * MARCO;
		return Math.max(Math.min(centro, abajo), Math.min(sobre, (abajo + sobre) / 2));
	}

	/** Uno que guarda objetos de verdad: sus huecos vacíos también se eligen. */
	static boolean almacen(Screen pantalla) {
		return lleva(pantalla, "baul");
	}

	private static boolean lleva(Screen pantalla, String letra) {
		return pantalla.getTitle().visit((estilo, texto) -> propia(estilo) && ((FontDescription.Resource) estilo.getFont()).id().getPath().equals(letra) ? Optional.of(true) : Optional.empty(), Style.EMPTY).isPresent();
	}

	private static boolean propia(Style estilo) {
		return estilo.getFont() instanceof FontDescription.Resource r && r.id().getNamespace().equals(CalvosCraft.ID);
	}
}
