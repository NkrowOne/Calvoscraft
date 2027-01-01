package gg.calvos.craft.juego;

import eu.pb4.polydex.api.v1.recipe.PolydexCategory;
import eu.pb4.polydex.api.v1.recipe.PolydexPage;
import eu.pb4.polydex.api.v1.recipe.PolydexPageUtils;
import gg.calvos.craft.Marca;
import gg.calvos.craft.PaqueteRecursos;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.server.level.ServerPlayer;

/** La olla, las estanterías, el buzón, el cubo de basura y la mesa de carpintería llevan en el título el dibujo de su mod: aquí se cambia por el nuestro (herramientas/generar_ventanas_mods.py). */
public final class VentanasDeMods {
	private static final Lamina LAMINA = new Lamina("ventanas_mods.json", "ventanas_mods");
	/** Cómo llama cada mod a su dibujo. */
	private static final Map<String, String> CUALES = Map.of("cooking_pot", "olla", "shelf", "balda", "shelf_2", "balda2", "mailbox_select", "buzon", "trashcan", "cubo");
	private static final FontDescription DIBUJO = Lamina.letra("ventanas_mods"), TITULO = Lamina.letra("contenedor");
	private static final int CLARO = 0xF4F7FF;
	/** Dónde empieza la lista de la mesa de carpintería, cuánto mide cada hueco y dónde va su barra. */
	private static final int LISTA = 78, HUECO = 18, BARRA = 156, ALTURAS = 28;

	private VentanasDeMods() {
	}

	/** Lo que pone el dibujo delante del título, o lo de siempre si no es uno de esos. */
	public static Function<Component, Component> fondo(String cual, Function<Component, Component> suyo) {
		String nuestro = CUALES.get(cual);
		return nuestro == null ? suyo : titulo -> con(nuestro, titulo);
	}

	private static MutableComponent con(String cual, Component titulo) {
		return Component.empty().append(LAMINA.pieza(LAMINA.datos.get(cual).getAsString())).append(titulo.copy().withStyle(s -> s.withFont(TITULO).withColor(CLARO)));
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
		t.append(Component.translatable("block.tsa.carpentry_table").withStyle(s -> s.withFont(TITULO).withColor(CLARO)));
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
		partes.stream().filter(p -> p.getStyle().getFont().equals(TITULO)).forEach(p -> t.append(p.copy().setStyle(Style.EMPTY)));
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
