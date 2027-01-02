package gg.calvos.craft.juego;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.Vecinos;
import gg.calvos.craft.red.EspaldaPayload.Puesta;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/** La tienda de la abuela Pura: las mochilas y los complementos para la espalda. Se los prueba el propio jugador, con su skin ({@link MenuEscaparate#puesta}). En Bedrock y sin los gráficos del servidor, las mochilas se eligen en {@link MenuMochila}. */
final class Sastreria {
	static final String CLAVE = "sastreria", QUIEN = "pura";
	private static final int MOCHILAS = 0, COMPLEMENTOS = 1, PERDIDAS = 2;
	private static final String SALUDO = "Elige la que más te guste.";

	private Sastreria() {
	}

	static void abrir(ServerPlayer j) {
		String frase = Vecinos.fraseTienda(j, CLAVE);
		boolean perdida = !Personales.mochilas(j).isEmpty();
		abrir(j, perdida && MenuEscaparate.cabe(j) ? PERDIDAS : MOCHILAS, null, perdida ? "¿Has perdido tu mochila?" : frase.isEmpty() ? SALUDO : frase);
	}

	static void complemento(ServerPlayer j, String clave) {
		abrir(j, COMPLEMENTOS, clave, "Pruébatelo sin prisa.");
	}

	private static void abrir(ServerPlayer j, int pestana, String elegido, String frase) {
		if (!Sesion.iniciada(j) || Obra.impideVender(j)) {
			return;
		}
		Mostrador.visto(j, CLAVE);
		if (!MenuEscaparate.cabe(j)) {
			MenuMochila.abrir(j, MenuMochila.muestra(0, 0));
			return;
		}
		Tienda m = new Tienda(0, j.getInventory(), j, pestana, elegido);
		Botonera.mostrar(j, new SimpleMenuProvider((id, inventario, quien) -> new Tienda(id, inventario, j, pestana, elegido), m.titulo(frase)), frase);
	}

	private static final class Tienda extends Bazar.Tiendas {
		private static final List<String> ESTILOS = List.copyOf(Mochila.ESTILOS.keySet()), COLORES = List.copyOf(Mochila.COLORES.keySet());
		private int color;
		/** Las que ha perdido. El escaparate gira en cada tic: basta con volver a mirarlas de vez en cuando. */
		private List<Personales.Perdida> perdidas;
		private int miradas;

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
			return "Sastrería";
		}

		@Override
		protected String quien() {
			return QUIEN;
		}

		@Override
		protected List<String> pestanas() {
			boolean perdidas = !this.perdidas().isEmpty();
			if (!perdidas && this.pestana == PERDIDAS) {
				this.pestana = MOCHILAS; // Acaba de recuperar la última.
			}
			return perdidas ? List.of("Mochilas", "Complementos", Personales.mochilas(this.jugador).isEmpty() ? "Expuestas" : "Perdidas") : List.of("Mochilas", "Complementos");
		}

		@Override
		protected int tinte() {
			return this.pestana == MOCHILAS ? this.color : -1;
		}

		@Override
		protected void tenir(int color) {
			this.color = color;
			this.contestar("Color " + COLORES.get(color) + ".");
		}

		@Override
		protected List<Articulo> articulos() {
			if (this.pestanas().size() > PERDIDAS && this.pestana == PERDIDAS) {
				return this.perdidas().stream().limit(9).map(q -> {
					Mochila.Aspecto a = Mochila.aspecto(q.objeto());
					Expositor.Expuesto e = Expositor.cual(this.jugador, q.numero());
					String donde = e != null ? "Está " + e.donde() + "." : q.activa() ? "Esta mochila aún está activa en tu tumba, con lo que lleva dentro: recógela allí."
						: "Es solo tuya. Se recupera vacía" + (q.tumba() != null ? ": lo que llevaba dentro sigue en tu tumba." : ".");
					return new Articulo(String.valueOf(q.numero()), "Mochila " + Mochila.TALLAS.get(a.talla()), a.huecos() + " huecos · " + a.color(), 0xFFD66E, donde, Mochila.expuesta(Mochila.crear(a), a, true), "mochila_" + a.estilo() + "_" + a.talla(), a.tela(), false);
				}).toList();
			}
			if (this.pestana == COMPLEMENTOS) {
				return Feria.TODOS.stream().filter(Feria.Objeto::espalda).map(o -> this.de(o, true)).toList();
			}
			List<Articulo> l = new ArrayList<>();
			for (String estilo : ESTILOS) {
				for (int talla = 0; talla < Mochila.HUECOS.length; talla++) {
					Mochila.Aspecto a = this.aspecto(estilo, talla);
					l.add(new Articulo(estilo + "_" + talla, Mochila.ESTILOS.get(estilo), a.huecos() + " huecos · " + a.color(), 0xFFD66E, "", Mochila.expuesta(Mochila.crear(a), a, true), "mochila_" + estilo + "_" + talla, a.tela(), false));
				}
			}
			return l;
		}

		@Override
		protected int cuesta(Articulo a) {
			return this.pestana == PERDIDAS ? Expositor.cual(this.jugador, this.perdida(a).numero()) != null ? -1 : this.perdida(a).precio() : this.pestana == COMPLEMENTOS ? super.cuesta(a) : MenuMochila.precio(a.clave().charAt(a.clave().length() - 1) - '0');
		}

		@Override
		protected String detalle(Articulo a) {
			return this.pestana != MOCHILAS ? "" : this.deLaClave(a.clave()).huecos() + " huecos";
		}

		@Override
		protected Puesta puesta(Articulo a) {
			if (this.pestana == COMPLEMENTOS) {
				return new Puesta(this.jugador.getUUID(), Feria.de(a.clave()).modelo().substring(CalvosCraft.ID.length() + 1), Espalda.SIN_TINTE, 0);
			}
			Mochila.Aspecto cual = this.pestana == PERDIDAS ? Mochila.aspecto(this.perdida(a).objeto()) : this.deLaClave(a.clave());
			return new Puesta(this.jugador.getUUID(), cual.modelo(), cual.tela(), cual.baja());
		}

		private List<Personales.Perdida> perdidas() {
			if (this.perdidas == null || this.jugador.tickCount - this.miradas > 20) {
				this.perdidas = Stream.concat(Expositor.mochilas(this.jugador).map(e -> new Personales.Perdida(Personales.numero(e.visto()), e.visto(), 0, null)), Personales.mochilas(this.jugador).stream()).toList();
				this.miradas = this.jugador.tickCount;
			}
			return this.perdidas;
		}

		private Personales.Perdida perdida(Articulo a) {
			return this.perdidas().stream().filter(q -> a.clave().equals(String.valueOf(q.numero()))).findFirst().orElseThrow();
		}

		private Mochila.Aspecto deLaClave(String clave) {
			return this.aspecto(clave.substring(0, clave.length() - 2), clave.charAt(clave.length() - 1) - '0');
		}

		private Mochila.Aspecto aspecto(String estilo, int talla) {
			return new Mochila.Aspecto(estilo, talla, COLORES.get(this.color));
		}

		@Override
		protected List<Accion> acciones(Articulo a) {
			if (this.pestana == COMPLEMENTOS) {
				return this.delObjeto(Feria.de(a.clave()));
			}
			if (this.pestana == PERDIDAS) {
				Personales.Perdida q = this.perdida(a);
				if (Expositor.cual(this.jugador, q.numero()) != null) {
					this.perdidas = null;
					return List.of(this.recoger(Expositor.cual(this.jugador, q.numero())));
				}
				return List.of(q.activa() ? new Accion(q.espera().isEmpty() ? "Está en tu tumba" : "Disponible en " + q.espera(), Tono.GRIS, j -> this.contestar(Personales.sigueEnTumba()))
					: this.pagar("Recuperar por ¤" + Texto.numero(q.precio()), "mochila perdida", q.precio(), () -> {
						this.perdidas = null;
						return Personales.recuperar(this.jugador, q.numero(), q.precio());
					}));
			}
			Mochila.Aspecto cual = this.deLaClave(a.clave());
			int precio = MenuMochila.precio(cual.talla());
			ItemStack suya = Mochila.ampliable(this.jugador);
			Accion comprar = this.pagar("Comprar por ¤" + Texto.numero(precio), "mochila " + a.clave(), precio, () -> MenuMochila.comprar(this.jugador, cual));
			List<Accion> l = new ArrayList<>(List.of(comprar));
			ItemStack mejorable = Mochila.mejorable(this.jugador);
			boolean dos = this.tactil || !suya.isEmpty() && !mejorable.isEmpty(); // En Bedrock van siempre a media altura.
			if (!suya.isEmpty()) {
				int talla = Mochila.aspecto(suya).talla() + 1, otro = Mochila.PRECIOS[talla];
				l.add(this.pagar(dos ? "Ampliar a " + Mochila.HUECOS[talla] + " por ¤" + otro : "Ampliar la mía a " + Mochila.HUECOS[talla] + " huecos por ¤" + Texto.numero(otro), "ampliar " + talla, otro, () -> MenuMochila.ampliar(this.jugador, suya)));
			}
			if (!mejorable.isEmpty()) {
				l.add(this.pagar(dos ? "Recoger objetos: ¤" + Mochila.MEJORA : "Que la mía recoja objetos por ¤" + Mochila.MEJORA, "mejora", Mochila.MEJORA, () -> MenuMochila.mejorar(this.jugador, mejorable)));
			}
			return l;
		}

		private Accion pagar(String texto, String que, int precio, java.util.function.Supplier<String> hacer) {
			boolean llega = this.tengo() >= precio;
			return this.cobrar(que, texto, "¤" + Texto.numero(precio), !llega ? Tono.GRIS : que.startsWith("mochila") ? Tono.ORO : Tono.AZUL, j -> {
				if (!llega) {
					this.contestar(Compras.faltan(j, precio));
				} else if (precio < CARO || this.seguro(que, Compras.quedaran(j, precio))) {
					this.unaVez(() -> this.contestar(hacer.get()));
				}
			});
		}
	}
}
