package gg.calvos.craft.cliente;

import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.social.PlayerEntry;
import net.minecraft.client.gui.screens.social.PlayerSocialManager;
import net.minecraft.client.gui.screens.social.SocialInteractionsPlayerList;
import net.minecraft.client.gui.screens.social.SocialInteractionsScreen.Page;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;

/**
 * Las interacciones sociales de Minecraft (tecla P): de quién se ven los mensajes. Los tres botones que flotaban encima de la lista van dentro, con el buscador al lado.
 * El juego sigue llevando la lista, la búsqueda y lo que hace cada botón (SocialInteractionsScreenMixin); aquí se coloca y se dibuja.
 */
public final class Sociales {
	/** Lo que SocialInteractionsScreenMixin saca de la ventana. */
	public interface Ventana {
		Page calvoscraft$pagina();

		void calvoscraft$ver(Page cual);
	}

	/** Como el buzón: también trata de los mensajes de los demás. */
	private static final Tinte T = Tinte.CARTON;
	/** Lo que mide como mucho, el aire que deja alrededor y el que hay dentro. */
	private static final int ANCHO = 300, ALTO = 300, BORDE = 8, MARGEN = 7;
	/** Las fichas para elegir a quién se ve, con el buscador a su altura, y el sitio de la lupa. */
	private static final int FICHA = 56, RENGLON = 18, ENTRE = 3, LUPA = 14;
	/** A qué altura empieza la lista, lo que mide su barra y lo que se guarda debajo para el botón de la cuenta. */
	private static final int LISTA = Recipiente.CABECERA + MARGEN + RENGLON + 2, BARRA = 6, CUENTA = 23;
	/** Lo que miden los botones de cada jugador con su nombre, y lo que los separa: que nadie denuncie queriendo ocultar. Si la ventana es estrecha, denunciar es solo la bandera. */
	private static final int OCULTAR = 58, DENUNCIAR = 66, BANDERA = 20, APARTE = 10;
	private static final String BUSCA = "Buscar jugador…";
	/** El aire que el juego deja encima de la primera fila y debajo de la última. */
	private static final int AIRE = 4;
	private static Screen puesta;
	private static Recipiente.Cerrar cerrar;
	private static EditBox busca;
	private static int x, y, ancho, alto, fin;

	private Sociales() {
	}

	/** Si la ventana es la de Minecraft, y no la de un paquete de recursos que haya puesto el jugador. */
	public static boolean deSerie() {
		return Contenedores.delJuego("sprites/social_interactions/background");
	}

	/** En lugar del «Hecho» de Minecraft. */
	public static void cerrar(Screen s) {
		cerrar = new Recipiente.Cerrar(s);
		Screens.getWidgets(s).add(cerrar);
	}

	private static int denunciar() {
		return ancho < ANCHO ? BANDERA : DENUNCIAR;
	}

	/** Coloca lo que ha creado el juego. @param suyos sus tres botones, que aquí son las fichas. @return si la ventana es la nuestra */
	public static boolean colocar(Screen s, EditBox caja, AbstractWidget cuenta, AbstractWidget[] suyos, Ficha[] fichas) {
		puesta = deSerie() ? s : null;
		for (int i = 0; i < fichas.length; i++) {
			suyos[i].visible = puesta == null;
			fichas[i].visible = puesta != null;
		}
		if (puesta == null) {
			return false;
		}
		ancho = Math.min(s.width - 2 * BORDE, ANCHO);
		alto = Math.min(s.height - 2 * BORDE, ALTO);
		x = (s.width - ancho) / 2;
		y = (s.height - alto) / 2;
		cerrar.colocar(x + ancho, y);
		int arriba = y + Recipiente.CABECERA + MARGEN, desde = x + MARGEN;
		for (Ficha f : fichas) {
			f.setPosition(desde, arriba);
			desde += FICHA + ENTRE;
		}
		busca = caja;
		CajaDelChat.letra(busca);
		busca.setRectangle(x + ancho - MARGEN - desde - ENTRE - LUPA, RENGLON, desde + ENTRE + LUPA, arriba);
		busca.setHint(Component.literal(BUSCA).withColor(T.rotulo & 0xFFFFFF));
		cuenta.setRectangle(Math.min(200, ancho - 2 * MARGEN), 20, s.width / 2 - Math.min(200, ancho - 2 * MARGEN) / 2, y + alto - MARGEN - 20);
		return true;
	}

	public static boolean lleva(Screen s) {
		return puesta == s && s != null;
	}

	public static boolean hay() {
		return puesta != null;
	}

	static void quitar(Screen s) {
		if (puesta == s) {
			puesta = null;
		}
	}

	// ---- La lista: dónde va y lo que mide cada fila ----

	/** Deja sitio debajo si está el botón de la cuenta. */
	public static void ajustar(SocialInteractionsPlayerList l, Page p) {
		fin = y + alto - MARGEN - (p == Page.BLOCKED ? CUENTA : 0);
		l.updateSizeAndPosition(ancho - 2 * MARGEN, fin + AIRE - y - LISTA, x + MARGEN, y + LISTA);
	}

	/** Lo que se ve de la lista: desde donde empieza la primera fila hasta el margen de abajo. */
	private static void recortar(Pintor p) {
		p.recortar(2 * (x + MARGEN), 2 * (y + LISTA + AIRE), 2 * (ancho - 2 * MARGEN), 2 * (fin - y - LISTA - AIRE));
	}

	public static int fila(int lista, boolean corre) {
		return corre ? lista - BARRA - 4 : lista;
	}

	/** La barra empieza y acaba donde las filas. @param parte por dónde va, de 0 a 1. @param mide lo que ocupa el mando, de 0 a 1 */
	public static void barra(GuiGraphicsExtractor g, int derecha, float parte, float mide) {
		int arriba = y + LISTA + AIRE, alta = fin - arriba;
		Pintor p = Pintor.enPuntos(g);
		p.caja(2 * (derecha - BARRA) + 2.5F, 2 * arriba, 7, 2 * alta, 3.5F, 0x38000000);
		p.fin();
		Recipiente.mando(g, T, derecha - BARRA, arriba + parte * (1 - mide) * alta, BARRA, mide * alta, true);
	}

	public static int sitioDeLaBarra(int derecha) {
		return derecha - BARRA;
	}

	// ---- El marco ----

	public static void fondo(GuiGraphicsExtractor g) {
		Pintor p = Pintor.enPuntos(g);
		float a = 2 * x, b = 2 * y, w = 2 * ancho, h = 2 * alto, cabecera = 2 * Recipiente.CABECERA, izquierda = a + 2 * MARGEN, letras = izquierda + 53, hasta = a + w - Recipiente.SIN_CERRAR;
		String nombre = "Interacciones sociales", frase = "Elige de quién ves los mensajes";
		Recipiente.marco(p, T, T.cuerpo, T.cuerpo2, a, b, w, h);
		Recipiente.cabecera(p, T, a, b, w, cabecera, Recipiente.fin(p, nombre, frase, letras, hasta));
		p.imagenDe("escena/brillo", izquierda + 22 - 44, b + cabecera / 2 - 44, 88, ARGB.color(70, T.barra));
		p.figura("mapa_mensaje", izquierda, b + (cabecera - 44) / 2, 44);
		Recipiente.rotulos(p, T, nombre, frase, letras, b, cabecera, hasta);
		p.fin();
	}

	/** Cuando no hay a quién enseñar: qué significa y qué se puede hacer. */
	public static void nada(GuiGraphicsExtractor g, Page cual, boolean buscando) {
		String que = buscando ? "No hay ningún jugador con ese nombre" : cual == Page.HIDDEN ? "No has ocultado a nadie" : "No has bloqueado a nadie";
		String como = buscando ? cual == Page.ALL ? "Comprueba cómo se escribe" : "Comprueba cómo se escribe o búscalo en «Todos»" : cual == Page.HIDDEN ? "Pulsa «Ocultar» junto a un jugador para dejar de ver sus mensajes" : "Los bloqueos se administran en tu cuenta de Microsoft";
		Pintor p = Pintor.enPuntos(g);
		float medio = 2 * (y + LISTA) + (alto - LISTA - MARGEN - (cual == Page.BLOCKED ? CUENTA : 0));
		p.centrado("gruesa_18", que, 2 * x + ancho, medio, 2 * ancho - 40, Recipiente.BLANCO);
		p.centrado("gruesa_13", como, 2 * x + ancho, medio + 20, 2 * ancho - 40, T.rotulo);
		p.fin();
	}

	/** Lo que el juego dibuja con sus piezas. @return si ya se ha dibujado la nuestra */
	public static boolean pieza(GuiGraphicsExtractor g, Identifier cual, int x, int y, int w, int h) {
		if (puesta == null || !cual.getNamespace().equals("minecraft")) {
			return false;
		}
		String q = cual.getPath();
		if (q.equals("social_interactions/background") || q.equals("icon/search")) {
			return true;
		}
		if (!q.startsWith("widget/text_field") && !q.startsWith("social_interactions/")) {
			return false;
		}
		boolean sobre = q.endsWith("_highlighted"), no = q.endsWith("_disabled");
		Pintor p = Pintor.enPuntos(g);
		if (q.startsWith("widget/")) {
			Recipiente.buscador(p, T, 2 * (x - LUPA), 2 * y, 2 * (w + LUPA), 2 * h, sobre, false);
			if (sobre && busca.getValue().isEmpty()) {
				// Al abrir la ventana ya se puede escribir, y el juego solo lo dice cuando no se puede.
				p.texto("gruesa_13", BUSCA, 2 * x + 22, 2 * y + h + 4.5F, ARGB.color(190, T.rotulo));
			}
		} else {
			recortar(p);
			float a = 2 * x, b = 2 * y, c = 2 * w, d = 2 * h;
			String dibujo = q.contains("/report") ? "bandera" : q.contains("/unmute") ? "bocadillo" : "callado", nombre = q.contains("/report") ? w > BANDERA ? "Denunciar" : null : q.contains("/unmute") ? "Mostrar" : "Ocultar";
			if (no) {
				p.caja(a, b, c, d, 8, ARGB.color(70, T.pie2));
				p.borde(a, b, c, d, 8, 1, ARGB.color(70, T.contorno));
			} else if (q.contains("/report")) {
				p.caja(a, b, c, d, 8, ARGB.color(sobre ? 150 : 60, T.pie2));
				p.borde(a, b, c, d, 8, 1, ARGB.color(sobre ? 230 : 130, T.contorno));
			} else {
				VentanaPropia.macizo(p, a, b, c, d, T.boton, T.boton2, T.filo, sobre ? 1 : 0, 0);
			}
			int letra = no ? ARGB.color(120, T.rotulo) : Recipiente.BLANCO;
			float todo = 24 + (nombre == null ? 0 : 6 + p.mide("gruesa_13", nombre)), desde = a + (c - todo) / 2;
			p.imagenDe("recipiente/" + dibujo, desde, b + d / 2 - 13, 24, letra);
			if (nombre != null) {
				p.texto("gruesa_13", nombre, desde + 30, b + d / 2 + 3.5F, letra);
			}
			p.sinRecortar();
		}
		p.fin();
		return true;
	}

	// ---- Cada jugador ----

	/** @param ocultar y los otros dos botones, null en la fila de uno mismo */
	public static void fila(GuiGraphicsExtractor g, PlayerEntry q, AbstractWidget ocultar, AbstractWidget mostrar, AbstractWidget denunciar, boolean fuera, int raton, int altura, float a) {
		Minecraft mc = Minecraft.getInstance();
		PlayerSocialManager trato = mc.getPlayerSocialManager();
		boolean bloqueado = trato.isBlocked(q.getPlayerId()), callado = trato.isHidden(q.getPlayerId()), sobre = q.isMouseOver(raton, altura);
		int arriba = q.getContentY(), alta = q.getContentHeight(), fin = q.getX() + q.getWidth() - (alta - 20) / 2;
		Pintor p = Pintor.enPuntos(g);
		recortar(p);
		float u = 2 * q.getX(), v = 2 * arriba, w = 2 * q.getWidth(), h = 2 * alta;
		int fondo = fuera ? ARGB.srgbLerp(.7F, T.fila, T.pie2) : sobre ? ARGB.srgbLerp(.5F, T.fila, T.cuerpo) : T.fila;
		p.caja(u, v, w, h, 9, fondo);
		p.borde(u, v, w, h, 9, 1, ARGB.color(sobre ? 200 : 80, T.contorno));
		p.cara(q.getSkinGetter().get().body().texturePath(), true, u + 8, v + (h - 48) / 2, 48, 6, fondo);
		if (fuera) {
			p.caja(u + 8, v + (h - 48) / 2, 48, 48, 6, ARGB.color(140, T.pie2));
		}
		String estado = ocultar == null ? "Tú" : bloqueado ? "Bloqueado en tu cuenta de Microsoft" : callado ? "No ves sus mensajes" : fuera ? null : "Ves sus mensajes";
		estado = !fuera ? estado : estado == null ? "Desconectado" : "Desconectado · " + estado;
		float letras = u + 70, cabe = (ocultar == null ? u + w - 16 : 2 * (fin - denunciar() - APARTE - OCULTAR) - 10) - letras;
		p.texto("gruesa_18", p.recortar("gruesa_18", q.getPlayerName(), cabe), letras, v + h / 2 - 2, fuera ? T.rotulo : Recipiente.BLANCO);
		p.texto("gruesa_13", p.recortar("gruesa_13", estado, cabe), letras, v + h / 2 + 17, fuera ? T.rotulo : T.acompana);
		p.sinRecortar();
		p.fin();
		if (ocultar != null && mostrar != null && denunciar != null) {
			for (AbstractWidget b : new AbstractWidget[]{ocultar, mostrar}) {
				b.setRectangle(OCULTAR, 20, fin - denunciar() - APARTE - OCULTAR, arriba + (alta - 20) / 2);
				b.extractRenderState(g, raton, altura, a);
			}
			denunciar.setRectangle(denunciar(), 20, fin - denunciar(), arriba + (alta - 20) / 2);
			denunciar.extractRenderState(g, raton, altura, a);
		}
	}

	/** A quién se ve: a todos, a los que se han ocultado o a los bloqueados. */
	public static final class Ficha extends AbstractButton {
		private final Ventana de;
		private final Page cual;

		public Ficha(Ventana de, Page cual) {
			super(0, 0, FICHA, RENGLON, Component.literal(cual == Page.ALL ? "Todos" : cual == Page.HIDDEN ? "Ocultos" : "Bloqueados"));
			this.de = de;
			this.cual = cual;
		}

		@Override
		protected void extractContents(GuiGraphicsExtractor g, int raton, int altura, float a) {
			Pintor p = Pintor.enPuntos(g);
			boolean es = this.de.calvoscraft$pagina() == this.cual;
			float u = 2 * this.getX(), v = 2 * this.getY(), w = 2 * this.getWidth(), h = 2 * this.getHeight();
			Recipiente.pestana(p, T, es ? ARGB.srgbLerp(.35F, T.fila, T.boton) : T.fila, u, v, w, h, es, this.isHoveredOrFocused());
			p.centrado("gruesa_13", this.getMessage().getString(), u + w / 2, v + h / 2 + 4, w - 10, es || this.isHoveredOrFocused() ? Recipiente.BLANCO : T.rotulo);
			p.fin();
		}

		@Override
		public void onPress(InputWithModifiers i) {
			this.de.calvoscraft$ver(this.cual);
		}

		@Override
		protected void updateWidgetNarration(NarrationElementOutput o) {
			this.defaultButtonNarrationText(o);
		}
	}
}
