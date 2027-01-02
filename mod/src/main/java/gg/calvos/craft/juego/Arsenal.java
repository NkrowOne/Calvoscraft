package gg.calvos.craft.juego;

import gg.calvos.craft.Precio;
import gg.calvos.craft.ciudad.Vecinos;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** El mostrador de Fausto, en la Armería: las armas especiales, los escudos y los aspectos. A quien llega con un arma en la mano le enseña directamente lo que puede hacer con ella. */
final class Arsenal {
	static final String CLAVE = "arsenal", QUIEN = "fausto", TITULO = "Arsenal";
	private static final int ARMAS = 0, ESCUDOS = 1, ASPECTOS = 2, EXCLUSIVOS = 3;

	private Arsenal() {
	}

	static void abrir(ServerPlayer j) {
		if (!Sesion.iniciada(j) || Obra.impideVender(j)) {
			return;
		}
		ItemStack i = Stream.of(InteractionHand.values()).map(j::getItemInHand).filter(x -> Armas.suya(j.getUUID(), x) || Aspectos.hueco(x) != null).findFirst().orElse(ItemStack.EMPTY);
		if (Armas.suya(j.getUUID(), i)) {
			abrir(j, Armas.puesto(i), Propio.rota(i) ? "Menuda paliza le has dado. Acude al Taller." : i.is(Items.SHIELD) ? "Buen escudo. Es de los míos." : "Buena elección. Esa es de las mías.");
			return;
		}
		if (i.isEmpty() && j.isHolding(Items.SHIELD)) {
			// Con un escudo corriente, los que puede comprar.
			abrir(j, Armas.ESCUDOS.getFirst().clave(), "¿Con eso sales? Mira estos.");
			return;
		}
		Aspectos.Hueco h = Aspectos.hueco(i);
		if (h == null) {
			String frase = Vecinos.fraseTienda(j, CLAVE);
			abrir(j, null, frase.isEmpty() ? "Tócalo sin miedo. Casi." : frase);
			return;
		}
		String tipo = h.tipo().nombre.toLowerCase();
		aspectos(j, h, "¿Qué le ponemos a " + (tipo.endsWith("a") ? "esa " : "ese ") + tipo + "?");
	}

	/** Los aspectos de esa arma. */
	static void aspectos(ServerPlayer j, Aspectos.Hueco h, String frase) {
		if (!Sesion.iniciada(j) || Obra.impideVender(j)) {
			return;
		}
		Mostrador.visto(j, CLAVE);
		if (!MenuEscaparate.cabe(j)) {
			Taller.aspectos(j, h);
			return;
		}
		Aspectos.Aspecto a = Aspectos.elegido(j, h);
		if (a != null && a.exclusivo() || h.normales().isEmpty()) {
			abrir(j, EXCLUSIVOS, (a != null && a.exclusivo() ? a : h.aspectos().stream().filter(Aspectos.Aspecto::exclusivo).findFirst().orElseThrow()).clave(), h, frase);
		} else {
			abrir(j, ASPECTOS, inicial(j, h), h, frase);
		}
	}

	/** El que lleva o, si no, el primero que tiene. */
	private static String inicial(ServerPlayer j, Aspectos.Hueco h) {
		Aspectos.Aspecto a = Aspectos.elegido(j, h);
		List<Aspectos.Aspecto> l = h.normales();
		return (a != null && !a.exclusivo() ? a : l.stream().filter(x -> Aspectos.tiene(j, x)).findFirst().orElse(l.getFirst())).clave();
	}

	/** Con esa arma a la vista, o las armas especiales. */
	static void abrir(ServerPlayer j, String clave, String frase) {
		if (!Sesion.iniciada(j) || Obra.impideVender(j)) {
			return;
		}
		Mostrador.visto(j, CLAVE);
		boolean escudo = Armas.de(clave) != null && Armas.de(clave).escudo();
		if (!MenuEscaparate.cabe(j)) {
			if (escudo) {
				Taller.escudos(j);
			} else {
				Taller.arsenal(j);
			}
			return;
		}
		abrir(j, escudo ? ESCUDOS : ARMAS, clave, null, frase);
	}

	/** Las armas que admiten aspecto. */
	static void aspectos(ServerPlayer j) {
		abrir(j, ASPECTOS, null, null, "¿Qué arma quieres cambiar?");
	}

	/** @param clave lo que se ve primero, o null; @param h el arma cuyos aspectos se ven, o null */
	private static void abrir(ServerPlayer j, int pestana, String clave, Aspectos.Hueco h, String frase) {
		MenuEscaparate.recibir(j, frase, (id, inventario) -> new Tienda(id, inventario, j, pestana, clave, h));
	}

	private static List<Aspectos.Aspecto> exclusivos(Armas.Tipo t) {
		return Aspectos.TODOS.stream().filter(a -> a.exclusivo() && a.tipo() == t).toList();
	}

	/** Las armas de ese tipo que tienen aspectos entre los que elegir, una por material. */
	private static List<Aspectos.Hueco> huecos(Armas.Tipo t) {
		return Aspectos.HUECOS.stream().filter(h -> h.tipo() == t && !h.normales().isEmpty()).toList();
	}

	/**
	 * A la izquierda, lo que se recibe: las armas y los escudos. A la derecha, los aspectos, con otro título en la cabecera.
	 * Los aspectos se eligen por pasos: el tipo de arma, su material, si lo tiene, y el diseño.
	 */
	private static final class Tienda extends Bazar.Tiendas {
		private static final int DORADO = 0xFFC93C;
		/** En qué paso está: null mientras elige el tipo y el arma. */
		private Armas.Tipo tipo;
		private Aspectos.Hueco hueco;

		Tienda(int id, Inventory inventario, ServerPlayer j, int pestana, String elegido, Aspectos.Hueco hueco) {
			super(id, inventario, j, pestana, elegido);
			// Un exclusivo ya dice de qué material es.
			this.hueco = pestana == ASPECTOS ? hueco : null;
			this.tipo = hueco == null ? null : hueco.tipo();
			this.colocar();
		}

		@Override
		protected String puesto() {
			return CLAVE;
		}

		@Override
		protected String nombre() {
			return this.deArmas() ? TITULO : Aspectos.TITULO;
		}

		@Override
		protected String quien() {
			return QUIEN;
		}

		@Override
		protected List<String> pestanas() {
			return List.of("Armas", "Escudos", "Aspectos", "Exclusivos");
		}

		private boolean deArmas() {
			return this.pestana == ARMAS || this.pestana == ESCUDOS;
		}

		@Override
		protected List<Articulo> articulos() {
			if (this.pestana == ARMAS) {
				return Armas.TODAS.stream().map(a -> new Articulo(a.clave(), a.nombre(), a.tipo().cifras(), color(a.rareza().color), a.que() + (a.tipo().diamante() ? " Es de diamante." : "") + (this.tactil && a.tipo() == Armas.Tipo.TRIDENTE ? " En Minecraft Bedrock verás un tridente corriente." : "") + (a.como() == null || Armas.tiene(this.jugador.getUUID(), a) ? "" : " " + a.como()), Armas.muestra(a), a.clave(), -1, Armas.tiene(this.jugador.getUUID(), a))).toList();
			}
			if (this.pestana == ESCUDOS) {
				return Armas.ESCUDOS.stream().map(a -> new Articulo(a.clave(), a.nombre(), a.tipo().nombre, DORADO, a.que() + " No lo pierdes al morir." + (this.tactil ? " En Minecraft Bedrock verás un escudo corriente. Los jugadores de Java sí verán este." : ""), Armas.muestra(a), a.clave(), -1, Armas.tiene(this.jugador.getUUID(), a))).toList();
			}
			if (this.pestana == EXCLUSIVOS) {
				return this.tipo != null ? exclusivos(this.tipo).stream().map(a -> this.delAspecto(suyo(a), a)).toList() : Stream.of(Armas.Tipo.values()).filter(t -> !exclusivos(t).isEmpty()).map(this::delExclusivo).toList();
			}
			if (this.tipo == null) {
				return Stream.of(Armas.Tipo.values()).filter(t -> !huecos(t).isEmpty()).map(this::delTipo).toList();
			}
			return this.hueco == null ? huecos(this.tipo).stream().map(this::delArmaCorriente).toList() : this.hueco.normales().stream().map(a -> this.delAspecto(this.hueco, a)).toList();
		}

		/** El arma de un exclusivo. */
		private static Aspectos.Hueco suyo(Aspectos.Aspecto a) {
			return Aspectos.HUECOS.stream().filter(h -> h.aspectos().contains(a)).findFirst().orElseThrow();
		}

		private Articulo delTipo(Armas.Tipo t) {
			List<Aspectos.Hueco> l = huecos(t);
			if (l.size() == 1) {
				Articulo a = this.delArmaCorriente(l.getFirst());
				return new Articulo(t.name(), a.nombre(), a.tipo(), a.color(), a.que(), a.icono(), a.vista(), -1, false);
			}
			Aspectos.Hueco h = l.stream().filter(x -> Aspectos.elegido(this.jugador, x) != null).findFirst().orElse(l.getLast());
			long con = l.stream().filter(x -> Aspectos.elegido(this.jugador, x) != null).count();
			ItemStack icono = Aspectos.icono(this.jugador, h);
			return new Articulo(t.name(), t.nombre, con == 0 ? "Sin aspecto" : con + " de " + l.size() + " con aspecto", DORADO, "Cada material lleva su propio aspecto: elige primero cuál quieres cambiar.", icono, this.seVe(h).clave(), -1, false);
		}

		private Articulo delExclusivo(Armas.Tipo t) {
			List<Aspectos.Aspecto> l = exclusivos(t);
			long tiene = l.stream().filter(a -> Aspectos.tiene(this.jugador, a)).count();
			ItemStack icono = Aspectos.muestra(l.getLast());
			icono.set(DataComponents.ITEM_NAME, Texto.de("&f" + t.nombre));
			return new Articulo(t.name(), t.nombre, "Exclusivos", DORADO, "Cada diseño existe para un solo material. Tienes " + tiene + " de " + l.size() + ".", icono, l.getLast().clave(), -1, false);
		}

		/** La que gira en grande: su aspecto o, si no lleva, uno de los que puede llevar. */
		private Aspectos.Aspecto seVe(Aspectos.Hueco h) {
			Aspectos.Aspecto a = Aspectos.elegido(this.jugador, h);
			return a != null ? a : h.normales().getFirst();
		}

		private Articulo delArmaCorriente(Aspectos.Hueco h) {
			Aspectos.Aspecto a = Aspectos.elegido(this.jugador, h);
			long tiene = h.normales().stream().filter(x -> Aspectos.tiene(this.jugador, x)).count();
			String que = (a == null ? "Ahora se ve como siempre. Puede verse, por ejemplo, así." : "Lleva puesto: " + a.nombre() + ".") + " Tienes " + tiene + " de " + h.normales().size() + (h.normales().size() == 1 ? " aspecto." : " aspectos.");
			return new Articulo(h.clave(), h.nombre(), a == null ? "Sin aspecto" : "Con aspecto", h.material() == null ? DORADO : h.material().color, que, Aspectos.icono(this.jugador, h), this.seVe(h).clave(), -1, false);
		}

		private Articulo delAspecto(Aspectos.Hueco h, Aspectos.Aspecto a) {
			boolean suyo = Aspectos.tiene(this.jugador, a);
			String clase = a.exclusivo() ? "Aspecto exclusivo" : "Aspecto";
			return new Articulo(a.clave(), a.nombre(), a == Aspectos.elegido(this.jugador, h) ? "Aspecto puesto" : clase, a.material() == null ? DORADO : a.material().color, (suyo ? "Para tus " + h.todas() + "." : Aspectos.aclara(h)) + " " + a.que() + (this.tactil && !a.enBedrock() ? " En Minecraft Bedrock verás el de siempre. Los jugadores de Java sí verán este." : ""), Aspectos.muestra(a), a.clave(), -1, suyo);
		}

		/** Si lo que se ve son armas entre las que elegir, y no aspectos. */
		private boolean eligiendo() {
			return !this.deArmas() && (this.pestana == EXCLUSIVOS ? this.tipo == null : this.hueco == null);
		}

		@Override
		protected void irA(int cual) {
			this.hueco = null;
			this.tipo = null;
			this.pestana = cual;
			this.pasar(null);
		}

		/** A otro paso o a otra pestaña, con lo que pregunta Fausto en él. */
		private void pasar(String clave) {
			this.saludo = switch (this.pestana) {
				case ARMAS -> "Armas de verdad, con habilidad propia.";
				case ESCUDOS -> "Escudos de verdad, para usarlos.";
				case EXCLUSIVOS -> "Aspectos de un solo material.";
				default -> this.tipo == null ? "¿Qué arma quieres cambiar?" : this.hueco == null ? "¿De qué material?" : "Aspectos para tus " + this.hueco.todas() + ".";
			};
			this.elegir(clave, this.saludo);
		}

		/** Un clic elige el arma y otro abre sus aspectos. */
		@Override
		protected void elegir(String clave) {
			if (clave != null && this.eligiendo() && clave.equals(this.elegido().clave())) {
				this.entrar(clave);
			} else {
				super.elegir(clave);
			}
		}

		private void entrar(String clave) {
			if (this.tipo == null) {
				this.tipo = Armas.Tipo.valueOf(clave);
				if (this.pestana == EXCLUSIVOS) {
					this.pasar(exclusivos(this.tipo).stream().filter(a -> a == Aspectos.elegido(this.jugador, suyo(a))).findFirst().orElse(exclusivos(this.tipo).getFirst()).clave());
					return;
				}
				if (huecos(this.tipo).size() > 1) {
					this.pasar(null);
					return;
				}
				clave = huecos(this.tipo).getFirst().clave();
			}
			this.hueco = Aspectos.hueco(clave);
			this.pasar(inicial(this.jugador, this.hueco));
		}

		/** Un paso atrás, con la misma arma elegida. */
		private void volver() {
			String clave = this.tipo.name();
			if (this.hueco != null && huecos(this.tipo).size() > 1) {
				clave = this.hueco.clave();
			} else {
				this.tipo = null;
			}
			this.hueco = null;
			this.pasar(clave);
		}

		@Override
		protected Runnable atras() {
			return this.tipo == null ? null : this::volver;
		}

		@Override
		protected int fondo(Articulo a) {
			return this.pestana == EXCLUSIVOS && !this.eligiendo() ? a.color() : -1;
		}

		@Override
		protected int cuesta(Articulo a) {
			return this.deArmas() ? super.cuesta(a) : this.eligiendo() ? -1 : Aspectos.de(a.clave()).precio();
		}

		@Override
		protected int antes(Articulo a) {
			return this.deArmas() ? super.antes(a) : this.cuesta(a);
		}

		/** Cuántos aspectos tiene de los que puede llevar esa arma. */
		@Override
		protected String cuenta(Articulo a) {
			if (this.deArmas() || !this.eligiendo()) {
				return "";
			}
			List<Aspectos.Aspecto> l = this.pestana == EXCLUSIVOS ? exclusivos(Armas.Tipo.valueOf(a.clave())) : this.tipo != null ? Aspectos.hueco(a.clave()).normales() : huecos(Armas.Tipo.valueOf(a.clave())).stream().flatMap(h -> h.normales().stream()).toList();
			return l.stream().filter(x -> Aspectos.tiene(this.jugador, x)).count() + "/" + l.size();
		}

		@Override
		protected String detalle(Articulo a) {
			return this.deArmas() ? "" : this.pestana == EXCLUSIVOS && !this.eligiendo() ? suyo(Aspectos.de(a.clave())).nombre() : a.tipo();
		}

		@Override
		protected List<Accion> acciones(Articulo x) {
			if (this.deArmas()) {
				Armas.Arma arma = Armas.de(x.clave());
				return !Armas.gastada(this.jugador, arma) ? this.delArma(arma) : List.of(new Accion("Mantenimiento en el Taller", Tono.ORO, j -> {
					this.cerrar();
					Mostrador.guiar(j, MenuTaller.CLAVE);
				}));
			}
			// Con dibujo, ese botón es el «Volver» del pie.
			Accion volver = this.tipo == null || !this.tactil ? null : new Accion("Elegir otra arma", Tono.AZUL, j -> this.unaVez(this::volver));
			if (this.eligiendo()) {
				return lista(new Accion(this.pestana == ASPECTOS && this.tipo == null && huecos(Armas.Tipo.valueOf(x.clave())).size() > 1 ? "Elegir el material" : "Ver sus aspectos", Tono.ORO, j -> this.unaVez(() -> this.entrar(x.clave()))), volver);
			}
			Aspectos.Aspecto a = Aspectos.de(x.clave());
			Aspectos.Hueco h = this.hueco != null ? this.hueco : suyo(a);
			if (Aspectos.tiene(this.jugador, a)) {
				return lista(new Accion(Aspectos.queHace(this.jugador, h, a), a == Aspectos.elegido(this.jugador, h) ? Tono.AZUL : Tono.ORO, j -> this.unaVez(() -> this.contestar(Aspectos.cambiar(j, h, a)))), volver);
			}
			boolean llega = this.tengo() >= a.precio();
			String cuanto = "¤" + Texto.numero(a.precio());
			return lista(this.cobrar("aspecto " + a.clave(), llega ? Precio.boton("Comprar aspecto", cuanto) : Compras.leFaltan(this.jugador, a.precio()), cuanto, llega ? Tono.ORO : Tono.GRIS, j -> {
				if (!llega) {
					this.contestar(Compras.faltan(j, a.precio()));
				} else if (this.seguro("aspecto " + a.clave(), Compras.quedaran(j, a.precio()))) {
					this.contestar(Aspectos.comprar(j, h, a));
				}
			}), volver);
		}
	}
}
