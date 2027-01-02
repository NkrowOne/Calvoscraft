package gg.calvos.craft.cliente;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.cursor.CursorTypes;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import xaero.common.minimap.waypoints.Waypoint;
import xaero.hud.minimap.waypoint.WaypointColor;
import xaero.hud.minimap.waypoint.WaypointPurpose;
import xaero.hud.minimap.world.MinimapWorld;

/** Guardar un sitio en el mapa o cambiar uno que ya lo está: nombre, coordenadas y color. Sustituye en el servidor a la ventana de Xaero, que tiene quince casillas. */
public final class SitioPropio extends Screen {
	private static final WaypointColor[] COLORES = {
		WaypointColor.RED, WaypointColor.GOLD, WaypointColor.YELLOW, WaypointColor.GREEN, WaypointColor.DARK_GREEN, WaypointColor.AQUA,
		WaypointColor.BLUE, WaypointColor.DARK_PURPLE, WaypointColor.PURPLE, WaypointColor.BROWN, WaypointColor.GRAY, WaypointColor.WHITE
	};
	private static final int ANCHO = 440, CABECERA = 52, AIRE = 18, BOTON = 34;

	private record Zona(float x, float y, float w, float h, Runnable que) {
	}

	private final Screen anterior;
	/** El que se cambia, o null si es nuevo. */
	private final Waypoint punto;
	private final MinimapWorld mundo;
	private final Campo nombre, donde;
	private WaypointColor color;
	private final List<Zona> zonas = new ArrayList<>();
	private float unidad = 1, ratonX, ratonY;
	private float[] panel = {0, 0, 0, 0};
	private boolean mal, seguro;
	private Campo escribe;

	private SitioPropio(Screen anterior, MinimapWorld mundo, Waypoint punto, String nombre, int x, int y, int z, WaypointColor color) {
		super(Component.literal(punto == null ? titulo(x, y, z) : "Editar el sitio"));
		this.anterior = anterior;
		this.mundo = mundo;
		this.punto = punto;
		this.nombre = new Campo("Por ejemplo: Mina de hierro", nombre, 32);
		this.donde = new Campo("X Y Z", x + (y == Puntos.SIN_ALTURA ? "" : " " + y) + " " + z, 40);
		this.color = color;
	}

	/** Aquí y no al crearla: al irse la ventana anterior, su casilla deja al juego sin recibir letras. */
	@Override
	protected void init() {
		super.init();
		if (!this.donde.activo()) {
			this.nombre.activar(false);
			this.nombre.activar(true);
		}
	}

	/** @return null si Xaero todavía no está listo */
	public static SitioPropio nuevo(Screen anterior, String nombre, int x, int y, int z) {
		MinimapWorld m = Puntos.mundo();
		return m == null ? null : new SitioPropio(anterior, m, null, nombre, x, y, z, COLORES[Puntos.todos().size() % COLORES.length]);
	}

	/** Si se guarda el lugar donde está el jugador, la ventana se llama como el botón del mapa. */
	private static String titulo(int x, int y, int z) {
		var j = Minecraft.getInstance().player;
		return j != null && j.getBlockX() == x && j.getBlockY() == y && j.getBlockZ() == z ? "Marcar ubicación actual" : "Guardar un sitio";
	}

	/** Donde está el jugador. */
	public static SitioPropio aqui() {
		var j = Minecraft.getInstance().player;
		return j == null ? null : nuevo(null, "", j.getBlockX(), j.getBlockY(), j.getBlockZ());
	}

	/** El que otro jugador ha compartido en el chat. */
	public static SitioPropio recibido(Waypoint w, MinimapWorld mundo) {
		return new SitioPropio(null, mundo, null, w.getLocalizedName(), w.getX(), w.isYIncluded() ? w.getY() : Puntos.SIN_ALTURA, w.getZ(), w.getWaypointColor());
	}

	static SitioPropio editar(Screen anterior, Waypoint w) {
		return new SitioPropio(anterior, Puntos.mundo(), w, w.getLocalizedName(), w.getX(), w.isYIncluded() ? w.getY() : Puntos.SIN_ALTURA, w.getZ(), w.getWaypointColor());
	}

	private void aceptar() {
		int[] p = Puntos.coordenadas(this.donde.texto());
		if (p == null || !Puntos.cabe(p[0], p[2])) {
			this.mal = true;
			this.nombre.activar(false);
			this.donde.activar(true);
			return;
		}
		String como = this.nombre.texto().isEmpty() ? "Sitio " + (Puntos.todos().size() + 1) : this.nombre.texto();
		String letra = como.substring(0, como.offsetByCodePoints(0, 1)).toUpperCase(Locale.ROOT);
		boolean alto = p[1] != Puntos.SIN_ALTURA;
		if (this.punto == null) {
			Puntos.anadir(this.mundo, new Waypoint(p[0], alto ? p[1] : 0, p[2], como, letra, this.color, WaypointPurpose.NORMAL, false, alto));
			GentePropia.quitar(this.minecraft.level.dimension(), p[0], p[2]); // Si se lo habían enviado, ya es suyo: una sola marca.
		} else {
			if (!como.equals(this.punto.getLocalizedName())) {
				this.punto.setName(como);
				this.punto.setSymbol(letra);
			}
			this.punto.setX(p[0]);
			this.punto.setY(alto ? p[1] : 0);
			this.punto.setZ(p[2]);
			this.punto.setYIncluded(alto);
			this.punto.setColor(this.color.ordinal());
			Puntos.guardar(this.mundo);
		}
		this.onClose();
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
		if (!this.seguro && Campo.intro(e)) {
			this.aceptar();
			return true;
		}
		if (!this.seguro && e.key() == InputConstants.KEY_TAB) {
			boolean alla = this.nombre.activo();
			this.nombre.activar(!alla);
			this.donde.activar(alla);
			return true;
		}
		if (this.donde.tecla(e)) {
			this.mal = false;
			return true;
		}
		return this.nombre.tecla(e) || super.keyPressed(e);
	}

	@Override
	public boolean charTyped(CharacterEvent e) {
		this.mal &= !this.donde.activo();
		return !this.seguro && (this.nombre.letra(e) || this.donde.letra(e));
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent e, boolean doble) {
		if (e.button() != InputConstants.MOUSE_BUTTON_LEFT) {
			return true;
		}
		float x = (float) e.x() / this.unidad, y = (float) e.y() / this.unidad;
		for (Zona q : this.zonas) {
			if (x >= q.x && x < q.x + q.w && y >= q.y && y < q.y + q.h) {
				AbstractWidget.playButtonClickSound(this.minecraft.getSoundManager());
				q.que.run();
				return true;
			}
		}
		if (!this.seguro) {
			boolean uno = this.nombre.pulsar(x, y, doble), otro = this.donde.pulsar(x, y, doble);
			this.escribe = uno ? this.nombre : otro ? this.donde : null;
		}
		if (x < this.panel[0] || x > this.panel[0] + this.panel[2] || y < this.panel[1] || y > this.panel[1] + this.panel[3]) {
			this.onClose();
		}
		return true;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
		if (this.escribe != null) {
			this.escribe.apuntar((float) e.x() / this.unidad, true);
		}
		return true;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent e) {
		this.escribe = null;
		return true;
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int x, int y, float a) {
		this.extractBlurredBackground(g);
	}

	private boolean zona(float x, float y, float w, float h, Runnable que) {
		this.zonas.add(new Zona(x, y, w, h, que));
		return this.ratonX >= x && this.ratonX < x + w && this.ratonY >= y && this.ratonY < y + h;
	}

	/** Un botón con su texto centrado. @return si está el ratón encima */
	private boolean boton(Pintor p, String t, float x, float y, float w, int arriba, int abajo, int filo, int tinta, Runnable que) {
		boolean encima = this.zona(x, y, w, BOTON, que);
		VentanaPropia.macizo(p, x, y, w, BOTON, arriba, abajo, filo, encima ? 1 : 0, 0);
		p.texto("gruesa_13", t, x + (w - p.mide("gruesa_13", t)) / 2, y + BOTON / 2F + 3, tinta);
		return encima;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int raton, int altura, float a) {
		Pintor p = new Pintor(g);
		this.unidad = p.unidad();
		this.ratonX = raton / this.unidad;
		this.ratonY = altura / this.unidad;
		this.zonas.clear();
		VentanaPropia.tintar(this.seguro ? Tinte.ALERTA : Tinte.AZUL);
		p.caja(0, 0, p.ancho, p.alto, 0, VentanaPropia.VELO);
		float w = Math.min(ANCHO, p.ancho - 24), h = this.seguro ? CABECERA + AIRE + 44 + BOTON + AIRE : CABECERA + AIRE + 2 * (18 + Campo.ALTO + 12) + 18 + 30 + 20 + BOTON + AIRE;
		float x = Math.round((p.ancho - w) / 2), y = Math.round((p.alto - h) / 2);
		this.panel = new float[] {x, y, w, h};
		VentanaPropia.marco(p, x, y, w, h);
		VentanaPropia.cabecera(p, x, y, w, CABECERA, "amanecer_c", Math.min(420, Math.round(w)), CABECERA);
		VentanaPropia.bajoCabecera(p, x, y + CABECERA, w);
		if (this.seguro) {
			p.imagenDe("ventana/alerta", x + 14, y - 8, 56, 0xFFFFFFFF);
		} else {
			VentanaPropia.posada(p, "descubre", x + 42, y + 18, 60, 0);
		}
		p.texto("gruesa_18", this.seguro ? "¿Seguro?" : this.title.getString(), x + 80, y + CABECERA / 2F + 6, 0xFFFFFFFF);
		boolean mano = MapaPropio.cerrar(p, x + w - 40, y + 12, this.zona(x + w - 40, y + 12, 28, 28, this::onClose));
		float cx = x + AIRE, cy = y + CABECERA + AIRE, cw = w - 2 * AIRE;
		if (this.seguro) {
			p.texto("fina_14", p.recortar("fina_14", "¿Seguro que quieres eliminar «" + this.punto.getLocalizedName() + "»?", cw), cx, cy + 16, VentanaPropia.BLANCO);
			cy += 44;
			float medio = (cw - 10) / 2;
			mano |= this.boton(p, "Sí, eliminar", cx, cy, medio, 0xFFB23A3E, 0xFF7E2430, 0xFFF77575, 0xFFFFFFFF, () -> {
				Puntos.borrar(this.punto);
				this.onClose();
			});
			mano |= this.boton(p, "No", cx + medio + 10, cy, medio, VentanaPropia.OTRO, VentanaPropia.OTRO2, VentanaPropia.FILO_BOTON, 0xFFFFFFFF, () -> this.seguro = false);
		} else {
			p.texto("gruesa_10", "Nombre", cx + 2, cy + 10, VentanaPropia.SUAVE);
			this.nombre.pintar(p, cx, cy + 18, cw, false);
			cy += 18 + Campo.ALTO + 12;
			p.texto("gruesa_10", this.mal ? "Escribe tres números, X Y Z, dentro del mundo. Por ejemplo: 120 64 -300" : "Coordenadas (X Y Z)", cx + 2, cy + 10, this.mal ? VentanaPropia.CORAL : VentanaPropia.SUAVE);
			this.donde.pintar(p, cx, cy + 18, cw, this.mal);
			cy += 18 + Campo.ALTO + 12;
			p.texto("gruesa_10", "Color", cx + 2, cy + 10, VentanaPropia.SUAVE);
			cy += 18;
			float cada = cw / COLORES.length;
			for (int i = 0; i < COLORES.length; i++) {
				WaypointColor c = COLORES[i];
				float px = cx + i * cada + (cada - 26) / 2;
				boolean encima = this.zona(px, cy, 26, 26, () -> this.color = c);
				mano |= encima;
				p.caja(px, cy, 26, 26, 7, c.getHex());
				if (this.color == c) {
					p.borde(px - 3, cy - 3, 32, 32, 9, 2, VentanaPropia.BLANCO);
				} else if (encima) {
					p.borde(px - 2, cy - 2, 30, 30, 9, 1.5F, VentanaPropia.SUAVE);
				}
			}
			cy += 30 + 20;
			float largo = this.punto == null ? cw : cw - 130;
			boolean encima = this.zona(cx, cy, largo, BOTON, this::aceptar);
			mano |= encima;
			VentanaPropia.dorado(p, cx, cy, largo, BOTON, encima ? 1 : 0, 0);
			p.texto("gruesa_13", "Guardar", cx + (largo - p.mide("gruesa_13", "Guardar")) / 2, cy + BOTON / 2F + 3, VentanaPropia.TINTA);
			if (this.punto != null) {
				mano |= this.boton(p, "Eliminar", cx + largo + 10, cy, 120, 0xFFB23A3E, 0xFF7E2430, 0xFFF77575, 0xFFFFFFFF, () -> this.seguro = true);
			}
		}
		p.fin();
		if (mano) {
			g.requestCursor(CursorTypes.POINTING_HAND);
		}
	}
}
