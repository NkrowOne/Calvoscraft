package gg.calvos.craft.cliente;

import gg.calvos.craft.mixin.AbstractRecipeBookScreenAccessor;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractRecipeBookScreen;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import net.minecraft.client.gui.screens.recipebook.SearchRecipeBookCategory;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.ExtendedRecipeBookCategory;
import net.minecraft.world.item.crafting.RecipeBookCategories;

/**
 * El libro de recetas de Minecraft, a la izquierda de la ventana y con su mismo marco y su mismo color.
 * Las clases de receta, que el juego saca por fuera como pestañas, van en una franja debajo de la cabecera. El juego busca las recetas y responde al ratón; aquí se decide dónde va cada cosa y cómo se ve.
 *
 * Las medidas van en puntos de la interfaz del juego y cuentan desde la esquina del marco.
 */
public final class Libro {
	/** Lo que mide, lo mínimo de alto, el aire de los lados y lo que se separa de la ventana. */
	private static final int ANCHO = 142, ALTO = 194, MARGEN = 9, SEPARA = 4;
	/** A qué altura van la franja de las clases, el buscador y la primera fila de recetas, y lo que mide cada una. */
	private static final int FRANJA = 24, BUSCA = Recipiente.CABECERA + FRANJA + 4, RENGLON = 16, REJILLA = BUSCA + RENGLON + 3, CASILLA = 25, FILAS = 4, COLUMNAS = 5;
	/** El botón que deja a la vista solo las que se pueden hacer, las flechas de las páginas, la lupa y, en medios puntos, el título de las variantes. */
	private static final int FILTRO = 44, FLECHA = 15, HOJAS = 13, LUPA = 14, TITULO = 18;
	private static final Map<ExtendedRecipeBookCategory, String> CLASES = Map.ofEntries(
		Map.entry(SearchRecipeBookCategory.CRAFTING, "Todas"), Map.entry(RecipeBookCategories.CRAFTING_EQUIPMENT, "Herramientas y armas"), Map.entry(RecipeBookCategories.CRAFTING_BUILDING_BLOCKS, "Construcción"),
		Map.entry(RecipeBookCategories.CRAFTING_MISC, "Varios"), Map.entry(RecipeBookCategories.CRAFTING_REDSTONE, "Redstone"),
		Map.entry(SearchRecipeBookCategory.FURNACE, "Todas"), Map.entry(RecipeBookCategories.FURNACE_FOOD, "Alimentos"), Map.entry(RecipeBookCategories.FURNACE_BLOCKS, "Bloques"), Map.entry(RecipeBookCategories.FURNACE_MISC, "Varios"),
		Map.entry(SearchRecipeBookCategory.BLAST_FURNACE, "Todas"), Map.entry(RecipeBookCategories.BLAST_FURNACE_BLOCKS, "Bloques"), Map.entry(RecipeBookCategories.BLAST_FURNACE_MISC, "Varios"),
		Map.entry(SearchRecipeBookCategory.SMOKER, "Todas"), Map.entry(RecipeBookCategories.SMOKER_FOOD, "Alimentos")
	);

	/** Donde se escribe lo que se busca. */
	private static EditBox caja;

	private Libro() {
	}

	/** Lo que cuenta el libro: si no cabe al lado de la ventana y se ve en su lugar, y si hay una receta marcada a la que le faltan materiales. */
	public interface Interior {
		boolean calvoscraft$solo();

		boolean calvoscraft$marcada();

		Paginas calvoscraft$paginas();
	}

	/** Las páginas de recetas. */
	public interface Paginas {
		/** Las recetas que se ven, entre todas las páginas. */
		int calvoscraft$cuantas();

		/** La que se ve, desde 0, y cuántas hay. */
		int calvoscraft$pagina();

		int calvoscraft$total();

		/** Si están a la vista las variantes de una receta. */
		boolean calvoscraft$variantes();

		AbstractWidget calvoscraft$antes();

		AbstractWidget calvoscraft$despues();

		void calvoscraft$pasar(int cuantas);
	}

	/** Las marcas de lo que falta. */
	public interface Marcas {
		boolean calvoscraft$hay();
	}

	// ---- Dónde ----

	/** Dónde empieza la ventana con el libro abierto a su izquierda: en su sitio de siempre o, si la pantalla no da para los dos, lo justo más a la derecha. */
	public static int ventana(int ancho, int suya) {
		return Math.max((ancho - suya) / 2, 2 + ANCHO + SEPARA + Recipiente.LADO);
	}

	/** Su marco en la pantalla: izquierda, arriba, ancho y alto. Null si la ventana no lleva el nuestro. @param sola si no cabe al lado de la ventana y se ve en su lugar */
	public static int[] marco(int ancho, int alto, boolean sola) {
		int[] m = Recipiente.marco();
		if (m == null) {
			return null;
		}
		int h = Math.max(ALTO, m[3] - 2);
		return new int[]{sola ? (ancho - ANCHO) / 2 : ventana(ancho, 176) - Recipiente.LADO - SEPARA - ANCHO, sola ? (alto - h) / 2 : Math.clamp(m[1] + 1, 3, Math.max(3, alto - 3 - h)), ANCHO, h};
	}

	/** El que está abierto en esa ventana, o null. */
	static int[] abierto(Screen s) {
		RecipeBookComponent<?> l = de(s);
		return l == null || !l.isVisible() ? null : marco(s.width, s.height, ((Interior) l).calvoscraft$solo());
	}

	/** Con la rueda del ratón se pasa de página. */
	public static boolean rueda(Screen s, double x, double y, double cuanto) {
		int[] m = Recipiente.lleva(s) ? abierto(s) : null;
		if (m == null || cuanto == 0 || x < m[0] || x >= m[0] + m[2] || y < m[1] || y >= m[1] + m[3]) {
			return false;
		}
		((Interior) de(s)).calvoscraft$paginas().calvoscraft$pasar(cuanto > 0 ? -1 : 1);
		return true;
	}

	private static RecipeBookComponent<?> de(Screen s) {
		return s instanceof AbstractRecipeBookScreen<?> ? ((AbstractRecipeBookScreenAccessor) s).calvoscraft$libro() : null;
	}

	/** De dónde parte el juego para colocar las casillas: las pone 11 puntos más a la derecha y 31 más abajo. */
	public static int columna(int[] m) {
		return m[0] + MARGEN - 11;
	}

	public static int rejilla(int[] m) {
		return m[1] + REJILLA - 31;
	}

	/** Coloca el buscador, el filtro y las flechas de las páginas. */
	public static void repartir(int[] m, EditBox busca, AbstractWidget filtro, AbstractWidget antes, AbstractWidget despues) {
		int x = m[0] + MARGEN, fin = m[0] + ANCHO - MARGEN;
		caja = busca;
		busca.setHint(Component.empty());
		CajaDelChat.letra(busca);
		busca.setRectangle(fin - x - FILTRO - 3 - LUPA, RENGLON, x + LUPA, m[1] + BUSCA);
		filtro.setRectangle(FILTRO, RENGLON, fin - FILTRO, m[1] + BUSCA);
		int y = hojas(m);
		antes.setRectangle(FLECHA, HOJAS, x, y);
		despues.setRectangle(FLECHA, HOJAS, fin - FLECHA, y);
	}

	/** La lupa también sirve para escribir. */
	public static ScreenRectangle lupa(int[] m) {
		return new ScreenRectangle(m[0] + MARGEN, m[1] + BUSCA, LUPA, RENGLON);
	}

	private static int hojas(int[] m) {
		int desde = REJILLA + FILAS * CASILLA;
		return m[1] + desde + (m[3] - desde - HOJAS) / 2;
	}

	/** Coloca una de las clases de receta, encima de su columna. */
	public static void clase(int[] m, AbstractWidget b, int cual, ExtendedRecipeBookCategory clase) {
		b.setRectangle(CASILLA, FRANJA, m[0] + MARGEN + CASILLA * cual, m[1] + Recipiente.CABECERA);
		String nombre = CLASES.get(clase);
		if (nombre != null) {
			b.setTooltip(Tooltip.create(Component.literal(nombre)));
		}
	}

	// ---- El dibujo ----

	/** El marco, con lo que no se puede pulsar. @param cuantas las recetas que se ven, entre todas las páginas */
	public static void pintar(GuiGraphicsExtractor g, int[] m, ExtendedRecipeBookCategory clase, String busca, boolean filtra, int cuantas, int pagina, int paginas, boolean variantes) {
		Tinte t = Recipiente.color();
		// En el inventario solo se ven las que caben en sus cuatro casillas.
		boolean aqui = Recipiente.de() == Estacion.INVENTARIO;
		Pintor p = Pintor.enPuntos(g);
		float x = 2 * m[0], y = 2 * m[1], w = 2 * m[2], h = 2 * m[3], d = 2 * Recipiente.CABECERA, f = 2 * FRANJA;
		Recipiente.marco(p, t, t.cuerpo, t.cuerpo2, x, y, w, h);
		p.caja(x, y + d, w, f, 0, ARGB.color(120, t.pie2));
		p.caja(x, y + d + f - 1, w, 1, 0, ARGB.color(120, t.filo));
		int lado = 44;
		float fx = x + 2 * MARGEN - 4, fy = y + (d - lado) / 2, letras = fx + lado + 9, hasta = x + w - 12;
		String nombre = "Libro de recetas", que = (busca.isBlank() ? CLASES.getOrDefault(clase, "Recetas") : "«" + busca.strip() + "»") + " · ";
		String frase = que + (aqui ? cuantas == 0 ? "ninguna cabe aquí" : cuantas == 1 ? "1 cabe aquí" : cuantas + " caben aquí" : cuantas == 0 ? "ninguna receta" : cuantas == 1 ? "1 receta" : cuantas + " recetas");
		if (aqui && cuantas > 0 && p.mide("gruesa_13", frase) > hasta - letras) {
			frase = que + (cuantas == 1 ? "cabe 1" : "caben " + cuantas);
		}
		Recipiente.cabecera(p, t, x, y, w, d, Recipiente.fin(p, nombre, frase, letras, hasta));
		p.imagenDe("escena/brillo", fx - lado / 2F, y + d / 2 - lado, lado * 2, ARGB.color(70, t.barra));
		p.figura("recetas", fx, fy, lado);
		Recipiente.rotulos(p, t, nombre, frase, letras, y, d, hasta);
		float a = x + 2 * MARGEN, b = y + 2 * REJILLA;
		if (cuantas == 0) {
			float ancho = 2 * COLUMNAS * CASILLA - 2, alto = 2 * FILAS * CASILLA - 2;
			p.caja(a + 1, b + 1, ancho - 2, alto, 9, ARGB.color(110, t.pie2));
			String[] l = !busca.isBlank() ? aqui ? new String[]{"Ninguna con ese nombre", "cabe aquí: búscala en", "la mesa de trabajo"} : new String[]{"Ninguna receta", "lleva ese nombre"} : filtra ? new String[]{"Con lo que llevas", "no puedes hacer", "ninguna de estas"} : new String[]{"Aquí no hay", "ninguna receta"};
			for (int i = 0; i < l.length; i++) {
				p.centrado("gruesa_13", l[i], a + ancho / 2, b + alto / 2 + 4.5F + 16 * i - 8 * (l.length - 1), ancho - 16, t.rotulo);
			}
		} else {
			// Las casillas que quedan libres en la última página.
			for (int i = Math.min(FILAS * COLUMNAS, cuantas - pagina * FILAS * COLUMNAS); i < FILAS * COLUMNAS; i++) {
				p.borde(a + 2 * CASILLA * (i % COLUMNAS) + 1, b + 2 * CASILLA * (i / COLUMNAS) + 1, 46, 46, 8, 1, ARGB.color(34, t.contorno));
			}
		}
		if (paginas > 1 && !variantes) {
			for (int i = 0; i < 2; i++) {
				// Debajo de las flechas, para cuando no quedan más páginas por ese lado.
				float c = i == 0 ? a : x + w - 2 * (MARGEN + FLECHA);
				p.caja(c + 1, 2 * hojas(m), 2 * FLECHA - 2, 2 * HOJAS - 1, 8, ARGB.color(90, t.pie2));
				p.flecha(c + FLECHA, 2 * hojas(m) + HOJAS, 8, i == 0 ? 270 : 90, ARGB.color(90, t.contorno));
			}
			p.centrado("gruesa_13", "Página " + (pagina + 1) + " de " + paginas, x + w / 2, 2 * hojas(m) + HOJAS + 4.5F, w - 4 * (MARGEN + FLECHA) - 8, Recipiente.BLANCO);
		}
		p.fin();
	}

	/** Una de las clases de receta, con su objeto. */
	public static void clase(GuiGraphicsExtractor g, int x, int y, ItemStack que, boolean elegida, boolean encima) {
		Pintor p = Pintor.enPuntos(g);
		Recipiente.pestana(p, Recipiente.color(), 2 * x, 2 * y, elegida, encima);
		p.fin();
		g.fakeItem(que, x + 4, y + 3);
	}

	/** Las piezas que dibuja el juego en el libro. @return si ya está la nuestra */
	static boolean pieza(Recipiente r, GuiGraphicsExtractor g, String q, int x, int y, int w, int h) {
		Tinte t = r.tinte;
		boolean encima = q.endsWith("highlighted");
		float a = 2 * x, b = 2 * y, c = 2 * w, d = 2 * h;
		if (q.startsWith("slot_")) {
			// La receta que se puede hacer, en una casilla clara; la que no, en una apagada.
			boolean vale = !q.contains("uncraftable");
			Pintor p = Pintor.enPuntos(g);
			if (vale) {
				p.caja(a + 1, b + 2, 46, 46, 8, 0x38000000);
			}
			p.caja(a + 1, b + 1, 46, 46, 8, vale ? ARGB.srgbLerp(.10F, t.casilla, 0xFFFFFFFF) : ARGB.color(64, t.pie2));
			p.borde(a + 1, b + 1, 46, 46, 8, 1, ARGB.color(vale ? 190 : 60, t.contorno));
			p.fin();
			return true;
		}
		if (q.startsWith("filter_") || q.startsWith("furnace_filter_")) {
			Pintor p = Pintor.enPuntos(g);
			if (q.contains("_enabled")) {
				p.caja(a + 1, b + 1, c - 2, d - 2, 7, Recipiente.ORO, Recipiente.ORO2, false);
				p.caja(a + 3.5F, b + 3.5F, c - 7, d - 7, 5, ARGB.srgbLerp(.25F, ARGB.srgbLerp(.55F, t.casilla, t.pie2), Recipiente.ORO));
			} else {
				p.caja(a + 1, b + 1, c - 2, d - 2, 7, ARGB.srgbLerp(.52F, t.casilla, t.pie2));
				p.borde(a + 1, b + 1, c - 2, d - 2, 7, encima ? 2 : 1, encima ? 0xFFFFFFFF : ARGB.color(150, t.contorno));
			}
			p.centrado("gruesa_13", "Puedo hacer", a + c / 2, b + d / 2 + 4.5F, c - 10, Recipiente.BLANCO);
			p.fin();
			return true;
		}
		if (q.startsWith("page_")) {
			Pintor p = Pintor.enPuntos(g);
			VentanaPropia.macizo(p, a + 1, b, c - 2, d, t.boton, t.boton2, t.filo, encima ? 1 : 0, 0);
			p.flecha(a + c / 2, b + d / 2, 8, q.contains("forward") ? 90 : 270, Recipiente.BLANCO);
			p.fin();
			return true;
		}
		if (q.equals("overlay_recipe")) {
			// Las variantes de una receta, con su título encima.
			Pintor p = Pintor.enPuntos(g);
			Recipiente.marco(p, t, t.pie, t.pie2, a + 2, b + 4 - TITULO, c - 4, d - 4 + TITULO);
			String titulo = "Elige una variante";
			p.centrado("gruesa_13", p.mide("gruesa_13", titulo) <= c - 16 ? titulo : "Elige una", a + c / 2, b + 4, c - 8, t.rotulo);
			p.fin();
			return true;
		}
		if (q.startsWith("crafting_overlay") || q.startsWith("furnace_overlay")) {
			boolean vale = !q.contains("disabled");
			Recipiente.opcion(g, t, x, y, w, h, encima ? 1 : 0, vale);
			if (q.startsWith("crafting")) {
				Pintor p = Pintor.enPuntos(g);
				for (int i = 0; i < 9; i++) {
					p.caja(a + 3.5F + 14 * (i % 3), b + 3.5F + 14 * (i / 3), 13, 13, 2.5F, ARGB.color(vale ? 70 : 45, 0xFF000000));
				}
				p.fin();
			}
			return true;
		}
		return false;
	}

	/** Lo que va encima del objeto de una receta: el velo de la que no se puede hacer, el recuadro del ratón y los tres puntos de la que tiene más de una. */
	public static void casilla(GuiGraphicsExtractor g, int x, int y, boolean vale, boolean varias, boolean encima) {
		Tinte t = Recipiente.color();
		float a = 2 * x, b = 2 * y;
		Pintor p = Pintor.enPuntos(g);
		if (!vale) {
			p.caja(a + 2, b + 2, 44, 44, 7, ARGB.color(encima ? 20 : 70, t.cuerpo));
		}
		if (varias) {
			p.caja(a + 27, b + 36, 18, 9, 4.5F, ARGB.color(225, t.pie2));
			for (int i = 0; i < 3; i++) {
				p.caja(a + 30.5F + 4.5F * i, b + 39, 3, 3, 1.5F, Recipiente.BLANCO);
			}
		}
		if (encima) {
			p.borde(a + 1, b + 1, 46, 46, 8, 2, 0xFFFFFFFF);
		}
		p.fin();
	}

	/** El buscador, con su lupa. @return si es el del libro */
	static boolean buscador(Recipiente r, GuiGraphicsExtractor g, int x, int y, int w, int h, boolean escribiendo) {
		int[] m = abierto(r.pantalla);
		if (m == null || x != m[0] + MARGEN + LUPA || y != m[1] + BUSCA) {
			return false;
		}
		Pintor p = Pintor.enPuntos(g);
		Recipiente.buscador(p, r.tinte, 2 * (x - LUPA) + 1, 2 * y, 2 * (w + LUPA) - 1, 2 * h, escribiendo, false);
		if (caja != null && caja.getValue().isEmpty()) {
			Recipiente.pista(p, r.tinte, "Buscar…", 2 * (x - LUPA) + 1, 2 * y, 2 * h, escribiendo);
		}
		p.fin();
		return true;
	}

	// ---- La receta elegida, sobre la mesa ----

	/** Si hay una receta marcada a la que le faltan materiales. */
	static boolean marcada(Screen s) {
		RecipeBookComponent<?> l = de(s);
		return l != null && ((Interior) l).calvoscraft$marcada();
	}

	/** Lo que falta se ve en su casilla, en rojo y medio transparente. El juego pone un cuadrado detrás del objeto y un velo delante. */
	public static boolean falta(GuiGraphicsExtractor g, Slot s, boolean delante) {
		Tinte t = Recipiente.color();
		if (t == null) {
			return false;
		}
		boolean resultado = Recipiente.ladoDe(s) > 0;
		float x = 2 * s.x, y = 2 * s.y;
		Pintor p = Pintor.enPuntos(g);
		if (delante) {
			p.caja(x, y, 32, 32, 3, ARGB.color(resultado ? 120 : 70, resultado ? ARGB.srgbLerp(.5F, t.casilla, t.pie2) : ARGB.srgbLerp(.5F, t.casilla, Recipiente.ROJO)));
			if (!resultado) {
				Recipiente.signoFalta(p, x - 2, y - 2);
			}
		} else if (!resultado) {
			Recipiente.falta(p, x - 2, y - 2);
		}
		p.fin();
		return true;
	}

	/** Qué pasa al pulsar una receta: el libro de Minecraft no lo dice en ningún sitio. */
	public static Component consejo(boolean vale) {
		return Component.literal(vale ? "Haz clic para colocar los materiales" : "Haz clic para ver qué te falta").withStyle(ChatFormatting.GRAY);
	}
}
