package gg.calvos.craft.juego;

import gg.calvos.craft.Precio;
import gg.calvos.craft.ciudad.Vecinos;
import gg.calvos.craft.juego.Premios.Rareza;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;

/** El bazar de Gus Bemol: juguetes y objetos raros. Los instrumentos los vende Lola ({@link Instrumentos}) y las armas especiales, Fausto ({@link Arsenal}). Se pagan con monedas o con los vales de la Calvomática; los que se ganan jugando solo se enseñan. */
final class Bazar {
	static final String CLAVE = "bazar", QUIEN = "gus";
	private static final Set<String> RAREZAS = Set.of("bola_cristal", "bola_nieve", "paraguas", "lampara", "platillo", "bola_disco", "dragon_papel", "disfraz_dino", "tiovivo", "detonador");

	private Bazar() {
	}

	static void abrir(ServerPlayer j) {
		String frase = Vecinos.fraseTienda(j, CLAVE);
		abrir(j, null, frase.isEmpty() ? "Mira, elige y pruébalo." : frase);
	}

	/** Con ese artículo a la vista, o el primero. */
	static void abrir(ServerPlayer j, String clave, String frase) {
		if (!Sesion.iniciada(j) || Obra.impideVender(j)) {
			return;
		}
		if (Armas.de(clave) != null) {
			Arsenal.abrir(j, clave, frase);
			return;
		}
		if (Instrumentos.vende(clave)) {
			Instrumentos.abrir(j, clave, frase);
			return;
		}
		Mostrador.visto(j, CLAVE);
		if (!MenuEscaparate.cabe(j)) {
			Taller.bazar(j);
			return;
		}
		Feria.Objeto o = Feria.de(clave);
		int pestana = RAREZAS.contains(clave == null ? "" : clave) ? 1 : 0;
		if (o != null && o.clase() == Feria.Clase.ESPALDA) {
			Sastreria.complemento(j, clave);
			return;
		}
		MenuEscaparate.recibir(j, frase, (id, inventario) -> new Tienda(id, inventario, j, pestana, clave));
	}

	// --- Lo que cuesta y lo que pasa al comprarlo -----------------------------------------------------------------

	/** El puesto que lo vende. */
	static String puesto(String clave) {
		Feria.Objeto o = Feria.de(clave);
		return Armas.de(clave) != null ? Arsenal.CLAVE : Instrumentos.vende(clave) ? Instrumentos.CLAVE : o != null && o.clase() == Feria.Clase.ESPALDA ? Sastreria.CLAVE : CLAVE;
	}

	/** En monedas, o 0 si solo se consigue jugando. Sale más barato que buscarlo en la cápsula, pero más caro que lo que toque al azar. */
	static int precio(String clave) {
		Armas.Arma a = Armas.de(clave);
		Feria.Objeto o = Feria.de(clave);
		if (a != null ? a.como() != null : o == null || o.como() != null) {
			return 0;
		}
		if (a != null && a.precio() > 0) {
			return a.precio();
		}
		if (o != null && o.precio() > 0) {
			return o.precio();
		}
		return switch (a != null ? a.rareza() : o.rareza()) {
			case CALVA -> a != null ? 9000 : 6000;
			case MELENA -> a != null ? 4000 : 2500;
			default -> a != null ? 1500 : 1000;
		};
	}

	/** Lo que le cuesta a ese jugador, con el descuento de Lola si lo tiene: el que se enseña y el que se cobra. */
	static int precioPara(UUID id, String clave) {
		int precio = precio(clave);
		return Instrumentos.vende(clave) && Trompeta.rebaja(id) ? Trompeta.rebajado(precio) : precio;
	}

	/** Lo que vende Gus, del más barato al más caro. */
	static List<Feria.Objeto> genero(boolean rarezas) {
		return Feria.TODOS.stream().filter(o -> o.clase() == Feria.Clase.JUGUETE && RAREZAS.contains(o.clave()) == rarezas).sorted(Comparator.comparingInt(o -> precio(o.clave()))).toList();
	}

	static boolean suyo(UUID id, String clave) {
		Armas.Arma a = Armas.de(clave);
		return a != null ? Armas.tiene(id, a) : Feria.tiene(id, Feria.de(clave));
	}

	/** Cobra las monedas y lo entrega. @param visto el precio que estaba viendo @return lo que se le contesta */
	static String comprar(ServerPlayer j, String clave, int visto) {
		UUID id = j.getUUID();
		int precio = precioPara(id, clave);
		boolean rebajado = precio < precio(clave);
		if (precio == 0 || suyo(id, clave)) {
			return "Ya es tuyo.";
		}
		if (Instrumentos.vende(clave) && Trompeta.aMedias(j)) {
			return "Termina antes el encargo de Lola.";
		}
		if (precio > visto) {
			return "Tu descuento ha caducado: cuesta ¤" + Texto.numero(precio) + ".";
		}
		if (Parcelas.cuenta(id).monedas < precio) {
			return Compras.faltan(j, precio);
		}
		Parcelas.anotar(Armas.de(clave) != null ? Armas.de(clave).escudo() ? "Escudos" : "Armas especiales" : Instrumentos.vende(clave) ? "Instrumentos" : "Bazar", -precio);
		Parcelas.cambiar(id, c -> {
			c.monedas -= precio;
			c.rebajaHasta = rebajado ? 0 : c.rebajaHasta; // Vale una sola vez.
		});
		entregar(j, clave);
		String hecha = Compras.hecha(j, precio);
		Armas.Arma a = Armas.de(clave);
		if (a == null) {
			return hecha;
		}
		String donde = Armas.enBaul(j, a) ? "Está en tu baúl: /baul" : "Está en tu inventario.";
		j.sendSystemMessage(Texto.aviso("&fHas comprado un " + (a.escudo() ? "escudo" : "arma") + ": " + a.rareza().color + a.nombre() + "&f. " + donde));
		return "Compra realizada. " + donde;
	}

	static void entregar(ServerPlayer j, String clave) {
		if (Armas.de(clave) != null) {
			Armas.conseguir(j, Armas.de(clave));
		} else {
			Feria.conseguir(j, Feria.de(clave));
		}
		Mercado.asentar(j);
	}

	// --- La ventana -------------------------------------------------------------------------------------------------

	/** Lo que comparten el bazar, los instrumentos y los complementos de la sastrería. */
	abstract static class Tiendas extends MenuEscaparate {
		protected Tiendas(int id, Inventory inventario, ServerPlayer j, int pestana, String elegido) {
			super(id, inventario, j, pestana, elegido);
		}

		protected final Articulo de(Feria.Objeto o, boolean puesta) {
			return new Articulo(o.clave(), o.nombre(), o.rareza().nivel, color(o.rareza().color), o.que() + (puesta || o.clave().equals("disfraz_dino") ? Espalda.aviso(this.jugador) : "") + (o.como() == null || Feria.tiene(this.jugador.getUUID(), o) ? "" : " " + o.como()), Feria.objeto(o), o.clave() + (puesta && o.clave().equals("guitarra") ? "_puesta" : ""), -1, Feria.tiene(this.jugador.getUUID(), o));
		}

		@Override
		protected int cuesta(Articulo a) {
			return precioPara(this.jugador.getUUID(), a.clave());
		}

		@Override
		protected int antes(Articulo a) {
			return precio(a.clave());
		}

		protected final Accion conMonedas(String clave) {
			int precio = precioPara(this.jugador.getUUID(), clave);
			boolean llega = this.tengo() >= precio;
			return this.cobrar("comprar " + clave, !llega ? Compras.leFaltan(this.jugador, precio) : Compras.rotulo(Armas.de(clave) == null ? "Comprar" : Armas.de(clave).escudo() ? "Comprar escudo" : "Comprar arma", precio), "¤" + Texto.numero(precio), llega ? Tono.ORO : Tono.GRIS, j -> {
				if (!llega) {
					this.contestar(Compras.faltan(j, precio));
				} else if (precio < CARO || this.seguro("comprar " + clave, Compras.quedaran(j, precio))) {
					this.contestar(comprar(j, clave, precio));
				}
			});
		}

		protected final Accion conVales(String clave) {
			int cuesta = Taller.enVales(clave), tiene = Parcelas.cuenta(this.jugador.getUUID()).vales;
			return this.cobrar("canjear " + clave, Precio.boton("Canjear", Taller.vales(cuesta)), Taller.vales(cuesta), tiene < cuesta ? Tono.GRIS : Tono.AZUL, j -> {
				if (tiene < cuesta) {
					this.contestar("Tienes " + Taller.vales(tiene) + ". Salen de premios repetidos.");
				} else if (this.seguro("canjear " + clave, tiene == cuesta ? "Te quedarás sin vales." : (tiene - cuesta == 1 ? "Te quedará " : "Te quedarán ") + Taller.vales(tiene - cuesta) + ".")) {
					this.contestar(Taller.conVales(j, clave));
				}
			});
		}

		private Accion capsula(Premios.Capsula cual) {
			return new Accion("Probar suerte", Tono.AZUL, j -> this.irse(q -> Calvomatica.ir(q, cual)));
		}

		/** Lo que está expuesto en una de sus parcelas. */
		protected final Accion recoger(Expositor.Expuesto e) {
			return new Accion(e.sitio == null ? "De camino a tu baúl" : "Recoger de tu parcela " + e.parcela(), e.sitio == null ? Tono.GRIS : Tono.ORO, j -> this.contestar(Expositor.recoger(j, e)));
		}

		protected final List<Accion> delArma(Armas.Arma a) {
			String clave = a.clave();
			if (!Armas.tiene(this.jugador.getUUID(), a)) {
				return a.como() != null ? List.of(new Accion(Taller.progreso(this.jugador, a), Tono.GRIS, j -> this.contestar(a.como()))) : a.escudo() ? List.of(this.conMonedas(clave)) : List.of(this.conMonedas(clave), this.conVales(clave), this.capsula(Premios.Capsula.ARMAS));
			}
			if (Expositor.cual(this.jugador, a) != null) {
				return List.of(this.recoger(Expositor.cual(this.jugador, a)));
			}
			boolean la = Armas.laTiene(this.jugador, a);
			return List.of(new Accion(la ? a.escudo() ? "Ya lo tienes" : "Ya la tienes" : "Recuperar gratis", la ? Tono.GRIS : Tono.ORO, j -> this.contestar(Taller.recuperar(j, a))));
		}

		protected final List<Accion> delObjeto(Feria.Objeto o) {
			boolean suyo = Feria.tiene(this.jugador.getUUID(), o);
			Accion suena = Feria.suena(o) ? new Accion("Escuchar", Tono.AZUL, j -> {
				Feria.oir(j, o, this.quien());
				this.contestar("Así suena.");
			}) : null;
			if (!suyo) {
				return o.como() != null ? lista(new Accion(Botin.es(o.clave()) ? "Asalto del sábado" : o.como().replaceAll("\\.$", ""), Tono.GRIS, j -> this.contestar(o.como())), suena) : lista(this.conMonedas(o.clave()), o.enCapsula() ? this.conVales(o.clave()) : null, suena != null ? suena : o.enCapsula() ? this.capsula(Premios.Capsula.FERIA) : null);
			}
			boolean puesto = o.clave().equals(Parcelas.cuenta(this.jugador.getUUID()).espalda);
			Accion espalda = o.espalda() ? new Accion(puesto ? "Quitármelo de la espalda" : "Llevarlo a la espalda", puesto ? Tono.AZUL : Tono.ORO, j -> {
				Taller.aLaEspalda(j, o);
				this.contestar(puesto ? "Quitado." : Espalda.conCapa(j) ? "Puesto. Te queda muy bien." : "Puesto. Los demás ya lo ven.");
			}) : null;
			if (o.clase() == Feria.Clase.ESPALDA) {
				return List.of(espalda);
			}
			boolean lo = Taller.loTiene(this.jugador, o);
			Expositor.Expuesto expuesto = Expositor.cual(this.jugador, o);
			Accion recuperar = expuesto != null ? this.recoger(expuesto) : new Accion(lo ? "Ya lo tienes" : "Recuperar gratis", lo ? Tono.GRIS : Tono.ORO, j -> this.contestar(lo ? "Está en tu inventario o en tu baúl." : Taller.devolver(j, o)));
			return lo && expuesto == null ? lista(espalda, recuperar, suena) : lista(recuperar, espalda, suena);
		}
	}

	private static final class Tienda extends Tiendas {
		Tienda(int id, Inventory inventario, ServerPlayer j, int pestana, String elegido) {
			super(id, inventario, j, pestana, elegido);
			this.colocar();
		}

		@Override
		protected String puesto() {
			return CLAVE;
		}

		@Override
		protected String nombre() {
			return "Bazar";
		}

		@Override
		protected String quien() {
			return QUIEN;
		}

		@Override
		protected List<String> pestanas() {
			return List.of("Juguetes", "Rarezas");
		}

		@Override
		protected List<Articulo> articulos() {
			return genero(this.pestana == 1).stream().map(o -> this.de(o, false)).toList();
		}

		@Override
		protected List<Accion> acciones(Articulo a) {
			return this.delObjeto(Feria.de(a.clave()));
		}
	}
}
