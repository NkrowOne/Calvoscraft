package gg.calvos.craft.juego;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import gg.calvos.craft.ciudad.Lugares;
import gg.calvos.craft.ciudad.Vecinos;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ShelfBlock;
import net.minecraft.world.level.block.entity.ShelfBlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** La tienda de instrumentos de Musicalvos, con Lola: se compran, se escuchan y se prueban ({@link Prueba}). Lo que hace cada uno está en {@link Feria}; los precios, en {@link Bazar#precio}. */
public final class Instrumentos {
	static final String CLAVE = "instrumentos", QUIEN = "lola", TITULO = "Musicalvos";
	/** El nombre del edificio en ciudad.json. */
	static final String LOCAL = "MUSICALVOS";

	private Instrumentos() {
	}

	static List<Feria.Objeto> todos() {
		return Feria.TODOS.stream().filter(o -> o.clase() == Feria.Clase.INSTRUMENTO).toList();
	}

	static boolean vende(String clave) {
		Feria.Objeto o = Feria.de(clave);
		return o != null && o.clase() == Feria.Clase.INSTRUMENTO;
	}

	static void abrir(ServerPlayer j) {
		String frase = Vecinos.fraseTienda(j, CLAVE);
		abrir(j, null, frase.isEmpty() ? "Elige uno y pruébalo." : frase);
	}

	/** Con ese instrumento a la vista, o el primero. */
	static void abrir(ServerPlayer j, String clave, String frase) {
		if (!Sesion.iniciada(j) || Obra.impideVender(j)) {
			return;
		}
		Mostrador.visto(j, CLAVE);
		if (!MenuEscaparate.cabe(j)) {
			if (clave == null) {
				ventana(j);
			} else {
				ficha(j, clave, null);
			}
			return;
		}
		Tienda m = new Tienda(0, j.getInventory(), j, clave);
		Botonera.mostrar(j, new SimpleMenuProvider((id, inventario, quien) -> new Tienda(id, inventario, j, clave), m.titulo(frase)), frase);
	}

	static LiteralArgumentBuilder<CommandSourceStack> ordenes(LiteralArgumentBuilder<CommandSourceStack> raiz) {
		return raiz.then(orden("ver", (j, k) -> abrir(j, k, "Aquí lo tienes."))).then(orden("probar", Instrumentos::probar)).then(orden("oir", (j, k) -> {
			Feria.oir(j, Feria.de(k));
			ficha(j, k, null);
		}));
	}

	private static LiteralArgumentBuilder<CommandSourceStack> orden(String nombre, BiConsumer<ServerPlayer, String> hacer) {
		return Commands.literal(nombre).then(Commands.argument("cual", StringArgumentType.word()).executes(c -> Comandos.desdeCasa(c, (j, x) -> {
			String k = StringArgumentType.getString(x, "cual");
			if (vende(k) && Sesion.iniciada(j) && !Obra.impideVender(j) && !Juegos.juega(j) && Proteccion.ciudad(j)) {
				hacer.accept(j, k);
			}
		})));
	}

	private static void probar(ServerPlayer j, String clave) {
		Feria.Objeto o = Feria.de(clave);
		String pega = o.como() != null || Feria.tiene(j.getUUID(), o) ? "Este instrumento no se puede probar." : Prueba.empezar(j, o);
		if (pega != null) {
			ficha(j, clave, "&c" + pega);
		}
	}

	/** El clic en un instrumento de los estantes abre su ficha. @return si era uno */
	static boolean tocado(ServerPlayer j, BlockHitResult golpe, boolean hace) {
		BlockPos pos = golpe.getBlockPos();
		if (j.level().dimension() != Level.OVERWORLD || !(j.level().getBlockEntity(pos) instanceof ShelfBlockEntity balda) || !Lugares.enLocal(Vec3.atCenterOf(pos), LOCAL)) {
			return false;
		}
		var bloque = j.level().getBlockState(pos);
		var hueco = bloque.getBlock() instanceof ShelfBlock b ? b.getHitSlot(golpe, bloque.getValue(ShelfBlock.FACING)) : java.util.OptionalInt.empty();
		Identifier modelo = hueco.isEmpty() ? null : balda.getItem(hueco.getAsInt()).get(DataComponents.ITEM_MODEL);
		String clave = modelo == null ? "" : modelo.getPath().replace("arma/", "");
		if (!vende(clave)) {
			return false;
		}
		if (hace) {
			abrir(j, clave, "Pruébalo antes de decidirte.");
		}
		return true;
	}

	// --- En ventanas, para quien no ve el escaparate ---------------------------------------------------------------

	private static ActionButton boton(String icono, String texto, String ayuda, int ancho, String orden) {
		return Ventanas.boton(icono, texto, ayuda, ancho, Ventanas.orden(orden));
	}

	private static void ventana(ServerPlayer j) {
		List<ActionButton> l = new ArrayList<>();
		for (Feria.Objeto o : todos()) {
			boolean suyo = Feria.tiene(j.getUUID(), o);
			l.add(boton(o.modelo(), (suyo ? "&a" : "&f") + o.nombre(), suyo ? "&aYa es tuyo" : o.como() != null ? "&7" + o.como() : "&e" + Taller.cuestan(j, Bazar.precio(o.clave()), o.clave()), 160, "/instrumentos ver " + o.clave()));
		}
		Ventanas.abrir(j, "&6&l" + TITULO, true, DialogAction.CLOSE, List.of(Ventanas.texto("&fElige un instrumento para escucharlo, probarlo o comprarlo. Tienes &e¤" + Texto.numero(Parcelas.cuenta(j.getUUID()).monedas) + "&f" + Taller.misCupones(j) + ".")), List.of(), l, Ventanas.boton("Cerrar", null, 120, null), 2);
	}

	private static void ficha(ServerPlayer j, String clave, String aviso) {
		if (MenuEscaparate.cabe(j)) {
			if (aviso != null) {
				j.sendSystemMessage(Texto.aviso(aviso));
			}
			return;
		}
		Taller.objeto(j, Feria.de(clave), aviso);
	}

	/** Los botones propios de los instrumentos, para su ficha en ventanas. */
	static List<ActionButton> botones(ServerPlayer j, Feria.Objeto o) {
		List<ActionButton> l = new ArrayList<>();
		if (o.como() == null && !Feria.tiene(j.getUUID(), o) && Prueba.dentro(j)) {
			l.add(Ventanas.principal(boton(o.modelo(), "&fProbar", "&7" + Prueba.DURA / 20 + " segundos en la tienda", 220, "/instrumentos probar " + o.clave())));
		}
		l.add(boton("jukebox", "&fEscuchar", "&7Así suena", 220, "/instrumentos oir " + o.clave()));
		return l;
	}

	// --- El escaparate -----------------------------------------------------------------------------------------------

	private static final class Tienda extends Bazar.Tiendas {
		private static final List<List<String>> FAMILIAS = List.of(
			List.of("guitarra", "electrica", "violin", "keytar", "acordeon"),
			List.of("trompeta", "saxofon", "gaita", "silbato", "bocina"),
			List.of("tambor", "maracas", "pandereta", "triangulo", "castanuelas", "cencerro"));

		Tienda(int id, Inventory inventario, ServerPlayer j, String elegido) {
			super(id, inventario, j, familia(elegido), elegido);
			this.colocar();
		}

		private static int familia(String clave) {
			for (int k = 0; k < FAMILIAS.size(); k++) {
				if (clave != null && FAMILIAS.get(k).contains(clave)) {
					return k;
				}
			}
			return 0;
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
			return List.of("Cuerda", "Viento", "Percusión");
		}

		@Override
		protected List<Articulo> articulos() {
			return FAMILIAS.get(this.pestana).stream().map(k -> this.de(Feria.de(k), false)).toList();
		}

		@Override
		protected List<Accion> acciones(Articulo a) {
			Feria.Objeto o = Feria.de(a.clave());
			if (o.como() != null || a.suyo()) {
				return this.delObjeto(o);
			}
			Accion probar = new Accion("Probar", Tono.VERDE, j -> {
				String pega = Prueba.empezar(j, o);
				if (pega != null) {
					this.contestar(pega);
				} else {
					j.closeContainer();
				}
			});
			if (this.enCupones()) {
				List<Accion> l = this.pagar(o, probar);
				return Cupones.cuesta(o.clave()) > 0 ? l : List.of(l.getFirst(), probar);
			}
			return List.of(this.conMonedas(o.clave()), probar, Parcelas.cuenta(this.jugador.getUUID()).vales >= o.rareza().canje() ? this.conVales(o.clave()) : new Accion("Escuchar", Tono.AZUL, j -> {
				Feria.oir(j, o);
				this.contestar("Así suena.");
			}));
		}
	}
}
