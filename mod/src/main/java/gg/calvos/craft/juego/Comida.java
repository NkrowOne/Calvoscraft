package gg.calvos.craft.juego;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import gg.calvos.craft.ciudad.Vecinos;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;

/** La pizzería de Vito: los platos, el pan y los dulces, cada uno en grande. El género, sus precios y sus existencias están en {@link Armeria}; los que giran, en herramientas/generar_escaparate.py (PLATOS), con la misma clave. */
final class Comida {
	static final String CLAVE = "comida", QUIEN = "vito";
	private static final String TITULO = "Pizza Calva";

	private record Carta(String nombre, String que) {
	}

	private static final Map<String, Carta> CARTA = Map.ofEntries(
		Map.entry("pizza", new Carta("Pizza margarita", "Tomate, mozzarella y albahaca.")),
		Map.entry("pizza_picante", new Carta("Pizza picante", "Salami y guindilla. Ten agua cerca.")),
		Map.entry("filete", new Carta("Filete", "Ternera a la brasa, en su punto.")),
		Map.entry("chuletas", new Carta("Chuletas", "De cerdo, con la grasa crujiente.")),
		Map.entry("cordero", new Carta("Cordero", "Asado despacio, muy tierno.")),
		Map.entry("pollo", new Carta("Pollo asado", "Con la piel dorada.")),
		Map.entry("salmon", new Carta("Salmón", "A la plancha y sin espinas.")),
		Map.entry("conejo", new Carta("Conejo", "Al romero, como en el pueblo.")),
		Map.entry("hamburguesa", new Carta("Hamburguesa", "Con lechuga, tomate y pan tierno.")),
		Map.entry("pasta", new Carta("Pasta con albóndigas", "Receta de la madre de Vito.")),
		Map.entry("pan", new Carta("Pan", "De la panadería de Candela.")),
		Map.entry("manzanas", new Carta("Manzanas", "Rojas y recién cogidas.")),
		Map.entry("zanahorias_oro", new Carta("Zanahorias doradas", "Las que más tiempo quitan el hambre.")),
		Map.entry("manzanas_oro", new Carta("Manzanas doradas", "Dan regeneración y absorción.")),
		Map.entry("galletas", new Carta("Galletas", "Con pepitas de chocolate.")),
		Map.entry("galletas_miel", new Carta("Galletas de miel", "Crujientes y muy dulces.")),
		Map.entry("tarta_calabaza", new Carta("Tarta de calabaza", "Con canela.")),
		Map.entry("tarta", new Carta("Tarta de fresa", "Colócala en el suelo: tiene siete raciones."))
	);

	private Comida() {
	}

	static void abrir(ServerPlayer j) {
		if (!Sesion.iniciada(j) || Obra.impideVender(j)) {
			return;
		}
		Mostrador.visto(j, CLAVE);
		if (!MenuEscaparate.cabe(j)) {
			ventana(j, null);
			return;
		}
		String suya = Vecinos.fraseTienda(j, CLAVE), frase = suya.isEmpty() ? "¿Qué te pongo?" : suya;
		Tienda m = new Tienda(0, j.getInventory(), j);
		Botonera.mostrar(j, new SimpleMenuProvider((id, inventario, quien) -> new Tienda(id, inventario, j), m.titulo(frase)), frase);
	}

	static LiteralArgumentBuilder<CommandSourceStack> ordenes(LiteralArgumentBuilder<CommandSourceStack> raiz) {
		return raiz.then(Commands.literal("comprar").then(Commands.argument("plato", StringArgumentType.word()).executes(c -> Comandos.desdeCasa(c, (j, x) -> pedir(j, StringArgumentType.getString(x, "plato"))))));
	}

	/** Uno de cada, con su nombre en la carta: para el modo creativo. */
	static Map<String, ItemStack> platos() {
		Map<String, ItemStack> l = new LinkedHashMap<>();
		Armeria.platos().forEach((clave, i) -> {
			if (CARTA.containsKey(clave)) {
				i.set(DataComponents.ITEM_NAME, Component.literal(CARTA.get(clave).nombre));
			}
			l.put(clave, i);
		});
		return l;
	}

	private static Carta carta(Armeria.Plato p) {
		return CARTA.getOrDefault(p.id(), new Carta(p.muestra().getHoverName().getString(), ""));
	}

	private static String que(Armeria.Plato p) {
		FoodProperties f = p.muestra().get(DataComponents.FOOD);
		if (f == null) {
			return carta(p).que;
		}
		int medios = f.nutrition();
		return carta(p).que + " Recupera " + (medios % 2 == 0 ? medios / 2 : medios / 2 + ",5") + (medios == 2 ? " punto" : " puntos") + " de hambre.";
	}

	private static String cuantos(Armeria.Plato p) {
		int n = p.muestra().getCount();
		return n == 1 ? "1 unidad" : n + " unidades";
	}

	// --- En ventanas, para quien no ve el escaparate ---------------------------------------------------------------

	private static void pedir(ServerPlayer j, String cual) {
		if (!Sesion.iniciada(j) || Obra.impideVender(j) || !Mostrador.aMano(j, CLAVE)) {
			return;
		}
		Armeria.comida(j).stream().filter(p -> p.id().equals(cual)).findFirst().ifPresent(p -> ventana(j, p.comprar().apply(p.precio())));
	}

	private static void ventana(ServerPlayer j, String aviso) {
		Mostrador.visto(j, CLAVE);
		int tengo = Parcelas.cuenta(j.getUUID()).monedas;
		List<ActionButton> l = new ArrayList<>();
		for (Armeria.Plato p : Armeria.comida(j)) {
			String modelo = String.valueOf(p.muestra().get(DataComponents.ITEM_MODEL)), icono = modelo.startsWith("calvoscraft:") ? modelo : BuiltInRegistries.ITEM.getKey(p.muestra().getItem()).toString().replace("minecraft:", "");
			boolean puede = p.pega() == null && tengo >= p.precio();
			l.add(Ventanas.boton(icono, (puede ? "&f" : "&7") + carta(p).nombre + " ×" + p.muestra().getCount(), p.pega() != null ? "&c" + p.pega() : (puede ? "&e" : "&c") + "¤" + Texto.numero(p.precio()), 160, p.pega() == null ? Ventanas.orden("/comida comprar " + p.id()) : null));
		}
		Ventanas.tienda(j, CLAVE, TITULO, aviso, l, 2);
	}

	// --- El escaparate -----------------------------------------------------------------------------------------------

	private static final class Tienda extends MenuEscaparate {
		Tienda(int id, Inventory inventario, ServerPlayer j) {
			super(id, inventario, j, 0, null);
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
			return List.of(Armeria.rotulo(0), Armeria.rotulo(1), Armeria.rotulo(2));
		}

		private List<Armeria.Plato> platos() {
			return Armeria.comida(this.jugador).stream().filter(p -> p.fila() == this.pestana).toList();
		}

		@Override
		protected List<Articulo> articulos() {
			return this.platos().stream().map(p -> new Articulo(p.id(), carta(p).nombre, cuantos(p), 0xFFC98A, que(p), p.muestra(), p.id(), -1, false)).toList();
		}

		@Override
		protected int cuesta(Articulo a) {
			return this.platos().stream().filter(q -> q.id().equals(a.clave())).findFirst().orElseThrow().precio();
		}

		@Override
		protected List<Accion> acciones(Articulo a) {
			Armeria.Plato p = this.platos().stream().filter(q -> q.id().equals(a.clave())).findFirst().orElseThrow();
			if (p.pega() != null) {
				return List.of(new Accion(p.pega(), Tono.GRIS, j -> this.contestar(p.pega())));
			}
			ItemStack i = p.muestra();
			return List.of(new Accion("Comprar " + (i.getCount() > 1 ? i.getCount() + " " : "") + "por ¤" + Texto.numero(p.precio()), this.tengo() < p.precio() ? Tono.GRIS : Tono.ORO, j -> this.contestar(p.comprar().apply(p.precio()))));
		}
	}
}
