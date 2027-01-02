package gg.calvos.craft.cliente;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.cursor.CursorTypes;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.Marca;
import gg.calvos.craft.Precio;
import gg.calvos.craft.mixin.EditBoxAccessor;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.dialog.DialogConnectionAccess;
import net.minecraft.client.gui.screens.dialog.DialogControlSet;
import net.minecraft.client.gui.screens.dialog.DialogScreen;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.dialog.MultiActionDialog;
import net.minecraft.server.dialog.body.DialogBody;
import net.minecraft.server.dialog.body.ItemBody;
import net.minecraft.server.dialog.body.PlainMessage;
import net.minecraft.util.ARGB;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Las ventanas del servidor con el diseño de CalvosCraft. Son las del propio Minecraft (juego/Ventanas.java): aquí solo cambia cómo se dibujan,
 * y lo que hace cada botón sigue siendo cosa del juego. Sin el modpack se ven las originales.
 */
public final class VentanaPropia extends DialogScreen<MultiActionDialog> {
	static final int BLANCO = 0xFFF4F7FF, ORO = 0xFFFFCC4D, VERDE = 0xFF58C47A, CORAL = 0xFFF77575, TINTA = 0xFF3E2608, LILA = 0xFFDFB6FF;
	/** Lo que se oscurece el juego detrás de una ventana. */
	public static final int VELO = 0x8C0A1022;
	private static final int PELIGRO = 0xFF5A2430, PELIGRO2 = 0xFF7A3040, ROJO = 0xFFB23A3E, ROJO2 = 0xFF7E2430;
	/** Los de la ventana que se está dibujando: cambian con su tema (Tinte). */
	static int PANEL, PANEL2, CARTA, CARTA2, HUNDIDA, AZUL, AZUL2, BARRA, BARRA2, LINEA, OTRO, OTRO2, FILO, FILO_BOTON, SUAVE, APAGADO, CIELO, ACOMPANA;

	static {
		tintar(Tinte.AZUL);
	}

	static void tintar(Tinte t) {
		Tinte botones = t == Tinte.ALERTA ? Tinte.AZUL : t;
		PANEL = t.panel;
		PANEL2 = t.panel2;
		CARTA = t.carta;
		CARTA2 = t.carta2;
		HUNDIDA = t.hundida;
		AZUL = t.cabecera;
		AZUL2 = t.cabecera2;
		BARRA = t.barra;
		BARRA2 = t.barra2;
		LINEA = t.linea;
		OTRO = botones.boton;
		OTRO2 = botones.boton2;
		FILO = t.filo;
		FILO_BOTON = botones.filo;
		SUAVE = t.suave;
		APAGADO = t.apagado;
		CIELO = t.cielo;
		ACOMPANA = t.acompana;
	}

	// ---- Las formas que comparten todas ----

	/** El panel, con su sombra y su marco. */
	static void marco(Pintor p, float x, float y, float w, float h) {
		p.caja(x - 3, y + 4, w + 6, h + 4, 18, 0x66000000);
		p.caja(x - 2, y - 2, w + 4, h + 4, 16, FILO, ARGB.srgbLerp(.55F, FILO, PANEL2), false);
		p.caja(x, y, w, h, 14, PANEL, PANEL2, false);
	}

	/** La cabecera con el paisaje de su tema. @param cual el nombre de la escena, y su medida */
	static void cabecera(Pintor p, float x, float y, float w, float h, String cual, int ancho, int alto) {
		cabecera(p, x, y, w, h, cual, ancho, alto, x);
	}

	/** @param libre dónde acaban las letras: el paisaje no se cruza con ellas, asoma después poco a poco */
	static void cabecera(Pintor p, float x, float y, float w, float h, String cual, int ancho, int alto, float libre) {
		p.caja(x, y, w, h, 14, AZUL, AZUL2, true);
		p.caja(x, y + h - 15, w, 15, 0, AZUL, AZUL2, true);
		p.imagenDe("escena/brillo", x + w * .58F - 210, y - 40, 420, 200, ARGB.color(46, BARRA));
		p.caja(x + 14, y + 1, w - 28, 1, 0, 0x40FFFFFF);
		if (cual == null) {
			return;
		}
		String escena = cual.indexOf('/') < 0 ? "escena/" + cual : cual;
		float desde = libre + 10, sobra = x + w - desde;
		if (desde <= x + w - ancho || libre <= x) {
			paisaje(p, x, y, w, h, escena, x + w - ancho, ancho, alto);
		} else if (sobra > 60) {
			p.recortar(desde, y, sobra, h);
			p.imagenDe(escena, x + w - ancho, y + h - alto, ancho, alto, 0xFFFFFFFF);
			float funde = Math.min(90, sobra);
			p.caja(desde - 2, y + 2, funde + 2, h - 2, 0, ARGB.srgbLerp((desde - x) / w, AZUL, AZUL2), ARGB.color(0, ARGB.srgbLerp((desde + funde - x) / w, AZUL, AZUL2)), true);
			p.sinRecortar();
		}
	}

	/** El paisaje de una cabecera, desde el punto que se pida. Si es más ancho que ella, sin salirse. */
	static void paisaje(Pintor p, float x, float y, float w, float h, String cual, float desde, int ancho, int alto) {
		boolean sale = desde < x || desde + ancho > x + w;
		if (sale) {
			p.recortar(x, y, w, h);
		}
		p.imagenDe(cual, desde, y + h - alto, ancho, alto, 0xFFFFFFFF);
		if (sale) {
			p.sinRecortar();
		}
	}

	/** Debajo de la cabecera: su filo de luz y la sombra que echa en el panel. */
	static void bajoCabecera(Pintor p, float x, float y, float w) {
		p.caja(x, y, w, 14, 0, 0x50000000, 0x00000000, false);
		p.caja(x, y - 1, w, 1.5F, 0, FILO);
	}

	/** Una tarjeta en relieve. @param sobre y hundido, de 0 a 1 */
	static void tarjeta(Pintor p, float x, float y, float w, float h, int color, int claro, int filo, float sobre, float hundido) {
		float baja = 2 * hundido;
		p.caja(x, y + 1, w, h + 2, 10, 0x55000000);
		p.caja(x, y + baja, w, h - baja, 10, ARGB.srgbLerp(.38F, color, 0xFF000000));
		float alto = h - 3;
		p.caja(x, y + baja, w, alto, 10, ARGB.srgbLerp(sobre, ARGB.srgbLerp(.45F, color, claro), ARGB.srgbLerp(.12F, claro, 0xFFFFFFFF)), ARGB.srgbLerp(sobre, color, claro), false);
		p.caja(x + 9, y + baja + 1, w - 18, 1, 0, 0x2EFFFFFF);
		p.borde(x, y + baja, w, alto, 10, sobre > .02F ? 1.5F : 1, ARGB.srgbLerp(sobre, ARGB.srgbLerp(.5F, color, filo), filo));
	}

	/** Un botón macizo, con su canto. */
	static void macizo(Pintor p, float x, float y, float w, float h, int arriba, int abajo, int filo, float sobre, float hundido) {
		float baja = 2 * hundido, luz = .16F * sobre;
		p.caja(x, y + baja, w, h - baja, 8, ARGB.srgbLerp(.45F, abajo, 0xFF000000));
		p.caja(x, y + baja, w, h - 3, 8, ARGB.srgbLerp(luz, arriba, 0xFFFFFFFF), ARGB.srgbLerp(luz, abajo, 0xFFFFFFFF), false);
		p.borde(x, y + baja, w, h - 3, 8, 1, ARGB.srgbLerp(sobre, filo, 0xFFFFFFFF));
	}

	static void dorado(Pintor p, float x, float y, float w, float h, float sobre, float hundido) {
		macizo(p, x, y, w, h, 0xFFFFDC7C, 0xFFF2AE38, 0xFFFFEDB4, sobre, hundido);
	}

	/** El color del hueco del precio, según el de su botón; en los que no son de estos, {@link #SOMBRA}. */
	static final int EN_ORO = 0xFF3B240A, EN_VERDE = 0xFF12351F, EN_GRIS = 0xFF23263A, SOMBRA = 0x96060A1C;
	/** Lo que queda entre ese hueco y el filo del botón. */
	private static final float ORILLA = 5;

	/** El precio de un botón, a la derecha y en su propio hueco, como las monedas de la cabecera. @param der dónde acaba @return lo que ocupa */
	static float precio(Pintor p, String letra, String t, float der, float y, float h, int fondo, float hundido) {
		float w = p.mide(letra, t) + 22, alto = h - 3 - 2 * ORILLA, arriba = y + ORILLA + 2 * hundido;
		p.caja(der - ORILLA - w, arriba, w, alto, 6, fondo);
		p.borde(der - ORILLA - w, arriba, w, alto, 6, 1, 0x38000000);
		p.texto(letra, t, der - ORILLA - w + 11, arriba + alto / 2 + baja(letra), 0xFFFFF3D6);
		return w + ORILLA;
	}

	/** Lo que dice un botón macizo, en el medio. Si lleva precio, es un dato aparte ({@link Precio#boton}). */
	static void rotulo(Pintor p, String letra, String t, float x, float y, float w, float h, int color, int fondo, float hundido) {
		String[] q = Precio.partes(t);
		float base = y + (h - 3) / 2 + baja(letra) + 2 * hundido;
		if (q == null) {
			p.centrado(letra, t, x + w / 2, base, w - 20, color);
			return;
		}
		float libre = w - precio(p, letra, q[1], x + w, y, h, fondo, hundido);
		p.centrado(letra, q[0], x + libre / 2, base, libre - 16, color);
	}

	/** De la mitad de un botón a la base de sus letras. */
	private static float baja(String letra) {
		return letra.endsWith("_10") ? 3.7F : 4.8F;
	}

	/** Donde se lee algo que no se pulsa: metido hacia dentro. */
	static void hueco(Pintor p, float x, float y, float w, float h) {
		p.caja(x, y, w, h, 9, ARGB.srgbLerp(.35F, HUNDIDA, 0xFF000000), HUNDIDA, false);
		p.borde(x, y, w, h, 9, 1, ARGB.srgbLerp(.35F, HUNDIDA, LINEA));
	}

	/** Una figura con su resplandor detrás y su sombra en el suelo. */
	static void posada(Pintor p, String figura, float cx, float cy, float lado, float sobre) {
		int halo = Math.round(lado * 1.75F), real = Math.round(lado + 4 * sobre);
		p.imagenDe("escena/brillo", cx - halo / 2F, cy - halo / 2F, halo, halo, ARGB.color(Math.round(62 + 60 * sobre), BARRA));
		p.imagenDe("escena/brillo", cx - lado * .5F, cy + lado * .30F, Math.round(lado), Math.round(lado * .34F), 0xA0000000);
		p.figura(figura, cx - real / 2F, cy - real / 2F - 2 * sobre, real);
	}

	/** El nombre de una sección, con una línea que se pierde hacia la derecha. */
	static void seccion(Pintor p, String t, float x, float base, float w) {
		p.caja(x, base - 10, 3, 12, 1.5F, ORO);
		p.texto("gruesa_13", t, x + 10, base, CIELO);
		float n = p.mide("gruesa_13", t) + 20;
		if (w > n + 10) {
			p.caja(x + n, base - 5, w - n, 1, 0, LINEA, ARGB.color(0, LINEA), true);
		}
	}

	/** El de la casilla de buscar. Se crea al usarlo: antes de entrar en un mundo, los objetos de Minecraft no existen. */
	private static ItemStack catalejo;
	/** Cuándo se vio una por última vez: de una a otra se pasa sin fundido, que parpadearía. */
	private static long ultima;
	/** Lo que se espera a la ventana siguiente, en milisegundos. A lo de un menú con objetos el servidor contesta siempre, aunque sea para cerrarlo. Si lo que llega es un mensaje del chat, ya no hay más que esperar: la ventana, si la hubiera, vendría con él. */
	private static final int ESPERA = 700, CONTESTA = 4000, DICHO = 120;

	private final MultiActionDialog datos;
	private final Map<String, String> marcas;
	/** Si es «Mi perfil», quien reparte sus botones en pestañas; si no, null. */
	private final PerfilPropio perfil;
	private final PasaportePropio pasaporte;
	/** Si es un apartado de «Mi colección», su escenario y su lista; si no, null. */
	private final VitrinaPropia vitrina;
	/** Si se elige a un jugador, la lista que cambia mientras se escribe; si no, null. */
	private BusquedaPropia busqueda;
	private DialogControlSet controles;
	private final Tinte tinte;
	private List<Casilla> casillas;
	/** Las que añade la propia ventana. */
	private final List<Casilla> propias = new ArrayList<>();
	private List<Boton> botones;
	private Boton salida;
	private final long abierta = Util.getMillis();
	/** Sale en el sitio de otra pantalla: sin fundido. */
	private final boolean seguida = Minecraft.getInstance().gui.screen() != null;
	/** Cuándo se ha pedido algo al servidor, o 0. */
	private long pedido;
	/** Se está pidiendo ahora mismo: el juego vuelve a poner esta pantalla, y eso no es volver a ella. */
	private boolean pidiendo;
	private int paciencia = ESPERA;
	private long antes = abierta;
	private float paso;
	private float baja, quiere, tope;
	private Boton pulsado;
	private Casilla escribe;
	/** La barra de desplazamiento: dónde está, cuánto recorre y por dónde se ha cogido. */
	private float barraX, barraY, barraH, recorrido, agarre = -1;
	private String nota;
	private float unidad = 1;
	/** Donde se dibuja este fotograma y, en las unidades del Pintor, dónde está el ratón. */
	GuiGraphicsExtractor lienzo;
	float ratonX, ratonY;
	/** Dónde estaba el ratón al abrirla: Minecraft lo deja en el centro, encima de una pieza cualquiera. Hasta que se mueve no señala nada. */
	private int quietoX = Integer.MIN_VALUE, quietoY;
	private boolean apunta;
	/** Dónde está el panel, para saber qué queda fuera. */
	private float panelX, panelY, panelW, panelH;

	public static boolean es(MultiActionDialog d) {
		return !Marca.leer(d.common().title()).isEmpty();
	}

	public VentanaPropia(Screen anterior, MultiActionDialog datos, DialogConnectionAccess conexion) {
		super(null, datos, conexion); // Al cerrarla se ve el juego. Adonde se vuelve es cosa del servidor: juego/Camino.java.
		this.datos = datos;
		this.marcas = Marca.leer(datos.common().title());
		this.tinte = this.marcas.containsKey("peligro") || plano(datos.common().title()).startsWith("¿Seguro") ? Tinte.ALERTA : Tinte.por(this.marcas.get("figura"));
		this.perfil = this.marcas.containsKey("perfil") ? new PerfilPropio(this, this.marcas) : null;
		this.pasaporte = this.marcas.containsKey("pasaporte") ? new PasaportePropio(this, this.marcas) : null;
		VitrinaPropia v = null;
		try {
			v = VitrinaPropia.de(this, this.marcas);
		} catch (RuntimeException | LinkageError e) { // Con un dato que no se entiende, la ventana de siempre.
			CalvosCraft.LOG.error("No se ha podido preparar la ventana «{}»", plano(datos.common().title()), e);
		}
		this.vitrina = v;
	}

	List<Boton> botones() {
		return this.botones;
	}

	/** Si el ratón señala lo que tiene debajo. */
	boolean apunta() {
		return this.apunta;
	}

	/** Los milisegundos que lleva abierta. */
	long lleva() {
		return Util.getMillis() - this.abierta;
	}

	/** Los puntos de la interfaz que ocupa cada unidad del Pintor. */
	float medida() {
		return this.unidad;
	}

	BusquedaPropia busqueda() {
		return this.busqueda;
	}

	Boton boton(ActionButton a) {
		return new Boton(a, this.controles.bindAction(a.action()));
	}

	/** Una casilla que no manda el servidor: sin su nombre encima y con una pista dentro. El cursor queda al final. */
	Casilla casilla(String pista, String texto, int letras) {
		EditBox e = new EditBox(this.font, 0, 0, 0, 0, Component.literal(pista));
		e.setMaxLength(letras);
		e.setValue(texto);
		Casilla c = new Casilla(e);
		c.pista = pista;
		this.propias.add(c);
		return c;
	}

	/** Otros botones, sin perder por dónde se iba escribiendo. */
	void cambiar(List<Boton> otros) {
		this.botones = otros;
		this.repositionElements();
	}

	// ---- Lo que da el juego ----

	@Override
	protected void populateBodyElements(LinearLayout lista, DialogControlSet controles, MultiActionDialog d, DialogConnectionAccess conexion) {
		this.controles = controles;
		this.casillas = new ArrayList<>();
		lista.visitWidgets(w -> {
			if (w instanceof EditBox c) {
				this.casillas.add(new Casilla(c));
			}
		});
		this.botones = new ArrayList<>();
		for (ActionButton a : d.actions()) {
			this.botones.add(this.boton(a));
		}
		this.busqueda = this.marcas.containsKey("busca") && !this.casillas.isEmpty() ? new BusquedaPropia(this, this.marcas.get("busca"), this.botones) : null;
		this.salida = d.exitAction().map(this::boton).orElse(null);
		if (this.busqueda == null && !this.casillas.isEmpty() && !this.sueltos().isEmpty() && !this.sueltos().getFirst().peligro) {
			this.sueltos().getFirst().principal = true;
		}
		this.casillas.addAll(this.propias);
	}

	@Override
	protected void updateHeaderAndFooter(HeaderAndFooterLayout l, DialogControlSet controles, MultiActionDialog d, DialogConnectionAccess conexion) {
	}

	/** Los del juego no se añaden: solo los nuestros. */
	@Override
	protected <T extends GuiEventListener & Renderable & NarratableEntry> T addRenderableWidget(T w) {
		return w;
	}

	@Override
	protected void repositionElements() {
		GuiEventListener foco = this.getFocused();
		this.clearWidgets();
		this.casillas.forEach(c -> this.addWidget(c.caja));
		this.botones.forEach(this::addWidget);
		if (this.salida != null) {
			this.addWidget(this.salida);
		}
		this.setFocused(foco != null ? foco : this.casillas.isEmpty() ? null : this.casillas.getFirst().caja);
	}

	/** Lo que se pide al servidor suele abrir otra ventana, que tarda un instante en llegar. Mientras tanto se sigue viendo esta: si se cerrara ya, asomaría la pantalla de detrás. */
	@Override
	public void runAction(Optional<ClickEvent> que, DialogAction despues) {
		if (this.pedido != 0) {
			if (que.isEmpty()) {
				this.cerrar();
			}
			return;
		}
		boolean espera = despues == DialogAction.CLOSE && que.isPresent() && (que.get() instanceof ClickEvent.RunCommand || que.get() instanceof ClickEvent.Custom);
		this.pedido = espera ? Util.getMillis() : 0;
		this.paciencia = this.marcas.containsKey("menu") ? CONTESTA : ESPERA;
		this.pidiendo = espera;
		super.runAction(que, espera ? DialogAction.NONE : despues);
		this.pidiendo = false;
	}

	/** Escape la cierra, aunque su botón sea el de volver. Si su botón hace otra cosa, como decir que no, también la hace. */
	@Override
	public void onClose() {
		if (this.pedido != 0 || this.salida != null && this.salida.marcas.containsKey("volver")) {
			this.cerrar();
		} else {
			super.onClose();
		}
	}

	/** El que le ha dado el servidor, o null. */
	String numero() {
		return this.marcas.get("n");
	}

	/** Al volver a ella desde otra pantalla, lo que se había pedido ya ha llegado. */
	@Override
	public void added() {
		super.added();
		if (!this.pidiendo) {
			this.pedido = 0;
		}
	}

	/** Ha llegado un mensaje al chat: si era la respuesta a un botón de esta, no va a abrirse nada más. */
	static void hanDicho() {
		if (Minecraft.getInstance().gui.screen() instanceof VentanaPropia v && v.pedido != 0 && v.paciencia == ESPERA) {
			v.paciencia = (int) Math.min(ESPERA, Util.getMillis() - v.pedido + DICHO);
		}
	}

	private void cerrar() {
		this.minecraft.gui.setScreen(null);
	}

	@Override
	public void tick() {
		super.tick();
		if (this.pedido != 0 && Util.getMillis() - this.pedido > this.paciencia) {
			this.cerrar();
			return;
		}
		if (this.busqueda != null) {
			this.busqueda.tic(this.casillas.getFirst().caja);
		}
	}

	// ---- Ratón y teclado ----

	/** Intro en una casilla hace lo del botón principal. */
	@Override
	public boolean keyPressed(KeyEvent e) {
		if ("novedades".equals(this.marcas.get("figura")) && TeclaNovedades.es(e)) {
			this.onClose();
			return true;
		}
		if (this.perfil != null && CalvosCraftCliente.esPerfil(e)) {
			this.onClose();
			return true;
		}
		if (this.getFocused() instanceof EditBox && (e.key() == InputConstants.KEY_RETURN || e.key() == InputConstants.KEY_NUMPADENTER)) {
			if (this.vitrina != null && this.vitrina.intro()) {
				return true;
			}
			if (this.busqueda != null) {
				this.busqueda.intro(this.casillas.getFirst().caja);
				return true;
			}
			Boton b = this.sueltos().stream().filter(q -> q.principal).findFirst().orElse(null);
			if (b != null) {
				b.playDownSound(this.minecraft.getSoundManager());
				b.onPress(e);
				return true;
			}
		}
		return super.keyPressed(e);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
		if (this.vitrina != null && this.vitrina.arrastrar((float) dx / this.unidad, (float) dy / this.unidad)) {
			return true;
		}
		if (this.escribe != null) {
			this.escribe.apuntar(e.x(), true);
			return true;
		}
		if (this.agarre >= 0) {
			this.quiere = this.baja = Math.clamp(((float) e.y() / this.unidad - this.agarre) * this.tope / Math.max(1, this.recorrido), 0, this.tope);
			return true;
		}
		return super.mouseDragged(e, dx, dy);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent e, boolean doble) {
		for (Boton b : this.todos()) {
			if (e.button() == InputConstants.MOUSE_BUTTON_LEFT && b.isMouseOver(e.x(), e.y())) {
				this.pulsado = b;
				b.playDownSound(this.minecraft.getSoundManager());
				return true;
			}
		}
		this.setFocused(null);
		for (Casilla c : this.casillas) {
			if (e.button() == InputConstants.MOUSE_BUTTON_LEFT && c.caja.isMouseOver(e.x(), e.y())) {
				this.setFocused(c.caja);
				if (c.secreta && e.x() > c.caja.getRight() - 34 * this.unidad) {
					c.oculta = !c.oculta;
				} else if (doble) {
					c.caja.moveCursorToEnd(false);
					c.caja.setHighlightPos(0);
				} else {
					c.apuntar(e.x(), e.hasShiftDown());
					this.escribe = c;
				}
				return true;
			}
		}
		float x = (float) e.x() / this.unidad, y = (float) e.y() / this.unidad;
		if (this.vitrina != null && this.vitrina.coger(x, y)) {
			return true;
		}
		if (this.perfil != null && this.perfil.cerrarAvisos(x, y)) {
			return true;
		}
		if (this.tope > .5F && Math.abs(x - this.barraX - 2) < 7 && y >= this.barraY && y <= this.barraY + this.barraH) {
			float largo = this.barraH - this.recorrido, sitio = this.barraY + this.recorrido * this.baja / this.tope;
			this.agarre = y >= sitio && y <= sitio + largo ? y - this.recorrido * this.baja / this.tope : this.barraY + largo / 2;
			return true;
		}
		if (e.button() == InputConstants.MOUSE_BUTTON_LEFT && this.panelW > 0 && (x < this.panelX || x > this.panelX + this.panelW || y < this.panelY || y > this.panelY + this.panelH)) {
			this.pulsarFuera();
			return true;
		}
		return super.mouseClicked(e, doble);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent e) {
		Boton b = this.pulsado;
		this.pulsado = null;
		this.escribe = null;
		this.agarre = -1;
		if (this.vitrina != null) {
			this.vitrina.soltar();
		}
		if (b != null) {
			if (b.isMouseOver(e.x(), e.y())) {
				b.onPress(e);
			}
			return true;
		}
		return super.mouseReleased(e);
	}

	@Override
	public boolean mouseScrolled(double x, double y, double dx, double dy) {
		this.ratonX = (float) x / this.unidad; // Puede haberse movido desde el último fotograma.
		this.ratonY = (float) y / this.unidad;
		if (this.vitrina != null && this.vitrina.rueda((float) dy)) {
			return true;
		}
		this.quiere = Math.clamp(this.quiere - (float) dy * 36, 0, this.tope);
		return true;
	}

	/** Cierra la ventana, salvo las de acceso y las que tengan algo a medio escribir. */
	private void pulsarFuera() {
		if (this.shouldCloseOnEsc() && this.casillas.stream().allMatch(c -> c.caja.getValue().isEmpty())) {
			this.onClose();
		}
	}

	private List<Boton> todos() {
		List<Boton> l = new ArrayList<>(this.botones);
		if (this.salida != null) {
			l.add(this.salida);
		}
		return l;
	}

	// ---- Dibujo ----

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int x, int y, float a) {
		this.extractBlurredBackground(g);
		this.minecraft.gui.hud.extractDeferredSubtitles();
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int raton, int ratonY, float a) {
		long ahora = Util.getMillis();
		this.paso = Math.min(1, (ahora - this.antes) / 90F);
		this.antes = ahora;
		this.baja += (this.quiere - this.baja) * Math.min(1, this.paso * 1.4F);
		this.nota = null;
		if (this.quietoX == Integer.MIN_VALUE) {
			this.quietoX = raton;
			this.quietoY = ratonY;
			this.apunta = this.vitrina == null || this.vitrina.sigue;
		}
		this.apunta |= raton != this.quietoX || ratonY != this.quietoY;
		boolean otro = this.agarre >= 0 || !this.apunta; // Si hay uno sobre otro, solo se ilumina el primero, que es el que recibe el clic.
		for (Boton b : this.todos()) {
			boolean encima = !otro && b.isMouseOver(raton, ratonY);
			otro |= encima;
			if (encima && b.cortado) {
				this.nota = b.ayuda;
			}
			b.sobre += ((encima || b.isFocused() ? 1 : 0) - b.sobre) * this.paso;
			b.hundido += ((this.pulsado == b && encima ? 1 : 0) - b.hundido) * Math.min(1, this.paso * 2);
			if (this.vitrina != null && this.vitrina.elegida != null) {
				float e = this.vitrina.es(b) ? 1 : 0;
				b.elegido = b.elegido < 0 ? e : b.elegido + (e - b.elegido) * this.paso;
			}
			if (encima) {
				g.requestCursor(CursorTypes.POINTING_HAND);
			}
		}
		Pintor p = new Pintor(g);
		this.unidad = p.unidad();
		this.lienzo = g;
		this.ratonX = raton / this.unidad;
		this.ratonY = ratonY / this.unidad;
		if (!this.seguida && this.abierta - ultima > 600) {
			float t = Math.min(1, (ahora - this.abierta) / 160F);
			p.alfa = 1 - (1 - t) * (1 - t);
		}
		if (ahora - this.abierta > 600) {
			ultima = ahora;
		}
		this.panel(p);
		if (this.nota != null) {
			this.nota(p, ratonY / this.unidad);
		}
		p.fin();
	}

	/** El texto que acompaña al principal: algo menos claro, pero cómodo de leer. */

	static String plano(Component c) {
		return c.getString().strip();
	}

	/** Lo que ocupa a lo ancho: lo justo para lo que lleva. */
	private int ancho(Pintor p) {
		if (this.agrupada()) {
			return Math.min(p.ancho - 32, 760);
		}
		if (this.busqueda != null) {
			return Math.min(p.ancho - 32, 640);
		}
		boolean tarjetas = this.columnas() > 1 && this.sueltos().stream().anyMatch(Boton::conDibujo);
		boolean datos = this.datos.common().body().stream().anyMatch(b -> b instanceof PlainMessage m && (Marca.leer(m.contents()).containsKey("tabla") || Marca.leer(m.contents()).containsKey("cifras")));
		if (this.datos.common().body().stream().anyMatch(b -> b instanceof PlainMessage m && Marca.leer(m.contents()).containsKey("podio"))) {
			return Math.min(p.ancho - 32, 560);
		}
		if (this.marcas.containsKey("maquina")) {
			return Math.min(p.ancho - 32, 740);
		}
		return Math.min(p.ancho - 32, this.columnas() > 2 && tarjetas ? 800 : tarjetas || datos || this.sueltos().size() > 8 ? 640 : 480);
	}

	/** Con muchas tarjetas, tres por fila aunque la ventana original lleve dos. */
	private int columnas() {
		List<Boton> l = this.sueltos();
		return this.datos.columns() == 2 && l.size() > 12 && l.getFirst().conDibujo() && this.sitio >= 832 ? 3 : this.datos.columns();
	}

	private int sitio = 960;

	/** El panel de la lista de jugadores, con la cabecera azul. */
	private void panel(Pintor p) {
		tintar(this.tinte);
		this.pintarPanel(p);
	}

	private void pintarPanel(Pintor p) {
		this.sitio = p.ancho;
		if (this.perfil != null || this.pasaporte != null || this.vitrina != null) {
			p.caja(0, 0, p.ancho, p.alto, 0, VELO);
			float[] q;
			try {
				q = this.perfil != null ? this.perfil.pintar(p, this.salida) : this.vitrina != null ? this.vitrina.pintar(p, this.salida) : this.pasaporte.pintar(p, this.salida);
			} catch (RuntimeException | LinkageError e) { // Un dato que no se entiende quita la ventana, no cierra el juego.
				CalvosCraft.LOG.error("No se ha podido dibujar la ventana «{}»", plano(this.getTitle()), e);
				this.minecraft.execute(this::onClose);
				return;
			}
			this.panelX = q[0];
			this.panelY = q[1];
			this.panelW = q[2];
			this.panelH = q[3];
			return;
		}
		int ancho = this.ancho(p), cab = 52, m = 16;
		List<Pieza> cuerpo = this.cuerpo(p, ancho - 2 * m);
		float pie = this.paginas() ? 44 : 0, sobra = cab + m + alto(cuerpo, 10) + m + pie - (p.alto - 32);
		if (sobra > 0) {
			// En una pantalla baja, las filas con dibujos se juntan antes que esconder los botones.
			cuerpo.forEach(q -> {
				if (q instanceof Tabla t) {
					t.apretar(sobra);
				}
			});
			float queda = cab + m + alto(cuerpo, 10) + m + pie - (p.alto - 32);
			cuerpo.forEach(q -> { // El tablero de premios, la mitad de lo que falte; el resto, el cartel, que va detrás.
				if (q instanceof TableroPremios t) {
					t.apretar(queda / 2);
				}
			});
			float falta = cab + m + alto(cuerpo, 10) + m + pie - (p.alto - 32);
			cuerpo.forEach(q -> {
				if (q instanceof Cartel c) {
					c.apretar(falta);
				}
			});
		}
		float alto = alto(cuerpo, 10), total = Math.min(p.alto - 32, cab + m + alto + m + pie);
		float x = Math.round((p.ancho - ancho) / 2F), y = Math.round((p.alto - total) / 2F);
		this.panelX = x;
		this.panelY = y;
		this.panelW = ancho;
		this.panelH = total;
		p.caja(0, 0, p.ancho, p.alto, 0, VELO);
		String figura = this.marcas.get("figura"), maquina = this.marcas.get("maquina");
		boolean alerta = this.tinte == Tinte.ALERTA && !this.marcas.containsKey("peligro");
		boolean boton = this.salida != null && !this.salidaAbajo(), volver = boton && this.salida.marcas.containsKey("volver");
		float tx = x + 20 + (volver ? 34 : 0), cabe = ancho - 40 - (boton ? 34 : 0);
		int ocupa = alerta || figura != null && maquina == null ? 60 : maquina != null ? 66 : 0;
		String nombre = p.recortar("gruesa_18", plano(this.title), cabe - ocupa), placa = this.marcas.get("placa");
		float acaba = tx + ocupa + p.mide("gruesa_18", nombre) + (placa == null ? 0 : 24 + p.mide("gruesa_13", placa));
		marco(p, x, y, ancho, total);
		cabecera(p, x, y, ancho, cab, this.tinte.escena == null ? null : maquina != null ? "suerte/cabecera_" + maquina : this.tinte.escena + "_c", Math.min(420, ancho), 52, acaba);
		bajoCabecera(p, x, y + cab, ancho);
		if (boton) {
			this.redondo(p, this.salida, volver ? "flecha" : "cerrar", volver ? x + 12 : x + ancho - 40, y + 12, 28);
		}
		if (alerta) {
			p.imagenDe("ventana/alerta", tx - 6, y - 8, 56, 0xFFFFFFFF);
		} else if (maquina != null) {
			p.imagenDe("suerte/maquina_" + maquina, tx - 14, y + cab - 82, 82, 0xFFFFFFFF); // De pie en la cabecera, asomando por encima del panel.
		} else if (figura != null) {
			posada(p, figura, tx + 22, y + 18, 60, 0); // Asoma un poco por encima del panel.
		}
		tx += ocupa;
		p.texto("gruesa_18", nombre, tx, y + cab / 2F + 6, 0xFFFFFFFF);
		if (placa != null) {
			float px = tx + p.mide("gruesa_18", nombre) + 12;
			p.caja(px, y + cab / 2F - 9, 1, 18, 0, 0x80FFFFFF);
			p.texto("gruesa_13", placa, px + 12, y + cab / 2F + 5, ORO);
		}
		this.desplazable(p, cuerpo, x + m, y + cab + m, ancho - 2 * m, total - cab - m - (pie > 0 ? pie : m), 10);
		if (pie > 0) {
			p.caja(x + m, y + total - pie, ancho - 2 * m, 1, 0, LINEA);
			this.pie(p, x + m, y + total - pie / 2 + .5F, ancho - 2 * m);
		}
	}

	/** La ayuda entera de un botón, si no cabe en él. */
	private void nota(Pintor p, float y) {
		float der = this.panelX + this.panelW;
		if (Etiqueta.cabe(p, this.panelX, der)) {
			Etiqueta.junto(p, List.of(Component.literal(this.nota)), this.panelX, der, y);
			return;
		}
		// Sin sitio a los lados, en la cabecera, a la derecha del título: nunca encima de los demás botones.
		Parrafo t = new Parrafo(p, Component.literal(this.nota), this.panelW - 60);
		boolean aspa = this.salida != null && !this.salidaAbajo() && !this.salida.marcas.containsKey("volver");
		float w = t.ancho() + 24, h = t.alto() + 12, x = Math.max(this.panelX + 14, der - w - (aspa ? 50 : 14));
		y = Math.max(6, this.panelY + Math.min(26 - h / 2, 46 - h));
		Etiqueta.caja(p, x, y, w, h);
		t.pintar(p, x + 12, y + 5, w);
	}

	private boolean paginas() {
		return this.marcas.containsKey("pagina");
	}

	private Boton pagina(String cual) {
		return this.botones.stream().filter(b -> b.marcas.containsKey(cual)).findFirst().orElse(null);
	}

	private List<Boton> sueltos() {
		return this.botones.stream().filter(b -> !b.marcas.containsKey("anterior") && !b.marcas.containsKey("siguiente") && !b.trozos.isEmpty()).toList();
	}

	/** Con muchas opciones, van repartidas por temas. */
	private boolean agrupada() {
		return this.botones.stream().anyMatch(b -> b.marcas.containsKey("grupo"));
	}

	/** Página anterior, en cuál estamos y siguiente. */
	private void pie(Pintor p, float x, float centro, float w) {
		String[] q = this.marcas.get("pagina").split("/");
		p.texto("fina_12", this.marcas.getOrDefault("cuantos", ""), x, centro + 4, APAGADO);
		String t = q[0] + " de " + q[1];
		float medio = p.mide("gruesa_13", t), der = x + w;
		for (String cual : new String[] {"siguiente", "anterior"}) {
			Boton b = this.pagina(cual);
			float bx = der - 28;
			if (b != null) {
				this.redondo(p, b, cual.equals("siguiente") ? "siguiente" : "volver", bx, centro - 14, 28);
			} else {
				p.caja(bx, centro - 14, 28, 28, 8, HUNDIDA);
				p.icono(cual.equals("siguiente") ? "siguiente" : "volver", bx + 14, centro, 12, 0xFF3D4D78);
			}
			der = bx - 12;
			if (cual.equals("siguiente")) {
				p.texto("gruesa_13", t, der - medio, centro + 4.5F, BLANCO);
				der -= medio + 12;
			}
		}
	}

	/** Un botón cuadrado que es solo un icono. */
	private void redondo(Pintor p, Boton b, String icono, float x, float y, int lado) {
		this.colocar(b, x, y, lado, lado);
		float h = b.hundido;
		if (b.marcas.containsKey("siguiente") || b.marcas.containsKey("anterior")) {
			macizo(p, x, y, lado, lado, OTRO, OTRO2, FILO_BOTON, b.sobre, h);
		} else {
			p.caja(x + h, y + h, lado - 2 * h, lado - 2 * h, 8, ARGB.srgbLerp(b.sobre, 0x70081024, 0xB0081024));
			p.borde(x + h, y + h, lado - 2 * h, lado - 2 * h, 8, 1, ARGB.srgbLerp(b.sobre, 0x30FFFFFF, 0x90FFFFFF));
		}
		p.icono(icono, x + lado / 2F, y + lado / 2F + (b.marcas.containsKey("siguiente") || b.marcas.containsKey("anterior") ? 2 * h - 1.5F : 0), 14, 0xFFFFFFFF);
	}

	private static float alto(List<Pieza> l, float aire) {
		return (float) l.stream().mapToDouble(Pieza::alto).sum() + Math.max(0, l.size() - 1) * aire;
	}

	private void desplazable(Pintor p, List<Pieza> piezas, float x, float y, float w, float h, float aire) {
		float todo = alto(piezas, aire);
		this.tope = Math.max(0, todo - h);
		this.quiere = Math.clamp(this.quiere, 0, this.tope);
		this.baja = Math.clamp(this.baja, 0, this.tope);
		boolean barra = this.tope > .5F;
		this.techo = y;
		this.suelo = y + h;
		this.vista = new float[] {x - 4, y, w + 8, h};
		if (barra) {
			p.recortar(x - 4, y, w + 8, h);
		}
		float py = y - this.baja;
		for (Pieza q : piezas) {
			q.pintar(p, x, py, w);
			py += q.alto() + aire;
		}
		this.techo = 0;
		this.suelo = 99999;
		if (barra) {
			p.sinRecortar();
			float largo = Math.max(28, h * h / todo);
			this.barraX = x + w + 5;
			this.barraY = y;
			this.barraH = h;
			this.recorrido = h - largo;
			p.caja(x + w + 5, y, 4, h, 2, 0x40000000);
			p.caja(x + w + 5, y + (h - largo) * this.baja / this.tope, 4, largo, 2, BARRA, BARRA2, false);
		}
	}

	private float techo, suelo = 99999;
	private float[] vista;

	private List<Pieza> cuerpo(Pintor p, float ancho) {
		List<Pieza> todo = new ArrayList<>(), despues = new ArrayList<>();
		for (DialogBody b : this.datos.common().body()) {
			if (b instanceof PlainMessage m) {
				Map<String, String> q = Marca.leer(m.contents());
				List<Pieza> l = q.containsKey("despues") ? despues : todo;
				if (q.containsKey("podio")) {
					List<Component> filas = hijos(m.contents(), "fila");
					l.add(new Podio(filas.stream().limit(3).map(f -> hijos(f, "celda").stream().map(VentanaPropia::plano).toList()).toList(), q.get("tabla").substring(q.get("tabla").lastIndexOf(',') + 1).toLowerCase(Locale.ROOT)));
					if (filas.size() > 3) {
						l.add(new Tabla(p, m.contents(), q.get("tabla").split(","), ancho, 3));
					}
				} else if (q.containsKey("vista") || q.containsKey("maqueta") && TableroPremios.MAQUETAS.contains(q.get("maqueta"))) {
					l.add(new TableroPremios(q.getOrDefault("maqueta", q.get("vista")), q, hijos(m.contents(), "fila").stream().map(f -> hijos(f, "celda")).toList()));
				} else if (q.containsKey("tabla")) {
					l.add(new Tabla(p, m.contents(), q.get("tabla").split(","), ancho, 0));
				} else if (q.containsKey("cartel")) {
					l.add(new Cartel(plano(hijos(m.contents(), "cifra").getFirst().getSiblings().getFirst()).replace(":", "").strip(), Integer.parseInt(q.get("cuanto")), q.getOrDefault("dibujo", q.get("cartel") + "_0_3d"), hijos(m.contents(), "cifras").stream().flatMap(l2 -> hijos(l2, "cifra").stream()).toList()));
				} else if (q.containsKey("cifras")) {
					l.add(new Cifras(hijos(m.contents(), "cifra")));
				} else if (q.containsKey("apartado")) {
					l.add(new Apartado(p, m.contents(), q.get("apartado"), ancho));
				} else if (q.containsKey("barra")) {
					l.add(new Progreso(p, m.contents(), q.get("barra").split("/"), ancho));
				} else if (q.containsKey("alerta")) {
					l.add(new Alerta());
				} else if (logo(m.contents())) {
					l.add(new Logo());
				} else {
					// Lo primero que se lee, más grande; si antes van los datos o no es lo primero, el texto acompaña.
					Parrafo t = new Parrafo(p, q.containsKey("corto") ? Component.literal(q.get("corto")) : m.contents(), ancho, todo.stream().allMatch(q2 -> q2 instanceof Logo || q2 instanceof Alerta || q2 instanceof Aviso) && l == todo ? Peso.GUIA : Peso.DETALLE);
					l.add(t.tono() == CORAL || t.tono() == VERDE ? new Aviso(new Parrafo(p, m.contents(), ancho - 48), t.tono()) : t);
				}
			} else if (b instanceof ItemBody i) {
				todo.add(new Objeto(i.item().create(), i.description().map(d -> new Parrafo(p, d.contents(), ancho - 62)).orElse(null)));
			}
		}
		this.casillas.forEach(todo::add);
		if (this.busqueda != null) {
			todo.add(this.busqueda);
			todo.addAll(despues);
			return todo;
		}
		if (this.agrupada()) {
			todo.add(new Grupos(this.sueltos(), ancho));
			todo.addAll(despues);
			return todo;
		}
		List<Boton> primeros = this.sueltos().stream().filter(b -> !b.marcas.containsKey("discreto")).toList(), otros = this.sueltos().stream().filter(b -> b.marcas.containsKey("discreto")).collect(Collectors.toCollection(ArrayList::new));
		if (this.salidaAbajo()) {
			otros.add(this.salida);
		}
		if (!primeros.isEmpty()) {
			todo.add(new Rejilla(p, primeros, this.columnas(), ancho));
		}
		todo.addAll(despues);
		if (!otros.isEmpty()) {
			todo.add(new Discretos(otros));
		}
		return todo;
	}

	/** El botón que cierra, con su texto debajo de los demás y no como un aspa: en las ventanas que preguntan antes de hacer algo. */
	private boolean salidaAbajo() {
		return this.salida != null && this.salida.marcas.containsKey("abajo");
	}

	private static boolean logo(Component c) {
		return c.getContents() instanceof TranslatableContents t && t.getKey().startsWith("calvoscraft.logo") || c.getSiblings().stream().anyMatch(VentanaPropia::logo);
	}

	private static List<Component> hijos(Component c, String marca) {
		return c.getSiblings().stream().filter(s -> Marca.leer(s).containsKey(marca)).toList();
	}

	// ---- Piezas ----

	interface Pieza {
		float alto();

		void pintar(Pintor p, float x, float y, float w);
	}

	private record Logo() implements Pieza {
		@Override
		public float alto() {
			return 46;
		}

		@Override
		public void pintar(Pintor p, float x, float y, float w) {
			p.imagen("logo", x + (w - 184) / 2, y + 2, 184, 40, 0xFFFFFFFF);
		}
	}

	/** La señal de peligro, enorme, sobre un resplandor rojo que late despacio. */
	private record Alerta() implements Pieza {
		private static final int LADO = 180, HALO = 300;

		@Override
		public float alto() {
			return LADO;
		}

		@Override
		public void pintar(Pintor p, float x, float y, float w) {
			float late = .5F + .5F * (float) Math.sin(Util.getMillis() / 420.0);
			p.imagenDe("ventana/alerta_halo", x + (w - HALO) / 2, y + (LADO - HALO) / 2F, HALO, ARGB.color(Math.round(110 + 110 * late), 0xFFFFFF));
			p.imagenDe("ventana/alerta", x + (w - LADO) / 2, y, LADO, 0xFFFFFFFF);
		}
	}

	/** Un error o algo que ha salido bien: todo el texto en rojo o en verde. */
	private record Aviso(Parrafo texto, int tono) implements Pieza {
		@Override
		public float alto() {
			return this.texto.alto() + 18;
		}

		@Override
		public void pintar(Pintor p, float x, float y, float w) {
			p.caja(x, y, w, this.alto(), 9, ARGB.color(38, this.tono));
			p.borde(x, y, w, this.alto(), 9, 1, ARGB.color(120, this.tono));
			p.icono(this.tono == CORAL ? "error" : "hecho", x + 20, y + this.alto() / 2, 16, this.tono);
			this.texto.pintar(p, x + 36, y + 9, w);
		}
	}

	private record Objeto(ItemStack que, Parrafo texto) implements Pieza {
		@Override
		public float alto() {
			return 50;
		}

		@Override
		public void pintar(Pintor p, float x, float y, float w) {
			hueco(p, x, y, w, 50);
			p.objeto(this.que, x + 27, y + 25, 32);
			if (this.texto != null) {
				this.texto.pintar(p, x + 54, y + 25 - this.texto.alto() / 2, w);
			}
		}
	}

	/** Uno del juego («tnt») o uno nuestro («calvoscraft:premio_monedas»). */
	/** El dibujo de un botón (herramientas/generar_iconos_boton.py), algo mayor que un objeto: lleva aire alrededor. */
	private static void menudo(Pintor p, String cual, float cx, float cy, int lado) {
		int real = Math.round(lado * 1.16F);
		p.imagenDe("boton/" + cual, cx - real / 2F, cy - real / 2F, real, BLANCO);
	}

	static ItemStack objeto(String cual) {
		Identifier id = Identifier.parse(cual);
		ItemStack i = new ItemStack(BuiltInRegistries.ITEM.getOptional(id).orElse(Items.PAPER));
		if (!id.getNamespace().equals("minecraft")) {
			i.set(DataComponents.ITEM_MODEL, id);
		}
		return i;
	}

	/** Un tema con su objeto, su título y una línea por cada cosa que contar. */
	private static final class Apartado implements Pieza {
		private static final int LADO = 58, CABEZA = 34, AIRE = 5;
		private final ItemStack icono;
		private final String titulo;
		private final List<Parrafo> cambios;
		private final Map<String, String> marcas;

		Apartado(Pintor p, Component c, String icono, float ancho) {
			this.icono = objeto(icono);
			this.marcas = Marca.leer(c);
			this.titulo = plano(hijos(c, "titulo").getFirst());
			this.cambios = hijos(c, "cambio").stream().map(q -> new Parrafo(p, q, ancho - LADO - 28)).toList();
		}

		@Override
		public float alto() {
			return CABEZA + VentanaPropia.alto(List.copyOf(this.cambios), AIRE) + 11;
		}

		@Override
		public void pintar(Pintor p, float x, float y, float w) {
			hueco(p, x, y, w, this.alto());
			float largo = Math.max(p.mide("gruesa_15", this.titulo), this.cambios.stream().map(Parrafo::ancho).max(Float::compare).orElse(0F) + 13);
			Fotos.lado(p, this.marcas, x + 1, y + 1, w - 2, this.alto() - 2, x + LADO + largo, x + w, .85F);
			if (this.marcas.containsKey("dibujo")) {
				menudo(p, this.marcas.get("dibujo"), x + LADO / 2F, y + 29, 34);
			} else {
				p.objeto(this.icono, x + LADO / 2F, y + 29, 32);
			}
			p.texto("gruesa_15", this.titulo, x + LADO, y + 24, BLANCO);
			float cy = y + CABEZA;
			for (Parrafo q : this.cambios) {
				p.caja(x + LADO + 1, cy + 6, 4, 4, 2, BARRA);
				q.pintar(p, x + LADO + 13, cy, w);
				cy += q.alto() + AIRE;
			}
		}
	}

	/** Cuánto falta para algo: una barra y, debajo, qué es. */
	private static final class Progreso implements Pieza {
		private final Parrafo texto;
		private final float parte;

		Progreso(Pintor p, Component c, String[] cuanto, float ancho) {
			this.texto = new Parrafo(p, c.getSiblings().getLast(), ancho);
			this.parte = Math.clamp(Float.parseFloat(cuanto[0]) / Math.max(1, Float.parseFloat(cuanto[1])), 0, 1);
		}

		@Override
		public float alto() {
			return 14 + this.texto.alto();
		}

		@Override
		public void pintar(Pintor p, float x, float y, float w) {
			p.caja(x, y, w, 8, 4, HUNDIDA);
			if (this.parte > 0) {
				p.caja(x, y, Math.max(8, w * this.parte), 8, 4, 0xFFF0A429, ORO, true);
			}
			this.texto.pintar(p, x, y + 13, w);
		}
	}

	/** Donde se escribe. El texto, el cursor y la selección los lleva la casilla del juego; aquí se dibuja. */
	final class Casilla implements Pieza {
		private static final int CAJA = 34, ARRIBA = 18, BAJA = 30;
		final EditBox caja;
		private final boolean secreta, error;
		/** Lo que se lee dentro mientras está vacía, si no lleva su nombre encima; si lo lleva, null. */
		private String pista;
		private boolean oculta;
		private float corrida, inicio;
		private float sobre;
		private int[] sitios = {0};

		Casilla(EditBox caja) {
			this.caja = caja;
			this.secreta = Marca.leer(caja.getMessage()).containsKey("secreta");
			this.oculta = this.secreta;
			this.error = tono(caja.getMessage()) == CORAL;
		}

		/** Lleva el cursor a la letra más cercana. */
		void apuntar(double raton, boolean seleccionar) {
			float x = (float) raton / VentanaPropia.this.unidad - this.inicio;
			int n = 0;
			while (n < this.sitios.length - 1 && x > (this.sitios[n] + this.sitios[n + 1]) / 2F) {
				n++;
			}
			this.caja.moveCursorTo(n, seleccionar);
		}

		@Override
		public float alto() {
			return ARRIBA + CAJA;
		}

		@Override
		public void pintar(Pintor p, float x, float y, float w) {
			boolean foco = this.caja.isFocused();
			boolean catalogo = VentanaPropia.this.busqueda != null || this.pista != null;
			int CAJA = this.pista == null ? Casilla.CAJA : BAJA;
			this.sobre += ((foco ? 1 : 0) - this.sobre) * VentanaPropia.this.paso;
			if (this.pista == null) {
				p.texto("gruesa_10", plano(this.caja.getMessage()), x + 2, y + 10, this.error ? CORAL : SUAVE);
				y += ARRIBA;
			}
			VentanaPropia.this.colocar(this.caja, x, y, w, CAJA);
			p.caja(x, y, w, CAJA, 8, 0xFF0B1226);
			p.borde(x, y, w, CAJA, 8, 1.5F, ARGB.srgbLerp(this.sobre, this.error ? CORAL : LINEA, this.error ? CORAL : BARRA));
			String t = this.caja.getValue();
			if (this.oculta) {
				t = "•".repeat(t.length());
			}
			this.sitios = new int[t.length() + 1];
			for (int i = 1; i <= t.length(); i++) {
				this.sitios[i] = p.mide("fina_12", t.substring(0, i));
			}
			float cabe = w - 24 - (this.secreta || catalogo ? 26 : 0), cursor = this.sitios[Math.min(this.caja.getCursorPosition(), t.length())];
			this.corrida = Math.clamp(this.corrida, Math.max(0, cursor - cabe), cursor);
			this.corrida = Math.max(0, Math.min(this.corrida, this.sitios[t.length()] - cabe + 2));
			this.inicio = x + 12 - this.corrida;
			if (catalogo) {
				if (t.isEmpty()) {
					p.texto("fina_12", this.pista == null ? "Escribe tres letras o más" : this.pista, x + 16, y + CAJA / 2F + 4, APAGADO);
				}
				if (catalejo == null) {
					catalejo = new ItemStack(Items.SPYGLASS);
				}
				p.objeto(catalejo, x + w - 18, y + CAJA / 2F, 20);
			}
			float techo = VentanaPropia.this.techo, suelo = VentanaPropia.this.suelo;
			float y0 = Math.max(y, techo), y1 = Math.min(y + CAJA, suelo);
			if (y1 > y0) {
				p.recortar(x + 10, y0, cabe + 4, y1 - y0);
				int otro = Math.min(((EditBoxAccessor) this.caja).calvoscraft$marcado(), t.length());
				if (foco && this.sitios[otro] != cursor) {
					float a = Math.min(cursor, this.sitios[otro]), b = Math.max(cursor, this.sitios[otro]);
					p.caja(this.inicio + a, y + 8, b - a, CAJA - 16, 2, 0xFF2F65AE);
				}
				p.texto("fina_12", t, this.inicio, y + CAJA / 2F + 4, BLANCO);
				if (foco && Util.getMillis() / 500 % 2 == 0) {
					p.caja(this.inicio + cursor, y + 9, 1, CAJA - 18, 0, BLANCO);
				}
				p.sinRecortar();
				if (VentanaPropia.this.tope > .5F) {
					p.recortar(VentanaPropia.this.vista[0], VentanaPropia.this.vista[1], VentanaPropia.this.vista[2], VentanaPropia.this.vista[3]);
				}
			}
			if (this.secreta) {
				p.icono(this.oculta ? "ver" : "ocultar", x + w - 18, y + CAJA / 2F, 16, SUAVE);
			}
		}
	}

	private record Palabra(String texto, String letra, int color, float x, int linea) {
	}

	/** Cuánto destaca un texto: el que abre la ventana, el que lo acompaña o el de dentro de otra pieza. */
	private enum Peso {
		GUIA, DETALLE, NORMAL
	}

	/** Texto con sus colores, repartido en líneas. */
	static final class Parrafo implements Pieza {
		private static final int SALTO = 17, SALTO_GUIA = 21;
		private final List<Palabra> palabras = new ArrayList<>();
		private final int lineas;
		/** Cuántas líneas ocupa lo que va en grande. */
		private int grandes;
		private float largo;

		Parrafo(Pintor p, Component c, float ancho) {
			this(p, c, ancho, Peso.NORMAL);
		}

		/** Lo que va de otro color es lo importante: también lleva la letra gruesa. En una guía, la primera frase va en grande y el resto acompaña. */
		Parrafo(Pintor p, Component c, float ancho, Peso peso) {
			float[] x = {0};
			int[] n = {0};
			List<Trozo> todo = trozos(c);
			boolean mezcla = todo.stream().anyMatch(t -> t.color == BLANCO || t.color == SUAVE) && todo.stream().anyMatch(t -> destaca(t.color));
			boolean guia = peso == Peso.GUIA && p.mide("fina_14", c.getString().split("\n", 2)[0]) < 1.9F * ancho;
			boolean[] grande = {guia};
			Precio.recorrer(c, (estilo, texto) -> {
				int tono = color(estilo);
				boolean gruesa = estilo.isBold() || mezcla && destaca(tono);
				boolean nueva = false;
				for (String linea : texto.split("\n", -1)) {
					if (nueva) {
						x[0] = 0;
						n[0]++;
						if (grande[0]) {
							grande[0] = false;
							this.grandes = n[0];
						}
					}
					nueva = true;
					String letra = grande[0] ? gruesa ? "gruesa_15" : "fina_14" : gruesa ? "gruesa_13" : "fina_12";
					int color = tono == BLANCO && !gruesa && !grande[0] && (guia || peso == Peso.DETALLE) ? ACOMPANA : tono;
					for (String palabra : linea.split(Precio.PALABRAS)) {
						float w = p.mide(letra, palabra);
						if (x[0] > 0 && x[0] + p.mide(letra, palabra.strip()) > ancho) {
							x[0] = 0;
							n[0]++;
						}
						if (!palabra.isEmpty()) {
							this.palabras.add(new Palabra(palabra, letra, color, x[0], n[0]));
						}
						x[0] += w;
						this.largo = Math.max(this.largo, x[0]);
					}
				}
			});
			this.lineas = n[0] + 1;
			if (grande[0]) {
				this.grandes = this.lineas;
			}
		}

		private static boolean destaca(int color) {
			return color != BLANCO && color != SUAVE;
		}

		/** Su color, si todo va en el mismo; si no, 0. */
		int tono() {
			return this.palabras.stream().mapToInt(Palabra::color).distinct().count() == 1 ? this.palabras.getFirst().color : 0;
		}

		float ancho() {
			return this.largo;
		}

		@Override
		public float alto() {
			return this.lineas * SALTO + this.grandes * (SALTO_GUIA - SALTO);
		}

		@Override
		public void pintar(Pintor p, float x, float y, float w) {
			for (Palabra q : this.palabras) {
				p.texto(q.letra, q.texto, x + q.x, y + (q.linea < this.grandes ? 14 : 12) + q.linea * SALTO + Math.min(q.linea, this.grandes) * (SALTO_GUIA - SALTO), q.color);
			}
		}
	}

	/** Los colores de siempre del chat, en los de nuestra paleta. */
	private static int color(Style s) {
		TextColor c = s.getColor();
		if (c == null) {
			return BLANCO;
		}
		return switch (c.serialize()) {
			case "yellow", "gold" -> ORO;
			case "green", "dark_green" -> VERDE;
			case "red", "dark_red" -> CORAL;
			case "aqua", "blue", "dark_aqua", "dark_blue" -> CIELO;
			case "light_purple", "dark_purple" -> LILA;
			case "gray", "dark_gray" -> SUAVE;
			case "white" -> BLANCO;
			default -> 0xFF000000 | c.getValue();
		};
	}

	/** Datos sueltos, cada uno en su ficha: arriba qué es y debajo, en grande, el valor. */
	private record Cifras(List<Component> todas) implements Pieza {
		/** Solo las monedas, o con las tiradas gratis al lado: el número manda. */
		private boolean caja() {
			return this.todas.size() < 3 && Marca.leer(this.todas.getFirst()).containsKey("monedas");
		}

		@Override
		public float alto() {
			return this.caja() ? 72 : 56;
		}

		@Override
		public void pintar(Pintor p, float x, float y, float w) {
			int n = this.todas.size();
			float cada = (w - 8 * (n - 1)) / n;
			for (int i = 0; i < n; i++) {
				Component c = this.todas.get(i);
				List<Component> s = c.getSiblings();
				float cx = x + i * (cada + 8), h = this.alto();
				String cuanto = plano(s.get(1));
				int monedas = Marca.leer(c).containsKey("monedas") ? Monedas.leer(cuanto) : -1;
				if (monedas >= 0) {
					// Sin ficha: el oro ya destaca sobre el panel.
					float grande = this.caja() ? 40 : 30, k = Math.min(1, cada / Monedas.todo(monedas, grande));
					Monedas.pintar(p, monedas, cx + (cada + Monedas.todo(monedas, grande * k)) / 2, y + h / 2 + grande * k * .5F, grande * k, 0);
					continue;
				}
				hueco(p, cx, y, cada, h);
				float ty = y + (h - 56) / 2;
				float tx = cx + 14, cabe = cada - 24;
				if (Marca.leer(c).containsKey("cara")) {
					p.cara(piel(cuanto), true, cx + 12, ty + 12, 32, 6, HUNDIDA);
					tx += 40;
					cabe -= 40;
				}
				String letra = p.mide("gruesa_18", cuanto) <= cabe ? "gruesa_18" : p.mide("gruesa_15", cuanto) <= cabe ? "gruesa_15" : "gruesa_13";
				String que = p.recortar("fina_10", plano(s.get(0)).replace(":", ""), cabe);
				Fotos.lado(p, Marca.leer(c), cx + 1, y + 1, cada - 2, h - 2, tx + Math.max(p.mide("fina_10", que), p.mide(letra, cuanto)), cx + cada, .85F);
				p.texto("fina_10", que, tx, ty + 19, SUAVE);
				p.texto(letra, p.recortar(letra, cuanto, cabe), tx, ty + 40, BLANCO);
			}
		}
	}

	/** El bote de las tragaperras, en un cartel de bombillas entre dos coronas de esa máquina (herramientas/generar_menu_suerte.py), y a cada lado, lo que tiene el jugador. */
	private static final class Cartel implements Pieza {
		private static final int ANCHO = 324, ALTO = 92, AIRE = 8, HOLGURA = 3, MARCO = 11, TURNO = 420, ENTRE = 14;
		private final String que, dibujo;
		private final List<Component> lados;
		private final int cuanto;
		private float escala = 1;

		Cartel(String que, int cuanto, String dibujo, List<Component> lados) {
			this.lados = lados;
			this.que = que;
			this.cuanto = cuanto;
			this.dibujo = dibujo;
		}

		void apretar(float sobra) {
			this.escala = Math.max(.7F, 1 - Math.max(0, sobra) / this.alto());
		}

		@Override
		public float alto() {
			return (ALTO + 2 * HOLGURA) * this.escala;
		}

		@Override
		public void pintar(Pintor p, float x, float y, float w) {
			float ancho = (w - ANCHO * this.escala) / 2 - ENTRE, h = ALTO * this.escala, arriba = y + HOLGURA * this.escala;
			if (this.lados.size() == 2 && ancho > 100) {
				this.lado(p, this.lados.get(0), x, arriba, ancho, h);
				this.lado(p, this.lados.get(1), x + w - ancho, arriba, ancho, h);
			}
			// Dibujado alrededor de su centro, que pasa a ser el (0, 0).
			p.girar(x + w / 2, y + this.alto() / 2, this.escala, 0);
			for (String capa : new String[] {"bote", "luces_" + Util.getMillis() / TURNO % 2}) {
				p.imagenDe("suerte/cartel_" + capa, -ANCHO / 2F - AIRE, -ALTO / 2F - AIRE, ANCHO + 2 * AIRE, ALTO + 2 * AIRE, 0xFFFFFFFF);
			}
			for (int lado = -1; lado <= 1; lado += 2) {
				p.imagenDe("suerte/" + this.dibujo, lado * 116 - 20, -20, 40, 0xFFFFFFFF);
			}
			p.texto("gruesa_13", this.que, -p.mide("gruesa_13", this.que) / 2F, MARCO + 17 - ALTO / 2F, 0xFFFFE9A8);
			float alto = 34 * Math.min(1, 184 / Monedas.todo(this.cuanto, 34));
			Monedas.fijas(p, this.cuanto, Monedas.todo(this.cuanto, alto) / 2, 8 + alto / 2, alto);
			p.soltar();
		}

		private void lado(Pintor p, Component c, float x, float y, float w, float h) {
			Map<String, String> q = Marca.leer(c);
			String que = q.getOrDefault("titulo", plano(c.getSiblings().get(0)).replace(":", "").strip()), cuanto = ("monedas".equals(q.get("fondo")) ? String.valueOf(Precio.MONEDA) : "") + plano(c.getSiblings().get(1));
			List<String> nota = new ArrayList<>();
			for (String palabra : q.getOrDefault("nota", "").split(" ")) {
				if (nota.isEmpty() || p.mide("fina_10", nota.getLast() + " " + palabra) > w * .55F) {
					nota.add(palabra);
				} else {
					nota.set(nota.size() - 1, nota.getLast() + " " + palabra);
				}
			}
			nota.remove("");
			int largo = Math.max(Math.max(p.mide("fina_12", que), p.mide("gruesa_18", cuanto)), nota.stream().mapToInt(l -> p.mide("fina_10", l)).max().orElse(0));
			hueco(p, x, y, w, h);
			if (q.containsKey("grupos")) {
				TableroPremios.grupos(p, que, cuanto.split(", "), x, y, w, h);
				return;
			}
			if (q.containsKey("van")) {
				TableroPremios.seguro(p, que, cuanto, q, x, y, w, h);
				return;
			}
			Fotos.lado(p, q, x + 1, y + 1, w - 2, h - 2, x + 14 + largo, x + w, .9F);
			float ty = y + (h - 34 - 12 * nota.size()) / 2 + 11;
			p.texto("fina_12", que, x + 14, ty, SUAVE);
			p.texto("gruesa_18", cuanto, x + 14, ty + 21, BLANCO);
			for (int i = 0; i < nota.size(); i++) {
				p.texto("fina_10", nota.get(i), x + 14, ty + 36 + 12 * i, SUAVE);
			}
		}
	}

	/** Los tres primeros, con su cara encima de su cajón. */
	private record Podio(List<List<String>> puestos, String que) implements Pieza {
		private static final int CAJON = 150, ALTO = 196;
		private static final int[][] COLORES = {{0xFFFFCC4D, 0xFFC98A24}, {0xFFAEBDDB, 0xFF667799}, {0xFFD6945F, 0xFF8D5630}};
		private static final int[] SUBE = {70, 52, 36}, CARA = {56, 44, 44};

		@Override
		public float alto() {
			return ALTO;
		}

		@Override
		public void pintar(Pintor p, float x, float y, float w) {
			hueco(p, x, y, w, ALTO);
			float cada = Math.min(CAJON, (w - 32) / 3), suelo = y + ALTO;
			for (int i = 0; i < 3; i++) {
				float cx = x + w / 2 + (i == 0 ? 0 : i == 1 ? -1 : 1) * (cada + 6), techo = suelo - SUBE[i];
				p.caja(cx - cada / 2, techo, cada, SUBE[i], 8, COLORES[i][0], COLORES[i][1], false);
				p.caja(cx - cada / 2, suelo - 9, cada, 9, 0, COLORES[i][1]);
				String n = String.valueOf(i + 1);
				p.texto("gruesa_18", n, cx - p.mide("gruesa_18", n) / 2F, techo + SUBE[i] / 2F + 6, 0xFFFFFFFF);
				if (i >= this.puestos.size()) {
					p.texto("fina_12", "Libre", cx - p.mide("fina_12", "Libre") / 2F, techo - 12, APAGADO);
					continue;
				}
				String quien = p.recortar("gruesa_13", this.puestos.get(i).get(1), cada), van = this.puestos.get(i).get(2);
				van += van.contains(":") ? "" : " " + (van.equals("1") ? this.que.substring(0, this.que.length() - 1) : this.que); // Un tiempo no lleva unidad.
				p.texto("fina_12", van, cx - p.mide("fina_12", van) / 2F, techo - 9, ORO);
				p.texto("gruesa_13", quien, cx - p.mide("gruesa_13", quien) / 2F, techo - 25, BLANCO);
				p.cara(piel(this.puestos.get(i).get(1)), true, cx - CARA[i] / 2F, techo - 42 - CARA[i], CARA[i], 8, HUNDIDA);
				if (i == 0) {
					p.imagen("corona", cx - 13, techo - 42 - CARA[i] - 20, 26, 26, ORO);
				}
			}
		}
	}

	private final class Tabla implements Pieza {
		private static final int CABEZA = 24, JUNTOS = 27;
		/** Lo que mide cada fila: más, si lleva varios dibujos en una celda. */
		private int fila;
		private final String[] columnas;
		private final float[] sitios;
		private final List<List<Component>> filas = new ArrayList<>();

		/** Cada columna es «nombre:ancho»; sin ancho, ocupa el resto. */
		Tabla(Pintor p, Component c, String[] que, float ancho, int desde) {
			this.columnas = new String[que.length];
			this.sitios = new float[que.length + 1];
			this.sitios[0] = 12;
			for (int i = 0; i < que.length; i++) {
				String[] q = que[i].split(":");
				this.columnas[i] = q[0];
				this.sitios[i + 1] = q.length > 1 ? this.sitios[i] + Integer.parseInt(q[1]) : ancho - 12;
			}
			for (Component f : hijos(c, "fila").stream().skip(desde).toList()) {
				this.filas.add(hijos(f, "celda"));
			}
			this.fila = this.filas.stream().flatMap(List::stream).anyMatch(q -> Marca.leer(q).containsKey("premios")) ? 40 : this.filas.stream().flatMap(List::stream).anyMatch(q -> Marca.leer(q).containsKey("veces")) ? 34 : 26;
		}

		void apretar(float sobra) {
			this.fila = Math.max(Math.min(this.fila, 26), this.fila - (int) Math.ceil(sobra / this.filas.size()));
		}

		@Override
		public float alto() {
			return CABEZA + this.filas.size() * this.fila;
		}

		@Override
		public void pintar(Pintor p, float x, float y, float w) {
			hueco(p, x, y, w, this.alto());
			for (int i = 0; i < this.columnas.length; i++) {
				p.texto("gruesa_10", this.columnas[i], x + this.sitios[i], y + 16, APAGADO);
			}
			int lado = Math.min(28, this.fila - 2);
			for (int f = 0; f < this.filas.size(); f++) {
				float fy = y + CABEZA + f * this.fila, c = fy + this.fila / 2F;
				if (f % 2 == 0) {
					boolean ultima = f == this.filas.size() - 1;
					p.caja(x + 4, fy, w - 8, this.fila - (ultima ? 4 : 0), 6, CARTA);
				}
				for (int i = 0; i < this.columnas.length; i++) {
					Component celda = this.filas.get(f).get(i);
					Map<String, String> q = Marca.leer(celda);
					float cx = x + this.sitios[i], cabe = this.sitios[i + 1] - this.sitios[i] - 8;
					String t = plano(celda);
					if (q.containsKey("cara")) {
						p.cara(piel(t), true, cx, c - 8, 16, 4, f % 2 == 0 ? CARTA : HUNDIDA);
						p.texto("gruesa_13", p.recortar("gruesa_13", t, cabe - 23), cx + 23, c + 4.5F, BLANCO);
					} else if (q.containsKey("premios")) {
						this.premios(p, q.get("premios").split(","), t.split(", "), cx, c, cabe);
					} else {
						String dibujo = q.get("dibujo"), veces = q.get("veces");
						if (veces != null) {
							int n = Integer.parseInt(veces);
							for (int k = 0; k < n; k++) {
								p.imagenDe(dibujo, cx + k * JUNTOS + (28 - lado) / 2F, c - lado / 2F, lado, BLANCO);
							}
							cx += n * JUNTOS + 10;
							cabe -= n * JUNTOS + 10;
							dibujo = q.get("premio");
						}
						if (dibujo != null) {
							if (dibujo.startsWith("item/") || dibujo.startsWith("block/")) {
								p.deMinecraft(dibujo, cx, c, 18);
							} else {
								p.imagenDe(dibujo, cx, c - 10, 20, BLANCO);
							}
							cx += 27;
							cabe -= 27;
						}
						int[] color = {BLANCO};
						celda.visit((s, z) -> {
							color[0] = color(s);
							return Optional.empty();
						}, Style.EMPTY);
						String letra = veces != null && dibujo == null && t.indexOf(Precio.MONEDA) >= 0 ? "gruesa_13" : "fina_12"; // Lo que se gana, en monedas, destaca.
						if (q.containsKey("cartel")) {
							// El bote: la cantidad y su cartel, con el marco y el fondo del grande.
							float tx = cx + p.texto(letra, q.get("corto"), cx, c + 4, color[0]) + 9;
							int mide = p.mide("gruesa_10", q.get("cartel"));
							p.caja(tx, c - 9, mide + 14, 18, 2.5F, 0xFFFFE08A, 0xFFD08A24, false);
							p.caja(tx + 2, c - 7, mide + 10, 14, 1, 0xFF2A4C9C, 0xFF14224E, false);
							p.texto("gruesa_10", q.get("cartel"), tx + 7, c + 3.5F, 0xFFFFE9A8);
							continue;
						}
						p.texto(letra, p.recortar(letra, t, cabe), cx, c + 4, color[0]);
					}
				}
			}
		}

		/** Dónde empieza cada objeto de una celda, de 0 a 1: el del medio tiene el nombre más largo. */
		private static final float[] PREMIOS = {0, 0.305F, 0.68F, 1};

		/** Hasta tres objetos en una celda, cada uno con su nombre al lado en dos líneas como mucho. */
		private void premios(Pintor p, String[] dibujos, String[] nombres, float x, float centro, float ancho) {
			for (int i = 0; i < dibujos.length; i++) {
				float ix = x + ancho * PREMIOS[i], cabe = ancho * (PREMIOS[i + 1] - PREMIOS[i]) - 38;
				p.deMinecraft(dibujos[i], ix, centro, 24);
				String una = nombres[i], otra = "";
				for (int k; p.mide("fina_12", una) > cabe && (k = una.lastIndexOf(' ')) > 0; una = una.substring(0, k)) {
					otra = una.substring(k) + otra;
				}
				p.texto("fina_12", una, ix + 31, centro + (otra.isEmpty() ? 4 : -3), BLANCO);
				p.texto("fina_12", p.recortar("fina_12", otra.strip(), cabe + 6), ix + 31, centro + 11, BLANCO);
			}
		}
	}

	static Identifier piel(String nombre) {
		var c = Minecraft.getInstance().getConnection();
		var i = c == null ? null : c.getPlayerInfo(nombre);
		return (i != null ? i.getSkin() : DefaultPlayerSkin.get(UUIDUtil.createOfflinePlayerUUID(nombre))).body().texturePath();
	}

	/** El color con que empieza un texto. */
	static int tono(Component c) {
		return trozos(c).stream().findFirst().map(Trozo::color).orElse(BLANCO);
	}

	private record Trozo(String texto, int color) {
	}

	private static List<Trozo> trozos(Component c) {
		List<Trozo> l = new ArrayList<>();
		Precio.recorrer(c, (s, t) -> l.add(new Trozo(t, color(s))));
		return l;
	}

	/** Donde responde al ratón, en las medidas del juego y sin lo que tape el desplazamiento. */
	void colocar(AbstractWidget q, float x, float y, float w, float h) {
		float u = this.unidad, arriba = Math.max(y, this.techo), abajo = Math.min(y + h, this.suelo);
		q.setRectangle(Math.round(w * u), Math.max(0, Math.round((abajo - arriba) * u)), Math.round(x * u), Math.round(arriba * u));
	}

	/** Los botones, en columnas. Una fila sin dibujos se reparte según lo que mide cada uno en la ventana original. */
	private final class Rejilla implements Pieza {
		private static final int AIRE = 8;
		private final List<Boton> todos;
		private final int columnas;
		private final int alto;
		private final boolean dibujos;
		/** Si solo se puede cerrar, un botón pequeño a la derecha: lo importante es lo que se lee. */
		private final boolean discreto;

		Rejilla(Pintor p, List<Boton> todos, int columnas, float ancho) {
			this.todos = todos;
			this.columnas = columnas;
			this.dibujos = todos.stream().anyMatch(Boton::conDibujo);
			// Pocas tarjetas con explicaciones: enteras. Si son muchas, una línea y el resto al pasar el ratón.
			boolean enteras = this.dibujos && todos.size() <= 9 && todos.stream().anyMatch(b -> b.ayuda != null && b.ayuda.contains("\n"));
			int lineas = 1;
			for (Boton b : todos) {
				int van = b == todos.getLast() && this.sola() ? 1 : columnas;
				float cabe = (ancho - AIRE * (van - 1)) / van - (b.marcas.containsKey("figura") ? 100 : 72);
				b.lineas = !enteras || b.ayuda == null ? null : b.partir(p, cabe);
				b.estrecha = b.lineas != null && van == 3 && b.marcas.containsKey("figura") && Fotos.tiene(b.marcas);
				if (b.estrecha) {
					List<String> cortas = b.partir(p, cabe * .72F);
					b.lineas = cortas.size() <= 3 ? cortas : b.lineas;
				}
				lineas = b.lineas == null ? lineas : Math.max(lineas, b.lineas.size());
			}
			boolean figuras = todos.stream().anyMatch(b -> b.marcas.containsKey("figura"));
			this.discreto = todos.size() == 1 && todos.getFirst().soloCierra;
			this.alto = this.discreto ? 30 : this.dibujos ? Math.max(figuras ? 84 : 0, (this.columnas == 3 && todos.size() > 21 ? 31 : 38) + 12 * lineas) : /* Con ocho filas, más bajas: así caben sin desplazarlas. */ todos.stream().anyMatch(b -> b.ayuda != null) ? 46 : 36;
		}

		/** Si la última fila es de una sola tarjeta con figura: la ocupa entera, sin dejar dos huecos al lado. */
		private boolean sola() {
			return this.columnas == 3 && this.todos.size() % 3 == 1 && this.todos.getLast().marcas.containsKey("figura");
		}

		@Override
		public float alto() {
			int f = (this.todos.size() + this.columnas - 1) / this.columnas;
			return Math.max(0, f * (this.alto + AIRE) - AIRE);
		}

		@Override
		public void pintar(Pintor p, float x, float y, float w) {
			if (this.discreto) {
				VentanaPropia.this.colocar(this.todos.getFirst(), x + w - 96, y, 96, this.alto);
				this.todos.getFirst().pintar(p, x + w - 96, y, 96, this.alto);
				return;
			}
			for (int f = 0; f * this.columnas < this.todos.size(); f++) {
				List<Boton> fila = this.todos.subList(f * this.columnas, Math.min(this.todos.size(), (f + 1) * this.columnas));
				int huecos = fila.size() == 1 && this.sola() ? 1 : this.dibujos ? this.columnas : fila.size();
				float libre = w - AIRE * (huecos - 1), suma = (float) fila.stream().mapToDouble(b -> b.medida).sum(), bx = x, by = y + f * (this.alto + AIRE);
				for (Boton b : fila) {
					float cada = this.dibujos ? libre / huecos : libre * b.medida / suma;
					VentanaPropia.this.colocar(b, bx, by, cada, this.alto);
					if (by + this.alto >= VentanaPropia.this.techo && by <= VentanaPropia.this.suelo) {
						b.pintar(p, bx, by, cada, this.alto);
					}
					bx += cada + AIRE;
				}
			}
		}
	}

	/** Muchas opciones: arriba, en grande, las principales; en medio, una columna por tema, y abajo, discretas, las que casi no se usan. */
	private final class Grupos implements Pieza {
		private static final int AIRE = 8, GRANDE = 50, TITULO = 34, LINEA = 38, BORDE = 6, MINIMO = 150;
		private final List<Boton> grandes = new ArrayList<>(), pequenos = new ArrayList<>();
		private final Map<String, List<Boton>> temas = new LinkedHashMap<>();
		private final int columnas;

		Grupos(List<Boton> todos, float ancho) {
			for (Boton b : todos) {
				b.lineas = null;
				String tema = b.marcas.get("grupo");
				(tema != null ? this.temas.computeIfAbsent(tema, t -> new ArrayList<>()) : this.temas.isEmpty() ? this.grandes : this.pequenos).add(b);
			}
			int caben = Math.max(1, (int) ((ancho + AIRE) / (MINIMO + AIRE)));
			this.columnas = this.temas.size() <= caben ? this.temas.size() : Math.min(caben, 2);
		}

		private List<List<Map.Entry<String, List<Boton>>>> filas() {
			List<Map.Entry<String, List<Boton>>> l = List.copyOf(this.temas.entrySet());
			List<List<Map.Entry<String, List<Boton>>>> f = new ArrayList<>();
			for (int i = 0; i < l.size(); i += this.columnas) {
				f.add(l.subList(i, Math.min(l.size(), i + this.columnas)));
			}
			return f;
		}

		private static int alto(List<Map.Entry<String, List<Boton>>> fila) {
			return TITULO + LINEA * fila.stream().mapToInt(e -> e.getValue().size()).max().orElse(0) + BORDE;
		}

		@Override
		public float alto() {
			return (this.grandes.isEmpty() ? 0 : GRANDE + AIRE) + this.filas().stream().mapToInt(f -> alto(f) + AIRE).sum() + (this.pequenos.isEmpty() ? 0 : Discretos.ALTO + AIRE) - AIRE;
		}

		@Override
		public void pintar(Pintor p, float x, float y, float w) {
			if (!this.grandes.isEmpty()) {
				float cada = (w - AIRE * (this.grandes.size() - 1)) / this.grandes.size(), bx = x;
				for (Boton b : this.grandes) {
					VentanaPropia.this.colocar(b, bx, y, cada, GRANDE);
					b.pintar(p, bx, y, cada, GRANDE);
					bx += cada + AIRE;
				}
				y += GRANDE + AIRE;
			}
			float cada = (w - AIRE * (this.columnas - 1)) / this.columnas;
			for (List<Map.Entry<String, List<Boton>>> fila : this.filas()) {
				float gx = x;
				for (Map.Entry<String, List<Boton>> g : fila) {
					hueco(p, gx, y, cada, alto(fila));
					seccion(p, g.getKey(), gx + 14, y + 22, cada - 26);
					float by = y + TITULO;
					for (Boton b : g.getValue()) {
						VentanaPropia.this.colocar(b, gx + BORDE, by, cada - 2 * BORDE, LINEA);
						b.fila(p, gx + BORDE, by, cada - 2 * BORDE, LINEA);
						by += LINEA;
					}
					gx += cada + AIRE;
				}
				y += alto(fila) + AIRE;
			}
			if (!this.pequenos.isEmpty()) {
				new Discretos(this.pequenos).pintar(p, x, y, w);
			}
		}
	}

	/** Los secundarios, en una fila aparte. */
	private final class Discretos implements Pieza {
		private static final int AIRE = 8, ALTO = 32;
		private final List<Boton> todos;

		Discretos(List<Boton> todos) {
			this.todos = todos;
		}

		@Override
		public float alto() {
			return ALTO;
		}

		@Override
		public void pintar(Pintor p, float x, float y, float w) {
			float cada = (w - AIRE * (this.todos.size() - 1)) / this.todos.size();
			for (Boton b : this.todos) {
				VentanaPropia.this.colocar(b, x, y, cada, ALTO);
				b.pequeno(p, x, y, cada, ALTO);
				x += cada + AIRE;
			}
		}
	}

	final class Boton extends AbstractButton {
		private final Supplier<Optional<ClickEvent>> accion;
		final Map<String, String> marcas;
		final String ayuda;
		private final List<Trozo> trozos;
		private final int medida;
		/** Lo que hace y lo que cuesta, si lleva precio; si no, null. */
		private final String[] precio;
		/** Borra o deshace algo: sale en rojo. Y «quitar»: el nombre acaba en un aspa. */
		private final boolean peligro, quitar;
		private final boolean soloCierra;
		boolean cortado;
		boolean principal;
		/** Una tarjeta de las de tres por fila con foto: figura más pequeña y líneas más cortas, para que la foto empiece donde acaba el texto y no debajo. */
		boolean estrecha;
		/** La explicación entera, si la ventana le hace sitio. */
		List<String> lineas;
		private ItemStack objeto;
		float sobre, hundido;
		/** Lo que lleva de ser la elegida, de 0 a 1; negativo, si acaba de aparecer. */
		float elegido = -1;

		Boton(ActionButton a, Supplier<Optional<ClickEvent>> accion) {
			super(0, 0, 0, 0, a.button().label());
			this.accion = accion;
			this.marcas = Marca.leer(a.button().label());
			this.ayuda = a.button().tooltip().map(VentanaPropia::plano).orElse(null);
			List<Trozo> l = trozos(a.button().label());
			this.quitar = !l.isEmpty() && l.getLast().texto.strip().equals("✕");
			this.trozos = this.quitar ? l.subList(0, l.size() - 1) : l;
			this.medida = Math.max(1, a.button().width());
			this.precio = Precio.partes(plano(a.button().label()));
			this.peligro = !this.trozos.isEmpty() && this.trozos.getFirst().color == CORAL && !this.marcas.containsKey("normal");
			this.principal = this.marcas.containsKey("principal");
			this.soloCierra = a.action().isEmpty() && !this.conDibujo() && this.ayuda == null;
		}

		ItemStack objeto() {
			if (this.objeto == null) {
				this.objeto = VentanaPropia.objeto(this.icono());
			}
			return this.objeto;
		}

		/** La exclamación de lo que espera al jugador. */
		private void avisa(Pintor p, float x, float y, float w) {
			if (this.marcas.containsKey("avisa")) {
				PerfilPropio.bolita(p, "!", x + w - 8, y + 6 + 2 * this.hundido);
			}
		}

		String icono() {
			return this.marcas.get("icono");
		}

		boolean conDibujo() {
			return this.icono() != null || this.marcas.containsKey("cara") || this.marcas.containsKey("imagen");
		}

		void pintar(Pintor p, float x, float y, float w, float h) {
			this.entero(p, x, y, w, h);
			this.avisa(p, x, y, w);
		}

		private void entero(Pintor p, float x, float y, float w, float h) {
			float s = this.sobre, k = this.hundido;
			boolean lleno = this.principal || !this.conDibujo();
			if (this.principal) {
				dorado(p, x, y, w, h, s, k);
			} else if (!this.conDibujo()) {
				this.lleno(p, x, y, w, h);
			} else if (this.peligro) {
				tarjeta(p, x, y, w, h, PELIGRO, PELIGRO2, CORAL, s, k);
			} else {
				tarjeta(p, x, y, w, h, CARTA, CARTA2, BARRA, s, k);
				Fotos.lado(p, this.marcas, x + 1, y + 1 + 2 * k, w - 2, h - 5 - 2 * k, x + this.margen() + this.largo(p, w - 20 - this.margen()), x + w - 22, .88F + .12F * s);
			}
			y += 2 * k - 1.5F;
			int nota = this.principal ? 0xFF6B4713 : lleno ? 0xFFEAF0FF : this.peligro ? 0xFFF0C4C4 : SUAVE, flecha = this.principal ? TINTA : ARGB.srgbLerp(s, BARRA, BLANCO);
			boolean dibujo = this.conDibujo(), figura = this.marcas.containsKey("figura");
			float tx = x + (figura ? this.margen() : dibujo ? 54 : 12), cabe = w - (figura ? 20 + this.margen() : dibujo ? 80 : 24) - (this.quitar ? 20 : 0);
			if (figura) {
				posada(p, this.marcas.get("figura"), x + this.margen() / 2F, y + h / 2, this.estrecha ? 58 : 66, s);
			} else if (this.marcas.containsKey("cara")) {
				p.cara(piel(this.marcas.get("cara")), true, x + 13, y + h / 2 - 14, 28, 6, this.principal ? 0xFFF8C55A : this.peligro ? PELIGRO : ARGB.srgbLerp(.4F + .6F * s, CARTA, CARTA2));
				this.enLinea(p, x + 39, y + h / 2 + 12, ARGB.srgbLerp(.4F + .6F * s, CARTA, CARTA2));
			} else if (this.marcas.containsKey("imagen")) {
				boolean corona = this.marcas.get("imagen").equals("corona");
				p.imagen(this.marcas.get("imagen"), x + (corona ? 14 : 13), y + h / 2 - (corona ? 13 : 10.5F), corona ? 26 : 28, corona ? 26 : 21, corona ? ORO : 0xFFFFFFFF);
			} else if (dibujo) {
				this.dibujo(p, x + 27, y + h / 2 - 1.5F * s, 32);
			}
			if (this.precio != null) {
				cabe -= precio(p, "gruesa_13", this.precio[1], x + w - (dibujo ? 20 : 0), y - 2 * k + 1.5F, h, this.principal ? EN_ORO : SOMBRA, k);
			}
			if (this.lineas != null) {
				this.cortado = false;
				int salto = figura ? 16 : 13;
				float ly = y + (h - 27 - (salto - 1) * this.lineas.size()) / 2 + 17;
				this.nombre(p, tx, ly, cabe, false);
				for (String l : this.lineas) {
					p.texto(this.letra(), l, tx, ly += salto, nota);
				}
				p.icono("siguiente", x + w - 15 + 2 * s, y + h / 2, 10, flecha);
				return;
			}
			this.cortado = this.ayuda != null && (this.ayuda.contains("\n") || p.mide("fina_10", this.ayuda) > cabe);
			String linea = this.ayuda == null ? null : p.recortar("fina_10", this.ayuda.replace("\n", ". ").replace("..", "."), cabe);
			this.nombre(p, tx, y + h / 2 + (linea == null ? 4.5F : -1.5F), cabe, !dibujo);
			if (linea != null) {
				p.texto("fina_10", linea, dibujo ? tx : tx + (cabe - p.mide("fina_10", linea)) / 2, y + h / 2 + 12.5F, nota);
			}
			if (this.quitar) {
				p.icono("cerrar", x + w - 18, y + h / 2, 12, ARGB.srgbLerp(s, CORAL, 0xFFFFB0AE));
			} else if (dibujo) {
				p.icono("siguiente", x + w - 15 + 2 * s, y + h / 2, 10, flecha);
			}
		}

		/** El relleno de los que no llevan dibujo. */
		private void lleno(Pintor p, float x, float y, float w, float h) {
			if (this.peligro) {
				macizo(p, x, y, w, h, 0xFFD4504F, 0xFFA33038, 0xFFFF9C98, this.sobre, this.hundido);
			} else {
				macizo(p, x, y, w, h, OTRO, OTRO2, FILO_BOTON, this.sobre, this.hundido);
			}
		}

		/** Dentro de un tema: solo el dibujo y el nombre. El fondo sale al pasar el ratón, y la explicación, en la etiqueta. */
		void fila(Pintor p, float x, float y, float w, float h) {
			float s = this.sobre, k = this.hundido;
			if (this.peligro) {
				p.caja(x, y + 2, w, h - 4, 8, PELIGRO);
			}
			if (s > .02F) {
				int fondo = ARGB.srgbLerp(k, this.peligro ? PELIGRO2 : CARTA2, CARTA);
				p.caja(x + k, y + 1 + k, w - 2 * k, h - 2 - 2 * k, 8, ARGB.color(Math.round(255 * s), fondo));
				p.borde(x + k, y + 1 + k, w - 2 * k, h - 2 - 2 * k, 8, 1.5F, ARGB.color(Math.round(255 * s), this.peligro ? CORAL : BARRA));
			}
			this.dibujo(p, x + 21, y + h / 2, 26);
			this.enLinea(p, x + 31, y + h / 2 + 10, ARGB.srgbLerp(s, HUNDIDA, CARTA2));
			float cabe = w - (this.quitar ? 72 : 50);
			if (this.precio != null) {
				float pw = p.mide("gruesa_13", this.precio[1]);
				p.texto("gruesa_13", this.precio[1], x + w - 8 - pw, y + h / 2 + 4.5F, BLANCO);
				cabe -= pw + 8;
			}
			String entero = this.precio != null ? this.precio[0] : plano(this.getMessage());
			if (this.trozos.size() > 1 || p.mide("gruesa_13", entero) * .88F <= cabe) {
				this.nombre(p, x + 42, y + h / 2 + 4.5F, cabe, false);
			} else {
				// Cortados, «Tronco de roble» y «Tronco de roble oscuro» parecían el mismo.
				List<String> l = p.partir("gruesa_10", entero, cabe, 2);
				for (int i = 0; i < l.size(); i++) {
					p.texto("gruesa_10", l.get(i), x + 42, y + h / 2 + (l.size() == 1 ? 3.5F : -2 + 11.5F * i), this.peligro ? 0xFFFFC2BF : BLANCO);
				}
			}
			if (this.quitar) {
				p.icono("cerrar", x + w - 16, y + h / 2, 12, ARGB.srgbLerp(s, CORAL, 0xFFFFB0AE));
			}
			this.cortado = this.ayuda != null;
		}

		/** Lo que casi no se usa: en letra fina y sin relleno. */
		void pequeno(Pintor p, float x, float y, float w, float h) {
			float s = this.sobre, k = this.hundido;
			this.lleno(p, x, y, w, h);
			y += 2 * k - 1.5F;
			String t = p.recortar("fina_12", plano(this.getMessage()), w - 40);
			float todo = p.mide("fina_12", t) + 24, tx = x + (w - todo) / 2;
			this.dibujo(p, tx + 8, y + h / 2, 18);
			p.texto("fina_12", t, tx + 24, y + h / 2 + 4, BLANCO);
			this.avisa(p, x, y - 2 * k + 1.5F, w);
			this.cortado = this.ayuda != null;
		}

		/** El punto verde de quien está jugando ahora, en la esquina de su cara. */
		private void enLinea(Pintor p, float cx, float cy, int fondo) {
			if (this.marcas.containsKey("linea")) {
				p.caja(cx - 6, cy - 6, 12, 12, 6, fondo);
				p.caja(cx - 4, cy - 4, 8, 8, 4, VERDE);
			}
		}

		private void dibujo(Pintor p, float cx, float cy, int lado) {
			if (this.marcas.containsKey("imagen")) {
				boolean corona = this.marcas.get("imagen").equals("corona");
				int alto = corona ? lado : lado * 3 / 4;
				p.imagen(this.marcas.get("imagen"), cx - lado / 2F, cy - alto / 2F, lado, alto, corona ? ORO : 0xFFFFFFFF);
			} else if (this.marcas.containsKey("cara")) {
				int cara = lado - 4;
				p.cara(piel(this.marcas.get("cara")), true, cx - cara / 2F, cy - cara / 2F, cara, 5, ARGB.srgbLerp(this.sobre, HUNDIDA, this.peligro ? PELIGRO : CARTA2));
			} else if (this.marcas.containsKey("dibujo")) {
				menudo(p, this.marcas.get("dibujo"), cx, cy, lado);
			} else if (this.icono() != null) {
				p.objeto(this.objeto(), cx, cy, lado);
			}
		}

		/** Lo que ocupan a lo ancho su nombre y su explicación. */
		private float largo(Pintor p, float cabe) {
			float n = p.mide("gruesa_13", plano(this.getMessage()));
			if (this.lineas != null) {
				for (String l : this.lineas) {
					n = Math.max(n, p.mide(this.letra(), l));
				}
			} else if (this.ayuda != null) {
				n = Math.max(n, p.mide("fina_10", this.ayuda.replace("\n", ". ")));
			}
			return Math.min(cabe, n);
		}

		/** Dónde empieza el texto, detrás de la figura. */
		private int margen() {
			return this.estrecha ? 68 : 80;
		}

		/** La de su explicación: en una tarjeta con figura, mayor. */
		private String letra() {
			return this.marcas.containsKey("figura") ? "fina_12" : "fina_10";
		}

		private List<String> partir(Pintor p, float cabe) {
			List<String> l = new ArrayList<>();
			for (String parrafo : this.ayuda.split("\n")) {
				String linea = "";
				for (String palabra : parrafo.split(" (?!\\d{3}(?!\\d))")) {
					String mas = linea.isEmpty() ? palabra : linea + " " + palabra;
					if (!linea.isEmpty() && p.mide(this.letra(), mas) > cabe) {
						l.add(linea);
						mas = palabra;
					}
					linea = mas;
				}
				l.add(linea);
			}
			return l;
		}

		/** Todos los nombres empiezan en blanco: del color original solo se conserva el de los detalles que siguen. */
		private void nombre(Pintor p, float x, float base, float cabe, boolean centrado) {
			if (this.precio != null) {
				int color = this.principal ? TINTA : BLANCO;
				if (centrado) {
					p.centrado("gruesa_13", this.precio[0], x + cabe / 2, base, cabe, color);
				} else {
					p.desde("gruesa_13", this.precio[0], x, base, cabe, color);
				}
				return;
			}
			float todo = 0;
			for (Trozo t : this.trozos) {
				todo += p.mide("gruesa_13", t.texto);
			}
			if (centrado) {
				x += Math.max(0, (cabe - todo) / 2);
			}
			if (this.trozos.size() == 1) {
				p.desde("gruesa_13", this.trozos.getFirst().texto, x, base, cabe, this.principal ? TINTA : this.peligro && this.conDibujo() ? 0xFFFFC2BF : BLANCO);
				return;
			}
			float queda = cabe;
			for (int i = 0; i < this.trozos.size() && queda > 12; i++) {
				String t = p.recortar("gruesa_13", this.trozos.get(i).texto, queda);
				p.texto("gruesa_13", t, x, base, i > 0 && !this.principal ? this.trozos.get(i).color : this.principal ? TINTA : this.peligro && this.conDibujo() ? 0xFFFFC2BF : BLANCO);
				float w = p.mide("gruesa_13", t);
				x += w;
				queda -= w;
			}
		}

		void elegir() {
			VentanaPropia.this.runAction(this.accion.get());
		}

		/** Lo que le diría al servidor. */
		Optional<ClickEvent> manda() {
			return this.accion.get();
		}

		@Override
		public void onPress(InputWithModifiers e) {
			if (VentanaPropia.this.pasaporte != null && VentanaPropia.this.pasaporte.pulsar(this) || VentanaPropia.this.vitrina != null && VentanaPropia.this.vitrina.pulsar(this)) {
				return;
			}
			if (VentanaPropia.this.perfil == null || !VentanaPropia.this.perfil.pulsar(this)) {
				this.elegir();
			}
		}

		@Override
		protected void extractContents(GuiGraphicsExtractor g, int x, int y, float a) {
		}

		@Override
		protected void updateWidgetNarration(NarrationElementOutput n) {
			this.defaultButtonNarrationText(n);
		}
	}
}
