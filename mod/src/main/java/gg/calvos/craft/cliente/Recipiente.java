package gg.calvos.craft.cliente;

import gg.calvos.craft.mixin.AbstractContainerScreenAccessor;
import gg.calvos.craft.mixin.SlotAccessor;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ImageButton;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

/**
 * El marco de las ventanas con objetos: el inventario, los cofres, las mesas, los hornos y las de los mods del servidor.
 * Todas llevan lo mismo que los demás menús: una cabecera con su figura, su nombre y una frase que dice cómo va o qué falta; los mismos márgenes; y «Tu inventario» siempre a la misma altura de la pantalla.
 * Lo que cambia de una a otra está en {@link Estacion}. Las casillas son las del juego: aquí se dibuja lo que hay debajo y algunas se mueven en la pantalla. Al servidor le da igual dónde se ven.
 *
 * Las medidas van en puntos de la interfaz del juego y cuentan desde donde empieza el dibujo de Minecraft (leftPos, topPos).
 */
public final class Recipiente {
	/** Lo que sobresale a cada lado del dibujo de Minecraft, lo que mide la cabecera y el aire que la separa de lo de dentro y a la última fila del borde de abajo. */
	static final int LADO = 4, CABECERA = 26, AIRE = 6, FONDO = 11;
	/** Cuánto baja lo del jugador, para que quepa «Tu inventario», y a qué distancia del centro de la pantalla queda su primera fila. */
	private static final int BAJA = 8, CENTRO = 11;
	/** Los márgenes de dentro: donde empiezan y acaban las nueve columnas. */
	static final float IZQUIERDA = 7.5F, DERECHA = 168.5F;
	static final int BLANCO = VentanaPropia.BLANCO, ORO = 0xFFFFD262, ORO2 = 0xFFF2AE38;
	private static final Map<Slot, int[]> ORIGEN = new WeakHashMap<>();
	private static Recipiente puesto;

	final AbstractContainerScreen<?> pantalla;
	final Estacion estacion;
	final Tinte tinte;
	/** Dónde empieza y acaba el marco, y dónde, la primera fila del inventario del jugador. */
	private int arriba, abajo, mio;
	private boolean compacta;
	private final List<Slot> suyos = new ArrayList<>(), propios = new ArrayList<>();
	/** Solo mientras se dibuja. */
	Pintor p;
	float x0, y0;

	private Recipiente(AbstractContainerScreen<?> pantalla, Estacion estacion) {
		this.pantalla = pantalla;
		this.estacion = estacion;
		this.tinte = estacion.tinte(pantalla);
		for (Slot s : pantalla.getMenu().slots) {
			(s.container instanceof Inventory && s.getContainerSlot() < 36 ? this.propios : this.suyos).add(s);
		}
	}

	// ---- Cuándo ----

	/** Al abrirse, antes de que la ventana ponga sus botones. @return a qué altura empieza el dibujo de Minecraft, o null si no es una de estas */
	public static Integer colocar(AbstractContainerScreen<?> s) {
		Estacion e = Estacion.de(s);
		puesto = e == null || !Contenedores.deSerie(e.dibujo) ? null : puesto != null && puesto.pantalla == s ? puesto : new Recipiente(s, e);
		return puesto == null ? null : puesto.medir();
	}

	static void quitar(Screen s) {
		if (puesto != null && puesto.pantalla == s) {
			puesto = null;
		}
	}

	public static boolean lleva(Screen s) {
		return puesto != null && puesto.pantalla == s;
	}

	/** Mueve una casilla respecto a donde la pone el juego. */
	static void mover(Slot s, int x, int y) {
		SlotAccessor a = (SlotAccessor) s;
		a.calvoscraft$x(x);
		a.calvoscraft$y(y);
	}

	private static int[] origen(Slot s) {
		return ORIGEN.computeIfAbsent(s, q -> new int[]{q.x, q.y});
	}

	private int medir() {
		int alto = this.pantalla.height;
		int primera = Integer.MAX_VALUE, ultima = 0;
		for (Slot s : this.propios) {
			primera = Math.min(primera, origen(s)[1]);
			ultima = Math.max(ultima, origen(s)[1]);
		}
		this.estacion.ordenar(this);
		int contenido = this.estacion.contenido, baja = this.estacion.baja;
		int cabecera = CABECERA + AIRE, pie = FONDO;
		this.compacta = ultima + baja + 17 + pie + cabecera - contenido > alto - 6;
		if (this.compacta) {
			cabecera = 21;
			baja = 0;
			pie = 5;
		}
		for (Slot s : this.propios) {
			mover(s, origen(s)[0], origen(s)[1] + baja);
		}
		this.mio = primera - 1 + baja;
		this.arriba = contenido - cabecera;
		if (this.estacion.boton() >= 0) {
			this.llevar(this.estacion.boton(), this.ancho() - 7 - ANCHO_RECETAS / 2 - 8, this.arriba + Math.round((this.cabecera() - 16) / 2F));
		}
		this.abajo = ultima + baja + 17 + pie;
		int y = alto / 2 + CENTRO - this.mio, minimo = 3 - this.arriba, maximo = alto - 3 - this.abajo;
		return minimo > maximo ? (alto - this.arriba - this.abajo) / 2 : Math.clamp(y, minimo, maximo);
	}

	// ---- Lo que hace el juego y aquí no se ve ----

	/** El fondo que trae la ventana: ya está el nuestro. */
	public static boolean tapa(Identifier cual) {
		return puesto != null && cual.getPath().equals("textures/gui/container/" + puesto.estacion.dibujo + ".png") && cual.getNamespace().equals("minecraft");
	}

	/** Los rótulos del juego: el título va en la cabecera y el del inventario, sobre sus casillas. */
	public static boolean calla(Component texto) {
		return puesto != null && (texto == puesto.pantalla.getTitle() || puesto.estacion.calla(puesto, texto));
	}

	/** Un objeto que aquí hace de botón o de indicador y ya está dibujado a nuestra manera. */
	public static boolean oculta(AbstractContainerScreen<?> s, Slot cual) {
		return lleva(s) && puesto.estacion.oculta(puesto, cual);
	}

	/** Las piezas sueltas. @return si ya se ha dibujado la nuestra */
	public static boolean pieza(GuiGraphicsExtractor g, Identifier cual, int x, int y, int w, int h) {
		if (puesto == null || !cual.getNamespace().equals("minecraft")) {
			return false;
		}
		String q = cual.getPath();
		if (q.startsWith("container/slot_highlight_")) {
			puesto.senalar(g, x + 4, y + 4, q.endsWith("front"));
			return true;
		}
		if (q.equals("recipe_book/button") || q.equals("recipe_book/button_highlighted")) {
			puesto.botonRecetas(g, x, y, w, h, q.endsWith("highlighted"));
			return true;
		}
		return puesto.estacion.calla(q);
	}

	/** Si ese punto está en el marco: pulsar ahí no tira al suelo lo que se lleva cogido. */
	public static boolean dentro(AbstractContainerScreen<?> s, double x, double y) {
		if (!lleva(s)) {
			return false;
		}
		double a = x - izquierda(s), b = y - arriba(s);
		return a >= -LADO - 1 && a < puesto.ancho() + LADO + 1 && b >= puesto.arriba - 1 && b < puesto.abajo + 1;
	}

	private static int izquierda(AbstractContainerScreen<?> s) {
		return ((AbstractContainerScreenAccessor) s).calvoscraft$izquierda();
	}

	private static int arriba(AbstractContainerScreen<?> s) {
		return ((AbstractContainerScreenAccessor) s).calvoscraft$arriba();
	}

	int ancho() {
		return ((AbstractContainerScreenAccessor) this.pantalla).calvoscraft$ancho();
	}

	/** El marco entero, en la pantalla: izquierda, arriba, ancho y alto. Null si esa ventana no lo lleva. */
	public static int[] marco(Screen s) {
		return !lleva(s) ? null : new int[]{izquierda(puesto.pantalla) - LADO - 1, arriba(puesto.pantalla) + puesto.arriba - 1, puesto.ancho() + 2 * LADO + 2, puesto.abajo - puesto.arriba + 2};
	}

	/** Lo que ocupa en la pantalla, con la mochila abierta a su lado: ahí no puede ponerse la lista de objetos. */
	public static int[] zona(Screen s) {
		int[] m = marco(s), q = PanelMochila.zona(s);
		if (m == null || q == null) {
			return m == null ? q : m;
		}
		int x = Math.min(m[0], q[0]), y = Math.min(m[1], q[1]);
		return new int[]{x, y, Math.max(m[0] + m[2], q[0] + q[2]) - x, Math.max(m[1] + m[3], q[1] + q[3]) - y};
	}

	// ---- El dibujo ----

	public static void pintar(GuiGraphicsExtractor g, Screen s) {
		if (lleva(s)) {
			puesto.pintar(g);
		}
	}

	private void pintar(GuiGraphicsExtractor g) {
		this.p = Pintor.enPuntos(g);
		this.x0 = izquierda(this.pantalla);
		this.y0 = arriba(this.pantalla);
		int w = this.ancho() + 2 * LADO, h = this.abajo - this.arriba;
		float x = -LADO, y = this.arriba;
		Tinte t = this.tinte;
		float corte = this.corte(), cabecera = this.cabecera();
		// El marco, con su sombra. Debajo queda la parte de «Tu inventario» y, encima, la de la ventana.
		marco(this.p, t, t.pie, t.pie2, this.u(x, true), this.u(y, false), 2 * w, 2 * h);
		float bajo = y + cabecera;
		if (corte > bajo) {
			this.p.caja(this.u(x, true), this.u(bajo, false), 2 * w, 2 * (corte - bajo), 0, t.cuerpo, t.cuerpo2, false);
			this.caja(x, corte, w, .5F, 0, ARGB.color(150, t.filo));
			this.p.caja(this.u(x, true), this.u(corte + .5F, false), 2 * w, 8, 0, 0x30000000, 0, false);
		}
		this.cabecera(x, y, w, cabecera);
		if (corte > bajo && !this.compacta && this.estacion.rotulada()) {
			this.texto("gruesa_13", "Tu inventario", IZQUIERDA + .5F, this.mio - 4.5F, t.suave);
		}
		this.estacion.pintar(this);
		for (Slot s : this.suyos) {
			if (s.isActive() && !this.estacion.propia(this, s)) {
				this.casilla(s.x - 1, s.y - 1);
			}
		}
		for (Slot s : this.propios) {
			this.casilla(s.x - 1, s.y - 1, t.casilla, ARGB.color(96, t.contorno));
		}
		this.p.fin();
		this.p = null;
	}

	/** El marco con su sombra, y el fondo de lo de dentro. Las medidas, en unidades del pintor: medios puntos. */
	static void marco(Pintor p, Tinte t, int fondo, int fondo2, float x, float y, float w, float h) {
		marco(p, t.filo, ARGB.srgbLerp(.45F, t.filo, t.pie2), fondo, fondo2, x, y, w, h);
	}

	static void marco(Pintor p, int filo, int filo2, int fondo, int fondo2, float x, float y, float w, float h) {
		p.caja(x - 3, y + 4, w + 6, h + 4, 18, 0x66000000);
		p.caja(x - 2, y - 2, w + 4, h + 4, 16, filo, filo2, false);
		p.caja(x, y, w, h, 14, fondo, fondo2, false);
	}

	/** La cabecera, con el paisaje de su color, sin figura ni letras. */
	static void cabecera(Pintor p, Tinte t, float x, float y, float w, float h) {
		p.caja(x, y, w, h, 14, t.cabecera, t.cabecera2, true);
		p.caja(x, y + h - 14, w, 14, 0, t.cabecera, t.cabecera2, true);
		if (t.escena != null) {
			p.recortar(x, y, w, h);
			p.alfa = .55F;
			p.imagenDe("escena/" + t.escena + "_c", x + w - 420 + 60, y + h - 52, 420, 52, 0xFFFFFFFF);
			p.alfa = 1;
			p.sinRecortar();
		}
		p.caja(x + 14, y + 1, w - 28, 1, 0, 0x40FFFFFF);
		p.caja(x, y + h, w, 10, 0, 0x46000000, 0, false);
		p.caja(x, y + h - 1, w, 1.5F, 0, t.filo);
	}

	/** El nombre y, debajo, su frase. @param hasta dónde acaba el sitio */
	static void rotulos(Pintor p, Tinte t, String nombre, String frase, float x, float y, float h, float hasta) {
		String letra = p.mide("gruesa_21", nombre) <= hasta - x ? "gruesa_21" : "gruesa_18";
		p.texto(letra, p.recortar(letra, nombre, hasta - x), x, frase == null ? y + h / 2 + 7 : y + 25, BLANCO);
		if (frase != null) {
			p.texto("gruesa_13", p.recortar("gruesa_13", frase, hasta - x), x, y + 41, t.acompana);
		}
	}

	private float cabecera() {
		return this.compacta ? 18 : CABECERA;
	}

	/** Donde empieza la parte del jugador. */
	private float corte() {
		return this.estacion.corte(this, this.compacta ? this.mio - 2 : this.mio - 14);
	}

	int mio() {
		return this.mio;
	}

	private void cabecera(float x, float y, float w, float h) {
		Tinte t = this.tinte;
		float a = this.u(x, true), b = this.u(y, false), c = 2 * w, d = 2 * h;
		cabecera(this.p, t, a, b, c, d);
		int lado = this.compacta ? 32 : 44;
		this.p.imagenDe("escena/brillo", a + 20 + lado / 2F - lado, b + d / 2 - lado, lado * 2, ARGB.color(70, t.barra));
		String figura = this.estacion.figura(this);
		if (figura == null) {
			this.p.caja(a + 22, b + (d - lado) / 2 + 4, lado - 4, lado - 4, 9, 0x50000000);
			this.p.cara(juego().player.getSkin().body().texturePath(), true, a + 24, b + (d - lado) / 2 + 4, lado - 8, 7, ARGB.srgbLerp(.12F, t.cabecera, t.cabecera2));
		} else {
			this.p.imagenDe("recipiente/figura/" + figura, a + 20, b + (d - lado) / 2, lado, 0xFFFFFFFF);
		}
		if (this.estacion.boton() >= 0 && this.hueco(this.estacion.boton()).hasItem()) {
			Slot s = this.hueco(this.estacion.boton());
			boton(this.p, this.estacion.signo(), this.u(s.x + 8 - ANCHO_RECETAS / 2, true), this.u(s.y + 8 - ALTO_RECETAS / 2, false), 2 * ANCHO_RECETAS, 2 * ALTO_RECETAS, t, this.senalado() == s);
		}
		rotulos(this.p, t, this.estacion.titulo(this), this.compacta ? null : this.estacion.frase(this), a + 29 + lado, b, d, a + c - 24 - (this.recetas() == null && this.estacion.boton() < 0 ? 0 : 2 * ANCHO_RECETAS + 8));
	}

	// ---- El botón de las recetas, arriba a la derecha ----

	static final int ANCHO_RECETAS = 20, ALTO_RECETAS = 16;

	private ImageButton recetas() {
		for (GuiEventListener l : this.pantalla.children()) {
			if (l instanceof ImageButton b) {
				float y = this.arriba + (this.cabecera() - ALTO_RECETAS) / 2F;
				b.setRectangle(ANCHO_RECETAS, ALTO_RECETAS, izquierda(this.pantalla) + this.ancho() - 7 - ANCHO_RECETAS, arriba(this.pantalla) + Math.round(y));
				return b;
			}
		}
		return null;
	}

	private void botonRecetas(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean encima) {
		Pintor q = Pintor.enPuntos(g);
		boton(q, "libro", 2 * x, 2 * y, 2 * w, 2 * h, this.tinte, encima);
		q.fin();
	}

	static void boton(Pintor q, String signo, float x, float y, float w, float h, Tinte t, boolean encima) {
		VentanaPropia.macizo(q, x, y, w, h, t.boton, t.boton2, t.filo, encima ? 1 : 0, 0);
		q.imagenDe("recipiente/" + signo, x + w / 2 - 12, y + h / 2 - (signo.equals("libro") ? 13.5F : 12), 24, signo.equals("flecha") ? 16 : 24, BLANCO);
	}

	/** La casilla que está bajo el ratón, o null. */
	private Slot senalado() {
		return ((AbstractContainerScreenAccessor) this.pantalla).calvoscraft$senalado();
	}

	// ---- Las formas, en puntos de la interfaz y desde donde empieza la ventana ----

	float u(float v, boolean horizontal) {
		return 2 * (v + (horizontal ? this.x0 : this.y0));
	}

	void caja(float x, float y, float w, float h, float radio, int color) {
		this.p.caja(this.u(x, true), this.u(y, false), 2 * w, 2 * h, 2 * radio, color);
	}

	void caja(float x, float y, float w, float h, float radio, int desde, int hasta, boolean derecha) {
		this.p.caja(this.u(x, true), this.u(y, false), 2 * w, 2 * h, 2 * radio, desde, hasta, derecha);
	}

	void borde(float x, float y, float w, float h, float radio, float grosor, int color) {
		this.p.borde(this.u(x, true), this.u(y, false), 2 * w, 2 * h, 2 * radio, 2 * grosor, color);
	}

	/** Un dibujo de textures/gui/recipiente. */
	void dibujo(String cual, float x, float y, float w, float h, int color) {
		this.p.imagenDe("recipiente/" + cual, this.u(x, true), this.u(y, false), Math.round(2 * w), Math.round(2 * h), color);
	}

	float texto(String letra, String t, float x, float base, int color) {
		return this.p.texto(letra, t, this.u(x, true), this.u(base, false), color) / 2F;
	}

	void centrado(String letra, String t, float x, float base, float cabe, int color) {
		this.p.centrado(letra, t, this.u(x, true), this.u(base, false), 2 * cabe, color);
	}

	void aLaDerecha(String letra, String t, float x, float base, int color) {
		this.p.texto(letra, t, this.u(x, true) - this.p.mide(letra, t), this.u(base, false), color);
	}

	/** Una casilla de 18 × 18, con su filo. */
	void casilla(float x, float y) {
		this.casilla(x, y, this.tinte.casilla, ARGB.color(96, this.tinte.contorno));
	}

	void casilla(float x, float y, int fondo, int filo) {
		casilla(this.p, this.u(x, true), this.u(y, false), fondo, filo);
	}

	/** Con las medidas en unidades del pintor. */
	static void casilla(Pintor p, float x, float y, int fondo, int filo) {
		int s = Math.clamp(Math.round(2 * p.escala()), 2, 8);
		p.imagenDe("recipiente/casilla_" + s, x, y, 36, fondo);
		p.imagenDe("recipiente/filo_" + s, x, y, 36, filo);
	}

	/** Lo que hay que recoger: más grande y con el borde de oro. @param lado lo que mide, con (x, y) en el centro */
	void resultado(float x, float y, float lado, boolean listo) {
		resultado(this.p, this.tinte, this.u(x, true), this.u(y, false), 2 * lado, listo);
	}

	static void resultado(Pintor p, Tinte t, float cx, float cy, float lado, boolean listo) {
		float x = cx - lado / 2, y = cy - lado / 2;
		p.caja(x, y + 2, lado, lado, 8, 0x50000000);
		p.caja(x, y, lado, lado, 8, listo ? ORO : ARGB.srgbLerp(.45F, ORO, t.cuerpo2), listo ? ORO2 : ARGB.srgbLerp(.5F, ORO2, t.cuerpo2), false);
		p.caja(x + 2.5F, y + 2.5F, lado - 5, lado - 5, 6, ARGB.srgbLerp(.22F, t.casilla, 0xFF000000), t.casilla, false);
		if (listo) {
			p.imagenDe("escena/brillo", x, y, Math.round(lado), ARGB.color(90, ORO));
		}
	}

	/** La flecha de todas las ventanas. @param parte cuánto está hecho, de 0 a 1: se llena de dorado */
	void flecha(float x, float y, float w, float h, float parte) {
		this.dibujo("flecha", x, y + .75F, w, h, 0x50000000);
		this.dibujo("flecha", x, y, w, h, ARGB.color(225, this.tinte.contorno));
		if (parte > 0) {
			this.p.recortar(this.u(x, true), this.u(y, false), 2 * w * Math.min(1, parte), 2 * h);
			this.dibujo("flecha", x, y, w, h, ORO);
			this.p.sinRecortar();
		}
	}

	/** Lo que queda de fuego, de 0 a 1. */
	void llama(float x, float y, float lado, float queda) {
		this.dibujo("llama_hueco", x, y, lado, lado, ARGB.color(215, this.tinte.contorno));
		if (queda > 0) {
			float alto = lado * Math.clamp(queda, .12F, 1);
			this.p.recortar(this.u(x, true), this.u(y + lado - alto, false), 2 * lado, 2 * alto);
			this.dibujo("llama", x, y, lado, lado, 0xFFFFFFFF);
			this.p.sinRecortar();
		}
	}

	/** Una ventana hundida: la del personaje, las listas, el mapa. */
	void hueco(float x, float y, float w, float h, float radio) {
		this.caja(x, y, w, h, radio, ARGB.srgbLerp(.35F, this.tinte.pie2, 0xFF000000), ARGB.srgbLerp(.15F, this.tinte.pie2, 0xFF000000), false);
		this.borde(x, y, w, h, radio, .5F, ARGB.color(110, this.tinte.contorno));
	}

	void signo(float cx, float cy, float lado, int color) {
		this.dibujo("mas", cx - lado / 2, cy - lado / 2 + .6F, lado, lado, 0x50000000);
		this.dibujo("mas", cx - lado / 2, cy - lado / 2, lado, lado, color);
	}

	/** El recuadro de la casilla que está bajo el ratón. */
	private void senalar(GuiGraphicsExtractor g, int x, int y, boolean delante) {
		float lado = 17, a = x - .5F, b = y - .5F;
		for (Slot s : this.suyos) {
			if (s.x == x && s.y == y) {
				if (this.estacion.oculta(this, s)) {
					return;
				}
				float suyo = this.estacion.lado(this, s);
				if (suyo > 0) {
					lado = suyo;
					a = x + 8 - suyo / 2;
					b = y + 8 - suyo / 2;
				}
			}
		}
		Pintor q = Pintor.enPuntos(g);
		if (delante) {
			q.borde(2 * a, 2 * b, 2 * lado, 2 * lado, lado > 18 ? 8 : 6.4F, 2, 0xFFFFFFFF);
		} else {
			q.caja(2 * a, 2 * b, 2 * lado, 2 * lado, lado > 18 ? 8 : 6.4F, 0x59FFFFFF);
		}
		q.fin();
	}

	// ---- Lo que necesitan las estaciones ----

	Slot hueco(int cual) {
		return this.pantalla.getMenu().getSlot(cual);
	}

	List<Slot> suyos() {
		return this.suyos;
	}

	/** Saca de la vista las casillas de un cofre que esa ventana no usa. */
	void apartar(Predicate<Slot> cuales) {
		for (Slot s : this.suyos) {
			if (cuales.test(s)) {
				this.llevar(s.index, -3000, -3000);
			}
		}
	}

	/** Lleva una casilla a otro sitio de la ventana. */
	void llevar(int cual, int x, int y) {
		Slot s = this.hueco(cual);
		origen(s);
		mover(s, x, y);
	}

	static Minecraft juego() {
		return Minecraft.getInstance();
	}
}
