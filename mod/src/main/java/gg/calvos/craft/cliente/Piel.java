package gg.calvos.craft.cliente;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.mixin.ClientTextTooltipAccessor;
import gg.calvos.craft.mixin.FontAccessor;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GlyphSource;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.font.glyphs.EffectGlyph;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.InBedChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;
import net.minecraft.client.gui.screens.inventory.BookEditScreen;
import net.minecraft.client.gui.screens.inventory.BookViewScreen;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

/**
 * La letra y las formas de CalvosCraft donde la pantalla no es nuestra: los carteles que salen al señalar algo, la cantidad y el desgaste de los objetos, y las pantallas de Minecraft y de los mods.
 * No mueve nada: cada cosa sigue en su sitio y solo cambia cómo se ve.
 */
public final class Piel {
	/** Por debajo no caben las formas de la letra, y por encima no hay pantallas. */
	private static final int MINIMA = 2, MAXIMA = 8;
	private static final FontDescription[] GRUESA = new FontDescription[MAXIMA + 1], FINA = new FontDescription[MAXIMA + 1];
	/** Los dieciséis colores de Minecraft y, en el mismo orden, los que se leen bien sobre azul marino. */
	private static final int[] SUYOS = {0x000000, 0x0000AA, 0x00AA00, 0x00AAAA, 0xAA0000, 0xAA00AA, 0xFFAA00, 0xAAAAAA, 0x555555, 0x5555FF, 0x55FF55, 0x55FFFF, 0xFF5555, 0xFF55FF, 0xFFFF55, 0xFFFFFF},
		NUESTROS = {0x8A99BC, 0x8DB4FF, 0x7FDB95, 0x6FD6DC, 0xF58A7E, 0xCF9BFF, 0xFFC24D, 0xBCC8E2, 0x8A99BC, 0x9CBCFF, 0x93EB9B, 0x93E9FF, 0xFF9188, 0xFAB0FF, 0xFFE48A, 0xF4F7FF};
	private static final Set<String> PIEZAS = Set.of("button", "button_disabled", "slider", "slider_handle", "checkbox", "checkbox_selected", "text_field", "tab", "tab_selected", "scroller", "scroller_background");
	private static Font gruesa, fina;
	/** Cuántas pantallas con nuestra letra se están preparando o dibujando: unas llaman a otras. */
	private static int dentro;

	static {
		for (int n = MINIMA; n <= MAXIMA; n++) {
			GRUESA[n] = new FontDescription.Resource(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "piel/gruesa_" + n));
			FINA[n] = new FontDescription.Resource(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "piel/fina_" + n));
		}
	}

	private Piel() {
	}

	// ---- La letra ----

	private static int escala() {
		return Math.min(MAXIMA, Minecraft.getInstance().getWindow().getGuiScale());
	}

	/** Quien pide la letra Unicode en las opciones la necesita: se respeta. */
	static boolean sirve() {
		Minecraft mc = Minecraft.getInstance();
		return mc.font != null && mc.getWindow().getGuiScale() >= MINIMA && !mc.options.forceUnicodeFont().get();
	}

	private static Font otra(FontDescription[] cual) {
		Font.Provider suya = ((FontAccessor) Minecraft.getInstance().font).calvoscraft$letras();
		return new Font(new Font.Provider() {
			@Override
			public GlyphSource glyphs(FontDescription c) {
				return suya.glyphs(c.equals(FontDescription.DEFAULT) ? cual[Math.max(MINIMA, escala())] : c);
			}

			@Override
			public EffectGlyph effect() {
				return suya.effect();
			}
		});
	}

	public static Font gruesa() {
		return gruesa == null ? gruesa = otra(GRUESA) : gruesa;
	}

	static Font fina() {
		return fina == null ? fina = otra(FINA) : fina;
	}

	/** Si es una de las dos: no llevan la sombra de la de Minecraft. */
	public static boolean es(Font f) {
		return f != null && (f == gruesa || f == fina);
	}

	// ---- En qué pantallas ----

	/** Las ventanas con objetos, el chat y las nuestras ya llevan la suya. En los libros y los carteles, lo que cabe en cada línea depende de la letra de Minecraft. */
	private static boolean lleva(Screen s) {
		return sirve() && !(s instanceof AbstractContainerScreen || s instanceof ChatScreen || s instanceof AbstractSignEditScreen || s instanceof BookViewScreen || s instanceof BookEditScreen)
			&& !s.getClass().getName().startsWith("gg.calvos.");
	}

	/** Antes de preparar o dibujar una pantalla. @return si hay que avisar al acabar */
	public static boolean entra(Screen s) {
		if (!lleva(s)) {
			return false;
		}
		dentro++;
		return true;
	}

	/** Antes de dibujar un botón de una pantalla cuyo texto no es nuestro. */
	public static boolean entraEnBoton() {
		Screen s = Minecraft.getInstance().gui.screen();
		if (dentro > 0 || !(s instanceof InBedChatScreen || s instanceof AbstractSignEditScreen || s instanceof BookViewScreen || s instanceof BookEditScreen) || !sirve()) {
			return false;
		}
		dentro++;
		return true;
	}

	public static void sale(boolean entro) {
		if (entro) {
			dentro--;
		}
	}

	/** Si se está preparando o dibujando una de ellas. */
	public static boolean activa() {
		return dentro > 0;
	}

	/** Si un texto que se pide ahora con esa letra debe salir con la nuestra. Se pregunta al pedirlo: se dibuja después, cuando ya no se sabe de qué pantalla era. */
	public static boolean cambia(Font f) {
		return dentro > 0 && f == Minecraft.getInstance().font;
	}

	/** Para que los anchos se midan con la misma letra. */
	public static FontDescription mide(Font f, FontDescription c) {
		return dentro > 0 && f == Minecraft.getInstance().font && c.equals(FontDescription.DEFAULT) ? GRUESA[escala()] : c;
	}

	// ---- Los carteles que salen al señalar algo ----

	private static int primero(ClientTooltipComponent c) {
		int[] color = {0};
		if (c instanceof ClientTextTooltipAccessor t) {
			t.calvoscraft$texto().accept((i, s, letra) -> {
				color[0] = s.getColor() == null ? 0xFFFFFF : s.getColor().getValue();
				return false;
			});
		}
		return color[0];
	}

	/** Los colores de Minecraft, aclarados: el azul y el gris oscuro no se leían. Los que pone el servidor no cambian. */
	public static FormattedCharSequence vestir(FormattedCharSequence t) {
		return salida -> t.accept((i, s, letra) -> salida.accept(i, color(s), letra));
	}

	/** El color con el que un mod pide un texto: sus grises estaban pensados para un fondo negro. */
	public static int legible(int color) {
		int c = color & 0xFFFFFF;
		for (int i = 0; i < SUYOS.length; i++) {
			if (SUYOS[i] == c) {
				return color & 0xFF000000 | NUESTROS[i];
			}
		}
		return c == 0x808080 || c == 0x7F7F7F || c == 0x777777 ? color & 0xFF000000 | 0xBCC8E2 : c == 0xA0A0A0 || c == 0x707070 ? color & 0xFF000000 | 0x8A99BC : color;
	}

	private static Style color(Style s) {
		if (s.getColor() != null) {
			int c = s.getColor().getValue();
			for (int i = 0; i < SUYOS.length; i++) {
				if (SUYOS[i] == c) {
					return s.withColor(TextColor.fromRgb(NUESTROS[i]));
				}
			}
		}
		return s;
	}

	/** Uno entero, con el nombre más grueso que lo que lo explica. @param estilo el de un objeto con su propio marco: se le deja */
	public static boolean cartel(GuiGraphicsExtractor g, List<ClientTooltipComponent> l, int raton, int altura, ClientTooltipPositioner donde, Identifier estilo) {
		if (estilo != null || !sirve()) {
			return false;
		}
		// Con un color propio en la primera línea, es un título; si no, son renglones de una misma frase.
		boolean titulo = l.size() == 1 || primero(l.get(0)) != primero(l.get(1));
		int w = 0, h = l.size() == 1 ? -2 : titulo ? 1 : -2;
		for (int i = 0; i < l.size(); i++) {
			Font f = titulo && i == 0 ? gruesa() : fina();
			w = Math.max(w, l.get(i).getWidth(f));
			h += l.get(i).getHeight(f);
		}
		var sitio = donde.positionTooltip(g.guiWidth(), g.guiHeight(), raton, altura, w, h);
		int x = Math.clamp(sitio.x(), 6, Math.max(6, g.guiWidth() - w - 6)), y = Math.clamp(sitio.y(), 5, Math.max(5, g.guiHeight() - h - 6));
		Pintor p = Pintor.enPuntos(g);
		float a = 2 * x - 11, b = 2 * y - 9, ancho = 2 * w + 22, alto = 2 * h + 19;
		p.caja(a, b + 2, ancho, alto, 9, 0x70000000);
		p.caja(a, b, ancho, alto, 9, 0xF81B3160, 0xF8101D3D, false);
		p.borde(a, b, ancho, alto, 9, 1.5F, 0xFF5B8BD6);
		if (titulo && l.size() > 1) {
			p.caja(2 * x, 2 * (y + l.get(0).getHeight(gruesa())) + .5F, 2 * w, 1, 0, 0x30FFFFFF);
		}
		p.fin();
		for (boolean texto : new boolean[] {true, false}) {
			int cy = y;
			for (int i = 0; i < l.size(); i++) {
				ClientTooltipComponent c = l.get(i);
				Font f = titulo && i == 0 ? gruesa() : fina();
				if (!texto) {
					c.extractImage(f, x, cy, w, h, g);
				} else if (c instanceof ClientTextTooltipAccessor t) {
					g.text(f, vestir(t.calvoscraft$texto()), x, cy, VentanaPropia.BLANCO, false);
				} else {
					c.extractText(g, f, x, cy);
				}
				cy += c.getHeight(f) + (titulo && i == 0 ? 3 : 0);
			}
		}
		return true;
	}

	// ---- Los objetos ----

	/** Cuántos hay, con un contorno oscuro para que se lea encima de cualquiera. */
	public static boolean cantidad(GuiGraphicsExtractor g, ItemStack s, int x, int y, String otra) {
		if (!sirve()) {
			return false;
		}
		if (s.getCount() != 1 || otra != null) {
			String t = otra == null ? String.valueOf(s.getCount()) : otra;
			Font f = gruesa();
			int tx = x + 17 - f.width(t), ty = y + 9;
			for (int i = 0; i < 4; i++) {
				g.pose().pushMatrix();
				g.pose().translate(i % 2 == 0 ? -.6F : .6F, i < 2 ? -.5F : .7F);
				g.text(f, t, tx, ty, 0xE60A1430, false);
				g.pose().popMatrix();
			}
			g.text(f, t, tx, ty, 0xFFFFFFFF, false);
		}
		return true;
	}

	/** Lo que le queda a una herramienta. */
	public static boolean desgaste(GuiGraphicsExtractor g, ItemStack s, int x, int y) {
		if (!sirve()) {
			return false;
		}
		if (s.isBarVisible()) {
			Pintor p = Pintor.enPuntos(g);
			p.caja(2 * x + 3, 2 * y + 25.5F, 26, 5, 2.5F, 0xF00A1430);
			float w = 24 * s.getBarWidth() / 13F;
			if (w > 0) {
				int c = ARGB.opaque(s.getBarColor());
				p.caja(2 * x + 4, 2 * y + 26.5F, Math.max(3, w), 3, 1.5F, ARGB.srgbLerp(.25F, c, 0xFFFFFFFF), c, false);
			}
			p.fin();
		}
		return true;
	}

	// ---- Los botones, las barras y los campos de texto ----

	/** Dónde está la última barra deslizante que se ha empezado a dibujar: su tirador viene después. */
	private static int barraX, barraY = Integer.MIN_VALUE, barraW;
	private static boolean barraEncima;

	/** Una de las piezas con las que Minecraft y los mods forman sus pantallas. @return si ya está dibujada */
	public static boolean pieza(GuiGraphicsExtractor g, Identifier cual, int x, int y, int w, int h, int color) {
		String q = cual.getPath();
		if (!q.startsWith("widget/") || !cual.getNamespace().equals("minecraft") || !sirve()) {
			return false;
		}
		q = q.substring(7);
		boolean encima = q.endsWith("_highlighted");
		if (encima) {
			q = q.substring(0, q.length() - 12);
		}
		if (!PIEZAS.contains(q)) {
			return false;
		}
		VentanaPropia.tintar(Tinte.AZUL);
		Pintor p = Pintor.enPuntos(g);
		p.alfa = ARGB.alpha(color) / 255F;
		float a = 2 * x, b = 2 * y, c = 2 * w, d = 2 * h;
		switch (q) {
			case "button" -> VentanaPropia.macizo(p, a, b, c, d, VentanaPropia.OTRO, VentanaPropia.OTRO2, VentanaPropia.FILO_BOTON, encima ? 1 : 0, 0);
			case "button_disabled" -> {
				p.alfa *= .6F;
				p.caja(a, b, c, d - 3, 8, VentanaPropia.CARTA, VentanaPropia.CARTA2, false);
				p.borde(a, b, c, d - 3, 8, 1, VentanaPropia.LINEA);
			}
			case "slider" -> {
				barraX = x;
				barraY = y;
				barraW = w;
				barraEncima = encima;
				p.caja(a, b, c, d - 3, 8, VentanaPropia.CARTA2, VentanaPropia.CARTA, false);
				p.borde(a, b, c, d - 3, 8, 1, encima ? VentanaPropia.FILO_BOTON : VentanaPropia.LINEA);
				p.caja(a + 10, b + d - 11, c - 20, 3, 1.5F, 0xFF0B1226);
			}
			case "slider_handle" -> {
				// La barra va por debajo de su nombre, como en nuestras opciones: así se lee entero.
				boolean suya = barraY == y && barraX <= x && barraW > w;
				float desde = suya ? 2 * barraX + 10 : a, sitio = suya ? desde + (x - barraX) * (2 * barraW - 20F) / (barraW - w) : a + c / 2;
				if (suya && sitio > desde + 1) {
					p.caja(desde, b + d - 11, sitio - desde, 3, 1.5F, VentanaPropia.BARRA);
				}
				p.caja(sitio - 5.5F, b + d - 14.5F, 11, 11, 5.5F, 0x60000000);
				p.caja(sitio - 5, b + d - 14.5F, 10, 10, 5, encima || barraEncima ? 0xFFFFFFFF : 0xFFDCE7FB);
			}
			case "checkbox", "checkbox_selected" -> {
				boolean si = q.endsWith("selected");
				p.caja(a + 1, b + 1, c - 2, d - 2, 7, si ? VentanaPropia.VERDE : VentanaPropia.HUNDIDA);
				p.borde(a + 1, b + 1, c - 2, d - 2, 7, 1.5F, encima ? 0xFFFFFFFF : si ? 0xFF9BE8B2 : VentanaPropia.FILO_BOTON);
				if (si) {
					p.cinta(new float[] {a + c * .27F, a + c * .44F, a + c * .74F}, new float[] {b + d * .52F, b + d * .69F, b + d * .33F}, new float[] {4, 4, 4}, new int[] {0xFFFFFFFF, 0xFFFFFFFF, 0xFFFFFFFF}, 3);
				}
			}
			case "text_field" -> {
				p.caja(a, b, c, d, 8, 0xFF0B1226);
				p.borde(a, b, c, d, 8, 1.5F, encima ? VentanaPropia.BARRA : VentanaPropia.LINEA);
			}
			case "tab", "tab_selected" -> {
				boolean si = q.endsWith("selected");
				p.caja(a + 3, b + 5, c - 6, d - 8, 8, si ? VentanaPropia.OTRO : VentanaPropia.CARTA2, si ? VentanaPropia.OTRO2 : VentanaPropia.CARTA, false);
				p.borde(a + 3, b + 5, c - 6, d - 8, 8, 1, encima ? 0xFFFFFFFF : si ? VentanaPropia.FILO_BOTON : VentanaPropia.BARRA);
			}
			case "scroller_background" -> p.caja(a + 1, b, c - 2, d, w - 1, 0x70050A18);
			case "scroller" -> p.caja(a + 1, b, c - 2, d, w - 1, VentanaPropia.BARRA, VentanaPropia.BARRA2, false);
			default -> {
			}
		}
		p.fin();
		return true;
	}
}
