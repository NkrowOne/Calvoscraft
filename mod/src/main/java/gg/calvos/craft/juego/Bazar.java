package gg.calvos.craft.juego;

import gg.calvos.craft.ciudad.Vecinos;
import gg.calvos.craft.juego.Premios.Rareza;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;

/** El bazar de Gus Bemol: las armas especiales y los objetos raros. Los instrumentos los vende Lola ({@link Instrumentos}). Se pagan con monedas o con los vales de la Calvomática; los que se ganan jugando solo se enseñan. */
final class Bazar {
	static final String CLAVE = "bazar", QUIEN = "gus";
	private static final List<Feria.Clase> CLASES = Arrays.asList(null, Feria.Clase.JUGUETE);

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
		int pestana = o == null ? 0 : CLASES.indexOf(o.clase());
		if (pestana < 0) {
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
		if (!Parcelas.pagar(j.getUUID(), precio, Instrumentos.vende(clave) ? "Instrumentos" : "Bazar")) {
			return "Te faltan " + Texto.numero(precio - Parcelas.cuenta(j.getUUID()).monedas) + " monedas.";
		}
		entregar(j, clave);
		return "Compra realizada.";
	}

	static void entregar(ServerPlayer j, String clave) {
		if (Armas.de(clave) != null) {
			Parcelas.cambiar(j.getUUID(), c -> c.armas.add(clave));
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

		protected final Accion conMonedas(String clave) {
			int precio = precio(clave), falta = precio - this.tengo();
			return new Accion("Comprar por " + Texto.numero(precio) + " monedas", falta > 0 ? Tono.GRIS : Tono.ORO, j -> {
				if (falta > 0) {
					this.contestar("Te faltan " + Texto.numero(falta) + " monedas.");
				} else if (this.confirmado("comprar " + clave, Texto.numero(precio) + " monedas")) {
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
			return new Accion("Probar suerte", Tono.AZUL, j -> this.irse(q -> MenuCalvomatica.abrir(q, cual)));
		}

		private static String una(Armas.Tipo t) {
			return (t.nombre.endsWith("a") ? "una " : "un ") + t.nombre.toLowerCase();
		}

		protected final List<Accion> delArma(Armas.Arma a) {
			String clave = a.clave();
			if (!Armas.tiene(this.jugador.getUUID(), a)) {
				return a.como() != null ? List.of(new Accion(Taller.progreso(this.jugador, a), Tono.GRIS, j -> this.contestar(a.como()))) : List.of(this.conMonedas(clave), this.conVales(clave), this.capsula(Premios.Capsula.ARMAS));
			}
			var mano = this.jugador.getMainHandItem();
			if (clave.equals(Armas.puesto(mano))) {
				return List.of(new Accion("Quitar el aspecto de mi arma", Tono.AZUL, j -> this.contestar(Taller.quitarAspecto(j))));
			}
			return a.tipo().es.test(mano) ? List.of(new Accion("Ponérselo a mi arma por " + Taller.ASPECTO + " monedas", Tono.ORO, j -> this.contestar(Taller.ponerAspecto(j, a))))
				: List.of(new Accion("Empuña " + una(a.tipo()) + " para ponérselo", Tono.GRIS, j -> this.contestar("Vuelve con " + una(a.tipo()) + " en la mano.")));
		}

		protected final List<Accion> delObjeto(Feria.Objeto o) {
			boolean suyo = Feria.tiene(this.jugador.getUUID(), o);
			Accion suena = Feria.suena(o) ? new Accion("Escuchar", Tono.AZUL, j -> {
				Feria.oir(j, o);
				this.contestar("Así suena.");
			}) : null;
			if (!suyo) {
				return o.como() != null ? lista(new Accion(o.como(), Tono.GRIS, j -> this.contestar(o.como())), suena) : lista(this.conMonedas(o.clave()), this.conVales(o.clave()), suena != null ? suena : this.capsula(Premios.Capsula.FERIA));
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
			return List.of("Armas", "Objetos");
		}

		@Override
		protected List<Articulo> articulos() {
			if (this.pestana > 0) {
				return Feria.TODOS.stream().filter(o -> o.clase() == CLASES.get(this.pestana)).map(o -> this.de(o, false)).toList();
			}
			return Armas.TODAS.stream().map(a -> new Articulo(a.clave(), a.nombre(), a.rareza().nivel + " · " + a.tipo().nombre, color(a.rareza().color), a.que(), Armas.muestra(a), a.clave(), -1, Armas.tiene(this.jugador.getUUID(), a))).toList();
		}

		@Override
		protected List<Accion> acciones(Articulo a) {
			return this.pestana == 0 ? this.delArma(Armas.de(a.clave())) : this.delObjeto(Feria.de(a.clave()));
		}
	}
}
