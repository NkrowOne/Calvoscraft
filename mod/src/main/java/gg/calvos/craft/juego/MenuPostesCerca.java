package gg.calvos.craft.juego;

import gg.calvos.craft.PaqueteRecursos;
import gg.calvos.craft.ciudad.Postes;
import gg.calvos.craft.ciudad.Postes.Poste;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Los postes de viaje, del más cercano al más lejano, desde «Mi perfil». No lleva a ninguno: lo señala con la flecha, y se viaja al tocarlo ({@link MenuPostes}). El dibujo sale de herramientas/generar_menu_postes.py. */
final class MenuPostesCerca extends Compras {
	static final String TITULO = "Postes de viaje";
	private static final String SALUDO = "Elige uno y sigue la flecha.";
	private static final Lamina LAMINA = MenuPostes.LAMINA;
	/** Las líneas del dibujo. Los que no caben, los más lejanos, se ven en el plano. */
	private static final int FILAS = LAMINA.datos.getAsJsonArray("cristales").size();
	private static final double NOMBRE = 6.4, LEJOS = 5.6, X_NOMBRE = 110.9, X_LEJOS = 166.5;

	private MenuPostesCerca(int id, Inventory inventario, ServerPlayer j) {
		super(id, inventario, j);
		this.colocar();
	}

	static void abrir(ServerPlayer j) {
		mostrar(j, SALUDO, (id, inventario) -> new MenuPostesCerca(id, inventario, j));
	}

	private static double metros(ServerPlayer j, Poste m) {
		return Math.hypot(m.aX() - j.getX(), m.aZ() - j.getZ());
	}

	private static List<Poste> cerca(ServerPlayer j) {
		return Postes.TODOS.stream().sorted(Comparator.comparingDouble(m -> metros(j, m))).toList();
	}

	/** Si lo tiene delante: no hay nada que señalar. */
	private static boolean junto(ServerPlayer j, Poste m) {
		return metros(j, m) < Seguimiento.LLEGA;
	}

	private static String lejos(ServerPlayer j, Poste m) {
		return junto(j, m) ? "Aquí" : Math.round(metros(j, m)) + " m";
	}

	/** Lo que se lee en su botón de «Mi perfil». */
	static String resumen(ServerPlayer j) {
		Poste m = cerca(j).getFirst();
		return junto(j, m) ? "Uno a tu lado" : "A " + lejos(j, m) + " de ti";
	}

	@Override
	protected String saludo() {
		return SALUDO;
	}

	private void senalar(Poste m) {
		if (junto(this.jugador, m)) {
			this.contestar(this.tactil ? "Ya estás aquí. Toca el poste para viajar." : "Ya estás aquí. Haz clic en el poste para viajar.");
		} else {
			this.irse(j -> {
				Seguimiento.poste(j, m.id());
				j.sendSystemMessage(Texto.aviso("&fSigue la flecha hasta el poste de viaje &e" + m.nombre() + "&f. " + (this.tactil ? "Tócalo" : "Haz clic en él") + " para ir a otro barrio."));
			});
		}
	}

	private void dejar() {
		Seguimiento.dejar(this.jugador);
		this.contestar("Ya no se muestra la flecha.");
	}

	@Override
	protected boolean enVentana() {
		return true;
	}

	/** Con el modpack, sobre la ciudad vista desde el aire (cliente/PostesPropio.java). */
	@Override
	protected VentanaDeMenu ventana(String frase) {
		ServerPlayer j = this.jugador;
		List<Poste> l = cerca(j);
		Poste sigue = Postes.de(Objects.requireNonNullElse(Seguimiento.poste(j), ""));
		VentanaDeMenu v = MenuPostes.ventana(j, frase, SALUDO, TITULO, "Del más cercano al más lejano").dato("elegido", (sigue == null ? junto(j, l.getFirst()) ? l.get(1) : l.getFirst() : sigue).id());
		for (Poste m : l) {
			boolean este = junto(j, m), va = m == sigue;
			MenuPostes.poste(v, m, lejos(j, m), este, va, este ? "GRIS Estás junto a él" : va ? "ROJO Quitar la flecha" : "ORO Señalar el camino", () -> {
				if (va) {
					this.dejar();
				} else {
					this.senalar(m);
				}
			});
		}
		return v;
	}

	@Override
	protected Aspecto aspecto(String frase) {
		if (!this.tactil) {
			return null;
		}
		ServerPlayer j = this.jugador;
		List<Poste> l = cerca(j);
		Poste sigue = Postes.de(Objects.requireNonNullElse(Seguimiento.poste(j), "")), primero = sigue != null ? sigue : junto(j, l.getFirst()) ? l.get(1) : l.getFirst();
		Aspecto a = Aspecto.taquilla(j, "poste", TITULO, frase.isEmpty() ? SALUDO : frase);
		for (Poste m : l) {
			boolean este = junto(j, m), va = m == sigue;
			MenuPostes.articulo(a, m, lejos(j, m), este, este ? new Aspecto.Toque(Aspecto.Papel.GRIS, "Estás junto a él", () -> this.senalar(m))
				: va ? new Aspecto.Toque(Aspecto.Papel.ROJO, "Quitar la flecha", this::dejar) : new Aspecto.Toque(Aspecto.Papel.ORO, "Señalar el camino", () -> this.senalar(m)), m == primero);
		}
		return a;
	}

	private Orden orden() {
		if (Seguimiento.poste(this.jugador) != null) {
			return new Orden("seguro", "Quitar la flecha", Items.BARRIER, this::dejar);
		}
		Poste m = cerca(this.jugador).getFirst();
		return junto(this.jugador, m) ? this.nada("Estás junto a un poste") : new Orden("aceptar", "Señalar el más cercano", Items.COMPASS, () -> this.senalar(m));
	}

	@Override
	protected int tono() {
		return Titulos.color("poste");
	}

	@Override
	protected Component titulo(String frase) {
		if (!PaqueteRecursos.tiene(this.jugador)) {
			return Texto.de("&0&l" + TITULO);
		}
		List<Poste> l = cerca(this.jugador);
		MutableComponent t = MenuMisiones.cabecera(this.jugador, "poste", TITULO, frase).append(LAMINA.pieza(LAMINA.datos.get("cerca").getAsString()))
			.append(LAMINA.pieza(LAMINA.datos.getAsJsonObject("aqui").get(l.getFirst().id()).getAsString()));
		for (int f = 0; f < FILAS; f++) {
			Poste m = l.get(f);
			String lejos = lejos(this.jugador, m);
			double x = X_LEJOS - LAMINA.ancho(lejos, LEJOS);
			t.append(LAMINA.pieza(LAMINA.datos.getAsJsonArray("cristales").get(f).getAsJsonObject().get(m.barrio()).getAsString()))
				.append(LAMINA.escribir("postes_nombre" + f, NOMBRE, X_NOMBRE, LAMINA.recortar(m.nombre(), NOMBRE, x - X_NOMBRE - 2), CLARO))
				.append(LAMINA.escribir("postes_lejos" + f, LEJOS, x, lejos, f == 0 ? ORO : SUAVE));
		}
		return t.append(this.pie(this.orden()));
	}

	@Override
	protected void rellenar() {
		List<Poste> l = cerca(this.jugador);
		for (int f = 0; f < (this.entero() ? FILAS : l.size()); f++) {
			Poste m = l.get(f);
			boolean centro = m.barrio().equals("centro");
			Inmobiliaria.Zona zona = centro ? null : MenuPostes.zona(m);
			ItemStack icono = icono(centro ? Items.COMPASS : zona.icono, (this.tactil ? "&f" : centro ? "&e" : zona.color) + m.nombre(),
				"&7" + (junto(this.jugador, m) ? "Estás aquí" : "A " + lejos(this.jugador, m)) + (centro || zona.nombre.equals(m.nombre()) ? "" : " · " + zona.nombre));
			if (this.tactil) {
				Formularios.dibujo(icono, "cristal_" + m.barrio());
			}
			if (this.entero()) {
				this.boton(9 * (f + 1) + 5, 4, 1, this.callado(icono), q -> this.senalar(m), 97.5, (f < 5 ? 35.2 : 49.4) + 18 * f, 73.5, 16.2);
			} else {
				this.boton(11 + 9 * (f / 5) + f % 5, 1, 1, icono, q -> this.senalar(m));
			}
		}
		this.abajo(this::orden);
	}
}
