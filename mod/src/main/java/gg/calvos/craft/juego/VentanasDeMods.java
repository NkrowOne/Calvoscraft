package gg.calvos.craft.juego;

import eu.pb4.polydex.api.v1.recipe.PolydexCategory;
import eu.pb4.polydex.api.v1.recipe.PolydexPage;
import eu.pb4.polydex.api.v1.recipe.PolydexPageUtils;
import eu.pb4.sgui.api.SlotHolder;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.Marca;
import gg.calvos.craft.PaqueteRecursos;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.StackedItemContents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeInput;

/** La olla, las estanterías, el buzón, el cubo de basura y la mesa de carpintería llevan en el título el dibujo de su mod: aquí se cambia por el nuestro (herramientas/generar_ventanas_mods.py). */
public final class VentanasDeMods {
	private static final Lamina LAMINA = new Lamina("ventanas_mods.json", "ventanas_mods");
	/** Cómo llama cada mod a su dibujo. */
	private static final Map<String, String> CUALES = Map.of("cooking_pot", "olla", "shelf", "balda", "shelf_2", "balda2", "mailbox_select", "buzon", "trashcan", "cubo");
	/** «%2$s de %1$s»: así titula su mod el buzón de una persona. */
	private static final String DE_ALGUIEN = "text.polydecorations.someones";
	/** El nombre, encima de la frase; en la mesa de carpintería, que tiene la cabecera más baja, en el centro. */
	private static final FontDescription DIBUJO = Lamina.letra("ventanas_mods"), TITULO = Lamina.letra("mueble"), TITULO_BAJO = Lamina.letra("mueble_bajo");
	private static final int CLARO = 0xF4F7FF;
	/** Lo que ocupa a la izquierda la figura de la cabecera. */
	private static final String FIGURA = Lamina.mover(24);
	/** Dónde empieza la lista de la mesa de carpintería, cuánto mide cada hueco y dónde va su barra. */
	private static final int LISTA = 78, HUECO = 18, BARRA = 156, ALTURAS = 28;

	/** En la ventana de la olla: dónde van sus ingredientes y dónde se ve lo que lleva cocido. */
	private static final int[] INGREDIENTES = {1, 2, 3, 10, 11, 12};
	public static final int COCIENDO = 4;
	private static final Identifier COCINAR = Identifier.fromNamespaceAndPath("farmersdelight", "cooking");

	private VentanasDeMods() {
	}

	/** Lo que hay en la olla, sin los huecos vacíos. */
	public static List<Item> ingredientes(SlotHolder olla) {
		return Arrays.stream(INGREDIENTES).mapToObj(olla::getCustomSlot).filter(s -> s != null && s.hasItem()).map(s -> s.getItem().getItem()).toList();
	}

	/** El nombre del plato que sale de esos ingredientes, o que no sale ninguno; null si no hay nada en la olla o no se puede saber. Cuenta los ingredientes como los cuenta el mod: uno de cada hueco. */
	public static Component plato(ServerLevel mundo, List<Item> dentro) {
		if (dentro.isEmpty()) {
			return null;
		}
		StackedItemContents lleva = new StackedItemContents();
		dentro.forEach(i -> lleva.accountStack(new ItemStack(i)));
		try {
			for (RecipeHolder<?> r : mundo.recipeAccess().getRecipes()) {
				if (COCINAR.equals(BuiltInRegistries.RECIPE_TYPE.getKey(r.value().getType())) && r.value().placementInfo().ingredients().size() == dentro.size() && lleva.canCraft(r.value(), null)) {
					return Marca.poner(hecho(r.value()).getHoverName().copy().withStyle(s -> s.withItalic(false)), "plato=1");
				}
			}
		} catch (RuntimeException e) {
			// El nombre del plato es un añadido nuestro: si el mod cambia, la olla tiene que abrirse igual.
			CalvosCraft.LOG.warn("No se puede saber qué plato sale de la olla", e);
			return null;
		}
		return Marca.poner(Component.literal("Esta combinación no tiene receta").withStyle(s -> s.withItalic(false)), "plato=0");
	}

	/** Lo que sale de una receta de la olla. No se puede mirar en lo que la receta enseña en el libro, que aquí está vacío; y para decirlo, esta no necesita saber qué hay dentro. */
	@SuppressWarnings("unchecked")
	private static ItemStack hecho(Recipe<?> r) {
		return ((Recipe<RecipeInput>) r).assemble(null);
	}

	/** Lo que pone el dibujo delante del título, o lo de siempre si no es uno de esos. */
	public static Function<Component, Component> fondo(String cual, Function<Component, Component> suyo) {
		String nuestro = CUALES.get(cual);
		return nuestro == null ? suyo : titulo -> con(nuestro, titulo);
	}

	private static MutableComponent con(String cual, Component titulo) {
		if (titulo.getContents() instanceof TranslatableContents t) {
			boolean deAlguien = t.getKey().equals(DE_ALGUIEN);
			if (cual.equals("balda2") && (deAlguien || t.getKey().endsWith("_mailbox"))) {
				// Lo que hay en un buzón se ve con el dibujo de la estantería doble.
				return con("correo", titulo);
			}
			if (deAlguien) {
				// Con el nombre de la madera y el de la persona, no cabría.
				return con(cual, Component.literal("Buzón de " + t.getArgs()[0]));
			}
		}
		return Component.empty().append(LAMINA.pieza(LAMINA.datos.get(cual).getAsString() + FIGURA)).append(titulo.copy().withStyle(s -> s.withFont(TITULO).withColor(CLARO)));
	}

	/**
	 * @param fila la del mueble elegido, o cualquier otra si no se ve
	 * @param barra por dónde va la lista, de 0 a 1, o -1 si cabe entera
	 */
	public static Component carpinteria(int columna, int fila, float barra) {
		MutableComponent t = Component.empty().append(LAMINA.pieza(LAMINA.datos.get("carpinteria").getAsString()));
		if (fila >= 0 && fila < 6) {
			t.append(LAMINA.en(LAMINA.datos.getAsJsonArray("elegido").get(fila).getAsString(), LISTA + HUECO * columna, 20, 0xFFFFFF));
		}
		t.append(LAMINA.en(barra < 0 ? LAMINA.datos.get("quieta").getAsString() : LAMINA.datos.getAsJsonArray("barra").get(Math.round(ALTURAS * Math.min(1, barra))).getAsString(), BARRA, 8, 0xFFFFFF));
		t.append(LAMINA.pieza(FIGURA)).append(Component.translatable("block.tsa.carpentry_table").withStyle(s -> s.withFont(TITULO_BAJO).withColor(CLARO)));
		// El modpack la dibuja de otra manera (cliente/Estacion.java) y necesita saber lo mismo.
		return Marca.poner(t, "elegido=" + columna + "/" + fila);
	}

	/** Quien no tiene los gráficos vería las letras con las que se hace el dibujo: a ese, solo el título. */
	public static Component para(ServerPlayer j, Component titulo) {
		if (PaqueteRecursos.tiene(j)) {
			return titulo;
		}
		List<Component> partes = titulo.toFlatList();
		if (partes.stream().noneMatch(p -> p.getStyle().getFont().equals(DIBUJO))) {
			return titulo;
		}
		MutableComponent t = Component.empty();
		partes.stream().filter(p -> p.getStyle().getFont().equals(TITULO) || p.getStyle().getFont().equals(TITULO_BAJO)).forEach(p -> t.append(p.copy().setStyle(Style.EMPTY)));
		return t;
	}

	/** Las recetas de una mesa o de la olla, en nuestra ventana. @return si las ha enseñado */
	public static boolean recetas(ServerPlayer j, PolydexCategory cuales, Runnable volver) {
		if (RecetasBedrock.usa(j) || !PolydexPageUtils.isReady()) {
			return false;
		}
		Set<PolydexPage> paginas = new HashSet<>(PolydexPageUtils.getPagesForCategory(cuales));
		List<Recetas.Objeto> l = Recetas.objetos(j).stream().filter(o -> o.entrada().getVisiblePages(j).stream().anyMatch(paginas::contains)).toList();
		if (l.isEmpty()) {
			return false;
		}
		MenuRecetas.lista(j, cuales.identifier().toString().contains("farmersdelight") ? "Recetas de la olla" : Recetas.TITULO, l, null, x -> {
			if (volver == null) {
				Recetas.abrir(x);
			} else {
				volver.run();
			}
		});
		return true;
	}
}
