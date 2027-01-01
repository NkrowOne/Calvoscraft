package gg.calvos.craft.cliente;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.cursor.CursorTypes;
import java.text.Normalizer;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Una casilla y su botón, sobre el mapa: el nombre de una casa o cuántas monedas se envían. Lo demás lo hace el comando de siempre, con sus límites. */
final class CasillaPropia extends Screen {
	private static final int ANCHO = 440, CABECERA = 52, AIRE = 18, BOTON = 34;
	/** Las partes de «/casa» (juego/Casas.java). */
	private static final List<String> RESERVADOS = List.of("guardar", "borrar", "lista", "renombrar");

	private final Screen anterior;
	private final Tinte tinte;
	private final String figura, pide, boton;
	private final Campo campo;
	/** Lo escrito, como lo admite el comando; y lo que tiene de malo, o null si vale. */
	private final UnaryOperator<String> limpia, pega;
	private final Consumer<String> hacer;
	private float unidad = 1;
	private float[] panel = {0, 0, 0, 0}, aspa = {0, 0, 0, 0}, guardar = {0, 0, 0, 0};
	private String mal;
	private boolean arrastra;

	private CasillaPropia(Screen anterior, String titulo, String figura, String pide, String boton, Campo campo, UnaryOperator<String> limpia, UnaryOperator<String> pega, Consumer<String> hacer) {
		super(Component.literal(titulo));
		this.anterior = anterior;
		this.tinte = Tinte.por(figura);
		this.figura = figura;
		this.pide = pide;
		this.boton = boton;
		this.campo = campo;
		this.limpia = limpia;
		this.pega = pega;
		this.hacer = hacer;
	}

	/**
	 * @param casas las que ya tiene, como las escribe el comando
	 * @param cual la que cambia de nombre, o null si es nueva
	 * @param hacer recibe el nombre ya como lo admite el comando
	 */
	static CasillaPropia casa(Screen anterior, List<String> casas, String cual, Consumer<String> hacer) {
		boolean nueva = cual == null;
		return new CasillaPropia(anterior, nueva ? "Establecer como casa" : "Renombrar la casa", "cama", nueva ? "Nombre para tu ubicación actual" : "Nombre nuevo", nueva ? "Establecer" : "Guardar",
			new Campo("Por ejemplo: Granja", nueva || cual.equals("casa") ? "" : cual.replace('_', ' '), 24),
			t -> t.isEmpty() && nueva && !casas.contains("casa") ? "casa" // La primera no necesita nombre: se vuelve con «/casa».
				: Normalizer.normalize(t, Normalizer.Form.NFD).replaceAll("\\s+", "_").replaceAll("[^0-9A-Za-z_.+-]", ""),
			n -> n.isEmpty() ? "Escribe un nombre con letras o números" : RESERVADOS.contains(n) ? "Ese nombre no se puede usar" : !n.equals(cual) && casas.contains(n) ? "Ya tienes una casa con ese nombre" : null,
			n -> {
				if (!n.equals(cual)) {
					hacer.accept(n);
				}
			});
	}

	/** @param hacer recibe la cantidad, solo con cifras */
	static CasillaPropia monedas(Screen anterior, String nombre, Consumer<String> hacer) {
		return new CasillaPropia(anterior, "Enviar monedas", "monedas", "Cantidad para " + nombre, "Enviar", new Campo("Por ejemplo: 100", "", 9),
			t -> t.replaceAll("[.\\s]", "").replaceFirst("^0+", ""), n -> n.matches("\\d{1,6}") ? null : "Escribe una cantidad con cifras", hacer);
	}

	@Override
	protected void init() {
		super.init();
		this.campo.activar(false);
		this.campo.activar(true);
	}

	private void aceptar() {
		String limpio = this.limpia.apply(this.campo.texto());
		this.mal = this.pega.apply(limpio);
		if (this.mal == null) {
			this.onClose();
			this.hacer.accept(limpio);
		}
	}

	@Override
	public void onClose() {
		this.minecraft.gui.setScreen(this.anterior);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public boolean keyPressed(KeyEvent e) {
		if (Campo.intro(e)) {
			this.aceptar();
			return true;
		}
		if (this.campo.tecla(e)) {
			this.mal = null;
			return true;
		}
		return e.key() == InputConstants.KEY_ESCAPE && super.keyPressed(e);
	}

	@Override
	public boolean charTyped(CharacterEvent e) {
		this.mal = null;
		return this.campo.letra(e);
	}

	private static boolean dentro(float[] z, float x, float y) {
		return x >= z[0] && x < z[0] + z[2] && y >= z[1] && y < z[1] + z[3];
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent e, boolean doble) {
		if (e.button() != InputConstants.MOUSE_BUTTON_LEFT) {
			return true;
		}
		float x = (float) e.x() / this.unidad, y = (float) e.y() / this.unidad;
		if (dentro(this.guardar, x, y)) {
			AbstractWidget.playButtonClickSound(this.minecraft.getSoundManager());
			this.aceptar();
		} else if (dentro(this.aspa, x, y) || !dentro(this.panel, x, y)) {
			AbstractWidget.playButtonClickSound(this.minecraft.getSoundManager());
			this.onClose();
		} else {
			this.arrastra = this.campo.pulsar(x, y, doble);
			this.campo.activar(true);
		}
		return true;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
		if (this.arrastra) {
			this.campo.apuntar((float) e.x() / this.unidad, true);
		}
		return true;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent e) {
		this.arrastra = false;
		return true;
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int x, int y, float a) {
		this.extractBlurredBackground(g);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int raton, int altura, float a) {
		Pintor p = new Pintor(g);
		this.unidad = p.unidad();
		float rx = raton / this.unidad, ry = altura / this.unidad;
		VentanaPropia.tintar(this.tinte);
		p.caja(0, 0, p.ancho, p.alto, 0, VentanaPropia.VELO);
		float w = Math.min(ANCHO, p.ancho - 24), h = CABECERA + AIRE + 18 + Campo.ALTO + 18 + BOTON + AIRE;
		float x = Math.round((p.ancho - w) / 2), y = Math.round((p.alto - h) / 2);
		this.panel = new float[] {x, y, w, h};
		VentanaPropia.marco(p, x, y, w, h);
		VentanaPropia.cabecera(p, x, y, w, CABECERA, "amanecer_c", Math.min(420, Math.round(w)), CABECERA);
		VentanaPropia.bajoCabecera(p, x, y + CABECERA, w);
		VentanaPropia.posada(p, this.figura, x + 42, y + 18, 60, 0);
		p.texto("gruesa_18", this.title.getString(), x + 80, y + CABECERA / 2F + 6, 0xFFFFFFFF);
		this.aspa = new float[] {x + w - 40, y + 12, 28, 28};
		boolean mano = MapaPropio.cerrar(p, x + w - 40, y + 12, dentro(this.aspa, rx, ry));
		float cx = x + AIRE, cy = y + CABECERA + AIRE, cw = w - 2 * AIRE;
		p.texto("gruesa_10", this.mal != null ? this.mal : this.pide, cx + 2, cy + 10, this.mal != null ? VentanaPropia.CORAL : VentanaPropia.SUAVE);
		this.campo.pintar(p, cx, cy + 18, cw, this.mal != null);
		cy += 18 + Campo.ALTO + 18;
		this.guardar = new float[] {cx, cy, cw, BOTON};
		boolean encima = dentro(this.guardar, rx, ry);
		VentanaPropia.dorado(p, cx, cy, cw, BOTON, encima ? 1 : 0, 0);
		p.texto("gruesa_13", this.boton, cx + (cw - p.mide("gruesa_13", this.boton)) / 2, cy + BOTON / 2F + 3, VentanaPropia.TINTA);
		p.fin();
		if (mano || encima) {
			g.requestCursor(CursorTypes.POINTING_HAND);
		}
	}
}
