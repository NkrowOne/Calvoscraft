package gg.calvos.craft.cliente;

import com.mojang.blaze3d.platform.cursor.CursorTypes;
import java.util.Collection;
import java.util.List;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.advancements.AdvancementType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.advancements.AdvancementTab;
import net.minecraft.client.gui.screens.advancements.AdvancementWidget;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

/**
 * Los progresos de Minecraft (tecla L). Las categorías, que eran pestañas por fuera y sin nombre, van dentro, a la izquierda; y el mapa, que medía siempre lo mismo, ocupa lo que deja la pantalla.
 * El juego sigue llevando la cuenta, el arrastre y la rueda (AdvancementsScreenMixin); aquí se dibuja.
 */
public final class Progresos {
	/** Una categoría, con lo que AdvancementTabMixin saca de ella. */
	public interface Categoria {
		Collection<AdvancementWidget> calvoscraft$logros();

		ItemStack calvoscraft$icono();

		Identifier calvoscraft$fondo();

		/** Cuánto está corrido el mapa, en horizontal y en vertical. */
		int[] calvoscraft$sitio();

		/** La próxima vez que se dibuje, el mapa vuelve al principio. */
		void calvoscraft$recolocar();
	}

	/** Un progreso, con lo que AdvancementWidgetMixin saca de él. */
	public interface Logro {
		AdvancementWidget calvoscraft$padre();

		AdvancementProgress calvoscraft$llevado();

		ItemStack calvoscraft$icono();
	}

	private static final Tinte T = Tinte.AZUL;
	/** Lo que mide como mucho, el aire que deja alrededor y el que hay entre el mapa y el marco. */
	private static final int ANCHO = 560, ALTO = 340, BORDE = 8, MARGEN = 7;
	/** Lo que mide la columna de las categorías, a qué altura de ella empiezan y lo que se guarda debajo para la ayuda. */
	private static final int COLUMNA = 118, EMPIEZAN = 15, AYUDA = 12;
	/** Lo más alta que es una categoría, con el hueco hasta la siguiente. */
	private static final int PASO = 22, ENTRE = 2;
	/** El centro de la casilla de un progreso, desde donde lo pone el juego; por dónde bajan las líneas, y la mitad de lo que mide. */
	private static final int CX = 16, CY = 13, BAJAN = 30, MEDIA = 11;
	private static final int CONSEGUIDO = 0xFF94611A;
	private static Screen puesta;
	private static Recipiente.Cerrar cerrar;
	private static int x, y, ancho, alto, columna, cuantas;

	private Progresos() {
	}

	/** Si la ventana es la de Minecraft, y no la de un paquete de recursos que haya puesto el jugador. */
	public static boolean deSerie() {
		return Contenedores.delJuego("advancements/window");
	}

	/** En lugar del «Hecho» de Minecraft. El juego dibuja los botones antes que la ventana, así que se vuelve a dibujar después. */
	public static void cerrar(Screen s) {
		cerrar = new Recipiente.Cerrar(s);
		Screens.getWidgets(s).add(cerrar);
	}

	/** @return dónde empieza el mapa, o null si la ventana se queda como estaba */
	public static int[] colocar(Screen s) {
		puesta = deSerie() ? s : null;
		if (puesta == null) {
			return null;
		}
		ancho = Math.min(s.width - 2 * BORDE, ANCHO);
		alto = Math.min(s.height - 2 * BORDE, ALTO);
		x = (s.width - ancho) / 2;
		y = (s.height - alto) / 2;
		cerrar.colocar(x + ancho, y);
		columna = Math.min(COLUMNA, ancho * 3 / 8);
		return new int[]{x + columna + MARGEN, y + Recipiente.CABECERA + MARGEN};
	}

	public static boolean lleva(Screen s) {
		return puesta == s && s != null;
	}

	static void quitar(Screen s) {
		if (puesta == s) {
			puesta = null;
		}
	}

	/** Lo que mide el mapa. @param suyo lo que mide el de Minecraft */
	public static int anchoDelMapa(int suyo) {
		return puesta == null ? suyo : ancho - columna - 2 * MARGEN;
	}

	public static int altoDelMapa(int suyo) {
		return puesta == null ? suyo : alto - Recipiente.CABECERA - 2 * MARGEN;
	}

	/** Dónde empieza un mapa que no cabe a lo alto: donde más progresos se ven y, entre esos sitios, el más cercano al primero. @param fin dónde acaba el mapa. @return lo que se corre */
	public static int empieza(Collection<AdvancementWidget> logros, AdvancementWidget primero, int fin) {
		int h = altoDelMapa(0), mejor = 0, vistos = -1, lejos = 0;
		int[] donde = logros.stream().filter(Progresos::seVe).mapToInt(AdvancementWidget::getY).toArray();
		for (int s = h - fin; s <= 0; s++) {
			int n = 0, d = Math.abs(h / 2 - primero.getY() - CY - s);
			for (int q : donde) {
				n += q + s >= 0 && q + s + 2 * CY <= h ? 1 : 0;
			}
			if (n > vistos || n == vistos && d < lejos) {
				mejor = s;
				vistos = n;
				lejos = d;
			}
		}
		return mejor;
	}

	private static int paso() {
		return Math.min(PASO, (alto - Recipiente.CABECERA - EMPIEZAN - AYUDA - 6) / Math.max(1, cuantas));
	}

	/** Si el ratón está encima de esa categoría. */
	public static boolean encima(AdvancementTab c, double raton, double altura) {
		int arriba = y + Recipiente.CABECERA + EMPIEZAN + paso() * c.getIndex();
		return raton >= x + MARGEN && raton < x + columna - MARGEN + 1 && altura >= arriba && altura < arriba + paso() - ENTRE;
	}

	private static boolean hecho(AdvancementWidget w) {
		AdvancementProgress p = ((Logro) w).calvoscraft$llevado();
		return p != null && p.isDone();
	}

	/** Los secretos no salen hasta que se consiguen. */
	private static boolean seVe(AdvancementWidget w) {
		return !w.getDisplay().hidden() || hecho(w);
	}

	private static long conseguidos(AdvancementTab c) {
		return ((Categoria) c).calvoscraft$logros().stream().filter(Progresos::hecho).count();
	}

	public static void pintar(GuiGraphicsExtractor g, Collection<AdvancementTab> categorias, AdvancementTab elegida, int raton, int altura) {
		cuantas = categorias.size();
		Pintor p = Pintor.enPuntos(g);
		float a = 2 * x, b = 2 * y, w = 2 * ancho, h = 2 * alto, cabecera = 2 * Recipiente.CABECERA, c = 2 * columna, bajo = b + cabecera, resto = h - cabecera;
		Recipiente.marco(p, T, T.cuerpo, T.cuerpo2, a, b, w, h);
		p.caja(a, bajo, c, resto, 14, T.pie, T.pie2, false);
		p.caja(a, bajo, c, 14, 0, T.pie, ARGB.srgbLerp(14 / resto, T.pie, T.pie2), false);
		p.caja(a + c - 14, bajo, 14, resto, 0, T.pie, T.pie2, false);
		p.caja(a + c, bajo, 1, resto, 0, ARGB.color(150, T.filo));
		long total = categorias.stream().mapToLong(Progresos::conseguidos).sum(), faltan = categorias.stream().flatMap(q -> ((Categoria) q).calvoscraft$logros().stream()).filter(Progresos::seVe).count() - total;
		String nombre = "Progresos", frase = total == 0 ? "Todavía no has conseguido ninguno" : total + (total == 1 ? " conseguido" : " conseguidos") + (faltan == 0 ? "" : " · " + faltan + " por conseguir");
		float izquierda = a + 2 * MARGEN, letras = izquierda + 53, hasta = a + w - Recipiente.SIN_CERRAR;
		Recipiente.cabecera(p, T, a, b, w, cabecera, Recipiente.fin(p, nombre, frase, letras, hasta));
		p.imagenDe("escena/brillo", izquierda + 22 - 44, b + cabecera / 2 - 44, 88, ARGB.color(70, T.barra));
		p.figura("progresos", izquierda, b + (cabecera - 44) / 2, 44);
		Recipiente.rotulos(p, T, nombre, frase, letras, b, cabecera, hasta);
		if (elegida == null) {
			vacio(p, a + c, bajo, w - c, resto);
			p.fin();
			cerrar.extractRenderState(g, raton, altura, 0);
			return;
		}
		p.texto("gruesa_13", "Categorías", a + 2 * MARGEN + 2, bajo + 21, T.rotulo);
		p.texto("gruesa_13", "Conseguidos", a + c - 2 * MARGEN - p.mide("gruesa_13", "Conseguidos"), bajo + 21, T.rotulo);
		float paso = 2 * paso(), alta = paso - 2 * ENTRE;
		for (AdvancementTab q : categorias) {
			float u = a + 2 * MARGEN, v = bajo + 2 * EMPIEZAN + paso * q.getIndex(), largo = c - 4 * MARGEN + 2;
			boolean es = q == elegida, sobre = encima(q, raton, altura);
			p.caja(u, v, largo, alta, 7, es ? ARGB.srgbLerp(.25F, T.casilla, T.boton) : ARGB.color(sobre ? 150 : 60, T.casilla), es ? ARGB.srgbLerp(.55F, T.casilla, T.boton2) : ARGB.color(sobre ? 150 : 60, T.casilla), false);
			p.borde(u, v, largo, alta, 7, 1, es ? T.contorno : ARGB.color(sobre ? 200 : 60, T.contorno));
			if (es) {
				p.caja(u + 2, v + 5, 3, alta - 10, 1.5F, Recipiente.ORO);
			}
			int icono = Math.min(32, Math.round(alta) - 2);
			p.objeto(((Categoria) q).calvoscraft$icono(), u + 9 + icono / 2F, v + alta / 2, icono);
			String n = String.valueOf(conseguidos(q));
			float fin = u + largo - 9 - p.mide("gruesa_13", n), desde = u + 15 + icono;
			p.texto("gruesa_13", p.recortar("gruesa_13", q.getTitle().getString(), fin - 6 - desde), desde, v + alta / 2 + 4.5F, Recipiente.BLANCO);
			p.texto("gruesa_13", n, fin, v + alta / 2 + 4.5F, es ? Recipiente.BLANCO : T.rotulo);
			if (sobre && !es) {
				g.requestCursor(CursorTypes.POINTING_HAND);
			}
		}
		if (elegida.canScrollHorizontally() || elegida.canScrollVertically()) {
			p.texto("gruesa_13", p.recortar("gruesa_13", "Arrastra el mapa", c - 4 * MARGEN), a + 2 * MARGEN + 2, b + h - 10, T.rotulo);
		}
		AdvancementWidget senalado = mapa(g, p, (Categoria) elegida, raton, altura);
		p.fin();
		cerrar.extractRenderState(g, raton, altura, 0);
		if (senalado != null) {
			g.nextStratum();
			ficha(g, senalado, ((Categoria) elegida).calvoscraft$sitio());
		}
	}

	private static void vacio(Pintor p, float u, float v, float w, float h) {
		p.centrado("gruesa_18", "Aquí verás lo que vayas consiguiendo", u + w / 2, v + h / 2, w - 24, Recipiente.BLANCO);
		p.centrado("gruesa_13", "Recoge madera y fabrica una mesa de trabajo para empezar", u + w / 2, v + h / 2 + 20, w - 24, T.rotulo);
	}

	// ---- El mapa ----

	/** @return el progreso que está bajo el ratón, o null */
	private static AdvancementWidget mapa(GuiGraphicsExtractor g, Pintor p, Categoria c, int raton, int altura) {
		int mx = x + columna + MARGEN, my = y + Recipiente.CABECERA + MARGEN, mw = anchoDelMapa(0), mh = altoDelMapa(0);
		int[] sitio = c.calvoscraft$sitio();
		float u = 2 * mx, v = 2 * my, w = 2 * mw, h = 2 * mh;
		int oscuro = ARGB.srgbLerp(.4F, T.pie2, 0xFF000000);
		p.recortar(u, v, w, h);
		g.blit(RenderPipelines.GUI_TEXTURED, c.calvoscraft$fondo(), 2 * mx, 2 * my, -2 * sitio[0], -2 * sitio[1], 2 * mw, 2 * mh, 32, 32);
		// El dibujo de cada categoría se adivina debajo, sin quitarles sitio a los objetos.
		p.caja(u, v, w, h, 0, ARGB.color(233, ARGB.srgbLerp(.5F, T.pie, T.pie2)));
		int linea = ARGB.srgbLerp(.65F, T.pie2, T.contorno);
		for (int vuelta = 0; vuelta < 3; vuelta++) {
			for (AdvancementWidget q : c.calvoscraft$logros()) {
				AdvancementWidget padre = ((Logro) q).calvoscraft$padre();
				if (padre != null && seVe(q) && (vuelta < 2 || hecho(q))) {
					union(p, u + 2 * sitio[0], v + 2 * sitio[1], padre, q, vuelta == 0 ? 3 : 1, vuelta == 0 ? oscuro : vuelta == 1 ? linea : Recipiente.ORO2);
				}
			}
		}
		boolean dentro = raton >= mx && raton < mx + mw && altura >= my && altura < my + mh && !Minecraft.getInstance().mouseHandler.isLeftPressed();
		AdvancementWidget senalado = null;
		for (AdvancementWidget q : c.calvoscraft$logros()) {
			int qx = mx + sitio[0] + q.getX() + CX, qy = my + sitio[1] + q.getY() + CY;
			if (!seVe(q) || qx < mx - CX || qx > mx + mw + CX || qy < my - CX || qy > my + mh + CX) {
				continue;
			}
			boolean sobre = dentro && Math.abs(raton + .5F - qx) <= MEDIA + 1 && Math.abs(altura + .5F - qy) <= MEDIA + 1;
			senalado = sobre ? q : senalado;
			casilla(p, 2 * qx, 2 * qy, q.getDisplay().type(), hecho(q), sobre);
			p.objeto(((Logro) q).calvoscraft$icono(), 2 * qx, 2 * qy, 32);
		}
		float desde = (v - 2 * y) / (2 * alto), hasta = (v + h - 2 * y) / (2 * alto);
		p.esquinas(u, v, w, h, 9, ARGB.srgbLerp(desde, T.cuerpo, T.cuerpo2), ARGB.srgbLerp(hasta, T.cuerpo, T.cuerpo2));
		p.sinRecortar();
		p.borde(u, v, w, h, 9, 1, ARGB.color(150, T.filo));
		return senalado;
	}

	/** La línea que va de un progreso al siguiente. @param medio la mitad de lo que mide de gruesa */
	private static void union(Pintor p, float x0, float y0, AdvancementWidget de, AdvancementWidget a, float medio, int color) {
		float x1 = x0 + 2 * (de.getX() + CX), y1 = y0 + 2 * (de.getY() + CY), x2 = x0 + 2 * (de.getX() + BAJAN), x3 = x0 + 2 * (a.getX() + CX), y2 = y0 + 2 * (a.getY() + CY);
		p.caja(x1, y1 - medio, x2 - x1 + medio, 2 * medio, 0, color);
		p.caja(x2 - medio, Math.min(y1, y2) - medio, 2 * medio, Math.abs(y2 - y1) + 2 * medio, 0, color);
		p.caja(x2 - medio, y2 - medio, x3 - x2 + medio, 2 * medio, 0, color);
	}

	/**
	 * La de un progreso normal es cuadrada; la de un objetivo, redonda; y la de un desafío, una estrella.
	 * Conseguido, como el resultado de cualquier ventana: la casilla clara, para que se vea lo que hay dentro, con el borde de oro. Sin conseguir, oscura y con el borde fino.
	 */
	private static void casilla(Pintor p, float cx, float cy, AdvancementType tipo, boolean hecho, boolean sobre) {
		int desde = ARGB.srgbLerp(hecho ? 0 : .45F, T.casilla, T.pie2), hasta = ARGB.srgbLerp(hecho ? .2F : .65F, T.casilla, T.pie2);
		int filo = sobre ? Recipiente.BLANCO : hecho ? Recipiente.ORO : ARGB.srgbLerp(.6F, T.pie2, T.contorno);
		float lado = 2 * MEDIA * (tipo == AdvancementType.CHALLENGE ? .86F : 1), radio = tipo == AdvancementType.GOAL ? lado : tipo == AdvancementType.CHALLENGE ? 4 : 8, grosor = sobre || hecho ? 3 : 1.5F;
		if (tipo == AdvancementType.CHALLENGE) {
			p.girar(cx, cy, 1, Mth.PI / 4);
			p.caja(-lado - grosor, -lado - grosor, 2 * (lado + grosor), 2 * (lado + grosor), radio + grosor, filo);
			p.soltar();
		}
		p.caja(cx - lado - grosor, cy - lado - grosor, 2 * (lado + grosor), 2 * (lado + grosor), radio + grosor, filo);
		if (tipo == AdvancementType.CHALLENGE) {
			p.girar(cx, cy, 1, Mth.PI / 4);
			p.caja(-lado, -lado, 2 * lado, 2 * lado, radio, ARGB.srgbLerp(.5F, desde, hasta));
			p.soltar();
		}
		p.caja(cx - lado, cy - lado, 2 * lado, 2 * lado, radio, desde, hasta, false);
	}

	// ---- La ficha del que se señala ----

	private static void ficha(GuiGraphicsExtractor g, AdvancementWidget q, int[] sitio) {
		Pintor p = Pintor.enPuntos(g);
		AdvancementProgress llevado = ((Logro) q).calvoscraft$llevado();
		boolean hecho = hecho(q);
		String titulo = q.getDisplay().title().getString(), tipo = switch (q.getDisplay().type()) {
			case TASK -> "Progreso";
			case GOAL -> "Objetivo";
			case CHALLENGE -> "Desafío";
		};
		String lleva = llevado == null || llevado.getProgressText() == null ? null : llevado.getProgressText().getString().replace("/", " de ");
		String estado = hecho ? "Conseguido" : lleva == null ? "Sin conseguir" : lleva;
		float borde = 14, w = Mth.clamp(Math.max(p.mide("gruesa_18", titulo), p.mide("gruesa_13", tipo) + p.mide("gruesa_13", estado) + 24) + 2 * borde, 230, 330), cabe = w - 2 * borde;
		List<String> nombre = p.partir("gruesa_18", titulo, cabe, 2), texto = p.partir("gruesa_13", q.getDisplay().description().getString(), cabe, 7);
		boolean barra = !hecho && lleva != null;
		float cabeza = 12 + 20 * nombre.size() + 20, h = cabeza + 8 + 16 * texto.size() + (barra ? 14 : 0) + 9;
		// A la derecha del progreso o, si no cabe, a su izquierda; y siempre entera en la pantalla.
		float cx = 2 * (x + columna + MARGEN + sitio[0] + q.getX() + CX), cy = 2 * (y + Recipiente.CABECERA + MARGEN + sitio[1] + q.getY() + CY), aire = 2 * MEDIA + 12;
		float u = cx + aire + w <= p.ancho - 8 ? cx + aire : Math.max(8, cx - aire - w), v = Mth.clamp(cy - 2 * MEDIA - 2, 8, Math.max(8, p.alto - h - 8));
		Recipiente.marco(p, T, T.cuerpo, T.cuerpo2, u, v, w, h);
		p.caja(u, v, w, cabeza, 14, hecho ? CONSEGUIDO : T.cabecera, hecho ? ARGB.srgbLerp(.3F, CONSEGUIDO, 0xFF000000) : T.cabecera2, true);
		p.caja(u, v + cabeza - 14, w, 14, 0, hecho ? CONSEGUIDO : T.cabecera, hecho ? ARGB.srgbLerp(.3F, CONSEGUIDO, 0xFF000000) : T.cabecera2, true);
		p.caja(u, v + cabeza - 1, w, 1.5F, 0, hecho ? Recipiente.ORO2 : T.filo);
		for (int i = 0; i < nombre.size(); i++) {
			p.texto("gruesa_18", nombre.get(i), u + borde, v + 26 + 20 * i, Recipiente.BLANCO);
		}
		float base = v + cabeza - 11;
		p.texto("gruesa_13", tipo, u + borde, base, T.acompana);
		p.texto("gruesa_13", estado, u + w - borde - p.mide("gruesa_13", estado), base, hecho ? Recipiente.ORO : T.acompana);
		for (int i = 0; i < texto.size(); i++) {
			p.texto("gruesa_13", texto.get(i), u + borde, v + cabeza + 20 + 16 * i, Recipiente.BLANCO);
		}
		if (barra) {
			float q0 = v + h - 17;
			p.caja(u + borde, q0, cabe, 6, 3, ARGB.color(200, T.pie2));
			p.caja(u + borde, q0, Math.max(6, cabe * llevado.getPercent()), 6, 3, Recipiente.ORO, Recipiente.ORO2, false);
		}
		p.fin();
	}
}
