package gg.calvos.craft.juego;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.Vecinos;
import gg.calvos.craft.red.EspaldaPayload.Puesta;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/** La tienda de la abuela Pura: las mochilas y los complementos para la espalda. Se los prueba el propio jugador, con su skin ({@link MenuEscaparate#puesta}). En Bedrock y sin los gráficos del servidor, las mochilas se eligen en {@link MenuMochila}. */
final class Sastreria {
	static final String CLAVE = "sastreria", QUIEN = "pura";
	private static final int MOCHILAS = 0, COMPLEMENTOS = 1;
	private static final String SALUDO = "Elige la que más te guste.";

	private Sastreria() {
	}

	static void abrir(ServerPlayer j) {
		String frase = Vecinos.fraseTienda(j, CLAVE);
		abrir(j, MOCHILAS, null, frase.isEmpty() ? SALUDO : frase);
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
			return List.of("Mochilas", "Complementos");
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
			return this.pestana == COMPLEMENTOS ? super.cuesta(a) : MenuMochila.precio(a.clave().charAt(a.clave().length() - 1) - '0');
		}

		@Override
		protected String detalle(Articulo a) {
			return this.pestana == COMPLEMENTOS ? "" : this.deLaClave(a.clave()).huecos() + " huecos";
		}

		@Override
		protected Puesta puesta(Articulo a) {
			if (this.pestana == COMPLEMENTOS) {
				return new Puesta(this.jugador.getUUID(), Feria.de(a.clave()).modelo().substring(CalvosCraft.ID.length() + 1), Espalda.SIN_TINTE, 0);
			}
			Mochila.Aspecto cual = this.deLaClave(a.clave());
			return new Puesta(this.jugador.getUUID(), cual.modelo(), cual.tela(), cual.baja());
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
			Mochila.Aspecto cual = this.deLaClave(a.clave());
			int precio = MenuMochila.precio(cual.talla());
			ItemStack suya = Mochila.ampliable(this.jugador);
			Accion comprar = this.pagar(this.paraComprar("mochila " + a.clave(), precio), "mochila " + a.clave(), precio, () -> MenuMochila.comprar(this.jugador, cual));
			List<Accion> l = new ArrayList<>(List.of(comprar));
			ItemStack mejorable = Mochila.mejorable(this.jugador);
			boolean dos = !this.tactil && !suya.isEmpty() && !mejorable.isEmpty(); // En la lista de Bedrock hay sitio para la frase entera.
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
			return new Accion(texto, !llega ? Tono.GRIS : que.startsWith("mochila") ? Tono.ORO : que.equals("mejora") ? Tono.AZUL : Tono.VERDE, que.startsWith("mochila") ? null : que.equals("mejora") ? "hopper" : "anvil", j -> {
				if (!llega) {
					this.contestar(Compras.faltan(j, precio));
				} else if (precio < CARO || this.confirmado(que, "¤" + Texto.numero(precio))) {
					this.contestar(hacer.get());
				}
			});
		}
	}
}
