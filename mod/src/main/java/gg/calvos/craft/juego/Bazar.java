package gg.calvos.craft.juego;

import gg.calvos.craft.ciudad.Vecinos;
import gg.calvos.craft.juego.Premios.Rareza;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;

/** El bazar de Gus Bemol: juguetes y objetos raros. Los instrumentos los vende Lola ({@link Instrumentos}) y las armas especiales, Fausto ({@link Arsenal}). Se pagan con monedas o con los vales de la Calvomática; los que se ganan jugando solo se enseñan. */
final class Bazar {
	static final String CLAVE = "bazar", QUIEN = "gus";
	private static final Set<String> RAREZAS = Set.of("bola_cristal", "bola_nieve", "paraguas", "lampara");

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
		Tienda m = new Tienda(0, j.getInventory(), j, pestana, clave);
		Botonera.mostrar(j, new SimpleMenuProvider((id, inventario, quien) -> new Tienda(id, inventario, j, pestana, clave), m.titulo(frase)), frase);
	}

	// --- Lo que cuesta y lo que pasa al comprarlo -----------------------------------------------------------------

	/** En monedas, o 0 si solo se consigue jugando. Sale más barato que buscarlo en la cápsula, pero más caro que lo que toque al azar. */
	static int precio(String clave) {
		Armas.Arma a = Armas.de(clave);
		Feria.Objeto o = Feria.de(clave);
		if (a != null ? a.como() != null : o == null || o.como() != null) {
			return 0;
		}
		return switch (a != null ? a.rareza() : o.rareza()) {
			case CALVA -> a != null ? 9000 : 6000;
			case MELENA -> a != null ? 4000 : 2500;
			default -> a != null ? 1500 : 1000;
		};
	}

	static boolean suyo(UUID id, String clave) {
		Armas.Arma a = Armas.de(clave);
		return a != null ? Armas.tiene(id, a) : Feria.tiene(id, Feria.de(clave));
	}

	/** Cobra las monedas y lo entrega. @return lo que se le contesta */
	static String comprar(ServerPlayer j, String clave) {
		int precio = precio(clave);
		if (precio == 0 || suyo(j.getUUID(), clave)) {
			return "Ya es tuyo.";
		}
		if (!Parcelas.pagar(j.getUUID(), precio, Armas.de(clave) != null ? "Armas especiales" : Instrumentos.vende(clave) ? "Instrumentos" : "Bazar")) {
			return "Te faltan ¤" + Texto.numero(precio - Parcelas.cuenta(j.getUUID()).monedas) + ".";
		}
		entregar(j, clave);
		return "Compra realizada.";
	}

	static void entregar(ServerPlayer j, String clave) {
		if (Armas.de(clave) != null) {
			Armas.conseguir(j, Armas.de(clave));
		} else {
			Feria.conseguir(j, Feria.de(clave));
		}
		Mercado.asentar(j);
		j.level().playSound(null, j.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.5F, 1.2F);
	}

	// --- La ventana -------------------------------------------------------------------------------------------------

	/** Lo que comparten el bazar, los instrumentos y los complementos de la sastrería. */
	abstract static class Tiendas extends MenuEscaparate {
		protected Tiendas(int id, Inventory inventario, ServerPlayer j, int pestana, String elegido) {
			super(id, inventario, j, pestana, elegido);
		}

		protected final Articulo de(Feria.Objeto o, boolean puesta) {
			return new Articulo(o.clave(), o.nombre(), o.rareza().nivel, color(o.rareza().color), o.que(), Feria.objeto(o), o.clave() + (puesta && o.clave().equals("guitarra") ? "_puesta" : ""), -1, Feria.tiene(this.jugador.getUUID(), o));
		}

		@Override
		protected int cuesta(Articulo a) {
			return precio(a.clave());
		}

		@Override
		protected int cupones(Articulo a) {
			return Cupones.cuesta(a.clave());
		}

		/** @param comprar qué hace al confirmar; @return lo que contesta */
		protected final Accion conCupones(String clave, java.util.function.Function<ServerPlayer, String> comprar) {
			int cuesta = Cupones.cuesta(clave), falta = cuesta - Cupones.saldo(this.jugador.getUUID());
			return new Accion("Comprar por " + Cupones.precio(cuesta), falta > 0 ? Tono.GRIS : Tono.CUPON, j -> {
				if (falta > 0) {
					this.contestar(Cupones.faltan(falta));
				} else if (this.confirmado("cupones " + clave, Cupones.cupones(cuesta))) {
					this.contestar(comprar.apply(j));
				}
			});
		}

		/** Rosa si le faltan para lo que está viendo: entonces es lo que toca pulsar. */
		protected final Accion conseguirCupones(String clave) {
			return new Accion("Conseguir cupones", Cupones.cuesta(clave) > Cupones.saldo(this.jugador.getUUID()) ? Tono.CUPON : Tono.ORO, j -> this.irse(Cupones::abrir));
		}

		/** Los de pagar un juguete o un instrumento, según cómo se vean los precios. @param otro el que va el último si no sobran vales, o null */
		protected final List<Accion> pagar(Feria.Objeto o, Accion otro) {
			if (this.enCupones() && Cupones.cuesta(o.clave()) > 0) {
				return lista(this.conCupones(o.clave(), j -> Cupones.comprar(j, o.clave())), this.conseguirCupones(o.clave()), otro);
			}
			Accion monedas = this.conMonedas(o.clave());
			return lista(this.enCupones() ? new Accion("Solo con monedas: ¤" + Texto.numero(precio(o.clave())), monedas.tono(), monedas.hacer()) : monedas, this.conVales(o.clave()), otro);
		}

		protected final Accion conMonedas(String clave) {
			int precio = precio(clave), falta = precio - this.tengo();
			return new Accion("Comprar por ¤" + Texto.numero(precio), falta > 0 ? Tono.GRIS : Tono.ORO, j -> {
				if (falta > 0) {
					this.contestar("Te faltan ¤" + Texto.numero(falta) + ".");
				} else if (this.confirmado("comprar " + clave, "¤" + Texto.numero(precio))) {
					this.contestar(comprar(j, clave));
				}
			});
		}

		protected final Accion conVales(String clave) {
			int cuesta = Taller.enVales(clave), tiene = Parcelas.cuenta(this.jugador.getUUID()).vales;
			return new Accion("Canjear " + Taller.vales(cuesta), tiene < cuesta ? Tono.GRIS : Tono.VERDE, j -> {
				if (tiene < cuesta) {
					this.contestar("Tienes " + Taller.vales(tiene) + ". Salen de premios repetidos.");
				} else if (this.confirmado("canjear " + clave, Taller.vales(cuesta))) {
					this.contestar(Taller.conVales(j, clave));
				}
			});
		}

		private Accion capsula(Premios.Capsula cual) {
			return new Accion("Probar suerte", Tono.AZUL, j -> this.irse(q -> Calvomatica.ir(q, cual)));
		}

		protected final List<Accion> delArma(Armas.Arma a) {
			String clave = a.clave();
			if (!Armas.tiene(this.jugador.getUUID(), a)) {
				return a.como() != null ? List.of(new Accion(Taller.progreso(this.jugador, a), Tono.GRIS, j -> this.contestar(a.como()))) : List.of(this.conMonedas(clave), this.conVales(clave), this.capsula(Premios.Capsula.ARMAS));
			}
			boolean la = Armas.laTiene(this.jugador, a);
			return List.of(new Accion(la ? "Ya la tienes" : "Recuperar gratis", la ? Tono.GRIS : Tono.ORO, j -> this.contestar(Taller.recuperar(j, a))));
		}

		protected final List<Accion> delObjeto(Feria.Objeto o) {
			boolean suyo = Feria.tiene(this.jugador.getUUID(), o);
			Accion suena = Feria.suena(o) ? new Accion("Escuchar", Tono.AZUL, j -> {
				Feria.oir(j, o);
				this.contestar("Así suena.");
			}) : null;
			if (!suyo) {
				return o.como() != null ? lista(new Accion(o.como(), Tono.GRIS, j -> this.contestar(o.como())), suena) : this.pagar(o, suena != null ? suena : this.capsula(Premios.Capsula.FERIA));
			}
			boolean puesto = o.clave().equals(Parcelas.cuenta(this.jugador.getUUID()).espalda);
			Accion espalda = o.espalda() ? new Accion(puesto ? "Quitármelo de la espalda" : "Llevarlo a la espalda", puesto ? Tono.AZUL : Tono.ORO, j -> {
				Taller.aLaEspalda(j, o);
				this.contestar(puesto ? "Quitado." : "Puesto. Te queda muy bien.");
			}) : null;
			if (o.clase() == Feria.Clase.ESPALDA) {
				return List.of(espalda);
			}
			boolean lo = Taller.loTiene(this.jugador, o);
			Accion recuperar = new Accion(lo ? "Ya lo tienes" : "Recuperar gratis", lo ? Tono.GRIS : Tono.ORO, j -> this.contestar(lo ? "Está en tu inventario o en tu baúl." : Taller.devolver(j, o)));
			return lista(recuperar, espalda, suena);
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
			return Feria.TODOS.stream().filter(o -> o.clase() == Feria.Clase.JUGUETE && RAREZAS.contains(o.clave()) == (this.pestana == 1)).sorted(Comparator.comparingInt(o -> precio(o.clave()))).map(o -> this.de(o, false)).toList();
		}

		@Override
		protected List<Accion> acciones(Articulo a) {
			return this.delObjeto(Feria.de(a.clave()));
		}
	}
}
