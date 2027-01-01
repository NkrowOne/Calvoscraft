package gg.calvos.craft.juego;

import gg.calvos.craft.ciudad.Vecinos;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** El mostrador de Fausto, en la Armería: las armas especiales, los escudos y los aspectos. A quien llega con un arma en la mano le enseña directamente lo que puede hacer con ella. */
final class Arsenal {
	static final String CLAVE = "arsenal", QUIEN = "fausto", TITULO = "Arsenal";
	private static final int ESPECIALES = 0, ESCUDOS = 1, OTRAS = 2, MATERIALES = 3;

	private Arsenal() {
	}

	static void abrir(ServerPlayer j) {
		if (!Sesion.iniciada(j) || Obra.impideVender(j)) {
			return;
		}
		ItemStack i = Stream.of(InteractionHand.values()).map(j::getItemInHand).filter(x -> Armas.suya(j.getUUID(), x) || !Aspectos.para(x).isEmpty()).findFirst().orElse(ItemStack.EMPTY);
		if (Armas.suya(j.getUUID(), i)) {
			abrir(j, Armas.puesto(i), Propio.rota(i) ? "Menuda paliza le has dado. Acude al Taller." : i.is(Items.SHIELD) ? "Buen escudo. Es de los míos." : "Buena elección. Esa es de las mías.");
			return;
		}
		if (i.isEmpty() && j.isHolding(Items.SHIELD)) {
			// Con un escudo corriente, los que puede comprar.
			abrir(j, Armas.ESCUDOS.getFirst().clave(), "¿Con eso sales? Mira estos.");
			return;
		}
		List<Aspectos.Aspecto> valen = Aspectos.para(i);
		if (valen.isEmpty()) {
			String frase = Vecinos.fraseTienda(j, CLAVE);
			abrir(j, null, frase.isEmpty() ? "Tócalo sin miedo. Casi." : frase);
			return;
		}
		Aspectos.Aspecto lleva = Aspectos.puesto(i), a = lleva != null ? lleva : valen.stream().filter(x -> Aspectos.tiene(j, x)).findFirst().orElse(valen.getFirst());
		String tipo = a.tipo().nombre.toLowerCase();
		String frase = "¿Qué le ponemos a " + (tipo.endsWith("a") ? "esa " : "ese ") + tipo + "?";
		if (Formularios.usa(j)) {
			// En una lista se ven todos los que le valen, y no solo el primero.
			Mostrador.visto(j, CLAVE);
			abrir(j, pestana(a), null, frase);
		} else {
			abrir(j, a.clave(), frase);
		}
	}

	/** Con esa arma o ese aspecto a la vista, o las armas especiales. */
	static void abrir(ServerPlayer j, String clave, String frase) {
		if (!Sesion.iniciada(j) || Obra.impideVender(j)) {
			return;
		}
		Mostrador.visto(j, CLAVE);
		Aspectos.Aspecto a = Aspectos.de(clave);
		boolean escudo = Armas.de(clave) != null && Armas.de(clave).escudo();
		if (!MenuEscaparate.cabe(j)) {
			if (escudo) {
				Taller.escudos(j);
			} else {
				Taller.arsenal(j, a == null ? null : a.tipo());
			}
			return;
		}
		abrir(j, escudo ? ESCUDOS : a == null ? ESPECIALES : pestana(a), clave, frase);
	}

	private static int pestana(Aspectos.Aspecto a) {
		return a.material() != null ? MATERIALES : OTRAS;
	}

	/** @param clave lo que se ve primero, o null */
	private static void abrir(ServerPlayer j, int pestana, String clave, String frase) {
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
			return List.of("Especiales", "Escudos", "Aspectos", "Por material");
		}

		@Override
		protected List<Articulo> articulos() {
			if (this.pestana == ESPECIALES) {
				return Armas.TODAS.stream().map(a -> new Articulo(a.clave(), a.nombre(), a.tipo().cifras(), color(a.rareza().color), a.que() + (a.tipo().diamante() ? " Es de diamante." : "") + (this.tactil && a.tipo() == Armas.Tipo.TRIDENTE ? " En Minecraft Bedrock verás un tridente corriente." : ""), Armas.muestra(a), a.clave(), -1, Armas.tiene(this.jugador.getUUID(), a))).toList();
			}
			if (this.pestana == ESCUDOS) {
				return Armas.ESCUDOS.stream().map(a -> new Articulo(a.clave(), a.nombre(), a.tipo().nombre, 0xFFC93C, a.que() + " No lo pierdes al morir." + (this.tactil ? " En Minecraft Bedrock verás un escudo corriente. Los jugadores de Java sí verán este." : ""), Armas.muestra(a), a.clave(), -1, Armas.tiene(this.jugador.getUUID(), a))).toList();
			}
			return Aspectos.TODOS.stream().filter(a -> pestana(a) == this.pestana)
				.map(a -> new Articulo(a.clave(), a.nombre(), a.para(), a.material() == null ? 0xFFC93C : a.material().color, a.que() + " Solo cambia el aspecto." + (this.tactil && !a.enBedrock() ? " En Minecraft Bedrock verás el de siempre. Los jugadores de Java sí verán este." : ""), Aspectos.muestra(a), a.clave(), -1, Aspectos.tiene(this.jugador, a))).toList();
		}

		private boolean deArmas() {
			return this.pestana == ESPECIALES || this.pestana == ESCUDOS;
		}

		/** Las espadas en una fila y los picos en la otra, cada uno bajo la suya. */
		@Override
		protected int lugar(int n) {
			int materiales = Aspectos.Material.values().length;
			return this.pestana == MATERIALES ? 1 + n / materiales * 9 + n % materiales : n;
		}

		@Override
		protected int fondo(Articulo a) {
			return this.pestana == MATERIALES ? a.color() : -1;
		}

		@Override
		protected int cuesta(Articulo a) {
			return this.deArmas() ? super.cuesta(a) : Aspectos.de(a.clave()).precio();
		}

		@Override
		protected String detalle(Articulo a) {
			return this.deArmas() ? "" : a.tipo();
		}

		@Override
		protected List<Accion> acciones(Articulo x) {
			if (this.deArmas()) {
				Armas.Arma arma = Armas.de(x.clave());
				return !Armas.gastada(this.jugador, arma) ? this.delArma(arma) : List.of(new Accion("Mantenimiento en el Taller", Tono.ORO, j -> {
					j.closeContainer();
					Mostrador.guiar(j, MenuTaller.CLAVE);
				}));
			}
			Aspectos.Aspecto a = Aspectos.de(x.clave());
			if (Aspectos.tiene(this.jugador, a)) {
				return List.of(new Accion(Aspectos.queHace(this.jugador, a), !Aspectos.puede(this.jugador, a) ? Tono.GRIS : Aspectos.lleva(this.jugador, a) ? Tono.AZUL : Tono.ORO, j -> this.contestar(Aspectos.cambiar(j, a))));
			}
			boolean llega = this.tengo() >= a.precio();
			String cuanto = "¤" + Texto.numero(a.precio());
			return List.of(this.cobrar("aspecto " + a.clave(), "Comprar por " + cuanto, cuanto, llega ? Tono.ORO : Tono.GRIS, j -> {
				if (!llega) {
					this.contestar(Compras.faltan(j, a.precio()));
				} else if (this.seguro("aspecto " + a.clave(), Compras.quedaran(j, a.precio()))) {
					String dice = Aspectos.comprar(j, a);
					// Con el arma en la mano, se le pone en el momento.
					this.contestar(Aspectos.tiene(j, a) && Aspectos.puede(j, a) && !Aspectos.lleva(j, a) ? "Compra realizada. " + Aspectos.cambiar(j, a) : dice);
				}
			}));
		}
	}
}
