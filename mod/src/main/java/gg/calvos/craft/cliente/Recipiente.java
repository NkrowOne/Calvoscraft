package gg.calvos.craft.cliente;

import gg.calvos.craft.mixin.AbstractContainerScreenAccessor;
import gg.calvos.craft.mixin.SlotAccessor;
import gg.calvos.craft.red.VestidorPayload.Pieza;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.ImageButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Util;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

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
	/** Los márgenes de dentro: donde empiezan y acaban las nueve columnas. */
	static final float IZQUIERDA = 7.5F, DERECHA = 168.5F;
	static final int BLANCO = VentanaPropia.BLANCO, ORO = 0xFFFFD262, ORO2 = 0xFFF2AE38, FALTA = 0xFFFFA99C, FALTA_LETRA = 0xFFFFCEC6, BIEN = 0xFF9BF0B4;
	/** Lo que se ve el filo de las casillas: más en la parte de arriba, que es más clara, para que se distingan igual en las dos. */
	static final int FILO = 168, FILO_BAJO = 96;
	private static final Map<Slot, int[]> ORIGEN = new WeakHashMap<>();
	private static Recipiente puesto;

	final AbstractContainerScreen<?> pantalla;
	final Estacion estacion;
	final Tinte tinte;
	/** Dónde empieza y acaba el marco, y dónde, la primera fila del inventario del jugador. */
	private int arriba, abajo, mio;
	/** Cuando la pantalla es baja: justa, sin el rótulo del inventario y con menos aire abajo; compacta, además, con la cabecera estrecha y sin su frase. */
	private boolean justa, compacta;
	private final List<Slot> suyos = new ArrayList<>(), propios = new ArrayList<>();
	/** Solo mientras se dibuja. */
	Pintor p;
	float x0, y0;

	private Recipiente(AbstractContainerScreen<?> pantalla, Estacion estacion) {
		this.pantalla = pantalla;
		this.estacion = estacion;
		this.tinte = estacion.tinte(pantalla);
		this.repartir();
	}

	/** Cuáles son del jugador y cuáles, de la ventana. */
	private void repartir() {
		this.suyos.clear();
		this.propios.clear();
		List<Slot> l = this.pantalla.getMenu().slots;
		for (int i = 0; i < l.size(); i++) {
			(this.estacion.delJugador(this, l.get(i), i) ? this.propios : this.suyos).add(l.get(i));
		}
	}

	/** En el modo creativo, al cambiar de clase de objetos, la ventana cambia todas sus casillas. */
	public static void releer(AbstractContainerScreen<?> s) {
		if (lleva(s)) {
			puesto.repartir();
			puesto.medir();
		}
	}

	// ---- Un aviso de paso ----

	/** Lo que tarda en volver la frase de siempre. */
	private static final long DURA = 5000;
	private static AbstractContainerMenu avisado;
	private static String aviso;
	private static long desde;

	/** Dice qué impide seguir, durante unos segundos, en el sitio de la frase de esa ventana. */
	static void avisar(AbstractContainerMenu donde, String que) {
		decir(donde, "!" + que);
	}

	/** Lo mismo, para contar algo que ha salido bien. */
	static void decir(AbstractContainerMenu donde, String que) {
		avisado = donde;
		aviso = que;
		desde = Util.getMillis();
	}

	private boolean avisa() {
		return this.pantalla.getMenu() == avisado && Util.getMillis() - desde < DURA;
	}

	// ---- Cuándo ----

	/** Al abrirse, antes de que la ventana ponga sus botones. @return a qué altura empieza el dibujo de Minecraft, o null si no es una de estas */
	public static Integer colocar(AbstractContainerScreen<?> s) {
		Estacion e = Estacion.de(s);
		puesto = e == null || !Contenedores.deSerie(e.dibujo) ? null : puesto != null && puesto.pantalla == s ? puesto : new Recipiente(s, e);
		if (s instanceof CreativeModeInventoryScreen) {
			PestanasPropias.alFrente(puesto != null);
		}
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

	/** El color de la ventana abierta, o null si no lleva nuestro marco. */
	static Tinte color() {
		return puesto == null ? null : puesto.tinte;
	}

	/** Cuál es la ventana abierta, o null. */
	static Estacion de() {
		return puesto == null ? null : puesto.estacion;
	}

	/** Si la ventana abierta lleva nuestro marco. */
	public static boolean hay() {
		return puesto != null;
	}

	/** Lo que mide una casilla más grande que las demás, la de recoger; las otras, 0. */
	static float ladoDe(Slot s) {
		return puesto == null ? 0 : puesto.estacion.lado(puesto, s);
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
		int cabecera = CABECERA + AIRE, pie = FONDO + this.estacion.faldon();
		this.justa = ultima + baja + 17 + pie + cabecera - contenido > alto - 6;
		this.compacta = false;
		if (this.justa) {
			baja = Math.min(baja, 0);
			pie = 5;
			int sobra = alto - 6 - (ultima + baja + 17 + pie + cabecera - contenido);
			this.compacta = sobra < -2;
			if (this.compacta) {
				cabecera = 21 + Math.clamp(sobra + CABECERA + AIRE - 21, 0, 3);
			} else {
				cabecera += Math.min(0, sobra);
				pie += Math.clamp(sobra, 0, FONDO - pie);
			}
		}
		for (Slot s : this.propios) {
			mover(s, origen(s)[0] + this.estacion.lateral(), origen(s)[1] + baja);
		}
		this.mio = primera - 1 + baja;
		this.arriba = contenido - cabecera;
		if (this.estacion.boton() >= 0) {
			this.llevar(this.estacion.boton(), this.ancho() - 7 - ANCHO_RECETAS / 2 - 8, this.arriba + Math.round((this.cabecera() - 16) / 2F));
		}
		this.abajo = ultima + baja + 17 + pie;
		// La primera fila del jugador, donde la pone Minecraft en sus ventanas: en el centro de la pantalla.
		int y = alto / 2 - this.mio, minimo = 3 - this.arriba, maximo = alto - 3 - this.abajo;
		return minimo > maximo || this.estacion.centrada() ? (alto - this.arriba - this.abajo) / 2 : Math.clamp(y, minimo, maximo);
	}

	// ---- Lo que hace el juego y aquí no se ve ----

	/** El fondo que trae la ventana: ya está el nuestro. */
	public static boolean tapa(Identifier cual) {
		return puesto != null && cual.getNamespace().equals("minecraft") && puesto.estacion.tapa(cual.getPath());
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
		if (q.startsWith("recipe_book/")) {
			return Libro.pieza(puesto, g, q.substring(12), x, y, w, h);
		}
		if (q.startsWith("widget/text_field") && Libro.buscador(puesto, g, x, y, w, h, q.endsWith("highlighted"))) {
			return true;
		}
		return puesto.estacion.pieza(puesto, g, q, x, y, w, h);
	}

	/** Si ese punto está en el marco: pulsar ahí no tira al suelo lo que se lleva cogido. */
	public static boolean dentro(AbstractContainerScreen<?> s, double x, double y) {
		if (!lleva(s)) {
			return false;
		}
		int[] l = Libro.abierto(s);
		if (l != null && x >= l[0] - 1 && x < l[0] + l[2] + LADO + 1 && y >= l[1] - 1 && y < l[1] + l[3] + 1) {
			return true;
		}
		double a = x - izquierda(s), b = y - arriba(s);
		return a >= -puesto.lado() - 1 && a < puesto.ancho() + LADO + 1 && b >= puesto.arriba - 1 && b < puesto.abajo + 1;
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

	/** Lo que sobresale el marco por la izquierda. */
	private int lado() {
		return LADO + this.estacion.sobra();
	}

	/** Cuánto hay que correr la ventana para que, con lo que sobresale, siga en el centro. */
	public static int corre(Screen s) {
		return lleva(s) ? puesto.estacion.sobra() / 2 : 0;
	}

	/** Cuánto se corre la lista para elegir de esa ventana respecto a donde la pone el juego: así cada casilla lleva su nombre y el mismo aire a los dos lados. */
	public static int correLista(Screen s) {
		return lleva(s) ? puesto.estacion.correLista(puesto) : 0;
	}

	/** Cuánto se ha corrido hacia la derecha la flecha de esa ventana, para que al pulsarla se abran sus recetas. */
	public static int correFlecha(Screen s) {
		return lleva(s) ? puesto.estacion.correFlecha() : 0;
	}

	/** El marco entero, en la pantalla: izquierda, arriba, ancho y alto. Null si esa ventana no lo lleva. */
	public static int[] marco(Screen s) {
		return !lleva(s) ? null : new int[]{izquierda(puesto.pantalla) - puesto.lado() - 1, arriba(puesto.pantalla) + puesto.arriba - 1, puesto.ancho() + puesto.lado() + LADO + 2, puesto.abajo - puesto.arriba + 2};
	}

	/** El de la ventana abierta. */
	static int[] marco() {
		return puesto == null ? null : marco(puesto.pantalla);
	}

	/** Lo que ocupa en la pantalla, con la mochila o el libro de recetas abiertos a su lado: ahí no puede ponerse la lista de objetos. */
	public static int[] zona(Screen s) {
		int[] m = marco(s), libro = Libro.abierto(s), q = libro != null ? libro : PanelMochila.zona(s);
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
		int w = this.ancho() + this.lado() + LADO, h = this.abajo - this.arriba;
		float x = -this.lado(), y = this.arriba;
		Tinte t = this.tinte;
		float corte = this.corte(), cabecera = this.cabecera();
		// El marco, con su sombra. Debajo queda la parte de «Tu inventario» y, encima, la de la ventana.
		marco(this.p, t.filo, filo2(t), t.pie, t.pie2, this.u(x, true), this.u(y, false), 2 * w, 2 * h, this.estacion.fina() ? this.p.hilo() : 2);
		if (!this.estacion.fondo(this, x, y, w, h)) {
			this.fondo(x, y, w, h, corte, cabecera);
		}
		this.estacion.pintar(this);
		for (Slot s : this.suyos) {
			if (s.isActive() && !this.estacion.propia(this, s)) {
				this.casilla(s.x - 1, s.y - 1);
			}
		}
		for (Slot s : this.propios) {
			this.casilla(s.x - 1, s.y - 1, t.casilla, ARGB.color(FILO_BAJO, t.contorno));
		}
		this.p.fin();
		this.p = null;
	}

	/** La cabecera, la parte de la ventana y la de «Tu inventario». */
	private void fondo(float x, float y, float w, float h, float corte, float cabecera) {
		Tinte t = this.tinte;
		float bajo = y + cabecera, desde = Math.max(x, this.estacion.corteDesde());
		if (corte > bajo) {
			int medio = t.cuerpo2;
			if (desde > x) {
				// A la izquierda, lo de la ventana llega hasta abajo: la lista de intercambios.
				float a = this.u(x, true), b = this.u(bajo, false), c = 2 * (desde - x), d = 2 * (this.abajo - bajo);
				this.p.caja(a, b, c, d, 14, t.cuerpo, t.cuerpo2, false);
				this.p.caja(a, b, c, 14, 0, t.cuerpo, ARGB.srgbLerp(14 / d, t.cuerpo, t.cuerpo2), false);
				this.p.caja(a + c - 14, b, 14, d, 0, t.cuerpo, t.cuerpo2, false);
				this.caja(desde - .5F, corte, .5F, this.abajo - corte, 0, ARGB.color(150, t.filo));
				medio = ARGB.srgbLerp((corte - bajo) / (this.abajo - bajo), t.cuerpo, t.cuerpo2);
			}
			this.p.caja(this.u(desde, true), this.u(bajo, false), 2 * (x + w - desde), 2 * (corte - bajo), 0, t.cuerpo, medio, false);
			this.caja(desde, corte, x + w - desde, .5F, 0, ARGB.color(150, t.filo));
			this.p.caja(this.u(desde, true), this.u(corte + .5F, false), 2 * (x + w - desde), 8, 0, 0x30000000, 0, false);
		}
		this.cabecera(x, y, w, cabecera);
		if (corte > bajo && this.estacion.rotulada() && this.cabeRotulo()) {
			this.texto("gruesa_13", "Tu inventario", this.propios.getFirst().x, this.mio - 4.5F, t.rotulo);
		}
	}

	/** El marco con su sombra, y el fondo de lo de dentro. Las medidas, en unidades del pintor: medios puntos. */
	static void marco(Pintor p, Tinte t, int fondo, int fondo2, float x, float y, float w, float h) {
		marco(p, t.filo, filo2(t), fondo, fondo2, x, y, w, h);
	}

	private static int filo2(Tinte t) {
		return ARGB.srgbLerp(.45F, t.filo, t.pie2);
	}

	static void marco(Pintor p, int filo, int filo2, int fondo, int fondo2, float x, float y, float w, float h) {
		marco(p, filo, filo2, fondo, fondo2, x, y, w, h, 2);
	}

	private static void marco(Pintor p, int filo, int filo2, int fondo, int fondo2, float x, float y, float w, float h, float grosor) {
		p.caja(x - 3, y + 4, w + 6, h + 4, 18, 0x66000000);
		p.caja(x - grosor, y - grosor, w + 2 * grosor, h + 2 * grosor, 14 + grosor, filo, filo2, false);
		p.caja(x, y, w, h, 14, fondo, fondo2, false);
	}

	/** La cabecera, con el paisaje de su color, sin figura ni letras. @param libre dónde acaban las letras: el paisaje empieza después, poco a poco, y no se cruza con ellas */
	static void cabecera(Pintor p, Tinte t, float x, float y, float w, float h, float libre) {
		p.caja(x, y, w, h, 14, t.cabecera, t.cabecera2, true);
		p.caja(x, y + h - 14, w, 14, 0, t.cabecera, t.cabecera2, true);
		float desde = Math.max(x, libre + 4), sobra = x + w - desde;
		if (t.escena != null && sobra > 20) {
			p.recortar(desde, y, sobra, h);
			p.alfa = .55F;
			p.imagenDe("escena/" + t.escena + "_c", x + w - 420 + 60, y + h - 52, 420, 52, 0xFFFFFFFF);
			p.alfa = 1;
			float funde = Math.min(90, sobra);
			p.caja(desde - 2, y + 2, funde + 2, h - 2, 0, ARGB.srgbLerp((desde - x) / w, t.cabecera, t.cabecera2), ARGB.color(0, ARGB.srgbLerp((desde + funde - x) / w, t.cabecera, t.cabecera2)), true);
			p.sinRecortar();
		}
		p.caja(x + 14, y + 1, w - 28, 1, 0, 0x40FFFFFF);
		p.caja(x, y + h, w, 10, 0, 0x46000000, 0, false);
		p.caja(x, y + h - 1, w, 1.5F, 0, t.filo);
	}

	/** Dónde acaban el nombre y la frase. */
	static float fin(Pintor p, String nombre, String frase, float x, float hasta) {
		int a = p.mide("gruesa_21", nombre);
		return Math.min(hasta, x + Math.max(a <= hasta - x ? a : p.mide("gruesa_18", nombre), frase == null ? 0 : falla(frase) ? SIGNO + p.mide("gruesa_13", frase.substring(1)) : p.mide("gruesa_13", frase)));
	}

	/** Lo que ocupa la exclamación de un aviso, con el aire que la separa de él, y su color: más vivo que el de la letra, porque un dibujo se distingue con menos contraste. */
	private static final int SIGNO = 21, SENAL = 0xFFFFB3A8;

	/** Las frases que dicen qué impide seguir empiezan por una exclamación: se leen en otro color y con su signo delante. */
	private static boolean falla(String frase) {
		return frase.startsWith("!");
	}

	/** El nombre y, debajo, su frase. @param hasta dónde acaba el sitio */
	static void rotulos(Pintor p, Tinte t, String nombre, String frase, float x, float y, float h, float hasta) {
		String letra = p.mide("gruesa_21", nombre) <= hasta - x ? "gruesa_21" : "gruesa_18";
		p.desde(letra, nombre, x, frase == null ? y + h / 2 + 7 : y + 25, hasta - x, BLANCO);
		if (frase != null && falla(frase)) {
			p.imagenDe("recipiente/aviso", x - 1, y + 27.5F, 18, SENAL);
			p.desde("gruesa_13", frase.substring(1), x + SIGNO, y + 41, hasta - x - SIGNO, t.aviso);
		} else if (frase != null) {
			p.desde("gruesa_13", frase, x, y + 41, hasta - x, t.acompana);
		}
	}

	private float cabecera() {
		return this.compacta ? 18 : CABECERA;
	}

	/** Donde empieza la parte del jugador. */
	private float corte() {
		return this.estacion.corte(this, this.cabeRotulo() ? this.mio - 14 : this.mio - 2);
	}

	/** Si hay sitio para «Tu inventario»: en una pantalla baja, solo cuando la ventana de Minecraft ya lo dejaba. */
	private boolean cabeRotulo() {
		return !this.justa || this.estacion.baja <= 0;
	}

	int mio() {
		return this.mio;
	}

	private void cabecera(float x, float y, float w, float h) {
		Tinte t = this.tinte;
		float a = this.u(x, true), b = this.u(y, false), c = 2 * w, d = 2 * h;
		int lado = this.compacta ? 32 : 44;
		String nombre = this.estacion.titulo(this), frase = this.compacta ? null : this.avisa() ? aviso : this.estacion.frase(this);
		Pieza rango = Estacion.RANGO.equals(frase) || Estacion.SIN_RANGO.equals(frase) ? PanelVestidor.rango() : null;
		float letras = a + 29 + lado, hasta = a + c - 24 - (this.recetas() == null && this.estacion.boton() < 0 ? 0 : 2 * ANCHO_RECETAS + 8) - (this.coleccion() ? 2 * (ANCHO_RECETAS + 4) : 0) - 2 * this.estacion.reserva(this);
		cabecera(this.p, t, a, b, c, d, fin(this.p, nombre, rango == null || !rango.suya() ? frase : frase + rango.nombre(), letras, hasta));
		this.p.imagenDe("escena/brillo", a + 20 + lado / 2F - lado, b + d / 2 - lado, lado * 2, ARGB.color(70, t.barra));
		String figura = this.estacion.figura(this);
		ItemStack muestra = this.estacion.muestra(this);
		if (muestra != null) {
			this.p.objeto(muestra, a + 20 + lado / 2F, b + d / 2, lado - 4);
		} else if (figura == null) {
			this.p.caja(a + 22, b + (d - lado) / 2 + 4, lado - 4, lado - 4, 9, 0x50000000);
			this.p.cara(juego().player.getSkin().body().texturePath(), true, a + 24, b + (d - lado) / 2 + 4, lado - 8, 7, ARGB.srgbLerp(.12F, t.cabecera, t.cabecera2));
		} else {
			this.p.imagenDe("recipiente/figura/" + figura, a + 20, b + (d - lado) / 2, lado, 0xFFFFFFFF);
		}
		if (this.estacion.boton() >= 0 && this.hueco(this.estacion.boton()).hasItem()) {
			Slot s = this.hueco(this.estacion.boton());
			boton(this.p, this.estacion.signo(), this.u(s.x + 8 - ANCHO_RECETAS / 2, true), this.u(s.y + 8 - ALTO_RECETAS / 2, false), 2 * ANCHO_RECETAS, 2 * ALTO_RECETAS, t, this.senalado() == s);
		}
		rotulos(this.p, t, nombre, frase, letras, b, d, hasta);
		this.rango(rango, frase, letras, b + 41, hasta);
	}

	/** Dónde se lee el rango, en unidades; sin ancho, si no se lee. */
	private float rangoX, rangoY, rangoAncho;

	/** El del jugador, después de la frase y de su color; si aún no tiene, basta con la frase. Subrayado con el ratón encima: se puede pulsar. */
	private void rango(Pieza rango, String frase, float x, float y, float hasta) {
		this.rangoAncho = 0;
		if (rango == null) {
			return;
		}
		float sigue = x + this.p.mide("gruesa_13", frase), desde = rango.suya() ? sigue : x;
		float acaba = Math.min(hasta, rango.suya() ? sigue + this.p.mide("gruesa_13", rango.nombre()) : sigue);
		int color = rango.suya() ? 0xFF000000 | rango.color() : this.tinte.acompana;
		if (rango.suya()) {
			this.p.desde("gruesa_13", rango.nombre(), desde, y, hasta - desde, color);
		}
		if (PanelVestidor.enElRango()) {
			this.p.caja(desde, y + 3, acaba - desde, 1.5F, 0, color);
		}
		this.rangoX = x;
		this.rangoY = y;
		this.rangoAncho = acaba - x;
	}

	/** Si el ratón, en puntos de la interfaz, está sobre el rango. */
	static boolean enElRango(double raton, double altura) {
		return puesto != null && puesto.rangoAncho > 0 && raton >= puesto.rangoX / 2 - 2 && raton < (puesto.rangoX + puesto.rangoAncho) / 2 + 2 && altura >= puesto.rangoY / 2 - 7 && altura < puesto.rangoY / 2 + 4;
	}

	// ---- El botón de las recetas, arriba a la derecha ----

	static final int ANCHO_RECETAS = 20, ALTO_RECETAS = 16;

	private AbstractWidget recetas() {
		for (GuiEventListener l : this.pantalla.children()) {
			if (l instanceof AbstractWidget b && (b instanceof ImageButton || b instanceof Recetas)) {
				float y = this.arriba + (this.cabecera() - ALTO_RECETAS) / 2F;
				b.setRectangle(ANCHO_RECETAS, ALTO_RECETAS, izquierda(this.pantalla) + this.ancho() - 7 - ANCHO_RECETAS, arriba(this.pantalla) + Math.round(y));
				return b;
			}
		}
		return null;
	}

	/** El acceso a «Mi colección», en el inventario y al lado de las recetas. @return si se ve */
	private boolean coleccion() {
		for (GuiEventListener l : this.pantalla.children()) {
			if (l instanceof Coleccion b) {
				b.visible = PanelVestidor.hay((InventoryScreen) this.pantalla);
				b.setRectangle(ANCHO_RECETAS, ALTO_RECETAS, izquierda(this.pantalla) + this.ancho() - 7 - 2 * ANCHO_RECETAS - 4, arriba(this.pantalla) + Math.round(this.arriba + (this.cabecera() - ALTO_RECETAS) / 2F));
				return b.visible;
			}
		}
		return false;
	}

	private void botonRecetas(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean encima) {
		Pintor q = Pintor.enPuntos(g);
		boolean abierto = Libro.abierto(this.pantalla) != null;
		boton(q, "libro", 2 * x, 2 * y, 2 * w, 2 * h, this.tinte, encima || abierto);
		if (abierto) { // Con él abierto, el botón se queda encendido.
			q.borde(2 * x, 2 * y, 2 * w, 2 * h - 1, 9, 1, 0xC0FFFFFF);
		}
		q.fin();
	}

	/** Las que no traen de serie el botón de las recetas lo llevan en el mismo sitio, y abre las suyas. */
	static void botones(Screen s, boolean jei) {
		if (s instanceof InventoryScreen && lleva(s)) {
			Screens.getWidgets(s).add(new Coleccion(puesto));
		}
		if (jei && conBoton(s)) {
			Screens.getWidgets(s).add(new Recetas(puesto));
		} else if (lleva(s) && puesto.recetas() instanceof ImageButton b) {
			b.setTooltip(Tooltip.create(jei ? Recetario.ayuda("Libro de recetas") : Component.literal("Libro de recetas")));
		}
	}

	/** El libro tapa lo que va a salir en su sitio: se recoge como si se pulsara su botón. */
	static void cerrarLibro(Screen s, InputWithModifiers clic) {
		if (Libro.abierto(s) != null && lleva(s) && puesto.recetas() instanceof ImageButton b) {
			b.onPress(clic);
		}
	}

	public static boolean conBoton(Screen s) {
		return lleva(s) && puesto.estacion.recetas() != null;
	}

	private static final class Recetas extends AbstractButton {
		private final Recipiente de;

		Recetas(Recipiente de) {
			super(0, 0, ANCHO_RECETAS, ALTO_RECETAS, Component.literal("Recetas"));
			this.de = de;
			this.setTooltip(Tooltip.create(Recetario.ayuda("Recetas")));
		}

		@Override
		protected void extractContents(GuiGraphicsExtractor g, int raton, int altura, float a) {
			this.de.botonRecetas(g, this.getX(), this.getY(), this.getWidth(), this.getHeight(), this.isHovered());
		}

		@Override
		public void onPress(InputWithModifiers i) {
			// Con las flechas del teclado, el botón se quedaría con el foco al volver.
			this.de.pantalla.setFocused(null);
			Recetario.abrir(this.de.estacion.recetas());
		}

		@Override
		protected void updateWidgetNarration(NarrationElementOutput o) {
			this.defaultButtonNarrationText(o);
		}
	}

	private static final class Coleccion extends AbstractButton {
		private final Recipiente de;

		Coleccion(Recipiente de) {
			super(0, 0, ANCHO_RECETAS, ALTO_RECETAS, Component.literal("Mi colección"));
			this.de = de;
			this.visible = false;
			this.setTooltip(Tooltip.create(this.getMessage()));
		}

		@Override
		protected void extractContents(GuiGraphicsExtractor g, int raton, int altura, float a) {
			Pintor q = Pintor.enPuntos(g);
			boton(q, "coleccion", 2 * this.getX(), 2 * this.getY(), 2 * this.getWidth(), 2 * this.getHeight(), this.de.tinte, this.isHovered());
			q.fin();
		}

		@Override
		public void onPress(InputWithModifiers i) {
			this.de.pantalla.setFocused(null);
			Pantallas.orden(Pantallas.Cual.INVENTARIO, "perfil coleccion");
		}

		@Override
		protected void updateWidgetNarration(NarrationElementOutput o) {
			this.defaultButtonNarrationText(o);
		}
	}

	/** Lo que mide el botón de cerrar y lo que se separa del borde, como en «Mi perfil». */
	private static final int CERRAR = 14, AIRE_CERRAR = 6;
	/** Lo que le quita a la frase de la cabecera, en unidades. */
	static final int SIN_CERRAR = 2 * (CERRAR + AIRE_CERRAR) + 8;

	/** Cierra los progresos y las interacciones sociales: el «Hecho» de Minecraft quedaba suelto, debajo de la ventana. Si se abrieron desde otra pantalla, regresa a ella: es una flecha, a la izquierda. */
	static final class Cerrar extends AbstractButton {
		private final Screen de;
		private final boolean vuelve;

		Cerrar(Screen de, boolean vuelve) {
			super(0, 0, CERRAR, CERRAR, Component.literal(vuelve ? "Volver" : "Cerrar"));
			this.de = de;
			this.vuelve = vuelve;
			this.setTooltip(Tooltip.create(this.getMessage()));
		}

		void colocar(int izquierda, int ancho, int arriba) {
			this.setPosition(this.vuelve ? izquierda + AIRE_CERRAR : izquierda + ancho - AIRE_CERRAR - CERRAR, arriba + AIRE_CERRAR);
		}

		/** Lo que queda libre a cada lado de la cabecera, en unidades. @param margen el de la ventana */
		float izquierda(float margen) {
			return this.vuelve ? SIN_CERRAR : margen;
		}

		float derecha(float margen) {
			return this.vuelve ? margen : SIN_CERRAR;
		}

		@Override
		protected void extractContents(GuiGraphicsExtractor g, int raton, int altura, float a) {
			Pintor p = Pintor.enPuntos(g);
			float x = 2 * this.getX(), y = 2 * this.getY(), lado = 2 * CERRAR;
			boolean sobre = this.isHoveredOrFocused();
			p.caja(x, y, lado, lado, 8, sobre ? 0xB0081024 : 0x70081024);
			p.borde(x, y, lado, lado, 8, 1, sobre ? 0x90FFFFFF : 0x40FFFFFF);
			p.icono(this.vuelve ? "flecha" : "cerrar", x + lado / 2, y + lado / 2, 14, BLANCO);
			p.fin();
		}

		@Override
		public void onPress(InputWithModifiers i) {
			this.de.onClose();
		}

		@Override
		protected void updateWidgetNarration(NarrationElementOutput o) {
			this.defaultButtonNarrationText(o);
		}
	}

	static void boton(Pintor q, String signo, float x, float y, float w, float h, Tinte t, boolean encima) {
		VentanaPropia.macizo(q, x, y, w, h, t.boton, t.boton2, t.filo, encima ? 1 : 0, 0);
		q.imagenDe("recipiente/" + signo, x + w / 2 - 12, y + h / 2 - (signo.equals("libro") ? 13.5F : 12), 24, signo.equals("flecha") ? 16 : 24, BLANCO);
	}

	/** La casilla que está bajo el ratón, o null. */
	Slot senalado() {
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

	/** Un texto que empieza en x y dispone de ese sitio. */
	void desde(String letra, String t, float x, float base, float cabe, int color) {
		this.p.desde(letra, t, this.u(x, true), this.u(base, false), 2 * cabe, color);
	}

	void aLaDerecha(String letra, String t, float x, float base, int color) {
		this.p.texto(letra, t, this.u(x, true) - this.p.mide(letra, t), this.u(base, false), color);
	}

	/** Una casilla de 18 × 18, con su filo. */
	void casilla(float x, float y) {
		this.casilla(x, y, this.tinte.casilla, ARGB.color(FILO, this.tinte.contorno));
	}

	void casilla(float x, float y, int fondo, int filo) {
		casilla(this.p, this.u(x, true), this.u(y, false), fondo, filo, this.estacion.fina() ? "hilo_" : "filo_");
	}

	/** El rojo de la casilla de algo que falta. */
	static final int ROJO = 0xFFB93A33;

	/** Lo que falta: la casilla, en rojo. Va detrás del objeto, que así se sigue viendo. @param x la esquina de la casilla */
	static void falta(Pintor p, float x, float y) {
		p.caja(x + 1, y + 1, 34, 34, 6.4F, ARGB.color(190, ROJO));
		p.borde(x + 1, y + 1, 34, 34, 6.4F, 1, FALTA);
	}

	/** Y su señal, para quien no distingue el rojo: en la esquina de arriba, delante del objeto. */
	static void signoFalta(Pintor p, float x, float y) {
		p.caja(x + 19, y - 2, 18, 18, 9, 0xFF5E1720);
		p.imagenDe("recipiente/aviso", x + 19.5F, y - 1.5F, 17, FALTA_LETRA);
	}

	/** Con las medidas en unidades del pintor. */
	static void casilla(Pintor p, float x, float y, int fondo, int filo) {
		casilla(p, x, y, fondo, filo, "filo_");
	}

	private static void casilla(Pintor p, float x, float y, int fondo, int filo, String canto) {
		int s = Math.clamp(Math.round(2 * p.escala()), 2, 8);
		p.imagenDe("recipiente/casilla_" + s, x, y, 36, fondo);
		p.imagenDe("recipiente/" + canto + s, x, y, 36, filo);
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

	/** La flecha de todas las ventanas: hueca, y se llena de dorado. @param parte cuánto está hecho, de 0 a 1 */
	void flecha(float x, float y, float w, float h, float parte) {
		flecha(this.p, this.tinte, this.u(x, true), this.u(y, false), Math.round(2 * w), Math.round(2 * h), parte);
	}

	/** Con las medidas en unidades del pintor. */
	static void flecha(Pintor p, Tinte t, float x, float y, int w, int h, float parte) {
		p.imagenDe("recipiente/flecha", x, y + 1.5F, w, h, 0x50000000);
		if (parte < 1) {
			p.imagenDe("recipiente/flecha", x, y, w, h, ARGB.srgbLerp(.30F, t.pie2, 0xFF000000));
			if (parte > 0) {
				// Lo que se ve de la punta a la cola: el dibujo deja medio punto de aire a cada lado.
				p.recortar(x, y, w * (.05F + .9F * parte), h);
				p.imagenDe("recipiente/flecha", x, y, w, h, ORO);
				p.sinRecortar();
			}
		}
		p.imagenDe("recipiente/flecha" + (parte < 1 ? "_hueco" : ""), x, y, w, h, parte < 1 ? t.contorno : ORO);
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
		this.caja(x, y, w, h, radio, ARGB.srgbLerp(.10F, this.tinte.pie2, 0xFF000000), this.tinte.pie, false);
		this.borde(x, y, w, h, radio, .5F, ARGB.color(120, this.tinte.contorno));
	}

	void signo(String cual, float cx, float cy, float lado, int color) {
		this.dibujo(cual, cx - lado / 2, cy - lado / 2 + .6F, lado, lado, 0x50000000);
		this.dibujo(cual, cx - lado / 2, cy - lado / 2, lado, lado, color);
	}

	/** La flecha, de 24 × 16, con un aspa encima si lo que hay puesto no sirve. */
	void flecha(float x, float y, boolean listo, boolean falla) {
		this.flecha(x, y, 24, 16, listo ? 1 : 0);
		if (falla) {
			this.signo("equis", x + 11.5F, y + 8, 15, FALTA);
		}
	}

	/** El de la derecha, si al lado hay algo: hasta dónde llega. */
	void nombre(String t, int cual, float hasta) {
		Slot s = this.hueco(cual);
		this.desde("gruesa_13", t, s.x + 21, s.y + 10.3F, hasta - s.x - 21, this.tinte.rotulo);
	}

	/** El nombre de una casilla que está en una columna, a su izquierda o a su derecha. */
	void nombre(String t, int cual, boolean derecha) {
		Slot s = this.hueco(cual);
		if (derecha) {
			this.texto("gruesa_13", t, s.x + 21, s.y + 10.3F, this.tinte.rotulo);
		} else {
			this.aLaDerecha("gruesa_13", t, s.x - 5, s.y + 10.3F, this.tinte.rotulo);
		}
	}

	/** Lo que se dice en una lista vacía, en una o dos líneas, centrado ahí. */
	void aviso(float cx, float cy, float cabe, String... l) {
		for (int i = 0; i < l.length; i++) {
			this.centrado("gruesa_13", l[i], cx, cy + 2.4F + 8 * i - 4 * (l.length - 1), cabe, this.tinte.rotulo);
		}
	}

	/** Una clase de receta, en la franja de debajo de la cabecera: la elegida, más clara y con el canto dorado. */
	static void pestana(Pintor p, Tinte t, float x, float y, boolean elegida, boolean encima) {
		pestana(p, t, x + 2, y + 4, 44, 38, elegida, encima);
	}

	static void pestana(Pintor p, Tinte t, float x, float y, float w, float h, boolean elegida, boolean encima) {
		pestana(p, t, t.casilla, x, y, w, h, elegida, encima);
	}

	/** @param color el de la pestaña, si no es el de las casillas */
	static void pestana(Pintor p, Tinte t, int color, float x, float y, float w, float h, boolean elegida, boolean encima) {
		if (elegida) {
			p.caja(x, y + 2, w, h, 8, 0x46000000);
			p.caja(x, y, w, h, 8, ARGB.srgbLerp(.25F, color, t.boton), ARGB.srgbLerp(.55F, color, t.boton2), false);
			p.borde(x, y, w, h, 8, 1, t.contorno);
			p.caja(x + 9, y + h - 3.5F, w - 18, 3, 1.5F, ORO);
		} else {
			p.caja(x, y, w, h, 8, ARGB.color(encima ? 150 : 70, color));
			p.borde(x, y, w, h, 8, 1, ARGB.color(encima ? 200 : 70, t.contorno));
		}
	}

	/** El sitio en el que se escribe lo que se busca, con su lupa. @param nada si no hay nada con ese nombre */
	static void buscador(Pintor p, Tinte t, float x, float y, float w, float h, boolean escribiendo, boolean nada) {
		buscador(p, t, x, y, w, h, escribiendo, nada, escribiendo || nada ? 1.5F : 1);
	}

	static void buscador(Pintor p, Tinte t, float x, float y, float w, float h, boolean escribiendo, boolean nada, float grosor) {
		p.caja(x, y, w, h, 9, ARGB.color(235, ARGB.srgbLerp(.35F, t.pie2, 0xFF000000)), ARGB.color(235, t.pie2), false);
		p.borde(x, y, w, h, 9, grosor, nada ? 0xFFFF8A7A : escribiendo ? ORO : ARGB.color(190, t.filo));
		p.imagenDe("recipiente/lupa", x + 9, y + h / 2 - 9, 18, escribiendo ? BLANCO : t.rotulo);
	}

	/** Lo que se puede escribir en un buscador vacío. Mientras se escribe, deja sitio al cursor, que parpadea delante. */
	static void pista(Pintor p, Tinte t, String que, float x, float y, float h, boolean escribiendo) {
		p.texto("gruesa_13", que, x + (escribiendo ? 50 : 36), y + h / 2 + 4, escribiendo ? ARGB.color(190, t.rotulo) : t.rotulo);
	}

	// ---- Las listas para elegir. Estas se dibujan después del fondo, cuando el juego pone cada pieza ----

	static void opcion(GuiGraphicsExtractor g, Tinte t, float x, float y, float w, float h, int estado) {
		opcion(g, t, x, y, w, h, estado, true);
	}

	/** Una de las opciones de una lista. @param estado 0, sin más; 1, bajo el ratón; 2, la elegida. @param vale si se puede conseguir con lo que se lleva */
	static void opcion(GuiGraphicsExtractor g, Tinte t, float x, float y, float w, float h, int estado, boolean vale) {
		Pintor q = Pintor.enPuntos(g);
		opcion(q, t, x, y, w, h, estado, vale);
		q.fin();
	}

	void opcion(float x, float y, float w, float h, int estado) {
		opcion(this.p, this.tinte, this.x0 + x, this.y0 + y, w, h, estado, true);
	}

	private static void opcion(Pintor q, Tinte t, float x, float y, float w, float h, int estado, boolean vale) {
		float a = 2 * x + 1, b = 2 * y + 1, c = 2 * w - 2, d = 2 * h - 2;
		if (estado == 2) {
			q.caja(a, b, c, d, 5, ORO, ORO2, false);
			q.caja(a + 2.5F, b + 2.5F, c - 5, d - 5, 3, ARGB.srgbLerp(.25F, ARGB.srgbLerp(.55F, t.casilla, t.pie2), ORO));
		} else {
			q.caja(a, b, c, d, 5, !vale ? ARGB.srgbLerp(estado == 1 ? .5F : .68F, t.casilla, t.pie2) : estado == 1 ? ARGB.srgbLerp(.28F, t.casilla, 0xFFFFFFFF) : ARGB.srgbLerp(.22F, t.casilla, t.pie2));
			q.borde(a, b, c, d, 5, estado == 1 ? 2 : 1, estado == 1 ? 0xFFFFFFFF : ARGB.color(80, t.contorno));
		}
	}

	/** El mando de la barra de una lista, que corre por su carril. Sin nada más que ver, apagado. */
	static void mando(GuiGraphicsExtractor g, Tinte t, float x, float y, float w, float h, boolean vale) {
		Pintor q = Pintor.enPuntos(g);
		float ancho = Math.min(14, 2 * w), a = 2 * x + w - ancho / 2;
		q.caja(a, 2 * y + 1, ancho, 2 * h - 2, 6, vale ? t.filo : ARGB.color(70, t.contorno), vale ? ARGB.srgbLerp(.30F, t.filo, t.pie2) : ARGB.color(70, t.contorno), false);
		if (vale) {
			for (int i = -1; i < 2; i++) {
				q.caja(a + ancho / 2 - 3, 2 * y + h - .5F + 4 * i, 6, 1.5F, .7F, ARGB.color(170, t.pie2));
			}
		}
		q.fin();
	}

	void carril(float x, float y, float alto) {
		this.caja(x + 2.5F, y, 7, alto, 3.5F, 0x38000000);
	}

	/** Lo que la ventana de un aldeano cuenta de su lista: el intercambio elegido, o -1; el primero que se ve, y si el ratón está en ese rectángulo. */
	public interface Trueques {
		int calvoscraft$elegido();

		int calvoscraft$primero();

		boolean calvoscraft$encima(int x, int y, int w, int h);
	}

	/** Los dos poderes elegidos en la ventana de un faro, o null. */
	public interface Poderes {
		Holder<MobEffect> calvoscraft$principal();

		Holder<MobEffect> calvoscraft$secundario();
	}

	/** El animal de la ventana de una montura. */
	public interface Jinete {
		LivingEntity calvoscraft$montura();
	}

	/** Dónde se dibuja la montura, en la pantalla: los cuatro lados de su recuadro. Null si esa ventana no lleva nuestro marco. */
	public static int[] establo(AbstractContainerScreen<?> s) {
		if (!lleva(s)) {
			return null;
		}
		int[] m = Estacion.recuadro(puesto, puesto.suyos.size() > 2);
		return new int[]{izquierda(s) + m[0], arriba(s) + 18, izquierda(s) + m[1], arriba(s) + 70};
	}

	private static boolean repite;

	/** Una pieza del juego, medio transparente. */
	static boolean apagada(GuiGraphicsExtractor g, String q, int x, int y, int w, int h) {
		if (repite) {
			return false;
		}
		repite = true;
		g.blitSprite(RenderPipelines.GUI_TEXTURED, Identifier.withDefaultNamespace(q), x, y, w, h, ARGB.color(105, 0xFFFFFFFF));
		repite = false;
		return true;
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
			q.borde(2 * a, 2 * b, 2 * lado, 2 * lado, lado > 18 ? 8 : 6.4F, this.estacion.fina() ? 2 * q.hilo() : 2, 0xFFFFFFFF);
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
