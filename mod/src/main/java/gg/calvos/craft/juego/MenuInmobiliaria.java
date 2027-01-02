package gg.calvos.craft.juego;

import com.google.gson.JsonPrimitive;
import gg.calvos.craft.PaqueteRecursos;
import gg.calvos.craft.ciudad.Plano;
import gg.calvos.craft.ciudad.Vecinos;
import gg.calvos.craft.juego.Inmobiliaria.Zona;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/** Las parcelas en venta y la ficha de cada una, con su sitio en el plano. El dibujo sale de herramientas/generar_menu_inmobiliaria.py. */
public final class MenuInmobiliaria extends Compras {
	private static final Lamina LAMINA = new Lamina("menu_inmobiliaria.json", "inmo_menu"), COMUN = MenuMisiones.LAMINA;
	/** Cuántas caben. Si hay más, la última línea es la de ver otras. */
	/** Las líneas de la lista sin los gráficos del servidor; con ellos cabe una más. */
	private static final int FILAS = 4;

	private enum Pestana {
		MEDIANAS("Medianas", Plano.Tamano.MEDIANA, Items.OAK_SIGN, 0, 2, 5, 37.5), GRANDES("Grandes", Plano.Tamano.GRANDE, Items.DARK_OAK_SIGN, 2, 2, 44, 34.5), MIAS("Mis parcelas", null, Items.GRASS_BLOCK, 4, 3, 80, 52);

		private final String nombre;
		private final Plano.Tamano tamano;
		private final Item icono;
		/** Sus casillas, y lo que mide su dibujo. */
		private final int hueco, casillas;
		private final double x, ancho;

		Pestana(String nombre, Plano.Tamano tamano, Item icono, int hueco, int casillas, double x, double ancho) {
			this.nombre = nombre;
			this.tamano = tamano;
			this.icono = icono;
			this.hueco = hueco;
			this.casillas = casillas;
			this.x = x;
			this.ancho = ancho;
		}
	}

	/** El centro de lo que va a la derecha del plano. */
	private static final double LADO = 134.2;

	private Pestana pestana;
	private int hoja;
	/** Solo se enseñan las de esta zona, o todas si es null. En «Mis parcelas» no cuenta. */
	private Zona zona;
	/** Está eligiendo la zona. */
	private boolean eligiendo;
	/** La de la ficha, o null en las listas. */
	private Plano.Parcela elegida;
	/** La ficha por la que se abrió, mientras no se pase a una lista. */
	private Plano.Parcela entrada;
	/** En la ventana del modpack, las pequeñas: la primera es gratis. */
	private boolean pequenas;

	private MenuInmobiliaria(int id, Inventory inventario, ServerPlayer j, Plano.Parcela elegida) {
		super(id, inventario, j);
		this.elegida = this.entrada = elegida;
		// Se abre por lo que puede comprar; si ya tiene la mediana, por las grandes.
		this.pestana = elegida != null && this.mia(elegida) ? Pestana.MIAS
			: elegida != null && elegida.tamano() == Plano.Tamano.GRANDE || elegida == null && Parcelas.siguiente(j.getUUID()) == Plano.Tamano.GRANDE ? Pestana.GRANDES : Pestana.MEDIANAS;
		this.pequenas = elegida == null && this.conPequenas();
		this.colocar();
	}

	public static void abrir(ServerPlayer j) {
		String frase = Vecinos.fraseTienda(j, "inmobiliaria");
		abrir(j, null, frase.isEmpty() ? null : frase);
	}

	/** La ficha de esa parcela. El precio de la suya se cambia desde cualquier sitio. */
	static void ver(ServerPlayer j, Plano.Parcela p) {
		Parcelas.Titulo t = Parcelas.titulo(p.id());
		boolean suya = t != null && t.dueno.equals(j.getUUID()) && p.tamano() != Plano.Tamano.PEQUENA;
		if (suya && !Mostrador.aMano(j, "inmobiliaria")) {
			Ventanas.vender(j, p, null);
			return;
		}
		if (!Mostrador.atiende(j, "inmobiliaria")) {
			return;
		}
		if (suya || Inmobiliaria.precio(p) > 0) {
			abrir(j, p, null);
		} else {
			abrir(j, null, "Esa parcela ya no está en venta.");
		}
	}

	private static void abrir(ServerPlayer j, Plano.Parcela p, String frase) {
		Mostrador.visto(j, "inmobiliaria");
		MenuInmobiliaria m = new MenuInmobiliaria(0, j.getInventory(), j, p);
		String dice = frase == null ? m.saludo() : frase;
		mostrar(j, dice, (id, inventario) -> new MenuInmobiliaria(id, inventario, j, p));
	}

	private boolean mia(Plano.Parcela p) {
		Parcelas.Titulo t = Parcelas.titulo(p.id());
		return t != null && t.dueno.equals(this.jugador.getUUID());
	}

	private boolean vaciando(Plano.Parcela p) {
		return this.mia(p) && Parcelas.titulo(p.id()).porVaciar;
	}

	private List<Plano.Parcela> parcelas() {
		return this.pestana == Pestana.MIAS ? Parcelas.de(this.jugador.getUUID()).stream().filter(p -> p.tamano() != Plano.Tamano.PEQUENA).toList() : this.enVenta(this.zona);
	}

	private List<Plano.Parcela> enVenta(Zona z) {
		return Inmobiliaria.enVenta(this.pestana.tamano).stream().filter(p -> z == null || Zona.de(p) == z).toList();
	}

	/** Las líneas de la lista. */
	private int filas() {
		return this.entero() ? FILAS + 1 : FILAS;
	}

	private int hojas() {
		return this.elegida != null || this.eligiendo ? 1 : this.parcelas().size() <= this.filas() ? 1 : Math.ceilDiv(this.parcelas().size(), this.filas() - 1);
	}

	private List<Plano.Parcela> visibles() {
		this.hoja = Math.min(this.hoja, this.hojas() - 1);
		int caben = this.hojas() > 1 ? this.filas() - 1 : this.filas();
		return this.parcelas().stream().skip((long) this.hoja * caben).limit(caben).toList();
	}

	@Override
	protected String saludo() {
		if (this.elegida != null) {
			return this.vaciando(this.elegida) ? "Estamos retirando su contenido. Te avisaremos al terminar."
				: !this.mia(this.elegida) ? "Compras solo el terreno."
				: Inmobiliaria.precio(this.elegida) > 0 ? "Recibirás ¤" + Texto.numero(Inmobiliaria.cobra(Inmobiliaria.precio(this.elegida))) + " al venderla."
				: "Véndela a otro jugador por monedas.";
		}
		if (this.eligiendo) {
			return "Elige el barrio de la parcela.";
		}
		return this.pestana == Pestana.MIAS ? "Elige una parcela para venderla." : "Compra parcelas a otros jugadores.";
	}

	private void ir(Pestana p, Plano.Parcela elegida) {
		if (p != this.pestana) {
			this.hoja = 0;
		}
		this.pestana = p;
		this.elegida = elegida;
		this.entrada = elegida == null ? null : this.entrada;
		this.eligiendo = false;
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
		if (this.eligiendo) {
			return new Orden("aceptar", "Ver todos los barrios", Items.COMPASS, () -> this.elegirZona(null));
		}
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
		return this.compra(Compras.rotulo("Comprar", precio), precio, "¿Comprar la parcela " + p.id() + " por ¤" + Texto.numero(precio) + "?", () -> {
			String error = Inmobiliaria.comprar(this.jugador, p, precio);
			if (error == null && this.propia) {
				this.pequenas = false;
				this.ir(Pestana.MIAS, p);
				return;
			}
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
		if (this.zona != null && this.pestana != Pestana.MIAS) {
			return new String[] {"No hay ninguna en el " + this.zona.nombre, "Elige otra zona de la ciudad para ver más"};
		}
		return switch (this.pestana) {
			case MEDIANAS -> new String[] {"No hay parcelas medianas en venta", "Cuando un jugador venda la suya, aparecerá aquí"};
			case GRANDES -> new String[] {"No hay parcelas grandes en venta", "Cuando un jugador venda la suya, aparecerá aquí"};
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
		if (this.eligiendo) {
			t.append(LAMINA.pieza(arte("zonas")));
			if (this.zona != null) {
				t.append(LAMINA.pieza(LAMINA.datos.getAsJsonObject("marcos").get(this.zona.clave).getAsString()));
			}
			int todas = 0;
			for (Zona z : Zona.values()) {
				int hay = this.enVenta(z).size();
				todas += hay;
				t.append(LAMINA.escribir("inmo_cuantas" + linea(z), 5.6, 167 - LAMINA.ancho(this.cuantas(z), 5.6), this.cuantas(z), hay == 0 ? SUAVE : CLARO));
			}
			t.append(LAMINA.centrar("inmo_total", 16, LADO, String.valueOf(todas), ORO))
				.append(LAMINA.centrar("inmo_total0", 6, LADO, "Parcelas " + (this.pestana == Pestana.GRANDES ? "grandes" : "medianas"), CLARO)).append(LAMINA.centrar("inmo_total1", 6, LADO, "en venta en la ciudad", SUAVE));
			return;
		}
		t.append(LAMINA.pieza(LAMINA.datos.getAsJsonArray("pestanas").get(this.pestana.ordinal()).getAsString()));
		if (this.pestana != Pestana.MIAS) {
			t.append(LAMINA.pieza(LAMINA.datos.getAsJsonObject("filtros").get(clave(this.zona)).getAsString()));
		}
		List<Plano.Parcela> l = this.visibles();
		if (l.isEmpty()) {
			String[] v = this.vacio();
			t.append(LAMINA.pieza(arte("vacio"))).append(LAMINA.centrar("inmo_vacio0", 7.4, 88, v[0], CLARO)).append(LAMINA.centrar("inmo_vacio1", 6.2, 88, v[1], SUAVE));
		} else if (l.size() < 3 && this.hojas() == 1) {
			t.append(LAMINA.pieza(LAMINA.datos.getAsJsonArray("sobra").get(l.size() - 1).getAsString())).append(LAMINA.centrar("inmo_vacio1", 6.2, 88, this.vacio()[1], SUAVE));
		}
		boolean mias = this.pestana == Pestana.MIAS;
		Plano.Tamano venden = mias ? Plano.Tamano.MEDIANA : this.pestana.tamano;
		int lado = Plano.PARCELAS.stream().filter(p -> p.tamano() == venden).findFirst().orElseThrow().lado();
		t.append(Pie.rotulo(mias ? "Vende a otros jugadores" : "Las que vende la ciudad", this.hojas() > 1 ? "Página " + (this.hoja + 1) + " de " + this.hojas() : "")).append(Pie.ficha()).append(LAMINA.pieza(arte("oficial")))
			.append(LAMINA.escribir("inmo_ciudad", 8.6, 72, mias ? "Tú pones el precio" : this.pestana == Pestana.GRANDES ? "Parcela grande" : "Parcela mediana", CLARO))
			.append(LAMINA.escribir("inmo_ciudad0", 6.2, 72, mias ? "De cada venta recibes" : lado + "×" + lado + " bloques", SUAVE))
			.append(LAMINA.escribir("inmo_ciudad1", 11, 72, mias ? Inmobiliaria.cobra(100) + " %" : "¤" + Texto.numero(venden.precio), ORO))
			.append(LAMINA.escribir("inmo_ciudad2", 5.8, 72, mias ? "Medianas y grandes" : "Precio oficial", SUAVE));
		for (int i = 0; i < l.size(); i++) {
			Plano.Parcela p = l.get(i);
			int precio = Inmobiliaria.precio(p);
			t.append(LAMINA.pieza(LAMINA.datos.getAsJsonArray("filas").get(i).getAsJsonArray().get(precio > 0 ? 1 : 0).getAsString()))
				.append(LAMINA.pieza(LAMINA.datos.getAsJsonArray("numeros").get(i).getAsJsonObject().get(Zona.de(p).clave).getAsString()))
				.append(LAMINA.centrar("inmo_numero" + i, 7, 14.9, String.valueOf(p.id()), CLARO))
				.append(LAMINA.escribir("inmo_fila" + i, 7, 27, Zona.de(p).nombre, CLARO))
				.append(LAMINA.escribir("inmo_nota" + i, 5.6, 27, recortar(this.nota(p), 5.6, 94), SUAVE));
			if (precio > 0) {
				t.append(LAMINA.escribir("inmo_precio" + i, 7.6, 136, Texto.numero(precio), ORO));
			}
		}
	}

	private void ficha(MutableComponent t, Plano.Parcela p) {
		int precio = Inmobiliaria.precio(p), oficial = p.tamano().precio;
		boolean mia = this.mia(p), dos = mia && precio > 0;
		t.append(LAMINA.pieza(LAMINA.datos.getAsJsonArray("planos").get(dos ? 1 : 0).getAsString())).append(LAMINA.pieza(LAMINA.datos.getAsJsonObject("sitios").get(String.valueOf(p.id())).getAsString()))
			.append(LAMINA.escribir("inmo_parcela", 9.4, 7, "Parcela " + p.id(), CLARO)).append(LAMINA.pieza(LAMINA.datos.getAsJsonObject("etiqueta").get(Zona.de(p).clave).getAsString()));
		String[][] datos = {{"Tamaño", tamano(p) + ", " + medida(p)}, {"Distancia", "A" + lejos(p).substring(1)}, {mia ? "Propietario" : "Vendedor", mia ? "Es tuya" : Parcelas.nombre(Parcelas.titulo(p.id()).dueno)}};
		for (int i = 0; i < datos.length; i++) {
			t.append(LAMINA.escribir("inmo_que" + i, 5.6, 104, datos[i][0], SUAVE)).append(LAMINA.escribir("inmo_dato" + i, 6.8, 104, recortar(datos[i][1], 6.8, 63), CLARO));
		}
		t.append(LAMINA.escribir("inmo_que3", 5.6, 104, precio > 0 ? "Precio de venta" : "Precio oficial", SUAVE)).append(LAMINA.escribir("inmo_precio", 11, 118, Texto.numero(precio > 0 ? precio : oficial), ORO));
		if (precio > 0) {
			t.append(LAMINA.escribir("inmo_oficial", 6, 104, "Oficial: ¤" + Texto.numero(oficial), SUAVE));
		}
		if (dos) {
			t.append(LAMINA.pieza(arte("precio")));
		} else {
			List<String> l = LAMINA.partir(mia ? "Véndela a otro jugador al precio que elijas." : "Compras el terreno, sin lo que haya construido.", 5.8, 62);
			for (int i = 0; i < Math.min(3, l.size()); i++) {
				t.append(LAMINA.escribir("inmo_aviso" + i, 5.8, 104, l.get(i), SUAVE));
			}
		}
		t.append(LAMINA.pieza(arte("visitar")));
	}

	@Override
	protected int tono() {
		return Toldo.color("inmobiliaria");
	}

	@Override
	protected Component titulo(String frase) {
		if (!PaqueteRecursos.tiene(this.jugador)) {
			return titulo(this.jugador, "Inmobiliaria");
		}
		MutableComponent t = Toldo.cabecera(this.jugador, "inmobiliaria", "Inmobiliaria", frase, false);
		if (this.elegida != null) {
			this.ficha(t, this.elegida);
		} else {
			this.lista(t);
			if (this.hojas() > 1) {
				t.append(LAMINA.pieza(arte("mas"))).append(LAMINA.centrar("inmo_mas", 6.6, 88, "Ver más (" + (this.hoja + 1) + " de " + this.hojas() + ")", SUAVE));
			}
		}
		return t.append(this.pie(this.orden()));
	}

	/** En Bedrock, como las demás tiendas: las parcelas en los estantes y, a un lado, la ficha de la que se toca. */
	@Override
	protected Aspecto aspecto(String frase) {
		if (!this.tactil) {
			return null;
		}
		boolean mias = this.pestana == Pestana.MIAS;
		Aspecto a = Aspecto.tienda(this.jugador, "inmobiliaria", "Inmobiliaria", frase);
		for (Pestana p : Pestana.values()) {
			a.pestana(p.nombre, p == this.pestana, () -> this.ir(p, null));
		}
		Plano.Tamano venden = mias ? Plano.Tamano.MEDIANA : this.pestana.tamano;
		int lado = Plano.PARCELAS.stream().filter(p -> p.tamano() == venden).findFirst().orElseThrow().lado();
		List<Plano.Parcela> l = this.parcelas();
		String[] vacio = this.vacio();
		a.entrada(mias ? "Vende a otros jugadores" : "Parcela " + venden.nombre, dibujo(venden), Stream.of(
			mias ? "&7Tú pones el precio, y de cada venta recibes el " + Inmobiliaria.cobra(100) + " %." : "&7" + lado + "×" + lado + " bloques", mias ? "" : "&fPrecio oficial: &e¤" + Texto.numero(venden.precio)
		).filter(t -> !t.isEmpty()).<Component>map(Botonera::linea).toList(), List.of(new Aspecto.Toque(Aspecto.Papel.VERDE, "Ver parcelas libres", () -> this.irse(Ventanas::libres))));
		if (l.isEmpty()) {
			a.sinNada("§f" + vacio[0] + "\n§r" + vacio[1], dibujo(venden));
		}
		Plano.Parcela antes = this.elegida;
		boolean seguro = this.seguro;
		for (Plano.Parcela p : l) {
			int precio = Inmobiliaria.precio(p);
			this.elegida = p;
			this.seguro = seguro && p == antes;
			Orden o = this.orden();
			List<Aspecto.Toque> toques = new ArrayList<>();
			toques.add(new Aspecto.Toque(switch (o.dibujo()) {
				case "entregar" -> Aspecto.Papel.VERDE;
				case "seguro" -> Aspecto.Papel.ROJO;
				case "aceptar" -> Aspecto.Papel.ORO;
				default -> Aspecto.Papel.GRIS;
			}, o.texto(), () -> {
				if (p != this.elegida) {
					this.elegida = p;
					this.seguro = false;
				}
				if (this.sigue()) {
					this.orden().accion().run();
				} else {
					this.elegir(p);
				}
			}));
			if (this.mia(p) && precio > 0) {
				toques.add(new Aspecto.Toque(Aspecto.Papel.AZUL, "Cambiar el precio", () -> this.irse(q -> Ventanas.vender(q, p, null))));
			}
			toques.add(new Aspecto.Toque(Aspecto.Papel.AZUL, "Visitar la parcela", () -> this.irse(q -> Comandos.visitar(q, p))));
			a.articulo(precio > 0 ? 'a' : 'i', precio > 0 ? String.valueOf(precio) : "", "Parcela " + p.id() + "\n" + Zona.de(p).nombre, dibujo(p.tamano()), List.of(
				linea("&7" + tamano(p) + ", de " + medida(p) + " bloques, " + lejos(p)), linea("&7" + this.nota(p)), linea("&7Precio oficial: ¤" + Texto.numero(p.tamano().precio))
			), toques, p == antes);
		}
		this.elegida = antes;
		this.seguro = seguro;
		return a;
	}

	// --- La ventana del modpack -------------------------------------------------------------------------------

	/** La primera se reclama gratis: si aún no la tiene, es lo que viene a buscar. */
	private boolean conPequenas() {
		return this.propia && Parcelas.siguiente(this.jugador.getUUID()) == Plano.Tamano.PEQUENA;
	}

	@Override
	protected boolean enVentana() {
		return true;
	}

	/** Allí se pasa de una a otra sin preguntar: con cada clic llega la que tenía delante. */
	@Override
	protected void mirando(String clave) {
		Plano.Parcela p = parcela(clave);
		if (p != this.elegida) {
			this.elegida = p;
			this.seguro = false;
		}
	}

	private static String clave(Plano.Parcela p) {
		return "p" + p.id();
	}

	private static Plano.Parcela parcela(String clave) {
		int n = clave.matches("p\\d{1,4}") ? Integer.parseInt(clave.substring(1)) : 0;
		return n > 0 && n <= Plano.PARCELAS.size() ? Plano.PARCELAS.get(n - 1) : null;
	}

	/** Las pestañas, con las pequeñas delante para quien aún no tiene la suya. */
	private void irA(int cual) {
		boolean con = this.conPequenas();
		this.pequenas = con && cual == 0;
		this.ir(this.pequenas ? Pestana.MEDIANAS : Pestana.values()[con ? cual - 1 : cual], null);
	}

	/**
	 * La ciudad desde el aire, con las parcelas que se pueden conseguir (cliente/InmobiliariaPropia.java): las que venden otros jugadores y las que están libres, que aquí se reclaman.
	 * De las libres, que son muchas y se consiguen todas igual, solo viaja el número y cómo es su zona.
	 */
	@Override
	protected VentanaDeMenu ventana(String frase) {
		UUID yo = this.jugador.getUUID();
		boolean mias = this.pestana == Pestana.MIAS, con = this.conPequenas();
		this.pequenas &= con;
		Plano.Tamano t = this.pequenas ? Plano.Tamano.PEQUENA : this.pestana.tamano;
		List<String> pestanas = new ArrayList<>(Stream.of(Pestana.values()).map(p -> p.nombre).toList());
		if (con) {
			pestanas.addFirst("Pequeñas");
		}
		VentanaDeMenu v = VentanaDeMenu.tienda(this.jugador, "inmobiliaria", "inmobiliaria", "Inmobiliaria", this.tono(), "amparo", frase, frase.equals(this.saludo()))
			.pestanas(pestanas, this.pequenas ? 0 : this.pestana.ordinal() + (con ? 1 : 0), this::irA)
			.hace("elige", () -> this.contestar(this.saludo())).hace("visita", VentanaDeMenu.cada(Plano.PARCELAS.size() + 1, n -> this.irse(q -> Comandos.visitar(q, Plano.PARCELAS.get(Math.max(n, 1) - 1)))));
		if (this.elegida != null) {
			v.dato("elegido", clave(this.elegida));
		}
		v.dato("mias", String.join("/", Parcelas.de(yo).stream().map(p -> String.valueOf(p.id())).toList()))
			.dato("barrios", Plano.PARCELAS.stream().map(p -> String.valueOf(Zona.de(p).ordinal())).collect(Collectors.joining()));
		Plano.Parcela antes = this.elegida;
		boolean seguro = this.seguro;
		for (Plano.Parcela p : mias ? Parcelas.de(yo) : this.pequenas ? List.<Plano.Parcela>of() : Inmobiliaria.enVenta(t)) {
			this.elegida = p;
			this.seguro = seguro && p == antes;
			int precio = Inmobiliaria.precio(p);
			boolean mia = this.mia(p), cambia = mia && precio > 0;
			Orden o = mia && p.tamano() == Plano.Tamano.PEQUENA ? this.nada("Las pequeñas no se venden") : this.orden();
			String impide = mia ? null : Inmobiliaria.impideComprar(this.jugador, p);
			if (!mia && impide == null) {
				impide = Inmobiliaria.limite(this.jugador, p);
			}
			List<Runnable> botones = new ArrayList<>(List.of(o.accion()));
			if (cambia) {
				botones.add(() -> this.irse(q -> Ventanas.vender(q, p, null)));
			}
			v.cosa(
				clave(p), "Parcela " + p.id(), impide != null ? impide : mia ? this.vaciando(p) ? "Se está vaciando: te avisaremos al terminar." : precio > 0 ? "En venta. Recibirás ¤" + Texto.numero(Inmobiliaria.cobra(precio)) + " cuando alguien la compre." : p.tamano() == Plano.Tamano.PEQUENA ? "Es tuya. Solo se venden las medianas y las grandes." : "Es tuya. Puedes venderla a otro jugador al precio que elijas." : "Compras el terreno, sin lo que haya construido.",
				net.minecraft.world.item.ItemStack.EMPTY,
				VentanaDeMenu.marcas("cuesta", precio > 0 ? precio : null, "vende", mia ? null : Parcelas.nombre(Parcelas.titulo(p.id()).dueno), "mia", mia ? "" : null, "a0", tono(o) + " " + o.texto(), "a1", cambia ? "OTRO Cambiar el precio" : null),
				botones
			);
		}
		this.elegida = antes;
		this.seguro = seguro;
		if (mias) {
			return v.dato("recibes", Inmobiliaria.cobra(100)).dato("vacio", "Aún no tienes parcela").dato("vacio2", con ? "Elige la primera en «Pequeñas»: es gratis." : "Elige una en las demás pestañas.");
		}
		Map<UUID, Boolean> activos = new HashMap<>();
		List<String> libres = Plano.PARCELAS.stream().filter(p -> p.tamano() == t && Parcelas.libre(p)).map(p -> p.id() + "." + Vecindad.de(p, yo, activos).cual()).toList();
		String turno = Parcelas.turno(yo, t);
		// El que espera el segundo clic es el de una sola.
		this.seguro = false;
		Orden o = this.reclamar(antes, t, turno);
		this.seguro = seguro;
		if (seguro && antes != null && Parcelas.libre(antes)) {
			Orden espera = this.reclamar(antes, t, turno);
			v.dato("seguro", clave(antes)).dato("a0seguro", tono(espera) + " " + espera.texto());
		}
		v.dato("libres", String.join("/", libres)).dato("precio", t.precio).dato("a0", tono(o) + " " + o.texto()).dato("que", turno != null ? turno.replaceAll("&.", "") : t.precio == 0 ? "Está libre. Tu primera parcela es gratis." : "Está libre: es tuya en cuanto la reclames.")
			.dato("vacio", "No quedan parcelas " + t.nombre + "s").dato("vacio2", "Cuando un jugador venda la suya, aparecerá aquí.")
			.hace("libre", VentanaDeMenu.cada(Plano.PARCELAS.size() + 1, n -> {
				this.elegida = Plano.PARCELAS.get(Math.max(n, 1) - 1);
				this.reclamar(this.elegida, this.elegida.tamano(), Parcelas.turno(yo, this.elegida.tamano())).accion().run();
			}));
		return v;
	}

	/** Lo que se hace con una que está libre. */
	private Orden reclamar(Plano.Parcela p, Plano.Tamano t, String turno) {
		if (turno != null) {
			return new Orden("dejar", "No puedes reclamarla", Items.BARRIER, () -> {
				this.sonar(false);
				this.contestar(turno.replaceAll("&.", ""));
			});
		}
		Runnable hacer = () -> {
			if (Parcelas.libre(p)) {
				this.irse(q -> Comandos.conseguir(q, p));
			} else {
				this.elegida = null;
				this.sonar(false);
				this.contestar("Esa parcela ya no está libre.");
			}
		};
		return t.precio == 0 ? new Orden("aceptar", "Reclamar gratis", Items.GRASS_BLOCK, hacer)
			: this.compra(Compras.rotulo("Reclamar", t.precio), t.precio, p == null ? "" : "¿Reclamar la parcela " + p.id() + " por ¤" + Texto.numero(t.precio) + "?", hacer);
	}

	private static String tono(Orden o) {
		return switch (o.dibujo()) {
			case "aceptar" -> "ORO";
			case "entregar" -> "VERDE";
			case "seguro" -> "ROJO";
			default -> "GRIS";
		};
	}

	private static String dibujo(Plano.Tamano t) {
		return t == Plano.Tamano.GRANDE ? "ui/calvos/figura-parcela-grande" : "ui/calvos/figura-parcela-mediana";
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
		this.abajo(this::orden);
	}

	@Override
	protected Runnable atras() {
		return this.propia || !this.eligiendo && this.elegida == this.entrada ? null : () -> this.ir(this.pestana, null);
	}

	private static String clave(Zona z) {
		return z == null ? "todas" : z.clave;
	}

	private String cuantas(Zona z) {
		int n = this.enVenta(z).size();
		return n == 0 ? "Ninguna" : n + " en venta";
	}

	private void elegirZona(Zona z) {
		this.zona = z;
		this.hoja = 0;
		this.ir(this.pestana, null);
	}

	/** En qué línea está dibujada al elegir. */
	private static int linea(Zona z) {
		return LAMINA.datos.getAsJsonArray("zonas_orden").asList().indexOf(new JsonPrimitive(z.clave));
	}

	private void zonas() {
		for (Zona z : Zona.values()) {
			int n = linea(z);
			this.boton(this.entero() ? 14 + 9 * n : 11 + 9 * (n / 3) + 2 * (n % 3), this.entero() ? 4 : 1, 1, icono(z.icono, z.color + z.nombre, "&7" + this.cuantas(z)), q -> this.elegirZona(z), 97.5, 35.2 + 18 * n, 73.5, 16.6);
		}
	}

	private void listar() {
		if (this.eligiendo) {
			this.zonas();
			return;
		}
		for (Pestana p : Pestana.values()) {
			this.boton(p.hueco, p.casillas, 1, icono(p.icono, (p == this.pestana ? "&e&l" : "&f") + p.nombre), q -> this.ir(p, null), p.x, Toldo.PESTANAS, p.ancho, Toldo.ALTO);
		}
		if (this.pestana != Pestana.MIAS) {
			this.boton(7, 2, 1, icono(this.zona == null ? Items.COMPASS : this.zona.icono, "&fZona: " + (this.zona == null ? "todas" : this.zona.color + this.zona.nombre)), q -> {
				this.eligiendo = true;
				this.contestar(this.saludo());
			}, 134.4, Toldo.PESTANAS, 36.6, Toldo.ALTO);
		}
		List<Plano.Parcela> l = this.visibles();
		if (l.isEmpty() && !this.dibujado) {
			String[] v = this.vacio();
			this.getContainer().setItem(22, icono(Items.PAPER, "&e" + v[0], "&7" + v[1]));
		}
		for (int i = 0; i < l.size(); i++) {
			Plano.Parcela p = l.get(i);
			int precio = Inmobiliaria.precio(p);
			String datos = "Parcela " + p.id() + " · " + medida(p), barrio = Zona.de(p).color + Zona.de(p).nombre;
			this.boton(
				9 + 9 * i, 9, 1,
				icono(
					Zona.de(p).icono, precio > 0 ? "&e¤" + Texto.numero(precio) : "&f" + datos,
					barrio + (precio > 0 ? " &7· " + datos : ""), "&7" + this.nota(p)
				),
				q -> this.elegir(p),
				5, 35.2 + 18 * i, 166, 16.6
			);
		}
		if (this.hojas() > 1) {
			this.boton(this.entero() ? 45 : 53, this.entero() ? 9 : 1, 1, icono(Items.MAP, "&fVer más", "&7Página " + (this.hoja + 1) + " de " + this.hojas()), q -> {
				this.hoja = (this.hoja + 1) % this.hojas();
				this.contestar(this.saludo());
			}, 5, 107.2, 166, 16.6);
		}
	}

	private void botones(Plano.Parcela p) {
		int precio = Inmobiliaria.precio(p);
		if (!this.dibujado) {
			this.getContainer().setItem(13, icono(
				Items.GRASS_BLOCK, "&eParcela " + p.id(), "&7" + tamano(p) + ", de " + medida(p) + " bloques", Zona.de(p).color + Zona.de(p).nombre + "&7, " + lejos(p), "&7" + (this.mia(p) ? "Es tuya" : this.nota(p)),
				precio > 0 ? "&fPrecio: &e¤" + Texto.numero(precio) : "&7No está en venta", "&7Precio oficial: " + Texto.numero(p.tamano().precio)
			));
		}
		boolean dos = this.mia(p) && precio > 0;
		this.boton(this.entero() ? 77 : 39, this.entero() ? 4 : 1, 1, icono(Items.ENDER_PEARL, "&fVisitar la parcela", "&7Ve a su entrada"), q -> this.irse(x -> Comandos.visitar(x, p)), 97.5, 175.6, 73.5, 15.4);
		if (dos) {
			this.boton(this.entero() ? 68 : 41, this.entero() ? 4 : 1, 1, icono(Items.NAME_TAG, "&fCambiar el precio"), q -> this.irse(x -> Ventanas.vender(x, p, null)), 97.5, 157.6, 73.5, 15.4);
		}
	}
}
