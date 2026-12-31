package gg.calvos.craft.juego;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import eu.pb4.polydex.api.v1.recipe.PolydexEntry;
import eu.pb4.polydex.api.v1.recipe.PolydexPageUtils;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** El buscador de Polydex es un yunque, incómodo con el dedo: en Bedrock se escribe en una casilla y los resultados son botones. La receta sí es la suya. */
final class RecetasBedrock {
	private static final int CABEN = 40;

	private record Objeto(PolydexEntry entrada, ItemStack icono, String nombre, String llano) {
	}

	private RecetasBedrock() {
	}

	static boolean usa(ServerPlayer j) {
		return j != null && Formularios.usa(j);
	}

	static void abrir(ServerPlayer j) {
		Ventanas.abrir(
			j, "&lRecetas", true, DialogAction.CLOSE, List.of(Ventanas.texto("&fDescubre cómo se fabrica cualquier objeto.")), List.of(Ventanas.campo("objeto", "Nombre del objeto", 40)),
			List.of(
				Ventanas.principal(Ventanas.boton("spyglass", "&a&lBuscar", "&7Escribe su nombre, o parte de él", 220, Ventanas.plantilla("recetas $(objeto)"))),
				Ventanas.boton("crafting_table", "&fVer todos los objetos", "&7Por páginas, como en un cofre", 220, Ventanas.orden("/recetas todas"))
			), Ventanas.boton("Cerrar", null, 100, null), 1
		);
	}

	static void buscar(ServerPlayer j, String que) {
		String busca = Ordenes.llana(que.strip());
		if (busca.isEmpty() || !PolydexPageUtils.isReady()) {
			abrir(j);
			return;
		}
		List<Objeto> todos = new ArrayList<>();
		for (PolydexEntry e : PolydexPageUtils.getAllEntries(true)) {
			if (e.getVisiblePagesSize(j) == 0) {
				continue;
			}
			ItemStack i = e.stack().toItemStack(j);
			String nombre = Formularios.sinColor(Formularios.texto(j, e.stack().getName())), llano = Ordenes.llana(nombre);
			if (llano.contains(busca)) {
				todos.add(new Objeto(e, i, nombre, llano));
			}
		}
		todos.sort(Comparator.comparing((Objeto o) -> !o.llano.equals(busca)).thenComparing(o -> !o.llano.startsWith(busca)).thenComparing(o -> o.llano.length()));
		if (todos.isEmpty()) {
			j.sendSystemMessage(Texto.aviso("&fNo hay ninguna receta con «" + Escritura.limpio(que) + "». Prueba con una palabra más corta: &e/recetas"));
			return;
		}
		if (todos.size() == 1) {
			ver(j, todos.getFirst(), () -> abrir(j));
			return;
		}
		List<Formularios.Boton> l = new ArrayList<>(todos.stream().limit(CABEN).map(o -> new Formularios.Boton("§f" + o.nombre, Formularios.imagen(o.icono), () -> ver(j, o, () -> buscar(j, que)))).toList());
		l.add(new Formularios.Boton("§fBuscar otro objeto", "items/spyglass", () -> abrir(j)));
		Formularios.lista(j, Texto.de("Recetas"), "§f" + (todos.size() > CABEN ? "Los " + CABEN + " más parecidos de " + todos.size() + ". Escribe el nombre completo para afinar." : todos.size() + " objetos encontrados.") + "\n", l, () -> true, () -> {
		});
	}

	private static void ver(ServerPlayer j, Objeto o, Runnable volver) {
		PolydexPageUtils.openRecipeListUi(j, o.entrada, volver);
	}
}
