package gg.calvos.craft.juego;

import com.google.gson.JsonArray;
import gg.calvos.craft.PaqueteRecursos;
import gg.calvos.craft.ciudad.Monolitos;
import gg.calvos.craft.ciudad.Monolitos.Monolito;
import java.util.Locale;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/** A qué parte de la ciudad ir desde un monolito. El dibujo sale de herramientas/generar_menu_monolitos.py. */
final class MenuMonolitos extends Compras {
	private static final Lamina LAMINA = new Lamina("menu_monolitos.json", "monolitos_menu");
	private static final Monolito PLAZA = Monolitos.TODOS.getFirst();

	/** En el que se está. */
	private final Monolito aqui;

	private MenuMonolitos(int id, Inventory inventario, ServerPlayer j, Monolito aqui) {
		super(id, inventario, j);
		this.aqui = aqui;
		this.colocar();
	}

	static void abrir(ServerPlayer j, Monolito aqui) {
		MenuMonolitos m = new MenuMonolitos(0, j.getInventory(), j, aqui);
		mostrar(j, new SimpleMenuProvider((id, inventario, q) -> new MenuMonolitos(id, inventario, j, aqui), m.titulo(m.saludo())), m.saludo());
	}

	@Override
	protected String saludo() {
		return "¿A qué parte de la ciudad quieres ir?";
	}

	private void viajar(Monolito a) {
		if (a == this.aqui) {
			this.contestar("Ya estás aquí. Elige otro sitio.");
		} else {
			this.irse(j -> Viajes.salir(j, () -> Monolitos.llevar(j, a)));
		}
	}

	private Orden orden() {
		return this.aqui == PLAZA ? this.nada("Estás en la plaza") : new Orden("aceptar", "Ir a la plaza", Items.COMPASS, () -> this.viajar(PLAZA));
	}

	private static String arte(String lista, Monolito m) {
		return LAMINA.datos.getAsJsonObject(lista).get(m.id()).getAsString();
	}

	@Override
	protected Component titulo(String frase) {
		if (!PaqueteRecursos.tiene(this.jugador)) {
			return Texto.de("&0&lViajar por la ciudad");
		}
		MutableComponent t = MenuMisiones.cabecera(this.jugador, "monolitos", "Monolitos", frase).append(LAMINA.pieza(LAMINA.datos.get("destinos").getAsString())).append(LAMINA.pieza(arte("aqui", this.aqui)));
		if (this.aqui != PLAZA) {
			t.append(LAMINA.pieza(arte("marcos", this.aqui)));
		}
		return t.append(LAMINA.pieza(LAMINA.datos.get("cerrar").getAsString())).append(this.dibujar(this.orden()));
	}

	private static Inmobiliaria.Zona zona(Monolito m) {
		return Inmobiliaria.Zona.valueOf(m.barrio().toUpperCase(Locale.ROOT));
	}

	@Override
	protected void rellenar() {
		for (Monolito m : Monolitos.TODOS) {
			boolean este = m == this.aqui;
			if (m == PLAZA || este && this.tactil) {
				continue;
			}
			JsonArray c = LAMINA.datos.getAsJsonObject("celdas").getAsJsonArray(m.id());
			int columna = c.get(0).getAsInt(), linea = c.get(1).getAsInt();
			Item icono = zona(m).icono;
			String nombre = zona(m).nombre;
			this.boton(
				12 + 9 * linea + 3 * columna, 3, 1, icono(icono, zona(m).color + m.nombre(), este ? "&7Estás aquí" : nombre.equals(m.nombre()) ? "&7Haz clic para ir" : "&7" + nombre),
				q -> this.viajar(m), 62 + 55.5 * columna, 34.5 + 18 * linea, 53.5, 16
			);
		}
		this.abajo("Cerrar", q -> this.cerrar(), this::orden);
	}
}
