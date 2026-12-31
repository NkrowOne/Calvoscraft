package gg.calvos.craft.juego;

import gg.calvos.craft.ciudad.Vecinos;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/** El mostrador de Fausto, en la Armería: las armas especiales y los aspectos, los de cupones en su propia pestaña. A quien llega con un arma en la mano le enseña directamente lo que puede hacer con ella. */
final class Arsenal {
	static final String CLAVE = "arsenal", QUIEN = "fausto", TITULO = "Arsenal";
	private static final int ESPECIALES = 0, ESCUDOS = 1, OTRAS = 2, CUPONES = 3;

	private Arsenal() {
	}

	static void abrir(ServerPlayer j) {
		if (!Sesion.iniciada(j) || Obra.impideVender(j)) {
			return;
		}
		ItemStack i = Stream.of(InteractionHand.values()).map(j::getItemInHand).filter(x -> Armas.suya(j.getUUID(), x) || !Aspectos.para(j, x).isEmpty()).findFirst().orElse(ItemStack.EMPTY);
		if (Armas.suya(j.getUUID(), i)) {
			abrir(j, Armas.puesto(i), Propio.rota(i) ? "Menuda paliza le has dado. Llévala al taller." : "Buena elección. Esa es de las mías.");
			return;
		}
		List<Aspectos.Aspecto> valen = Aspectos.para(j, i);
		if (valen.isEmpty()) {
			String frase = Vecinos.fraseTienda(j, CLAVE);
			abrir(j, null, frase.isEmpty() ? "Tócalo sin miedo. Casi." : frase);
			return;
		}
		Aspectos.Aspecto lleva = Aspectos.puesto(i), a = lleva != null ? lleva : valen.stream().filter(x -> Aspectos.tiene(j, x)).findFirst().orElse(valen.getFirst());
		String tipo = a.tipo().nombre.toLowerCase();
		abrir(j, a.clave(), "¿Qué le ponemos a " + (tipo.endsWith("a") ? "esa " : "ese ") + tipo + "?");
	}

	/** Con esa arma o ese aspecto a la vista, o las armas especiales. */
	static void abrir(ServerPlayer j, String clave, String frase) {
		if (!Sesion.iniciada(j) || Obra.impideVender(j)) {
			return;
		}
		Mostrador.visto(j, CLAVE);
		Aspectos.Aspecto a = Aspectos.de(clave);
		if (!MenuEscaparate.cabe(j)) {
			Taller.arsenal(j, a == null ? null : a.tipo());
			return;
		}
		int pestana = a == null ? ESPECIALES : a.material() != null ? CUPONES : a.tipo() == Armas.Tipo.ESCUDO ? ESCUDOS : OTRAS;
		Tienda m = new Tienda(0, j.getInventory(), j, pestana, clave);
		Botonera.mostrar(j, new SimpleMenuProvider((id, inventario, quien) -> new Tienda(id, inventario, j, pestana, clave), m.titulo(frase)), frase);
	}

	private static final class Tienda extends Bazar.Tiendas {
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
			return TITULO;
		}

		@Override
		protected String quien() {
			return QUIEN;
		}

		@Override
		protected List<String> pestanas() {
			return Aspectos.visibles(this.jugador).size() == Aspectos.TODOS.size() ? List.of("Especiales", "Escudos", "Otras armas", "Cupones") : List.of("Especiales", "Escudos", "Otras armas");
		}

		@Override
		protected List<Articulo> articulos() {
			if (this.pestana == ESPECIALES) {
				return Armas.TODAS.stream().map(a -> new Articulo(a.clave(), a.nombre(), a.tipo().cifras(), color(a.rareza().color), a.que() + (a.tipo().diamante() ? " Es de diamante." : ""), Armas.muestra(a), a.clave(), -1, Armas.tiene(this.jugador.getUUID(), a))).toList();
			}
			return Aspectos.TODOS.stream().filter(a -> a.material() != null ? this.pestana == CUPONES : this.pestana == (a.tipo() == Armas.Tipo.ESCUDO ? ESCUDOS : OTRAS))
				.map(a -> new Articulo(a.clave(), a.nombre(), a.para(), a.material() == null ? 0xFFC93C : a.material().color, a.que() + " Solo cambia el aspecto.", Aspectos.muestra(a), a.clave(), -1, Aspectos.tiene(this.jugador, a))).toList();
		}

		/** Las espadas en una fila y los picos en la otra, cada uno bajo la suya. */
		@Override
		protected int lugar(int n) {
			int materiales = Aspectos.Material.values().length;
			return this.pestana == CUPONES ? 1 + n / materiales * 9 + n % materiales : n;
		}

		@Override
		protected int fondo(Articulo a) {
			return this.pestana == CUPONES ? a.color() : -1;
		}

		@Override
		protected int cupones(Articulo a) {
			return this.pestana == ESPECIALES ? 0 : super.cupones(a);
		}

		@Override
		protected int cuesta(Articulo a) {
			return this.pestana == ESPECIALES ? super.cuesta(a) : Aspectos.de(a.clave()).precio();
		}

		@Override
		protected List<Accion> acciones(Articulo x) {
			if (this.pestana == ESPECIALES) {
				Armas.Arma arma = Armas.de(x.clave());
				return !Armas.gastada(this.jugador, arma) ? this.delArma(arma) : List.of(new Accion("Mantenimiento en el taller", Tono.ORO, j -> {
					j.closeContainer();
					Mostrador.guiar(j, MenuTaller.CLAVE);
				}));
			}
			Aspectos.Aspecto a = Aspectos.de(x.clave());
			if (Aspectos.tiene(this.jugador, a)) {
				return List.of(new Accion(Aspectos.queHace(this.jugador, a), !Aspectos.puede(this.jugador, a) ? Tono.GRIS : Aspectos.lleva(this.jugador, a) ? Tono.AZUL : Tono.ORO, j -> this.contestar(Aspectos.cambiar(j, a))));
			}
			if (this.enCupones()) {
				return List.of(this.conCupones(a.clave(), j -> this.estrenar(j, a, Cupones.comprar(j, a.clave()))), this.conseguirCupones(a.clave()));
			}
			int falta = a.precio() - this.tengo();
			return List.of(new Accion("Comprar por ¤" + Texto.numero(a.precio()), falta > 0 ? Tono.GRIS : Tono.ORO, j -> {
				if (falta > 0) {
					this.contestar("Te faltan ¤" + Texto.numero(falta) + ".");
				} else if (this.confirmado("aspecto " + a.clave(), "¤" + Texto.numero(a.precio()))) {
					this.contestar(this.estrenar(j, a, Aspectos.comprar(j, a)));
				}
			}));
		}

		/** Con el arma en la mano, se le pone en el momento. */
		private String estrenar(ServerPlayer j, Aspectos.Aspecto a, String dice) {
			if (!Aspectos.tiene(j, a) || !Aspectos.puede(j, a) || Aspectos.lleva(j, a)) {
				return dice;
			}
			Aspectos.cambiar(j, a);
			return "Comprado y puesto.";
		}
	}
}
