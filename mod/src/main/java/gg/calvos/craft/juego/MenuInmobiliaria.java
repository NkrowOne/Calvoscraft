package gg.calvos.craft.juego;

import gg.calvos.craft.PaqueteRecursos;
import gg.calvos.craft.ciudad.Plano;
import gg.calvos.craft.ciudad.Vecinos;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/** Las parcelas en venta y la ficha de cada una, con su sitio en el plano. El dibujo sale de herramientas/generar_menu_inmobiliaria.py. */
public final class MenuInmobiliaria extends Compras {
	private static final Lamina LAMINA = new Lamina("menu_inmobiliaria.json", "inmo_menu"), COMUN = MenuMisiones.LAMINA;
	private static final int FILAS = 3;

	private enum Pestana {
		MEDIANAS("Medianas", Plano.Tamano.MEDIANA, Items.OAK_SIGN), GRANDES("Grandes", Plano.Tamano.GRANDE, Items.DARK_OAK_SIGN), MIAS("Mis parcelas", null, Items.GRASS_BLOCK);

		private final String nombre;
		private final Plano.Tamano tamano;
		private final Item icono;

		Pestana(String nombre, Plano.Tamano tamano, Item icono) {
			this.nombre = nombre;
			this.tamano = tamano;
			this.icono = icono;
		}
	}

	private Pestana pestana;
	private int hoja;
	/** La de la ficha, o null en las listas. */
	private Plano.Parcela elegida;

	private MenuInmobiliaria(int id, Inventory inventario, ServerPlayer j, Plano.Parcela elegida) {
		super(id, inventario, j);
		this.elegida = elegida;
		// Se abre por lo que puede comprar; si ya tiene la mediana, por las grandes.
		this.pestana = elegida != null && this.mia(elegida) ? Pestana.MIAS
			: elegida != null && elegida.tamano() == Plano.Tamano.GRANDE || elegida == null && Parcelas.siguiente(j.getUUID()) == Plano.Tamano.GRANDE ? Pestana.GRANDES : Pestana.MEDIANAS;
		this.colocar();
	}

	public static void abrir(ServerPlayer j) {
		String frase = Vecinos.fraseTienda(j, "inmobiliaria");
		abrir(j, null, frase.isEmpty() ? null : frase);
	}

	/** La ficha de esa parcela. */
	static void ver(ServerPlayer j, Plano.Parcela p) {
		Parcelas.Titulo t = Parcelas.titulo(p.id());
		boolean suya = t != null && t.dueno.equals(j.getUUID()) && p.tamano() != Plano.Tamano.PEQUENA;
		if (suya || Inmobiliaria.precio(p) > 0) {
			abrir(j, p, null);
		} else {
			abrir(j, null, "Esa parcela ya no está en venta.");
		}
	}

	private static void abrir(ServerPlayer j, Plano.Parcela p, String frase) {
		MenuInmobiliaria m = new MenuInmobiliaria(0, j.getInventory(), j, p);
		String dice = frase == null ? m.saludo() : frase;
		mostrar(j, new SimpleMenuProvider((id, inventario, q) -> new MenuInmobiliaria(id, inventario, j, p), m.titulo(dice)), dice);
	}

	private boolean mia(Plano.Parcela p) {
		Parcelas.Titulo t = Parcelas.titulo(p.id());
		return t != null && t.dueno.equals(this.jugador.getUUID());
	}

	private boolean vaciando(Plano.Parcela p) {
		return this.mia(p) && Parcelas.titulo(p.id()).porVaciar;
	}

	private List<Plano.Parcela> parcelas() {
		return this.pestana == Pestana.MIAS ? Parcelas.de(this.jugador.getUUID()).stream().filter(p -> p.tamano() != Plano.Tamano.PEQUENA).toList() : Inmobiliaria.enVenta(this.pestana.tamano);
	}

	private int hojas() {
		return this.elegida != null ? 1 : Math.max(1, Math.ceilDiv(this.parcelas().size(), FILAS));
	}

	private List<Plano.Parcela> visibles() {
		this.hoja = Math.min(this.hoja, this.hojas() - 1);
		return this.parcelas().stream().skip((long) this.hoja * FILAS).limit(FILAS).toList();
	}

	@Override
	protected String saludo() {
		if (this.elegida != null) {
			return this.vaciando(this.elegida) ? "Se está vaciando. Recibirás un aviso cuando esté lista."
				: !this.mia(this.elegida) ? "Compras solo el terreno."
				: Inmobiliaria.precio(this.elegida) > 0 ? "Recibirás " + Texto.numero(Inmobiliaria.cobra(Inmobiliaria.precio(this.elegida))) + " monedas al venderla."
				: "Véndela a otro jugador por monedas.";
		}
		return this.pestana == Pestana.MIAS ? "Elige una parcela para venderla." : "Compra parcelas a otros jugadores.";
	}

	private void ir(Pestana p, Plano.Parcela elegida) {
		if (p != this.pestana) {
			this.hoja = 0;
		}
		this.pestana = p;
		this.elegida = elegida;
		this.seguro = false;
		this.contestar(this.saludo());
	}

	/** Lo que ha pasado con la de la ficha mientras se miraba. */
	private boolean sigue() {
		return this.elegida == null || this.mia(this.elegida) || Inmobiliaria.precio(this.elegida) > 0;
	}

	private void elegir(Plano.Parcela p) {
		this.ir(this.pestana, p);
		if (!this.sigue()) {
			this.elegida = null;
			this.contestar("Esa parcela ya no está en venta.");
		}
	}

	private Orden orden() {
		Plano.Parcela p = this.elegida;
		if (p == null) {
			return new Orden("aceptar", "Ver parcelas libres", Items.GRASS_BLOCK, () -> this.irse(Ventanas::libres));
		}
		int precio = Inmobiliaria.precio(p);
		if (this.vaciando(p)) {
			return this.nada("Se está vaciando");
		}
		if (this.mia(p)) {
			return precio == 0 ? new Orden("aceptar", "Poner en venta", Items.OAK_SIGN, () -> this.irse(q -> Ventanas.vender(q, p, null)))
				: new Orden("seguro", "Retirar de la venta", Items.BARRIER, () -> {
					Inmobiliaria.retirar(this.jugador, p);
					this.contestar("Ya no está en venta.");
				});
		}
		String pega = Inmobiliaria.impideComprar(this.jugador, p), impide = pega == null && this.saldo() >= precio ? Inmobiliaria.limite(this.jugador, p) : pega;
		if (impide != null) {
			return new Orden("dejar", "No puedes comprarla", Items.BARRIER, () -> {
				this.sonar(false);
				this.contestar(impide);
			});
		}
		return this.compra("Comprar por " + Texto.numero(precio), precio, "¿Comprar la parcela " + p.id() + " por " + Texto.numero(precio) + " monedas?", () -> {
			String error = Inmobiliaria.comprar(this.jugador, p, precio);
			if (error == null) {
				this.cerrar();
				return;
			}
			this.sonar(false);
			if (!this.sigue()) {
				this.elegida = null;
			}
			this.contestar(error);
		});
	}

	// --- Lo que se lee ----------------------------------------------------------------------------------------

	private String nota(Plano.Parcela p) {
		return this.pestana != Pestana.MIAS ? "Vende " + Parcelas.nombre(Parcelas.titulo(p.id()).dueno) : this.vaciando(p) ? "Se está vaciando" : Inmobiliaria.precio(p) > 0 ? "En venta" : "No está en venta";
	}

	private static String medida(Plano.Parcela p) {
		return p.lado() + "×" + p.lado();
	}

	private static String lejos(Plano.Parcela p) {
		return "a " + (int) Math.sqrt(p.umbral().distSqr(Plano.SPAWN)) + " m de la plaza";
	}

	private static String tamano(Plano.Parcela p) {
		String n = p.tamano().nombre;
		return Character.toUpperCase(n.charAt(0)) + n.substring(1);
	}

	private String[] vacio() {
		return switch (this.pestana) {
			case MEDIANAS -> new String[] {"No hay parcelas medianas en venta", "La ciudad las vende por " + Texto.numero(Plano.Tamano.MEDIANA.precio) + " monedas"};
			case GRANDES -> new String[] {"No hay parcelas grandes en venta", "La ciudad las vende por " + Texto.numero(Plano.Tamano.GRANDE.precio) + " monedas"};
			case MIAS -> new String[] {"No tienes parcelas para vender", "Solo se venden las medianas y las grandes"};
		};
	}

	// --- El dibujo --------------------------------------------------------------------------------------------

	private static String recortar(String texto, double alto, double ancho) {
		String t = texto;
		while (LAMINA.ancho(t, alto) > ancho) {
			t = t.substring(0, t.length() - 2).stripTrailing() + "…";
		}
		return t;
	}

	private static String arte(String clave) {
		return LAMINA.datos.get(clave).getAsString();
	}

	private void lista(MutableComponent t) {
		t.append(LAMINA.pieza(LAMINA.datos.getAsJsonArray("pestanas").get(this.pestana.ordinal()).getAsString()));
		List<Plano.Parcela> l = this.visibles();
		if (l.isEmpty()) {
			String[] v = this.vacio();
			t.append(LAMINA.pieza(arte("vacio"))).append(LAMINA.centrar("inmo_vacio0", 6.8, 88, v[0], CLARO)).append(LAMINA.centrar("inmo_vacio1", 6, 88, v[1], SUAVE));
		}
		for (int i = 0; i < l.size(); i++) {
			Plano.Parcela p = l.get(i);
			int precio = Inmobiliaria.precio(p);
			t.append(LAMINA.pieza(LAMINA.datos.getAsJsonArray("filas").get(i).getAsJsonArray().get(precio > 0 ? 1 : 0).getAsString()))
				.append(LAMINA.pieza(LAMINA.datos.getAsJsonArray("numeros").get(i).getAsJsonObject().get(Inmobiliaria.barrio(p)).getAsString()))
				.append(LAMINA.centrar("inmo_numero" + i, 7, 14.9, String.valueOf(p.id()), CLARO))
				.append(LAMINA.escribir("inmo_fila" + i, 6.6, 27, "Barrio " + Inmobiliaria.barrio(p) + " · " + medida(p), CLARO))
				.append(LAMINA.escribir("inmo_nota" + i, 5.4, 27, recortar(this.nota(p), 5.4, 92), SUAVE));
			if (precio > 0) {
				t.append(LAMINA.escribir("inmo_precio" + i, 7, 132, Texto.numero(precio), ORO));
			}
		}
	}

	private void ficha(MutableComponent t, Plano.Parcela p) {
		int precio = Inmobiliaria.precio(p), oficial = p.tamano().precio;
		t.append(LAMINA.pieza(arte("plano"))).append(LAMINA.pieza(LAMINA.datos.getAsJsonObject("sitios").get(String.valueOf(p.id())).getAsString()))
			.append(LAMINA.escribir("inmo_parcela", 8.6, 67, "Parcela " + p.id(), CLARO))
			.append(LAMINA.escribir("inmo_dato0", 6, 67, tamano(p) + ", de " + medida(p) + " bloques", SUAVE))
			.append(LAMINA.escribir("inmo_dato1", 6, 67, "Barrio " + Inmobiliaria.barrio(p) + ", " + lejos(p), SUAVE))
			.append(LAMINA.escribir("inmo_dato2", 6, 67, recortar(this.mia(p) ? "Es tuya" : this.nota(p), 6, 98), SUAVE))
			.append(LAMINA.escribir("inmo_precio", 9, 78, Texto.numero(precio > 0 ? precio : oficial), ORO));
		String pie = precio > 0 ? "Oficial: " + Texto.numero(oficial) : "Precio oficial";
		t.append(LAMINA.escribir("inmo_oficial", 5.4, 166 - LAMINA.ancho(pie, 5.4), pie, SUAVE));
		if (this.mia(p) && precio > 0) {
			LAMINA.datos.getAsJsonArray("acciones").forEach(a -> t.append(LAMINA.pieza(a.getAsString())));
		} else {
			t.append(LAMINA.pieza(arte("visitar")));
		}
	}

	@Override
	protected Component titulo(String frase) {
		if (!PaqueteRecursos.tiene(this.jugador)) {
			return Texto.de("&0&lInmobiliaria &8· &0" + Texto.numero(this.saldo()) + " monedas");
		}
		MutableComponent t = MenuMisiones.cabecera(this.jugador, 10, frase).append(COMUN.escribir("mision_grande", 13, 10, "Inmobiliaria", CLARO));
		if (this.elegida != null) {
			this.ficha(t, this.elegida);
		} else {
			this.lista(t);
			if (this.hojas() > 1) {
				t.append(LAMINA.pieza(arte("siguiente")));
			}
		}
		return t.append(MenuMonedas.volver()).append(this.dibujar(this.orden()));
	}

	// --- Los botones ------------------------------------------------------------------------------------------

	@Override
	protected void rellenar() {
		if (!this.sigue()) {
			this.elegida = null;
		}
		if (this.elegida != null) {
			this.botones(this.elegida);
		} else {
			this.listar();
		}
		this.abajo(q -> {
			if (this.elegida == null) {
				this.irse(Ventanas::parcelas);
			} else {
				this.ir(this.pestana, null);
			}
		}, this::orden);
	}

	private void listar() {
		for (Pestana p : Pestana.values()) {
			if (p == this.pestana && this.tactil) {
				continue; // Allí la lista ya se lee: su propio botón sobra.
			}
			this.boton((this.dibujado ? 9 : 0) + 3 * p.ordinal(), 3, 1, icono(p.icono, (p == this.pestana ? "&e&l" : "&f") + p.nombre), q -> this.ir(p, null), 5 + 56.5 * p.ordinal(), 36, 53, 15.4);
		}
		List<Plano.Parcela> l = this.visibles();
		if (l.isEmpty() && !this.dibujado) {
			String[] v = this.vacio();
			this.getContainer().setItem(22, icono(Items.PAPER, "&e" + v[0], "&7" + v[1]));
		}
		for (int i = 0; i < l.size(); i++) {
			Plano.Parcela p = l.get(i);
			int precio = Inmobiliaria.precio(p);
			String datos = "Parcela " + p.id() + " · " + medida(p);
			this.boton(
				18 + 9 * i, 9, 1,
				icono(
					Items.GRASS_BLOCK, precio > 0 ? "&e" + Texto.numero(precio) + " monedas" : "&f" + datos,
					"&7" + (precio > 0 ? datos + " · " : "") + "Barrio " + Inmobiliaria.barrio(p), "&7" + this.nota(p)
				),
				q -> this.elegir(p),
				5, 54.6 + 18 * i, 166, 16
			);
		}
		if (this.hojas() > 1) {
			this.boton(this.dibujado ? 8 : 53, 1, 1, icono(Items.MAP, "&fVer más", "&7Página " + (this.hoja + 1) + " de " + this.hojas()), q -> {
				this.hoja = (this.hoja + 1) % this.hojas();
				this.contestar(this.saludo());
			}, 151, 18.4, 18, 12);
		}
	}

	private void botones(Plano.Parcela p) {
		int precio = Inmobiliaria.precio(p);
		if (!this.dibujado) {
			this.getContainer().setItem(13, icono(
				Items.GRASS_BLOCK, "&eParcela " + p.id(), "&7" + tamano(p) + ", de " + medida(p) + " bloques", "&7Barrio " + Inmobiliaria.barrio(p) + ", " + lejos(p), "&7" + (this.mia(p) ? "Es tuya" : this.nota(p)),
				precio > 0 ? "&fPrecio: &e" + Texto.numero(precio) + " monedas" : "&7No está en venta", "&7Precio oficial: " + Texto.numero(p.tamano().precio)
			));
		}
		boolean dos = this.mia(p) && precio > 0;
		this.boton(39, dos ? 3 : 6, 1, icono(Items.ENDER_PEARL, "&fVisitar la parcela", "&7Ve a su entrada"), q -> this.irse(x -> Comandos.visitar(x, p)), 61.4, 88.8, dos ? 54 : 110, 15);
		if (dos) {
			this.boton(42, 3, 1, icono(Items.NAME_TAG, "&fCambiar el precio"), q -> this.irse(x -> Ventanas.vender(x, p, null)), 117.4, 88.8, 54, 15);
		}
	}
}
