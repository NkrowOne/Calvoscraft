package gg.calvos.craft.juego;

import com.google.gson.JsonArray;
import gg.calvos.craft.PaqueteRecursos;
import gg.calvos.craft.ciudad.Postes;
import gg.calvos.craft.ciudad.Postes.Poste;
import java.util.Locale;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** A qué parte de la ciudad ir desde uno de los postes. El dibujo sale de herramientas/generar_menu_postes.py. */
final class MenuPostes extends Compras {
	private static final Lamina LAMINA = new Lamina("menu_postes.json", "postes_menu");
	private static final Poste PLAZA = Postes.TODOS.getFirst();

	/** En el que se está. */
	private final Poste aqui;

	private MenuPostes(int id, Inventory inventario, ServerPlayer j, Poste aqui) {
		super(id, inventario, j);
		this.aqui = aqui;
		this.colocar();
	}

	static void abrir(ServerPlayer j, Poste aqui) {
		MenuPostes m = new MenuPostes(0, j.getInventory(), j, aqui);
		mostrar(j, new SimpleMenuProvider((id, inventario, q) -> new MenuPostes(id, inventario, j, aqui), m.titulo(m.saludo())), m.saludo());
	}

	@Override
	protected String saludo() {
		return "¿A qué parte de la ciudad quieres ir?";
	}

	private void viajar(Poste a) {
		if (a == this.aqui) {
			this.contestar("Ya estás aquí. Elige otro destino.");
		} else {
			this.irse(j -> Viajes.salir(j, () -> Postes.llevar(j, a)));
		}
	}

	private Orden orden() {
		return this.aqui == PLAZA ? this.nada("Estás en la plaza") : new Orden("aceptar", "Ir a la plaza", Items.COMPASS, () -> this.viajar(PLAZA));
	}

	private static String arte(String lista, Poste m) {
		return LAMINA.datos.getAsJsonObject(lista).get(m.id()).getAsString();
	}

	@Override
	protected Component titulo(String frase) {
		if (!PaqueteRecursos.tiene(this.jugador)) {
			return Texto.de("&0&lViajar por la ciudad");
		}
		MutableComponent t = MenuMisiones.cabecera(this.jugador, "poste", "Viajar", frase).append(LAMINA.pieza(LAMINA.datos.get("destinos").getAsString())).append(LAMINA.pieza(arte("aqui", this.aqui)));
		return t.append(LAMINA.pieza(arte("marcos", this.aqui))).append(LAMINA.pieza(LAMINA.datos.get("cerrar").getAsString()));
	}

	private static Inmobiliaria.Zona zona(Poste m) {
		return Inmobiliaria.Zona.valueOf(m.barrio().toUpperCase(Locale.ROOT));
	}

	@Override
	protected void rellenar() {
		for (Poste m : Postes.TODOS) {
			boolean este = m == this.aqui;
			if (this.tactil && (este || m == PLAZA)) {
				continue;
			}
			JsonArray c = LAMINA.datos.getAsJsonObject("celdas").getAsJsonArray(m.id());
			int columna = c.get(0).getAsInt(), linea = c.get(1).getAsInt();
			ItemStack icono;
			if (m == PLAZA) {
				icono = icono(Items.COMPASS, "&e" + m.nombre(), este ? "&7Estás aquí" : "&7Haz clic para ir");
			} else {
				Inmobiliaria.Zona zona = zona(m);
				icono = icono(zona.icono, (this.tactil ? "&f" : zona.color) + m.nombre(), este ? "&7Estás aquí" : zona.nombre.equals(m.nombre()) ? "&7Haz clic para ir" : "&7" + zona.nombre);
				if (this.tactil) {
					Formularios.dibujo(icono, "cristal_" + zona.clave);
				}
			}
			this.boton(
				12 + 9 * linea + 3 * columna, 3, 1, icono,
				q -> this.viajar(m), 62 + 55.5 * columna, 34.5 + 18 * linea, 53.5, 16
			);
		}
		if (this.tactil) {
			this.abajo("Cerrar", q -> this.cerrar(), this::orden); // En la lista de Bedrock, volver a la plaza va lo primero.
		} else {
			this.boton(45, 3, 1, icono(Items.ARROW, "&fCerrar"), q -> this.cerrar(), 5, 106.5, 53, 16);
		}
	}
}
