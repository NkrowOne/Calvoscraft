package gg.calvos.craft.cliente;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.cursor.CursorTypes;
import gg.calvos.craft.cliente.Ajuste.Barra;
import gg.calvos.craft.cliente.Ajuste.Boton;
import gg.calvos.craft.cliente.Ajuste.Ciclo;
import gg.calvos.craft.cliente.Ajuste.Grupo;
import gg.calvos.craft.cliente.Ajuste.Paquete;
import gg.calvos.craft.cliente.Ajuste.Pieza;
import gg.calvos.craft.cliente.Ajuste.Tecla;
import gg.calvos.craft.cliente.AjustesDelJuego.Apartado;
import gg.calvos.craft.cliente.AjustesDelJuego.Pie;
import gg.calvos.craft.cliente.BotonPropio.Clase;
import gg.calvos.craft.mixin.OptionsSubScreenAccessor;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.options.AccessibilityOptionsScreen;
import net.minecraft.client.gui.screens.options.ChatOptionsScreen;
import net.minecraft.client.gui.screens.options.LanguageSelectScreen;
import net.minecraft.client.gui.screens.options.MouseSettingsScreen;
import net.minecraft.client.gui.screens.options.OnlineOptionsScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.client.gui.screens.options.SkinCustomizationScreen;
import net.minecraft.client.gui.screens.options.SoundOptionsScreen;
import net.minecraft.client.gui.screens.options.VideoSettingsScreen;
import net.minecraft.client.gui.screens.options.controls.ControlsScreen;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;
import net.minecraft.util.Util;

/**
 * Las opciones, en una sola ventana: los apartados a la izquierda y, a la derecha, cada opción con su interruptor, su barra o sus valores. Sustituye a las pantallas de opciones del juego.
 * Lo que hay en cada apartado, en AjustesDelJuego y GraficosDeLosMods.
 */
public final class AjustesPropios extends Screen {
	public enum Seccion {
		GENERAL("General", "ajustes", "Las opciones más usadas"), GRAFICOS("Gráficos", "op_pantalla", "La calidad de la imagen y la fluidez"), SONIDO("Sonido", "op_altavoz", "El volumen de cada sonido"),
		CONTROLES("Controles", "op_raton", "El ratón y los movimientos"), TECLAS("Teclas", "op_teclas", "Qué tecla hace cada cosa"), CHAT("Chat", "mapa_mensaje", "El tamaño y el aspecto del chat"),
		ASPECTO("Tu aspecto", "skin", "Las capas de tu skin y tu mano principal"), IDIOMA("Idioma", "op_mundo", "El idioma de Minecraft"), RECURSOS("Recursos", "op_pincel", "Paquetes que cambian el aspecto del juego"),
		ACCESIBILIDAD("Accesibilidad", "op_persona", "El texto, los destellos y el movimiento"), EN_LINEA("En línea", "servidor", "Tu cuenta de Microsoft y tu privacidad"), MODS("Mods", "taller", "");

		private final String nombre, figura, frase;

		Seccion(String nombre, String figura, String frase) {
			this.nombre = nombre;
			this.figura = figura;
			this.frase = frase;
		}
	}

	private static final int ANCHO = 800, ALTO = 480, CABECERA = 62, MARGEN = 14, LADO = 168, FILA = 34, PAQUETE = 50, BOTON = 36, AIRE = 8, PIE = 46;
	/** La última que se ha abierto: se vuelve a ella. */
	private static Seccion ultima = Seccion.GENERAL;

	private final Screen anterior;
	private final Map<Seccion, Apartado> apartados = new EnumMap<>(Seccion.class);
	private final List<Lateral> lados = new ArrayList<>();
	private final List<AbstractWidget> dentro = new ArrayList<>();
	private final List<Renglon> renglones = new ArrayList<>();
	private final List<Tarjeta> tarjetas = new ArrayList<>();
	private final List<BotonPropio> pie = new ArrayList<>();
	private final long abierta = Util.getMillis();
	private Seccion seccion;
	private int pagina;
	private Campo busca;
	private String buscado = "";
	private Pintor.Medida medida;
	/** La ventana, el sitio de las opciones y lo que miden todas. */
	private float x, y, w, h, cx, cy, cw, ch, largo;
	/** Cuánto se ha bajado y hasta dónde se va a bajar. */
	private float bajado, meta;
	private long antes = Util.getMillis();
	private boolean arrastraBarra;
	private Renglon senalado;
	/** El que tiene puesto el recorte de las opciones. */
	private Pintor recorte;

	AjustesPropios(Screen anterior, Seccion seccion) {
		super(Component.translatable("options.title"));
		this.anterior = anterior;
		this.seccion = seccion;
	}

	// ---- Cuándo se abre ----

	/** La de opciones del juego, o la nuestra en su lugar. */
	static Screen cambiar(Screen s) {
		if (Minecraft.getInstance().gui.screen() instanceof AjustesPropios a && a.apartados.get(Seccion.RECURSOS) instanceof AjustesDelJuego.Recursos r && r.es(s)) {
			return a;
		}
		Seccion cual = switch (s) {
			case OptionsScreen o -> ultima;
			case SoundOptionsScreen o -> Seccion.SONIDO;
			case ControlsScreen o -> Seccion.CONTROLES;
			case MouseSettingsScreen o -> Seccion.CONTROLES;
			case KeyBindsScreen o -> Seccion.TECLAS;
			case ChatOptionsScreen o -> Seccion.CHAT;
			case SkinCustomizationScreen o -> Seccion.ASPECTO;
			case LanguageSelectScreen o -> Seccion.IDIOMA;
			case AccessibilityOptionsScreen o -> Seccion.ACCESIBILIDAD;
			case OnlineOptionsScreen o -> Seccion.EN_LINEA;
			case null, default -> null;
		};
		return cual == null ? s : abre(s instanceof OptionsScreen o ? o.getLastScreen() : ((OptionsSubScreenAccessor) s).calvoscraft$anterior(), cual, 0);
	}

	/** Si se pide desde la propia ventana, solo cambia de apartado. */
	static Screen abre(Screen anterior, Seccion cual, int pagina) {
		if (anterior instanceof AjustesPropios a) {
			a.ve(cual, pagina);
			return a;
		}
		AjustesPropios a = new AjustesPropios(anterior, cual);
		a.pagina = pagina;
		return a;
	}

	private Apartado apartado() {
		return this.apartados.computeIfAbsent(this.seccion, this::crea);
	}

	private Apartado crea(Seccion s) {
		Options o = Minecraft.getInstance().options;
		return switch (s) {
			case GENERAL, MODS -> new AjustesDelJuego.General(this);
			case GRAFICOS -> {
				GraficosDeLosMods m = GraficosDeLosMods.lee();
				yield m == null ? new AjustesDelJuego.DelJuego("", new VideoSettingsScreen(this, Minecraft.getInstance(), o)) : new AjustesDelJuego.Graficos(m, this::llenar);
			}
			case SONIDO -> new AjustesDelJuego.DelJuego("Con los auriculares puestos, activa el audio direccional para saber de dónde viene cada sonido.", new SoundOptionsScreen(this, o));
			case CONTROLES -> new AjustesDelJuego.DelJuego("Con «Alternar», una pulsación activa la acción y otra la detiene.", new MouseSettingsScreen(this, o), new ControlsScreen(this, o));
			case TECLAS -> new AjustesDelJuego.Teclas();
			case CHAT -> new AjustesDelJuego.DelJuego("Para escribir en el chat, pulsa " + AjustesDelJuego.tecla("key.chat").get() + ".", new ChatOptionsScreen(this, o));
			case ASPECTO -> new AjustesDelJuego.Aspecto(new SkinCustomizationScreen(this, o));
			case IDIOMA -> new AjustesDelJuego.Idioma();
			case RECURSOS -> new AjustesDelJuego.Recursos(this::llenar);
			case ACCESIBILIDAD -> new AjustesDelJuego.DelJuego("Reduce el balanceo y los destellos si jugar te marea.", new AccessibilityOptionsScreen(this, o));
			case EN_LINEA -> new AjustesDelJuego.EnLinea(this, new OnlineOptionsScreen(this, o));
		};
	}

	private void ve(Seccion cual, int pagina) {
		if (cual == Seccion.MODS) {
			this.minecraft.gui.setScreen(PausaPropia.mods(this));
			return;
		}
		if (cual != this.seccion) {
			Apartado a = this.apartados.remove(this.seccion);
			if (a != null) {
				a.cierra();
			}
			this.seccion = cual;
			ultima = cual;
			this.busca = null;
			this.buscado = "";
		}
		this.pagina = pagina;
		this.bajado = this.meta = 0;
		if (this.medida != null) {
			this.llenar();
		}
	}

	// ---- Dónde va cada cosa ----

	@Override
	protected void init() {
		this.medida = Pintor.Medida.ahora();
		this.w = Math.min(ANCHO, this.medida.ancho() - 20);
		this.h = Math.min(ALTO, this.medida.alto() - 20);
		this.x = Math.round((this.medida.ancho() - this.w) / 2);
		this.y = Math.round((this.medida.alto() - this.h) / 2);
		this.lados.clear();
		this.dentro.clear();
		List<Seccion> van = new ArrayList<>(List.of(Seccion.values()));
		if (!FabricLoader.getInstance().isModLoaded("modmenu")) {
			van.remove(Seccion.MODS);
		}
		float ly = this.y + CABECERA + MARGEN, cada = (this.h - CABECERA - 2 * MARGEN + 3) / van.size();
		for (Seccion s : van) {
			this.lados.add(this.addRenderableWidget(new Lateral(s, this.x + MARGEN, ly, LADO, cada - 3)));
			ly += cada;
		}
		this.addRenderableWidget(new Cerrar());
		this.apartado().relee();
		this.llenar();
	}

	@Override
	protected void repositionElements() {
		this.rebuildWidgets();
	}

	/** Las opciones del apartado, otra vez desde el principio. */
	private void llenar() {
		this.dentro.forEach(this::removeWidget);
		this.dentro.clear();
		this.renglones.clear();
		this.tarjetas.clear();
		this.pie.clear();
		this.senalado = null;
		Apartado a = this.apartado();
		this.cx = this.x + MARGEN + LADO + 16;
		this.cw = this.x + this.w - MARGEN - this.cx;
		this.cy = this.y + CABECERA + MARGEN;
		float fin = this.y + this.h - MARGEN - PIE - AIRE;
		List<Component> paginas = a.paginas();
		if (!paginas.isEmpty()) {
			this.pagina = Math.clamp(this.pagina, 0, paginas.size() - 1);
			float letras = 0;
			for (Component n : paginas) {
				letras += mide("gruesa_13", n.getString());
			}
			float sobra = (this.cw - 6 * (paginas.size() - 1) - letras) / paginas.size(), px = this.cx;
			for (int i = 0; i < paginas.size(); i++) {
				float ancho = mide("gruesa_13", paginas.get(i).getString()) + sobra;
				this.meter(new Pagina(paginas.get(i).getString(), i, px, this.cy, ancho, 30));
				px += ancho + 6;
			}
			this.cy += 30 + AIRE;
		}
		if (a.pista() != null) {
			if (this.busca == null) {
				this.busca = new Campo(a.pista(), "", 40);
			}
			this.cy += Campo.ALTO + AIRE;
		}
		if (a.conPersonaje()) {
			this.cw -= 178;
		}
		this.ch = fin - this.cy;
		float ancho = this.cw - 12, fy = 0;
		for (Grupo g : a.grupos(this.pagina, this.buscado)) {
			if (fy > 0) {
				fy += 12;
			}
			if (g.titulo() != null) {
				this.tarjetas.add(new Tarjeta(g.titulo()::getString, true, 0, fy, ancho, 24));
				fy += 24;
			}
			if (g.rotulo() != null) {
				Component frase = g.rotulo().get();
				List<String> lineas = partir(frase.getString(), ancho);
				for (String linea : lineas) {
					this.tarjetas.add(new Tarjeta(lineas.size() == 1 ? () -> g.rotulo().get().getString() : () -> linea, false, color(frase), fy, ancho, 17));
					fy += 17;
				}
				fy += 5;
			}
			if (g.columnas() > 0) {
				float cada = (ancho - AIRE * (g.columnas() - 1)) / g.columnas();
				for (int i = 0; i < g.piezas().size(); i++) {
					int c = i % g.columnas();
					this.renglon(new Renglon(g.piezas().get(i), this.cx + c * (cada + AIRE), fy, cada, BOTON, false, true));
					if (c == g.columnas() - 1 || i == g.piezas().size() - 1) {
						fy += BOTON + 6;
					}
				}
				fy -= g.piezas().isEmpty() ? 5 : 6;
				continue;
			}
			float desde = fy;
			for (int i = 0; i < g.piezas().size(); i++) {
				Pieza p = g.piezas().get(i);
				float alto = p instanceof Paquete ? PAQUETE : FILA;
				this.renglon(new Renglon(p, this.cx, fy, ancho, alto, i > 0, false));
				fy += alto;
			}
			if (fy > desde) {
				this.tarjetas.add(new Tarjeta(null, false, 0, desde, ancho, fy - desde + 3));
				fy += 3;
			}
		}
		this.largo = fy;
		this.meta = Math.clamp(this.meta, 0, this.tope());
		this.bajado = Math.clamp(this.bajado, 0, this.tope());
		for (Pie q : a.pie()) {
			BotonPropio b = new BotonPropio(q.principal() ? Clase.DORADO : Clase.NORMAL, q.nombre(), null, () -> "", q.que());
			b.sirve = q.sirve();
			this.pie.add(this.meter(b));
		}
		this.bajar();
	}

	private <T extends AbstractWidget> T meter(T w) {
		this.dentro.add(w);
		return this.addRenderableWidget(w);
	}

	private void renglon(Renglon r) {
		this.renglones.add(this.meter(r));
	}

	private float tope() {
		return Math.max(0, this.largo - this.ch);
	}

	/** Pone cada renglón donde le toca según lo que se ha bajado. */
	private void bajar() {
		for (Renglon r : this.renglones) {
			r.colocar();
		}
		float px = this.x + this.w - MARGEN - 8, py = this.y + this.h - MARGEN - PIE + 7;
		for (BotonPropio b : this.pie.reversed()) {
			b.active = b.sirve.getAsBoolean();
			float ancho = mide("gruesa_13", b.getMessage().getString()) + 32;
			px -= ancho;
			b.colocar(px, py, ancho, 32, this.medida.unidad());
			px -= AIRE;
		}
	}

	/** Lo que mide un texto antes de dibujar. */
	private static int mide(String letra, String t) {
		return Pintor.medir(letra, t);
	}

	private static List<String> partir(String t, float ancho) {
		List<String> l = new ArrayList<>();
		for (String parrafo : t.split("\n")) {
			StringBuilder linea = new StringBuilder();
			for (String palabra : parrafo.split(" ")) {
				if (!linea.isEmpty() && mide("fina_12", linea + " " + palabra) > ancho) {
					l.add(linea.toString());
					linea.setLength(0);
				}
				linea.append(linea.isEmpty() ? "" : " ").append(palabra);
			}
			l.add(linea.toString());
		}
		return l;
	}

	private static int color(Component c) {
		return c.getStyle().getColor() == null ? VentanaPropia.SUAVE : 0xFF000000 | c.getStyle().getColor().getValue();
	}

	// ---- El ratón y las teclas ----

	private AjustesDelJuego.Teclas teclas() {
		return this.apartado() instanceof AjustesDelJuego.Teclas t && t.esperando() ? t : null;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent e, boolean doble) {
		if (this.teclas() != null) {
			this.teclas().pulsada(InputConstants.Type.MOUSE.getOrCreate(e.button()));
			return true;
		}
		float u = this.medida.unidad(), rx = (float) e.x() / u, ry = (float) e.y() / u;
		if (this.busca != null && this.busca.pulsar(rx, ry, doble)) {
			this.clearFocus();
			return true;
		}
		if (e.button() == InputConstants.MOUSE_BUTTON_LEFT && this.tope() > 0 && rx >= this.cx + this.cw - 10 && rx < this.cx + this.cw + 4 && ry >= this.cy && ry < this.cy + this.ch) {
			this.arrastraBarra = true;
			this.barraHasta(ry);
			return true;
		}
		if (rx < this.x || rx > this.x + this.w || ry < this.y || ry > this.y + this.h) {
			this.onClose();
			return true;
		}
		return super.mouseClicked(e, doble);
	}

	private void barraHasta(float ry) {
		float tira = Math.max(30, this.ch * this.ch / this.largo);
		this.bajado = this.meta = Math.clamp((ry - this.cy - tira / 2) / (this.ch - tira), 0, 1) * this.tope();
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
		if (this.arrastraBarra) {
			this.barraHasta((float) e.y() / this.medida.unidad());
			return true;
		}
		return super.mouseDragged(e, dx, dy);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent e) {
		this.arrastraBarra = false;
		return super.mouseReleased(e);
	}

	@Override
	public boolean mouseScrolled(double x, double y, double lado, double cuanto) {
		this.meta = Math.clamp(this.meta - (float) cuanto * 56, 0, this.tope());
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent e) {
		if (this.teclas() != null) {
			this.teclas().pulsada(e.isEscape() ? InputConstants.UNKNOWN : InputConstants.getKey(e));
			return true;
		}
		if (this.busca != null && this.busca.tecla(e)) {
			this.buscar();
			return true;
		}
		if (e.key() == InputConstants.KEY_TAB && e.hasControlDown()) {
			int n = this.lados.size(), i = 0;
			while (this.lados.get(i).seccion != this.seccion) {
				i++;
			}
			do {
				i = Math.floorMod(i + (e.hasShiftDown() ? -1 : 1), n);
			} while (this.lados.get(i).seccion == Seccion.MODS);
			this.ve(this.lados.get(i).seccion, 0);
			return true;
		}
		if (this.busca != null && e.key() == InputConstants.KEY_F && e.hasControlDown()) {
			this.clearFocus();
			this.busca.activar(true);
			return true;
		}
		return super.keyPressed(e);
	}

	@Override
	public boolean charTyped(CharacterEvent e) {
		if (this.busca != null && this.busca.letra(e)) {
			this.buscar();
			return true;
		}
		return super.charTyped(e);
	}

	private void buscar() {
		String t = this.busca.texto().toLowerCase();
		if (!t.equals(this.buscado)) {
			this.buscado = t;
			this.bajado = this.meta = 0;
			this.llenar();
		}
	}

	@Override
	public void onFilesDrop(List<Path> archivos) {
		int cual = this.apartado().sueltan(archivos);
		if (cual >= 0 && this.minecraft.gui.screen() == this) {
			this.ve(this.seccion, cual);
		}
	}

	@Override
	public void onClose() {
		this.apartados.values().forEach(Apartado::cierra);
		this.apartados.clear();
		if (this.minecraft.gui.screen() == this) {
			this.minecraft.gui.setScreen(this.anterior);
		}
	}

	@Override
	public void removed() {
		this.minecraft.options.save();
		// Si la sustituye otra pantalla (se corta la conexión, por ejemplo), lo que esperaba a «Aplicar» no se pierde. Después: al salir de un mundo no se puede recargar nada.
		if (this.apartados.get(Seccion.GRAFICOS) instanceof Apartado a) {
			this.minecraft.schedule(a::cierra);
		}
	}

	/** Al cerrar el juego con la ventana abierta: el juego no guarda lo que se acaba de cambiar. */
	static void guardar() {
		if (Minecraft.getInstance().gui.screen() instanceof AjustesPropios a) {
			if (a.apartados.get(Seccion.GRAFICOS) instanceof Apartado g) {
				g.cierra();
			}
			Minecraft.getInstance().options.save();
		}
	}

	// ---- El dibujo ----

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int raton, int altura, float a) {
		if (this.minecraft.level == null) {
			this.extractPanorama(g, a);
		}
		if (this.minecraft.gui.screen() == this) {
			this.extractBlurredBackground(g);
		}
		Pintor p = new Pintor(g);
		p.alfa = this.anterior instanceof PausaPropia ? 1 : Math.min(1, (Util.getMillis() - this.abierta) / 160F);
		p.caja(0, 0, p.ancho, p.alto, 0, VentanaPropia.VELO);
		p.alfa = 1;
		VentanaPropia.tintar(Tinte.AZUL);
		VentanaPropia.marco(p, this.x, this.y, this.w, this.h);
		p.recortar(this.x, this.y + 1, this.w, CABECERA);
		VentanaPropia.cabecera(p, this.x, this.y, this.w, CABECERA, "taller", 780, 72);
		p.sinRecortar();
		VentanaPropia.bajoCabecera(p, this.x, this.y + CABECERA, this.w);
		float cx = this.x + MARGEN + (this.anterior == null ? 0 : 38);
		VentanaPropia.posada(p, this.seccion.figura, cx + 27, this.y + CABECERA / 2F, 48, 0);
		p.texto("gruesa_21", "Opciones", cx + 62, this.y + 30, 0xFFFFFFFF);
		p.texto("fina_14", this.seccion.frase, cx + 62, this.y + 48, VentanaPropia.ACOMPANA);
		// La columna de los apartados, algo más oscura.
		p.caja(this.x + MARGEN + LADO + 7.5F, this.y + CABECERA + MARGEN, 1, this.h - CABECERA - 2 * MARGEN, 0, VentanaPropia.LINEA);
		p.fin();
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int raton, int altura, float a) {
		long ahora = Util.getMillis();
		float falta = this.meta - this.bajado;
		this.bajado = Math.abs(falta) < .4F ? this.meta : this.bajado + falta * (1 - (float) Math.exp((this.antes - ahora) / 55F));
		this.antes = ahora;
		this.bajar();
		VentanaPropia.tintar(Tinte.AZUL);
		for (AbstractWidget w : this.lados) {
			w.extractRenderState(g, raton, altura, a);
		}
		for (var w : this.children()) {
			if (w instanceof Cerrar || w instanceof Pagina) {
				((AbstractWidget) w).extractRenderState(g, raton, altura, a);
			}
		}
		Pintor p = this.recorte = new Pintor(g);
		if (this.busca != null) {
			this.busca.pintar(p, this.cx, this.cy - Campo.ALTO - AIRE, this.cw - 12, false);
			if (this.busca.texto().isEmpty()) {
				p.imagenDe("recipiente/lupa", this.cx + this.cw - 38, this.cy - Campo.ALTO / 2F - AIRE - 8, 16, 16, 0x90FFFFFF);
			}
		}
		p.recortar(this.cx - 3, this.cy, this.cw + 3, this.ch);
		float sube = this.cy - this.bajado;
		for (Tarjeta t : this.tarjetas) {
			if (sube + t.y + t.h > this.cy && sube + t.y < this.cy + this.ch) {
				t.pintar(p, this.cx, sube + t.y);
			}
		}
		if (this.renglones.isEmpty()) {
			p.centrado("fina_14", "No hay nada con ese nombre", this.cx + this.cw / 2, this.cy + this.ch / 2, this.cw, VentanaPropia.SUAVE);
		}
		p.fin();
		this.senalado = null;
		for (Renglon r : this.renglones) {
			if (r.seVe()) {
				r.extractRenderState(g, raton, altura, a);
				if (r.isHoveredOrFocused()) {
					this.senalado = r;
				}
			}
		}
		p = new Pintor(g);
		p.sinRecortar();
		if (this.tope() > 0) {
			this.corte(p);
		}
		this.abajo(p);
		if (this.apartado().conPersonaje()) {
			this.personaje(g, p, raton, altura);
		}
		p.fin();
		for (BotonPropio b : this.pie) {
			b.extractRenderState(g, raton, altura, a);
		}
	}

	/** Lo que sigue por arriba o por abajo se pierde en el fondo; a la derecha, la barra. */
	private void corte(Pintor p) {
		int arriba = ARGB.srgbLerp(.2F, VentanaPropia.PANEL, VentanaPropia.PANEL2), abajo = ARGB.srgbLerp(.85F, VentanaPropia.PANEL, VentanaPropia.PANEL2);
		p.alfa = Math.min(1, this.bajado / 20);
		p.caja(this.cx - 2, this.cy, this.cw - 8, 14, 0, arriba, ARGB.color(0, arriba), false);
		p.alfa = Math.min(1, (this.tope() - this.bajado) / 20);
		p.caja(this.cx - 2, this.cy + this.ch - 14, this.cw - 8, 14, 0, ARGB.color(0, abajo), abajo, false);
		p.alfa = 1;
		float bx = this.cx + this.cw - 6, tira = Math.max(30, this.ch * this.ch / this.largo);
		p.caja(bx, this.cy, 6, this.ch, 3, 0x50000000);
		p.caja(bx, this.cy + (this.ch - tira) * this.bajado / this.tope(), 6, tira, 3, this.arrastraBarra ? 0xFFFFFFFF : VentanaPropia.BARRA);
	}

	/** Lo que hace la opción señalada. Siempre en el mismo sitio: así no tapa las demás. */
	private void abajo(Pintor p) {
		float ax = this.x + MARGEN + LADO + 16, aw = this.x + this.w - MARGEN - ax, ay = this.y + this.h - MARGEN - PIE;
		VentanaPropia.hueco(p, ax, ay, aw, PIE);
		float cabe = aw - 24;
		for (BotonPropio b : this.pie) {
			cabe -= mide("gruesa_13", b.getMessage().getString()) + 32 + AIRE;
		}
		Component dice = this.senalado == null ? null : this.senalado.explica();
		boolean suyo = dice != null && !dice.getString().isBlank();
		List<String> l = partir(suyo ? dice.getString() : this.apartado().consejo(), cabe);
		int n = Math.min(l.size(), 3);
		float base = ay + PIE / 2F - (n - 1) * 7 + 4;
		for (int i = 0; i < n; i++) {
			String t = i == 2 && l.size() > 3 ? p.recortar("fina_12", l.get(i) + " " + l.get(i + 1), cabe) : l.get(i);
			p.texto("fina_12", t, ax + 12, base + i * 14, suyo ? VentanaPropia.BLANCO : VentanaPropia.SUAVE);
		}
	}

	/** El jugador, que se ve con las capas que tenga puestas y sigue al ratón. */
	private void personaje(GuiGraphicsExtractor g, Pintor p, int raton, int altura) {
		float px = this.cx + this.cw + 4, pw = this.x + this.w - MARGEN - px, u = this.medida.unidad();
		p.caja(px, this.cy, pw, this.ch, 10, VentanaPropia.AZUL, VentanaPropia.CARTA2, false);
		p.imagenDe("escena/brillo", px + pw / 2 - 120, this.cy + this.ch * .42F - 120, 240, 240, ARGB.color(110, VentanaPropia.BARRA));
		p.imagenDe("escena/brillo", px + pw / 2 - 55, this.cy + this.ch - 54, 110, 34, 0xB0000000);
		p.borde(px, this.cy, pw, this.ch, 10, 1, VentanaPropia.FILO);
		InventoryScreen.extractEntityInInventoryFollowsMouse(g, Math.round(px * u), Math.round((this.cy + 10) * u), Math.round((px + pw) * u), Math.round((this.cy + this.ch - 10) * u), Math.round(this.ch * .37F * u), .0625F, raton, altura, this.minecraft.player);
	}

	/** El nombre de un grupo, una frase suelta o el fondo de sus opciones. @param y desde arriba de todas */
	private record Tarjeta(Supplier<String> texto, boolean titulo, int color, float y, float w, float h) {
		private void pintar(Pintor p, float x, float y) {
			if (this.texto == null) {
				VentanaPropia.tarjeta(p, x, y, this.w, this.h, VentanaPropia.CARTA, VentanaPropia.CARTA2, VentanaPropia.BARRA, 0, 0);
			} else if (this.titulo) {
				VentanaPropia.seccion(p, this.texto.get(), x, y + 14, this.w);
			} else {
				p.texto("fina_12", this.texto.get(), x + 2, y + 12, this.color);
			}
		}
	}

	// ---- Los botones de la ventana ----

	/** Uno que se dibuja solo, con su brillo al pasar el ratón por encima. */
	private abstract class Pulsable extends AbstractButton {
		final float px, py, pw, ph;
		float sobre;
		private long ultimo = Util.getMillis();

		private Pulsable(String nombre, float x, float y, float w, float h) {
			super(0, 0, 0, 0, Component.literal(nombre));
			this.px = x;
			this.py = y;
			this.pw = w;
			this.ph = h;
			float u = AjustesPropios.this.medida.unidad();
			this.setRectangle(Math.round(w * u), Math.round(h * u), Math.round(x * u), Math.round(y * u));
		}

		abstract void pintar(Pintor p);

		@Override
		protected void extractContents(GuiGraphicsExtractor g, int x, int y, float a) {
			long ahora = Util.getMillis();
			this.sobre = Math.clamp(this.sobre + (this.isHoveredOrFocused() ? 1 : -1) * (ahora - this.ultimo) / 110F, 0, 1);
			this.ultimo = ahora;
			Pintor p = new Pintor(g);
			this.pintar(p);
			p.fin();
		}

		@Override
		protected void updateWidgetNarration(NarrationElementOutput o) {
			this.defaultButtonNarrationText(o);
		}
	}

	/** Un apartado, en la columna de la izquierda. */
	private final class Lateral extends Pulsable {
		private final Seccion seccion;

		private Lateral(Seccion s, float x, float y, float w, float h) {
			super(s.nombre, x, y, w, h);
			this.seccion = s;
		}

		@Override
		void pintar(Pintor p) {
			boolean esta = AjustesPropios.this.seccion == this.seccion;
			if (esta) {
				p.caja(this.px, this.py, this.pw, this.ph, 8, VentanaPropia.OTRO, VentanaPropia.OTRO2, false);
				p.borde(this.px, this.py, this.pw, this.ph, 8, 1, VentanaPropia.FILO_BOTON);
				p.caja(this.px + 4, this.py + 7, 3, this.ph - 14, 1.5F, VentanaPropia.ORO);
			} else if (this.sobre > 0) {
				p.caja(this.px, this.py, this.pw, this.ph, 8, ARGB.color(Math.round(34 * this.sobre), 0xFFFFFFFF));
			}
			int lado = Math.round(Math.min(26, this.ph - 2));
			p.figura(this.seccion.figura, this.px + 13 - lado / 2F + 10, this.py + (this.ph - lado) / 2, lado);
			p.texto("gruesa_13", this.seccion.nombre, this.px + 44, this.py + this.ph / 2 + 4.5F, esta ? VentanaPropia.ORO : ARGB.srgbLerp(this.sobre, VentanaPropia.ACOMPANA, 0xFFFFFFFF));
			if (this.seccion == Seccion.MODS) {
				p.icono("siguiente", this.px + this.pw - 14, this.py + this.ph / 2, 10, 0x90FFFFFF);
			}
		}

		@Override
		public void onPress(InputWithModifiers i) {
			if (AjustesPropios.this.seccion != this.seccion) {
				AjustesPropios.this.ve(this.seccion, 0);
			}
		}
	}

	/** Una página de un apartado que tiene varias. */
	private final class Pagina extends Pulsable {
		private final int cual;

		private Pagina(String nombre, int cual, float x, float y, float w, float h) {
			super(nombre, x, y, w, h);
			this.cual = cual;
		}

		@Override
		void pintar(Pintor p) {
			boolean esta = AjustesPropios.this.pagina == this.cual;
			if (esta) {
				VentanaPropia.macizo(p, this.px, this.py, this.pw, this.ph, VentanaPropia.OTRO, VentanaPropia.OTRO2, VentanaPropia.FILO_BOTON, 0, 0);
				p.caja(this.px + 10, this.py + this.ph - 6, this.pw - 20, 2, 1, VentanaPropia.ORO);
			} else {
				VentanaPropia.macizo(p, this.px, this.py, this.pw, this.ph, VentanaPropia.CARTA2, VentanaPropia.CARTA, VentanaPropia.BARRA, this.sobre * .6F, 0);
			}
			p.centrado("gruesa_13", this.getMessage().getString(), this.px + this.pw / 2, this.py + this.ph / 2 + 3, this.pw - 8, esta ? VentanaPropia.ORO : VentanaPropia.BLANCO);
		}

		@Override
		public void onPress(InputWithModifiers i) {
			if (AjustesPropios.this.pagina != this.cual) {
				// Cuando acabe el clic: los botones que lo atienden siguen en uso.
				AjustesPropios.this.minecraft.schedule(() -> AjustesPropios.this.ve(AjustesPropios.this.seccion, this.cual));
			}
		}
	}

	private final class Cerrar extends Pulsable {
		private Cerrar() {
			super("Volver", AjustesPropios.this.anterior == null ? AjustesPropios.this.x + AjustesPropios.this.w - MARGEN - 28 : AjustesPropios.this.x + MARGEN, AjustesPropios.this.y + 17, 28, 28);
		}

		@Override
		void pintar(Pintor p) {
			MapaPropio.salir(p, AjustesPropios.this.anterior == null ? "cerrar" : "flecha", this.px, this.py, this.isHoveredOrFocused());
		}

		@Override
		public void onPress(InputWithModifiers i) {
			AjustesPropios.this.onClose();
		}
	}

	// ---- Cada opción ----

	/** Una opción en su renglón: su nombre a la izquierda y, a la derecha, lo que se puede tocar. O, si va en columnas, un botón. */
	private final class Renglon extends AbstractWidget {
		private static final int VALOR = 92, TIRA = 160, CAJA = 196, TECLA = 148, MINIMO = 56, MAXIMO = 262;

		private final Pieza pieza;
		private final float px, arriba, pw, ph;
		private final boolean raya, boton;
		private float py, sobre;
		private boolean arrastra;
		private long ultimo = Util.getMillis();
		/** Dónde está el ratón, en unidades de Pintor. */
		private float rx, ry;

		private Renglon(Pieza pieza, float x, float arriba, float w, float h, boolean raya, boolean boton) {
			super(0, 0, 0, 0, pieza.nombre);
			this.pieza = pieza;
			this.px = x;
			this.arriba = arriba;
			this.pw = w;
			this.ph = h;
			this.raya = raya;
			this.boton = boton;
		}

		private void colocar() {
			this.active = this.pieza.activa.getAsBoolean();
			this.py = AjustesPropios.this.cy - AjustesPropios.this.bajado + this.arriba;
			float u = AjustesPropios.this.medida.unidad();
			this.setRectangle(Math.round(this.pw * u), Math.round(this.ph * u), Math.round(this.px * u), Math.round(this.py * u));
		}

		private boolean seVe() {
			return this.py + this.ph > AjustesPropios.this.cy && this.py < AjustesPropios.this.cy + AjustesPropios.this.ch;
		}

		private boolean alcanza(double y) {
			float u = AjustesPropios.this.medida.unidad();
			return y >= AjustesPropios.this.cy * u && y < (AjustesPropios.this.cy + AjustesPropios.this.ch) * u;
		}

		@Override
		public boolean isMouseOver(double x, double y) {
			return super.isMouseOver(x, y) && this.alcanza(y);
		}

		private Component explica() {
			return this.pieza instanceof Tecla t && !t.choca.get().isEmpty() ? Component.literal("Esa tecla también hace otra cosa: " + t.choca.get() + ".") : this.pieza.explica.get();
		}

		// ---- Lo que se hace con ella ----

		/** Dónde empieza lo que se toca. */
		private float derecha() {
			return this.px + this.pw - 12;
		}

		private float[] segmentos(Ciclo c) {
			List<Component> l = c.todos.get();
			if (l.size() < 2 || l.size() > 4) {
				return null;
			}
			float[] n = new float[l.size()];
			float suma = 0;
			for (int i = 0; i < n.length; i++) {
				n[i] = Math.max(MINIMO, mide("gruesa_13", Ajuste.dice(l.get(i))) + 22);
				suma += n[i];
			}
			return suma <= MAXIMO ? n : null;
		}

		@Override
		public void onClick(MouseButtonEvent e, boolean doble) {
			float u = AjustesPropios.this.medida.unidad(), x = (float) e.x() / u, der = this.derecha();
			switch (this.pieza) {
				case Ciclo c -> {
					float[] n = c.deDos() ? null : this.segmentos(c);
					if (n == null) {
						c.pasa.accept(!c.deDos() && x < der - CAJA + 30 && x >= der - CAJA ? -1 : 1);
						return;
					}
					float sx = der;
					for (float v : n) {
						sx -= v;
					}
					for (int i = 0; i < n.length; i++) {
						if (x >= sx && x < sx + n[i] && i != c.cual()) {
							c.pasa.accept(i - c.cual());
							return;
						}
						sx += n[i];
					}
				}
				case Barra b -> {
					if (x >= der - VALOR - TIRA - 8 && x <= der - VALOR + 8) {
						this.arrastra = true;
						this.mover(b, x);
					}
				}
				case Boton b -> b.que.run();
				case Tecla t -> {
					if (!t.deSerie.getAsBoolean() && x >= der - TECLA - 32 && x < der - TECLA) {
						t.devuelve.run();
					} else {
						t.espera.run();
					}
				}
				case Paquete q -> {
					float bx = der - 76;
					if (x >= bx) {
						if (q.pulsa != null) {
							q.pulsa.run();
						}
					} else if (x >= bx - 34 && q.baja != null) {
						q.baja.run();
					} else if (x >= bx - 66 && x < bx - 34 && q.sube != null) {
						q.sube.run();
					}
				}
			}
		}

		private void mover(Barra b, float x) {
			b.pon.accept(Math.clamp((x - (this.derecha() - VALOR - TIRA)) / (double) TIRA, 0, 1));
		}

		@Override
		protected void onDrag(MouseButtonEvent e, double dx, double dy) {
			if (this.arrastra && this.pieza instanceof Barra b) {
				this.mover(b, (float) e.x() / AjustesPropios.this.medida.unidad());
			}
		}

		@Override
		public void onRelease(MouseButtonEvent e) {
			if (this.arrastra && this.pieza instanceof Barra b) {
				this.arrastra = false;
				b.suelta.run();
				super.playDownSound(Minecraft.getInstance().getSoundManager());
			}
		}

		/** Las barras suenan al soltarlas. */
		@Override
		public void playDownSound(SoundManager s) {
			if (!(this.pieza instanceof Barra)) {
				super.playDownSound(s);
			}
		}

		@Override
		public boolean keyPressed(KeyEvent e) {
			if (!this.isActive()) {
				return false;
			}
			int n = e.isLeft() ? -1 : e.isRight() ? 1 : 0;
			if (this.pieza instanceof Barra b && n != 0) {
				b.pasa.accept(n);
				return true;
			}
			if (this.pieza instanceof Ciclo c && (n != 0 || e.isSelection())) {
				c.pasa.accept(n == 0 ? 1 : n);
			} else if (e.isSelection() && this.pieza instanceof Boton b) {
				b.que.run();
			} else if (e.isSelection() && this.pieza instanceof Tecla t) {
				t.espera.run();
			} else if (e.isSelection() && this.pieza instanceof Paquete q && q.pulsa != null) {
				q.pulsa.run();
			} else {
				return false;
			}
			this.playDownSound(Minecraft.getInstance().getSoundManager());
			return true;
		}

		/** Con el teclado se llega también a las que no se ven: se baja hasta ellas. */
		@Override
		public void setFocused(boolean si) {
			super.setFocused(si);
			if (si && Minecraft.getInstance().getLastInputType().isKeyboard()) {
				AjustesPropios v = AjustesPropios.this;
				v.meta = Math.clamp(v.meta, Math.clamp(this.arriba + this.ph + 20 - v.ch, 0, v.tope()), Math.clamp(this.arriba - 20, 0, v.tope()));
			}
		}

		// ---- Cómo se ve ----

		@Override
		protected void extractWidgetRenderState(GuiGraphicsExtractor g, int raton, int altura, float a) {
			long ahora = Util.getMillis();
			if (this.isHovered && !this.alcanza(altura)) {
				this.isHovered = false;
			}
			boolean encima = (this.isHoveredOrFocused() || this.arrastra) && this.active;
			this.sobre = Math.clamp(this.sobre + (encima ? 1 : -1) * (ahora - this.ultimo) / 110F, 0, 1);
			this.ultimo = ahora;
			float u = AjustesPropios.this.medida.unidad();
			this.rx = this.isHovered ? raton / u : -1;
			this.ry = altura / u;
			Pintor p = new Pintor(g);
			p.dentroDe(AjustesPropios.this.recorte);
			if (this.raya) {
				p.caja(this.px + 12, this.py - .5F, this.pw - 24, 1, 0, 0x16FFFFFF);
			}
			p.alfa = this.active ? 1 : .42F;
			if (this.boton && this.pieza instanceof Boton b) {
				this.ficha(p, b);
			} else {
				if (this.sobre > 0) {
					p.caja(this.px + 3, this.py + 2, this.pw - 6, this.ph - 3, 8, ARGB.color(Math.round(22 * this.sobre), 0xFFFFFFFF));
				}
				float medio = this.py + this.ph / 2 + .5F, der = this.derecha(), hasta = switch (this.pieza) {
					case Ciclo c -> this.ciclo(p, c, der, medio);
					case Barra b -> this.barra(p, b, der, medio);
					case Tecla t -> this.tecla(p, t, der, medio);
					case Paquete q -> this.paquete(p, q, der, medio);
					case Boton b -> {
						p.icono("siguiente", der - 6, medio, 11, ARGB.srgbLerp(this.sobre, VentanaPropia.BARRA, 0xFFFFFFFF));
						yield der - 20;
					}
				};
				if (!(this.pieza instanceof Paquete)) {
					p.desde("gruesa_13", this.pieza.nombre.getString(), this.px + 14, medio + 4, hasta - this.px - 26, VentanaPropia.BLANCO);
				}
			}
			p.fin();
			if (this.isHovered) {
				g.requestCursor(this.active ? CursorTypes.POINTING_HAND : CursorTypes.NOT_ALLOWED);
			}
		}

		private void ficha(Pintor p, Boton b) {
			boolean si = b.elegido.getAsBoolean();
			if (si) {
				VentanaPropia.dorado(p, this.px, this.py, this.pw, this.ph, this.sobre, 0);
			} else {
				VentanaPropia.macizo(p, this.px, this.py, this.pw, this.ph, VentanaPropia.CARTA2, VentanaPropia.CARTA, VentanaPropia.BARRA, this.sobre * .7F, 0);
			}
			String t = b.nombre.getString();
			if (Pintor.tiene(t)) {
				p.centrado("gruesa_13", t, this.px + this.pw / 2, this.py + this.ph / 2 + 3, this.pw - 16, si ? VentanaPropia.TINTA : VentanaPropia.BLANCO);
			} else {
				p.centradoDeMinecraft(t, this.px + this.pw / 2, this.py + this.ph / 2 - 1.5F, si ? VentanaPropia.TINTA : VentanaPropia.BLANCO);
			}
		}

		private boolean raton(float x, float y, float w, float h) {
			return this.active && this.rx >= x && this.rx < x + w && this.ry >= y && this.ry < y + h;
		}

		private int valor() {
			return this.pieza.cambiada.getAsBoolean() ? VentanaPropia.ORO : VentanaPropia.BLANCO;
		}

		/** @return dónde empieza, para que el nombre no lo pise */
		private float ciclo(Pintor p, Ciclo c, float der, float medio) {
			if (c.deDos()) {
				PerfilPropio.interruptor(p, der - 38, medio - 11, c.encendida());
				if (c.cambiada.getAsBoolean()) {
					p.borde(der - 39, medio - 12, 40, 24, 12, 1.5F, VentanaPropia.ORO);
				}
				return der - 40;
			}
			float[] n = this.segmentos(c);
			if (n == null) {
				float x = der - CAJA;
				p.caja(x, medio - 12, CAJA, 24, 8, VentanaPropia.HUNDIDA);
				p.borde(x, medio - 12, CAJA, 24, 8, 1, VentanaPropia.LINEA);
				boolean atras = this.raton(x, medio - 12, 30, 24), sigue = this.raton(x + 30, medio - 12, CAJA - 30, 24);
				p.icono("anterior", x + 13, medio, 10, atras ? 0xFFFFFFFF : VentanaPropia.BARRA);
				p.icono("siguiente", der - 13, medio, 10, sigue ? 0xFFFFFFFF : VentanaPropia.BARRA);
				p.centrado("gruesa_13", Ajuste.dice(c.valor.get()), x + CAJA / 2F, medio + 4, CAJA - 52, this.valor());
				return x;
			}
			float ancho = 0;
			for (float v : n) {
				ancho += v;
			}
			float x = der - ancho;
			p.caja(x, medio - 12, ancho, 24, 8, VentanaPropia.HUNDIDA);
			p.borde(x, medio - 12, ancho, 24, 8, 1, VentanaPropia.LINEA);
			int esta = c.cual();
			float sx = x;
			for (int i = 0; i < n.length; i++) {
				if (i == esta) {
					p.caja(sx + 2, medio - 10, n[i] - 4, 20, 6, VentanaPropia.OTRO, VentanaPropia.OTRO2, false);
					p.borde(sx + 2, medio - 10, n[i] - 4, 20, 6, 1, VentanaPropia.FILO_BOTON);
				}
				p.centrado("gruesa_13", Ajuste.dice(c.todos.get().get(i)), sx + n[i] / 2, medio + 4, n[i] - 8, i == esta ? this.valor() : this.raton(sx, medio - 12, n[i], 24) ? 0xFFFFFFFF : VentanaPropia.SUAVE);
				sx += n[i];
			}
			return x;
		}

		private float barra(Pintor p, Barra b, float der, float medio) {
			float x = der - VALOR - TIRA, van = (float) Math.clamp(b.lee.getAsDouble(), 0, 1) * TIRA, r = this.arrastra || this.raton(x - 8, medio - 12, TIRA + 16, 24) ? 8 : 7;
			p.caja(x, medio - 3, TIRA, 6, 3, VentanaPropia.HUNDIDA);
			p.borde(x, medio - 3, TIRA, 6, 3, 1, VentanaPropia.LINEA);
			if (van > 3) {
				p.caja(x, medio - 3, van, 6, 3, VentanaPropia.BARRA2, VentanaPropia.BARRA, true);
			}
			p.caja(x + van - r - 1, medio - r, 2 * r + 2, 2 * r + 2, r + 1, 0x60000000);
			p.caja(x + van - r, medio - r, 2 * r, 2 * r, r, 0xFFFFFFFF, 0xFFD5E2F8, false);
			p.ajustado("gruesa_13", Ajuste.dice(b.valor.get()), der, medio + 4, VALOR - 14, this.valor(), 1);
			return x - 8;
		}

		private float tecla(Pintor p, Tecla t, float der, float medio) {
			float x = der - TECLA;
			boolean espera = t.esperando.getAsBoolean();
			VentanaPropia.macizo(p, x, medio - 13, TECLA, 27, espera ? VentanaPropia.HUNDIDA : VentanaPropia.OTRO, espera ? VentanaPropia.HUNDIDA : VentanaPropia.OTRO2, espera ? VentanaPropia.ORO : VentanaPropia.FILO_BOTON, this.raton(x, medio - 13, TECLA, 26) && !espera ? 1 : 0, 0);
			p.centrado("gruesa_13", espera ? "Pulsa una tecla" : t.tecla.get().getString(), x + TECLA / 2F, medio + 3.5F, TECLA - 14, espera ? VentanaPropia.ORO : t.choca.get().isEmpty() ? VentanaPropia.BLANCO : VentanaPropia.CORAL);
			if (t.deSerie.getAsBoolean()) {
				return x;
			}
			boolean encima = this.raton(x - 32, medio - 13, 30, 26);
			p.caja(x - 31, medio - 12, 25, 24, 7, encima ? 0x50FFFFFF : 0x20FFFFFF);
			p.imagenDe("recipiente/deshacer", x - 26, medio - 7.5F, 15, 15, 0xFFFFFFFF);
			return x - 34;
		}

		private float paquete(Pintor p, Paquete q, float der, float medio) {
			p.caja(this.px + 12, medio - 18, 36, 36, 6, VentanaPropia.HUNDIDA);
			p.imagenDeMinecraft(q.dibujo, this.px + 12, medio - 18, 36);
			p.esquinas(this.px + 12, medio - 18, 36, 36, 6, VentanaPropia.CARTA2, VentanaPropia.CARTA);
			float bx = der - 76, hasta = bx;
			if (q.pulsa == null) {
				p.centrado("fina_12", "Fijo", bx + 38, medio + 4, 76, VentanaPropia.APAGADO);
			} else {
				boolean encima = this.raton(bx, medio - 13, 76, 26);
				VentanaPropia.macizo(p, bx, medio - 13, 76, 27, q.puesto ? VentanaPropia.CARTA2 : VentanaPropia.OTRO, q.puesto ? VentanaPropia.CARTA : VentanaPropia.OTRO2, VentanaPropia.FILO_BOTON, encima ? 1 : 0, 0);
				p.centrado("gruesa_13", q.puesto ? "Quitar" : "Usar", bx + 38, medio + 3.5F, 66, VentanaPropia.BLANCO);
			}
			if (q.sube != null || q.baja != null) {
				hasta = bx - 68;
				for (int i = 0; i < 2; i++) {
					boolean vale = (i == 0 ? q.sube : q.baja) != null, encima = vale && this.raton(bx - 66 + 32 * i, medio - 13, 30, 26);
					p.caja(bx - 65 + 32 * i, medio - 12, 27, 24, 7, encima ? 0x50FFFFFF : vale ? 0x20FFFFFF : 0x0CFFFFFF);
					p.flecha(bx - 51.5F + 32 * i, medio, 7, i == 0 ? 0 : 180, vale ? 0xFFFFFFFF : 0x50FFFFFF);
				}
			}
			float tx = this.px + 58, cabe = hasta - tx - 12;
			p.desde("gruesa_13", p.recortar("gruesa_13", q.nombre.getString(), cabe), tx, medio - 3, cabe, VentanaPropia.BLANCO);
			p.texto("fina_12", p.recortar("fina_12", q.frase, cabe), tx, medio + 13, VentanaPropia.SUAVE);
			return hasta;
		}

		@Override
		protected void updateWidgetNarration(NarrationElementOutput o) {
			String valor = switch (this.pieza) {
				case Ciclo c -> ": " + c.valor.get().getString();
				case Barra b -> ": " + b.valor.get().getString();
				case Tecla t -> ": " + t.tecla.get().getString();
				default -> "";
			};
			o.add(NarratedElementType.TITLE, Component.literal(this.pieza.nombre.getString() + valor));
			Component dice = this.pieza.explica.get();
			if (dice != null) {
				o.add(NarratedElementType.HINT, dice);
			}
		}
	}
}
