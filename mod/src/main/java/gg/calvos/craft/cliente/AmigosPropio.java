package gg.calvos.craft.cliente;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.cursor.CursorTypes;
import gg.calvos.craft.red.AmigosPayload;
import gg.calvos.craft.red.GentePayload.Trato;
import gg.calvos.craft.red.ListaPayload.Lugar;
import gg.calvos.craft.red.MisAmigosPayload;
import gg.calvos.craft.red.MisAmigosPayload.Ficha;
import gg.calvos.craft.red.PideGentePayload.Que;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;

/**
 * Los amigos: a la izquierda, la lista; al lado, el que se elige, con su personaje delante del sitio en el que está y lo que se puede hacer con él.
 * El servidor los manda todos a la vez (juego/MenuAmigos.java) y solo vuelve a escribir si algo cambia: pasar de uno a otro es inmediato.
 * Lo que da o quita se pide como en el panel del mapa (GentePropia); lo demás son las órdenes de siempre.
 */
public final class AmigosPropio extends Screen {
	private static final int ANCHO = 800, ALTO = 504, CABECERA = 52, MARGEN = 14, AIRE = 8, LISTA = 236, FILA = 44, TITULO = 25, PIE = 36, AZULEJO = 46, TARJETA = 44;
	/** Cada cuántos tics se pregunta si algo ha cambiado. */
	private static final int CADA = 40;
	/** Lo que se ve una respuesta, lo que se funde al irse y lo que tarda en cambiar de un amigo a otro, en milisegundos. */
	private static final int RESPUESTA = 3600, FUNDE = 250, CAMBIO = 200;
	private static final int ROJO = 0xFFB23A3E, ROJO2 = 0xFF7E2430;

	/** Algo que se puede pulsar. Cuánto tiene de iluminado y de hundido se guarda aparte, por su clave, para que no dé saltos. */
	private record Zona(String clave, float x, float y, float w, float h, Runnable que) {
		boolean dentro(float px, float py) {
			return px >= this.x && px < this.x + this.w && py >= this.y && py < this.y + this.h;
		}
	}

	private record Seccion(String nombre, List<Ficha> gente) {
	}

	/** La que se ha dejado para ir a otra ventana: al volver, la lista sigue por donde iba. */
	private static AmigosPropio dejada;
	/** El número que le ha dado el servidor, y si se puede volver a otra (juego/Camino.java). */
	private int ventana;
	private boolean vuelve;
	private final Personaje personaje = new Personaje();
	private final List<Zona> zonas = new ArrayList<>();
	private final Map<String, float[]> luces = new HashMap<>();
	private MisAmigosPayload datos = new MisAmigosPayload(0, false, null, "", false, List.of());
	private UUID elegido;
	/** Se ha pulsado «Quitar de mis amigos» y falta confirmarlo. */
	private boolean quita;
	private String dice = "", nota, pulsada, escena, escenaAntes;
	private long diceHasta, cambiado, antes = Util.getMillis();
	private float unidad = 1, ratonX, ratonY, paso, baja, quiere, tope, alto = -1;
	private boolean tapado, mano;
	private float[] panel = {0, 0, 0, 0}, lista = {0, 0, 0, 0}, barra = {0, 0, 0};
	/** Por dónde se ha cogido la barra de la lista, o -1. */
	private float agarre = -1;
	private int tics;

	private AmigosPropio() {
		super(Component.literal("Amigos"));
	}

	// ---- Lo que llega del servidor ----

	static void recibir(MisAmigosPayload m) {
		Minecraft mc = Minecraft.getInstance();
		Screen delante = mc.gui.screen();
		AmigosPropio a = delante instanceof AmigosPropio q ? q : null;
		if (m.ventana() == 0) {
			if (a != null) {
				a.datos = m;
				a.comprobar();
			}
			return;
		}
		if (a == null) {
			a = dejada != null ? dejada : new AmigosPropio();
			a.datos = m;
			a.comprobar();
			mc.gui.setScreen(a);
		}
		dejada = null;
		a.ventana = m.ventana();
		a.vuelve = m.vuelve();
		a.datos = m;
		if (m.elige() != null) {
			a.elegir(m.elige());
		}
		a.comprobar();
		if (!m.aviso().isEmpty()) {
			a.decir(m.aviso());
		}
	}

	void decir(String t) {
		this.dice = t;
		this.diceHasta = Util.getMillis() + RESPUESTA;
	}

	/** Si quien se enseñaba ya no está, se pasa al primero que lo merezca: quien espera respuesta, quien está en línea, quien sea. */
	private void comprobar() {
		if (this.elegida() == null) {
			this.quita = false;
			this.elegido = this.secciones().stream().filter(s -> !s.nombre.equals(OTROS)).flatMap(s -> s.gente.stream()).map(Ficha::id).findFirst().orElse(null);
			this.empezar();
		}
	}

	private Ficha elegida() {
		return this.datos.fichas().stream().filter(f -> f.id().equals(this.elegido)).findFirst().orElse(null);
	}

	private void elegir(UUID id) {
		if (!id.equals(this.elegido)) {
			this.elegido = id;
			this.quita = false;
			this.empezar();
		}
	}

	private void empezar() {
		this.cambiado = Util.getMillis();
		Ficha f = this.elegida();
		if (f != null && (f.enLinea() || f.trato() == Trato.TE_ANADIO)) {
			this.personaje.saludar();
		}
	}

	private static final String OTROS = "Jugadores en línea";

	private List<Seccion> secciones() {
		List<Seccion> l = new ArrayList<>();
		this.seccion(l, "Solicitudes", f -> f.trato() == Trato.TE_ANADIO);
		this.seccion(l, "En línea", f -> f.trato() == Trato.MUTUO && f.enLinea());
		this.seccion(l, "Sin conexión", f -> f.trato() == Trato.MUTUO && !f.enLinea());
		this.seccion(l, "Falta su respuesta", f -> f.trato() == Trato.ESPERA);
		this.seccion(l, OTROS, f -> f.trato() == Trato.NADA);
		return l;
	}

	private void seccion(List<Seccion> l, String nombre, java.util.function.Predicate<Ficha> cuales) {
		List<Ficha> g = this.datos.fichas().stream().filter(cuales).sorted(Comparator.comparing(Ficha::nombre, String.CASE_INSENSITIVE_ORDER)).toList();
		if (!g.isEmpty()) {
			l.add(new Seccion(nombre, g));
		}
	}

	// ---- Lo que se pide ----

	private void orden(String cual) {
		dejada = this;
		Pantallas.orden(this.ventana, cual);
	}

	/** Lo que se hace en el mundo o se contesta en el chat: la ventana ya no hace falta. */
	private void fuera(String orden) {
		this.orden(orden);
		this.onClose();
	}

	private void pedir(Que que, UUID quien) {
		GentePropia.pedir(que, quien, "");
		GentePropia.pedir(Que.FICHAS, null, "");
		this.tics = 0;
	}

	// ---- Responde ----

	@Override
	public void tick() {
		if (++this.tics >= CADA) {
			this.tics = 0;
			GentePropia.pedir(Que.FICHAS, null, "");
		}
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	/** Al juego, aunque se haya abierto desde otra pantalla: a ella lleva «Volver». */
	@Override
	public void onClose() {
		dejada = null;
		this.minecraft.gui.setScreen(null);
	}

	@Override
	public boolean keyPressed(KeyEvent e) {
		int va = e.key() == InputConstants.KEY_DOWN ? 1 : e.key() == InputConstants.KEY_UP ? -1 : 0;
		if (va == 0) {
			return super.keyPressed(e);
		}
		List<Ficha> l = this.secciones().stream().flatMap(s -> s.gente.stream()).toList();
		if (!l.isEmpty()) {
			int cual = Math.clamp(l.indexOf(this.elegida()) + va, 0, l.size() - 1);
			this.elegir(l.get(cual).id());
			this.alcanzar();
		}
		return true;
	}

	/** Mueve la lista lo justo para que se vea el elegido. */
	private void alcanzar() {
		float y = 0;
		for (Seccion s : this.secciones()) {
			y += TITULO;
			for (Ficha f : s.gente) {
				if (f.id().equals(this.elegido)) {
					this.quiere = Math.clamp(this.quiere, Math.max(0, y + FILA + 6 - this.lista[3]), Math.max(0, y - TITULO));
					return;
				}
				y += FILA + 4;
			}
			y += 4;
		}
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent e, boolean doble) {
		if (e.button() != InputConstants.MOUSE_BUTTON_LEFT) {
			return true;
		}
		float x = (float) e.x() / this.unidad, y = (float) e.y() / this.unidad;
		if (this.tope > 0 && x >= this.barra[0] - 6 && x <= this.barra[0] + 10 && y >= this.lista[1] && y <= this.lista[1] + this.lista[3]) {
			this.agarre = y >= this.barra[1] && y <= this.barra[1] + this.barra[2] ? y - this.barra[1] : this.barra[2] / 2;
			this.arrastrar(y);
			return true;
		}
		for (Zona z : this.zonas) {
			if (z.dentro(x, y)) {
				this.pulsada = z.clave;
				AbstractWidget.playButtonClickSound(this.minecraft.getSoundManager());
				z.que.run();
				return true;
			}
		}
		if (x < this.panel[0] || x > this.panel[0] + this.panel[2] || y < this.panel[1] - 10 || y > this.panel[1] + this.panel[3]) {
			this.onClose();
		}
		return true;
	}

	private void arrastrar(float y) {
		float recorrido = this.lista[3] - this.barra[2];
		this.quiere = this.baja = recorrido <= 0 ? 0 : Math.clamp((y - this.agarre - this.lista[1]) / recorrido, 0, 1) * this.tope;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
		if (this.agarre >= 0) {
			this.arrastrar((float) e.y() / this.unidad);
		}
		return true;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent e) {
		this.agarre = -1;
		this.pulsada = null;
		return true;
	}

	@Override
	public boolean mouseScrolled(double x, double y, double dx, double dy) {
		float px = (float) x / this.unidad;
		if (px >= this.lista[0] && px <= this.lista[0] + this.lista[2]) {
			this.quiere = Math.clamp(this.quiere - (float) dy * 40, 0, this.tope);
		}
		return true;
	}

	/** @return lo iluminado y lo hundido que está, de 0 a 1. Si hay uno sobre otro, responde el primero que se apunta. */
	private float[] zona(String clave, float x, float y, float w, float h, String ayuda, Runnable que) {
		Zona z = new Zona(clave, x, y, w, h, que);
		this.zonas.add(z);
		boolean encima = !this.tapado && this.agarre < 0 && z.dentro(this.ratonX, this.ratonY);
		float[] l = this.luces.computeIfAbsent(clave, k -> new float[2]);
		l[0] += ((encima ? 1 : 0) - l[0]) * this.paso;
		l[1] += ((encima && clave.equals(this.pulsada) ? 1 : 0) - l[1]) * Math.min(1, this.paso * 2);
		if (encima) {
			this.tapado = true;
			this.mano = true;
			this.nota = ayuda;
		}
		return l;
	}

	// ---- El dibujo ----

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int x, int y, float a) {
		this.extractBlurredBackground(g);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int raton, int altura, float a) {
		long ahora = Util.getMillis();
		this.paso = Math.min(1, (ahora - this.antes) / 90F);
		this.antes = ahora;
		Pintor p = new Pintor(g);
		this.unidad = p.unidad();
		this.ratonX = raton / this.unidad;
		this.ratonY = altura / this.unidad;
		this.zonas.clear();
		this.tapado = this.mano = false;
		this.nota = null;
		VentanaPropia.tintar(Tinte.ROSA);
		p.caja(0, 0, p.ancho, p.alto, 0, VentanaPropia.VELO);
		float w = Math.min(ANCHO, p.ancho - 32), h = Math.min(ALTO, p.alto - 32), x = Math.round((p.ancho - w) / 2), y = Math.round((p.alto - h) / 2);
		this.panel = new float[] {x, y, w, h};
		VentanaPropia.marco(p, x, y, w, h);
		VentanaPropia.cabecera(p, x, y, w, CABECERA, "feria_c", Math.min(420, Math.round(w)), CABECERA);
		VentanaPropia.bajoCabecera(p, x, y + CABECERA, w);
		this.titulo(p, x, y, w, ahora);
		float bx = x + MARGEN, by = y + CABECERA + MARGEN, bh = h - CABECERA - 2 * MARGEN - 12 - PIE, lw = w >= 740 ? LISTA : 214, rx = bx + lw + MARGEN, rw = x + w - MARGEN - rx;
		this.lista(p, bx, by, lw, bh);
		Ficha f = this.elegida();
		if (f == null) {
			this.nadie(p, rx, by, rw, bh);
		} else {
			this.ficha(g, p, f, rx, by, rw, bh, ahora);
		}
		this.pie(p, bx, by + bh + 12, lw, rx, rw);
		if (this.nota != null) {
			this.ayuda(p);
		}
		p.fin();
		if (this.mano) {
			g.requestCursor(CursorTypes.POINTING_HAND);
		}
	}

	/** Lo que contesta el servidor ocupa un momento el sitio de la cuenta: así no tapa nada. */
	private void titulo(Pintor p, float x, float y, float w, long ahora) {
		float tx = x + 20, medio = y + CABECERA / 2F;
		if (this.vuelve) {
			this.redondo(p, "volver", "flecha", x + 12, y + 12, "Volver", () -> Pantallas.volver(this.ventana));
			tx += 34;
		} else {
			this.redondo(p, "cerrar", "cerrar", x + w - 40, y + 12, null, this::onClose);
		}
		VentanaPropia.posada(p, "amigos", tx + 22, y + 18, 60, 0);
		tx += 60;
		p.texto("gruesa_18", "Amigos", tx, medio + 6, 0xFFFFFFFF);
		tx += p.mide("gruesa_18", "Amigos") + 12;
		long suyos = this.datos.fichas().stream().filter(f -> f.trato() == Trato.MUTUO).count(), estan = this.datos.fichas().stream().filter(f -> f.trato() == Trato.MUTUO && f.enLinea()).count();
		float queda = this.diceHasta - ahora, ve = this.dice.isEmpty() ? 0 : Math.clamp(Math.min(queda / FUNDE, (RESPUESTA - queda) / 120F), 0, 1), antes = p.alfa;
		if (suyos == 0 && ve == 0) {
			return;
		}
		p.caja(tx, medio - 9, 1, 18, 0, 0x80FFFFFF);
		tx += 12;
		if (suyos > 0 && ve < .97F) {
			p.alfa = antes * (1 - ve);
			p.texto("gruesa_13", estan == 0 ? "Ninguno en línea" : estan + " de " + suyos + " en línea", tx, medio + 5, VentanaPropia.ORO);
		}
		p.alfa = antes * ve;
		List<String> l = ve < .03F ? List.of() : p.partir("gruesa_13", this.dice, x + w - 250 - tx, 2);
		for (int i = 0; i < l.size(); i++) {
			p.texto("gruesa_13", l.get(i), tx, medio + 5 + 16 * i - 8 * (l.size() - 1), 0xFFFFFFFF);
		}
		p.alfa = antes;
	}

	private void redondo(Pintor p, String clave, String icono, float x, float y, String ayuda, Runnable que) {
		float[] l = this.zona(clave, x, y, 28, 28, ayuda, que);
		p.caja(x + l[1], y + l[1], 28 - 2 * l[1], 28 - 2 * l[1], 8, ARGB.srgbLerp(l[0], 0x70081024, 0xB0081024));
		p.borde(x + l[1], y + l[1], 28 - 2 * l[1], 28 - 2 * l[1], 8, 1, ARGB.srgbLerp(l[0], 0x30FFFFFF, 0x90FFFFFF));
		p.icono(icono, x + 14, y + 14, 14, 0xFFFFFFFF);
	}

	// ---- La lista ----

	private void lista(Pintor p, float x, float y, float w, float h) {
		VentanaPropia.hueco(p, x, y, w, h);
		float ix = x + 7, iy = y + 7, ih = h - 14;
		List<Seccion> l = this.secciones();
		if (l.isEmpty()) {
			p.centrado("gruesa_13", "Todavía no hay nadie", x + w / 2, y + h / 2 - 4, w - 30, VentanaPropia.SUAVE);
			p.centrado("fina_12", "Aquí verás a tus amigos", x + w / 2, y + h / 2 + 14, w - 30, VentanaPropia.APAGADO);
			this.tope = 0;
			return;
		}
		float todo = -4;
		for (Seccion s : l) {
			todo += TITULO + s.gente.size() * (FILA + 4) + 4;
		}
		this.tope = Math.max(0, todo - ih);
		this.quiere = Math.clamp(this.quiere, 0, this.tope);
		this.baja = Math.clamp(this.baja + (this.quiere - this.baja) * Math.min(1, this.paso * 1.4F), 0, this.tope);
		this.lista = new float[] {x, iy, w, ih};
		float iw = w - 14 - (this.tope > 0 ? 9 : 0), fy = iy - this.baja;
		p.recortar(x, iy, w, ih);
		for (Seccion s : l) {
			if (fy + TITULO > iy && fy < iy + ih) {
				VentanaPropia.seccion(p, s.nombre, ix + 2, fy + 14, iw - 4);
				if (s.nombre.equals("Solicitudes")) {
					PerfilPropio.bolita(p, String.valueOf(s.gente.size()), ix + iw - 12, fy + 9);
				}
			}
			fy += TITULO;
			for (Ficha f : s.gente) {
				if (fy + FILA > iy && fy < iy + ih) {
					this.fila(p, f, ix, fy, iw, iy, iy + ih);
				}
				fy += FILA + 4;
			}
			fy += 4;
		}
		p.sinRecortar();
		if (this.tope > 0) {
			float largo = Math.max(30, ih * ih / todo), bx = x + w - 10, by = iy + (ih - largo) * this.baja / this.tope;
			this.barra = new float[] {bx, by, largo};
			p.caja(bx, iy, 4, ih, 2, 0x40000000);
			p.caja(bx, by, 4, largo, 2, VentanaPropia.BARRA, VentanaPropia.BARRA2, false);
		}
	}

	/** Solo responde la parte que se ve. */
	private float[] visible(String clave, float x, float y, float w, float h, float arriba, float abajo, String ayuda, Runnable que) {
		float desde = Math.max(y, arriba), hasta = Math.min(y + h, abajo);
		return this.zona(clave, x, desde, w, Math.max(0, hasta - desde), ayuda, que);
	}

	private void fila(Pintor p, Ficha f, float x, float y, float w, float arriba, float abajo) {
		boolean esta = f.id().equals(this.elegido), pide = f.trato() == Trato.TE_ANADIO, lejos = f.trato() == Trato.MUTUO && !f.enLinea();
		float[] si = pide ? this.visible("si" + f.id(), x + w - 64, y + 8, 27, 28, arriba, abajo, "Aceptar la solicitud", () -> this.pedir(Que.ANADIR, f.id())) : null;
		float[] no = pide ? this.visible("no" + f.id(), x + w - 34, y + 8, 27, 28, arriba, abajo, "Rechazar la solicitud", () -> this.pedir(Que.DESCARTAR, f.id())) : null;
		float[] l = this.visible("fila" + f.id(), x, y, w, FILA, arriba, abajo, null, () -> this.elegir(f.id()));
		int base = ARGB.srgbLerp(.45F, VentanaPropia.HUNDIDA, VentanaPropia.CARTA), fondo = esta ? VentanaPropia.CARTA2 : ARGB.srgbLerp(l[0], base, ARGB.srgbLerp(.5F, VentanaPropia.CARTA, VentanaPropia.CARTA2));
		p.caja(x, y, w, FILA, 9, fondo);
		if (esta) {
			p.borde(x, y, w, FILA, 9, 1.5F, VentanaPropia.BARRA);
		}
		p.cara(Personaje.piel(f).body().texturePath(), true, x + 7, y + 7, 30, 7, fondo);
		if (lejos) {
			p.caja(x + 7, y + 7, 30, 30, 7, ARGB.color(120, fondo));
		} else if (f.enLinea()) {
			p.caja(x + 29, y + 28, 12, 12, 6, fondo);
			p.caja(x + 31, y + 30, 8, 8, 4, VentanaPropia.VERDE);
		}
		float tx = x + 47, cabe = w - 47 - (pide ? 70 : 10);
		p.desde("gruesa_13", f.nombre(), tx, y + 19, cabe, lejos ? VentanaPropia.SUAVE : VentanaPropia.BLANCO);
		Sitio s = Sitio.de(f);
		String que = pide ? "Solicitud recibida" : f.trato() == Trato.ESPERA ? "Solicitud enviada" : f.enLinea() ? s.nombre : f.visto().isEmpty() ? "Sin conexión" : mayuscula(f.visto());
		float sx = tx;
		if (f.trato() == Trato.MUTUO && f.enLinea() && s.icono != null) {
			p.imagen(s.icono, tx, y + 25, 12, 12, s.color);
			sx += 16;
		}
		p.desde("fina_12", que, sx, y + 35, cabe - (sx - tx), lejos ? VentanaPropia.APAGADO : VentanaPropia.SUAVE);
		if (pide) {
			VentanaPropia.dorado(p, x + w - 64, y + 8, 27, 28, si[0], si[1]);
			p.icono("hecho", x + w - 50.5F, y + 20.5F + 2 * si[1], 15, VentanaPropia.TINTA);
			VentanaPropia.macizo(p, x + w - 34, y + 8, 27, 28, ROJO, ROJO2, VentanaPropia.CORAL, no[0], no[1]);
			p.icono("cerrar", x + w - 20.5F, y + 20.5F + 2 * no[1], 11, 0xFFFFFFFF);
		}
	}

	private static String mayuscula(String t) {
		return t.isEmpty() ? t : Character.toUpperCase(t.charAt(0)) + t.substring(1);
	}

	// ---- La ficha ----

	/** Dónde está, con el icono y el color de la lista de jugadores y la foto que se ve detrás de él. */
	private enum Sitio {
		EN_LINEA("En línea", null, 0, "calvomatica"), FUERA("Sin conexión", "ausente", 0xFFB9A9BC, "busca"), ENTRANDO("Entrando", "ausente", 0xFFB9A9BC, "poste"), CIUDAD("En la ciudad", "ciudad", 0xFF5EB2F5, "viaje"),
		PARCELA("En su parcela", "parcela", 0xFF58C47A, "parcela"), VISITA("De visita en otra parcela", "parcela", 0xFF6FD6C0, "parcela"), SALVAJE("En el mundo salvaje", "salvaje", 0xFFF0A429, "salvaje"),
		NETHER("En el Nether", "nether", 0xFFF77575, "nether"), END("En el End", "end", 0xFF6FD6C0, "end"), JUEGOS("En una partida", "juegos", 0xFFC79BFF, "juegos");

		final String nombre, icono, foto;
		final int color;

		Sitio(String nombre, String icono, int color, String foto) {
			this.nombre = nombre;
			this.icono = icono;
			this.color = color;
			this.foto = foto;
		}

		static Sitio de(Ficha f) {
			return !f.enLinea() ? FUERA : f.lugar() == Lugar.NINGUNO ? EN_LINEA : valueOf(f.lugar().name());
		}
	}

	private record Azulejo(String clave, String nombre, String detalle, String figura, boolean puede, String ayuda, Runnable que) {
	}

	private void ficha(GuiGraphicsExtractor g, Pintor p, Ficha f, float x, float y, float w, float h, long ahora) {
		boolean amigo = f.trato() == Trato.MUTUO;
		List<Azulejo> l = amigo ? this.acciones(f) : List.of();
		int columnas = w < 470 ? 2 : 3, filas = Math.ceilDiv(l.size(), columnas);
		boolean algoMas = amigo || f.construye() || f.parcelas() > 0;
		float abajo = (amigo ? filas * (AZULEJO + AIRE) : TARJETA + AIRE) + (algoMas ? TARJETA + AIRE : 0), debe = h - abajo;
		this.alto = this.alto < 0 ? debe : Math.abs(debe - this.alto) < .5F ? debe : this.alto + (debe - this.alto) * Math.min(1, this.paso * 1.5F);
		float cy = y + this.alto + AIRE;
		float cada = (w - (columnas - 1) * AIRE) / columnas;
		for (int i = 0; i < l.size(); i++) {
			this.azulejo(p, l.get(i), x + i % columnas * (cada + AIRE), cy + i / columnas * (AZULEJO + AIRE), cada);
		}
		if (!amigo) {
			this.responder(p, f, x, cy, w);
		}
		float ty = y + h - TARJETA;
		if (this.quita) {
			this.seguro(p, f, x, ty, w);
		} else if (algoMas) {
			this.permisos(p, f, x, ty, w, amigo);
		}
		this.escena(g, p, f, x, y, w, this.alto, ahora); // Al final: el personaje asoma por encima.
	}

	private List<Azulejo> acciones(Ficha f) {
		String n = f.nombre(), id = f.id().toString();
		Azulejo parcela = new Azulejo("parcela", "Visitar su parcela", f.parcelas() == 0 ? "Aún no tiene" : f.parcelas() == 1 ? "Entra por la puerta" : f.parcelas() + " parcelas", "parcela", f.parcelas() > 0, f.parcelas() == 0 ? n + " todavía no tiene ninguna parcela" : null, () -> this.fuera("parcela visitar " + n));
		Azulejo monedas = new Azulejo("monedas", "Enviar monedas", f.pega().isEmpty() ? "Elige la cantidad" : "Todavía no es posible", "monedas", f.pega().isEmpty(), f.pega().isEmpty() ? null : f.pega(), () -> this.orden("pagar " + id));
		if (!f.enLinea()) {
			return List.of(new Azulejo("correo", "Enviar un correo", "Lo leerá cuando entre", "mapa_correo", true, null, () -> this.orden("perfil correo " + id)), parcela, monedas);
		}
		return List.of(
			new Azulejo("ir", "Ir a su lado", "Si acepta tu petición", "viaje", true, n + " debe aceptar tu petición de teletransporte", () -> this.fuera("ir " + n)),
			new Azulejo("traer", "Traer aquí", "Si acepta tu petición", "brujula", true, n + " debe aceptar tu petición de teletransporte", () -> this.fuera("traer " + n)),
			new Azulejo("llamar", "Llamar por voz", f.voz() ? "A cualquier distancia" : "Ahora no es posible", "latas", f.voz(), f.voz() ? null : "Los dos necesitáis el chat de voz, y que " + n + " no esté ya en tu llamada", () -> this.fuera("amigos llamar " + id + " ficha")),
			new Azulejo("jugar", "Invitar a jugar", "A la próxima partida", "juegos", true, "A la próxima partida de los Juegos del Calvo", () -> this.orden("juegos invitar " + id + " ficha")), parcela, monedas
		);
	}

	private void azulejo(Pintor p, Azulejo a, float x, float y, float w) {
		float[] l = a.puede ? this.zona(a.clave, x, y, w, AZULEJO, a.ayuda, a.que) : new float[2];
		if (!a.puede && !this.tapado && new Zona("", x, y, w, AZULEJO, null).dentro(this.ratonX, this.ratonY)) {
			this.nota = a.ayuda;
		}
		VentanaPropia.tarjeta(p, x, y, w, AZULEJO, VentanaPropia.CARTA, VentanaPropia.CARTA2, VentanaPropia.BARRA, l[0], l[1]);
		float baja = 2 * l[1], antes = p.alfa;
		p.alfa *= a.puede ? 1 : .4F;
		dibujo(p, a.figura, x + 22, y + 22 + baja, 30, l[0]);
		p.alfa = antes;
		p.desde("gruesa_13", a.nombre, x + 42, y + 19 + baja, w - 48, a.puede ? VentanaPropia.BLANCO : VentanaPropia.SUAVE);
		p.desde("fina_10", a.detalle, x + 42, y + 33 + baja, w - 48, a.puede ? VentanaPropia.SUAVE : VentanaPropia.APAGADO);
	}

	/** El dibujo de un botón, con su brillo y su sombra. @param sobre cuánto tiene de iluminado */
	private static void dibujo(Pintor p, String cual, float cx, float cy, float lado, float sobre) {
		int halo = Math.round(lado * 1.6F), real = Math.round(lado + 3 * sobre);
		p.imagenDe("escena/brillo", cx - halo / 2F, cy - halo / 2F, halo, halo, ARGB.color(Math.round(50 + 60 * sobre), VentanaPropia.BARRA));
		p.imagenDe("boton/" + cual, cx - real / 2F, cy - real / 2F - sobre, real, 0xFFFFFFFF);
	}

	/** Lo que se contesta a una solicitud, se retira o se envía. */
	private void responder(Pintor p, Ficha f, float x, float y, float w) {
		switch (f.trato()) {
			case TE_ANADIO -> {
				float si = Math.round((w - AIRE) * .62F);
				this.grande(p, "aceptar", "Aceptar", x, y, si, 0, () -> this.pedir(Que.ANADIR, f.id()));
				this.grande(p, "rechazar", "Rechazar", x + si + AIRE, y, w - si - AIRE, 1, () -> this.pedir(Que.DESCARTAR, f.id()));
			}
			case ESPERA -> this.grande(p, "cancelar", "Cancelar la solicitud", x, y, w, 1, () -> this.pedir(Que.QUITAR, f.id()));
			default -> this.grande(p, "enviar", "Enviar una solicitud de amistad", x, y, w, 0, () -> this.pedir(Que.ANADIR, f.id()));
		}
	}

	/** @param como 0, lo principal; 1, lo que rechaza o quita; 2, lo demás */
	private void grande(Pintor p, String clave, String t, float x, float y, float w, int como, Runnable que) {
		float[] l = this.zona(clave, x, y, w, TARJETA, null, que);
		if (como == 0) {
			VentanaPropia.dorado(p, x, y, w, TARJETA, l[0], l[1]);
		} else {
			VentanaPropia.macizo(p, x, y, w, TARJETA, como == 1 ? ROJO : VentanaPropia.OTRO, como == 1 ? ROJO2 : VentanaPropia.OTRO2, como == 1 ? VentanaPropia.CORAL : VentanaPropia.FILO, l[0], l[1]);
		}
		p.centrado("gruesa_15", t, x + w / 2, y + 25 + 2 * l[1], w - 16, como == 0 ? VentanaPropia.TINTA : 0xFFFFFFFF);
	}

	private void permisos(Pintor p, Ficha f, float x, float y, float w, boolean amigo) {
		if (!amigo) {
			// Puede construir contigo sin ser tu amigo: aquí se le retira el permiso.
			float cada = f.construye() && f.parcelas() > 0 ? (w - AIRE) / 2 : w;
			if (f.construye()) {
				this.interruptor(p, "construye", "Construye contigo", "Aunque no seáis amigos", true, true, x, y, cada, f.nombre() + " puede construir y abrir cofres en tus parcelas y en tus bases", () -> this.pedir(Que.PERMITIR, f.id()));
			}
			if (f.parcelas() > 0) {
				this.grande(p, "parcela", "Visitar su parcela", x + w - cada, y, cada, 2, () -> this.fuera("parcela visitar " + f.nombre()));
			}
			return;
		}
		float cada = (w - TARJETA - 2 * AIRE) / 2;
		boolean oculto = this.datos.oculto();
		this.interruptor(p, "construye", "Construye contigo", f.deja() ? "Y tú, con " + f.nombre() : "En tus parcelas y bases", f.construye(), true, x, y, cada, f.nombre() + " puede construir y abrir cofres en tus parcelas y en tus bases", () -> this.pedir(Que.PERMITIR, f.id()));
		this.interruptor(p, "mapa", "Os veis en el mapa", oculto ? "Ahora no te ve nadie" : "También en el minimapa", !f.escondido() && !oculto, !oculto, x + cada + AIRE, y, cada, oculto ? "Has pedido que no te vea ningún amigo. Actívalo abajo, en «Visible en el mapa»" : "Si lo apagas, ninguno de los dos sabrá dónde está el otro", () -> this.pedir(Que.ESCONDERME, f.id()));
		float bx = x + w - TARJETA;
		float[] l = this.zona("quitar", bx, y, TARJETA, TARJETA, "Quitar de mis amigos", () -> this.quita = true);
		VentanaPropia.macizo(p, bx, y, TARJETA, TARJETA, ROJO, ROJO2, VentanaPropia.CORAL, l[0], l[1]);
		p.imagenDe("boton/borrar", bx + 8, y + 7 + 2 * l[1], 28, 0xFFFFFFFF);
	}

	private void interruptor(Pintor p, String clave, String t, String detalle, boolean si, boolean puede, float x, float y, float w, String ayuda, Runnable que) {
		float[] l = puede ? this.zona(clave, x, y, w, TARJETA, ayuda, que) : new float[2];
		if (!puede && !this.tapado && new Zona("", x, y, w, TARJETA, null).dentro(this.ratonX, this.ratonY)) {
			this.nota = ayuda;
		}
		VentanaPropia.tarjeta(p, x, y, w, TARJETA, VentanaPropia.CARTA, VentanaPropia.CARTA2, VentanaPropia.BARRA, l[0], l[1]);
		float baja = 2 * l[1], antes = p.alfa;
		p.desde("gruesa_13", t, x + 12, y + 18 + baja, w - 70, puede ? VentanaPropia.BLANCO : VentanaPropia.SUAVE);
		p.desde("fina_10", detalle, x + 12, y + 32 + baja, w - 70, puede ? VentanaPropia.SUAVE : VentanaPropia.APAGADO);
		p.alfa *= puede ? 1 : .45F;
		PerfilPropio.interruptor(p, x + w - 50, y + 9.5F + baja, si);
		p.alfa = antes;
	}

	private void seguro(Pintor p, Ficha f, float x, float y, float w) {
		p.caja(x, y, w, TARJETA - 3, 10, 0xFF5A2430, 0xFF431B26, false);
		p.borde(x, y, w, TARJETA - 3, 10, 1, VentanaPropia.CORAL);
		float no = 64, si = 92, cabe = w - no - si - 46;
		p.desde("gruesa_13", "¿Quitar a " + f.nombre() + " de tus amigos?", x + 14, y + 18, cabe, VentanaPropia.BLANCO);
		p.desde("fina_10", f.construye() ? "Dejaréis de veros en el mapa. Seguirá pudiendo construir contigo." : "Dejaréis de veros en el mapa.", x + 14, y + 31, cabe, VentanaPropia.SUAVE);
		this.chico(p, "si", "Sí, quitar", x + w - no - si - 14, y + 6, si, true, () -> {
			this.quita = false;
			this.pedir(Que.QUITAR, f.id());
		});
		this.chico(p, "no", "No", x + w - no - 7, y + 6, no, false, () -> this.quita = false);
	}

	private void chico(Pintor p, String clave, String t, float x, float y, float w, boolean rojo, Runnable que) {
		float[] l = this.zona(clave, x, y, w, 30, null, que);
		VentanaPropia.macizo(p, x, y, w, 30, rojo ? 0xFFD0484C : VentanaPropia.OTRO, rojo ? 0xFF9A2E3A : VentanaPropia.OTRO2, rojo ? VentanaPropia.CORAL : VentanaPropia.FILO, l[0], l[1]);
		p.centrado("gruesa_13", t, x + w / 2, y + 18 + 2 * l[1], w - 10, 0xFFFFFFFF);
	}

	// ---- El personaje y el sitio ----

	private void escena(GuiGraphicsExtractor g, Pintor p, Ficha f, float x, float y, float w, float h, long ahora) {
		Sitio s = f.trato() == Trato.MUTUO ? Sitio.de(f) : null;
		String foto = s == null || !Fotos.hay(s.foto) ? "amigos" : s.foto;
		if (!foto.equals(this.escena)) {
			this.escenaAntes = this.escena;
			this.escena = foto;
		}
		float t = Math.min(1, (ahora - this.cambiado) / (float) CAMBIO), entra = 1 - (1 - t) * (1 - t), antes = p.alfa, desde = x + w * .28F;
		boolean lejos = s == Sitio.FUERA;
		p.caja(x, y, w, h, 12, VentanaPropia.CARTA2, VentanaPropia.CARTA, false);
		if (entra < 1 && this.escenaAntes != null) {
			p.foto(this.escenaAntes, desde, y, x + w - desde, h, 12, x + w * .62F, x + w * .74F, .95F);
		}
		p.alfa = antes * entra;
		p.foto(foto, desde, y, x + w - desde, h, 12, x + w * .62F, x + w * .74F, .95F);
		p.alfa = antes;
		float sombra = Math.min(90, h * .55F);
		p.caja(x, y + h - sombra, w, sombra, 12, ARGB.color(0, VentanaPropia.PANEL2), ARGB.color(215, VentanaPropia.PANEL2), false);
		p.borde(x, y, w, h, 12, 1, VentanaPropia.LINEA);
		// De rodillas para arriba. La cabeza de quien está en línea asoma por encima de la foto; quien no está se queda dentro, a oscuras.
		float pw = Math.min(190, w * .42F), sube = lejos ? -12 : 8, ph = h + sube, cx = x + w * .78F, entero = Math.min((h + 8) * 1.42F, 330);
		p.recortar(cx - pw / 2, lejos ? y + 1 : y - 10, pw, lejos ? h - 2 : h + 9);
		this.personaje.pintar(g, p, Personaje.piel(f), cx - pw / 2 + 18 * (1 - entra), y + h - ph, pw, entero, -24, this.ratonX, this.ratonY);
		p.sinRecortar();
		if (lejos) {
			p.caja(x, y, w, h, 12, 0x66140A1C);
		}
		p.alfa = antes * entra;
		this.datos(p, f, s, x + 20, y, cx - pw / 2 + 14 - x - 20, h);
		p.alfa = antes;
	}

	/** Cómo se llama, qué es en el servidor y dónde está. */
	private void datos(Pintor p, Ficha f, Sitio s, float x, float y, float w, float h) {
		AmigosPayload.Amigo donde = s == null ? null : AmigosEnElMapa.amigos.stream().filter(a -> a.id().equals(f.id())).findFirst().orElse(null);
		var yo = this.minecraft.player;
		boolean cerca = donde != null && yo != null && yo.level().dimension() == donde.mundo(), mapa = cerca && FabricLoader.getInstance().isModLoaded("xaeroworldmap") && FabricLoader.getInstance().isModLoaded("xaerominimap");
		boolean algo = !f.titulo().isEmpty() || !f.rango().isEmpty();
		float todo = (algo ? 20 : 0) + 30 + 20 + (mapa ? 38 : 0), cy = y + (h - todo) / 2;
		if (algo) {
			float tx = x;
			if (!f.titulo().isEmpty()) {
				p.matizado("gruesa_13", f.titulo(), tx, cy + 12, w, 0xFF000000 | f.color());
				tx += Math.min(w, p.mide("gruesa_13", f.titulo())) + 8;
			}
			if (!f.rango().isEmpty() && tx < x + w - 30) {
				if (tx > x) {
					p.caja(tx, cy + 2, 1, 12, 0, 0x70FFFFFF);
					tx += 9;
				}
				p.desde("fina_12", f.rango(), tx, cy + 12, x + w - tx, VentanaPropia.SUAVE);
			}
			cy += 20;
		}
		p.desde("gruesa_26", f.nombre(), x, cy + 23, w, 0xFFFFFFFF);
		cy += 30;
		if (s == null) {
			String t = f.trato() == Trato.TE_ANADIO ? "Te ha enviado una solicitud de amistad" : f.trato() == Trato.ESPERA ? "Aún no ha contestado a tu solicitud" : "En línea. Todavía no sois amigos";
			p.desde("fina_14", t, x, cy + 15, w, VentanaPropia.BLANCO);
			return;
		}
		float tx = x;
		if (s.icono != null) {
			p.imagen(s.icono, x, cy + 2, 16, 16, s.color);
			tx += 22;
		} else {
			p.caja(x + 2, cy + 6, 8, 8, 4, VentanaPropia.VERDE);
			tx += 17;
		}
		String t = s == Sitio.FUERA && !f.visto().isEmpty() ? "Última vez, " + f.visto() : s.nombre;
		if (cerca) {
			int lejos = (int) Math.round(Math.hypot(donde.x() + .5 - yo.getX(), donde.z() + .5 - yo.getZ()));
			t += lejos < 12 ? ", a tu lado" : ", a " + numero(lejos) + " bloques";
		}
		p.desde("fina_14", t, tx, cy + 15, x + w - tx, VentanaPropia.BLANCO);
		cy += 20;
		if (mapa) {
			float bw = 40 + p.mide("gruesa_13", "Ver en el mapa");
			float[] l = this.zona("vermapa", x, cy + 10, bw, 28, null, () -> MapaPropio.en(this, donde.x(), donde.z()));
			VentanaPropia.macizo(p, x, cy + 10, bw, 28, VentanaPropia.OTRO, VentanaPropia.OTRO2, VentanaPropia.FILO, l[0], l[1]);
			p.icono("rumbo", x + 17, cy + 22.5F + 2 * l[1], 12, 0xFFFFFFFF);
			p.desde("gruesa_13", "Ver en el mapa", x + 28, cy + 27 + 2 * l[1], bw - 32, 0xFFFFFFFF);
		}
	}

	private static String numero(int n) {
		return n < 10_000 ? String.valueOf(n) : n / 1000 + " " + String.format("%03d", n % 1000);
	}

	/** Sin amigos ni solicitudes: para qué sirve y por dónde se empieza. */
	private void nadie(Pintor p, float x, float y, float w, float h) {
		this.alto = -1;
		float foto = Math.round(w / Pintor.FOTO);
		p.caja(x, y, w, h, 12, VentanaPropia.CARTA2, VentanaPropia.CARTA, false);
		p.foto("amigos", x, y, w, foto, 12, x + 1, x + w / 2, 1);
		p.caja(x, y + foto - 50, w, 50, 0, ARGB.color(0, VentanaPropia.CARTA2), ARGB.srgbLerp(foto / h, VentanaPropia.CARTA2, VentanaPropia.CARTA), false);
		p.borde(x, y, w, h, 12, 1, VentanaPropia.LINEA);
		float cy = y + foto + 20, cx = x + w / 2;
		p.centrado("gruesa_21", "Juega con tus amigos", cx, cy + 12, w - 40, 0xFFFFFFFF);
		cy += 36;
		for (String t : p.partir("fina_14", "Envía una solicitud a otro jugador. Cuando la acepte, os veréis en el mapa, podréis ir el uno hasta el otro y enviaros sitios.", w - 90, 3)) {
			p.centrado("fina_14", t, cx, cy, w - 60, VentanaPropia.SUAVE);
			cy += 19;
		}
		this.grande(p, "primero", "Añadir un amigo", cx - 120, y + h - TARJETA - 18, 240, 0, () -> this.orden("amigos añadir"));
	}

	// ---- El pie ----

	private void pie(Pintor p, float x, float y, float lw, float rx, float rw) {
		float[] l = this.zona("anadir", x, y, lw, PIE, null, () -> this.orden("amigos añadir"));
		VentanaPropia.dorado(p, x, y, lw, PIE, l[0], l[1]);
		p.centrado("gruesa_13", "Añadir un amigo", x + lw / 2, y + 21 + 2 * l[1], lw - 16, VentanaPropia.TINTA);
		// Cada uno, según lo que mide su texto.
		String visible = rw < 470 ? "En el mapa" : "Visible en el mapa";
		float ultimo = p.mide("gruesa_13", visible) + 68, resto = rw - 2 * AIRE - ultimo, cada = Math.round(resto * .58F), corto = resto - cada, vx = rx + rw - ultimo;
		this.otro(p, "invitar", "Trae a un amigo", "regalo", rx, y, cada, "Invita a alguien que aún no juegue aquí: ganáis un premio los dos", () -> this.orden("amigos invitar"));
		this.otro(p, "permisos", "Permisos", "candado", rx + cada + AIRE, y, corto, "Quién puede construir contigo", () -> this.orden("parcela permisos"));
		boolean si = !this.datos.oculto();
		float[] v = this.zona("visible", vx, y, ultimo, PIE, si ? "Tus amigos ven dónde estás. Si lo apagas, tú tampoco los verás a ellos" : "Tus amigos no ven dónde estás, ni tú dónde están ellos", () -> this.pedir(Que.OCULTARME, null));
		VentanaPropia.tarjeta(p, vx, y, ultimo, PIE, VentanaPropia.CARTA, VentanaPropia.CARTA2, VentanaPropia.BARRA, v[0], v[1]);
		p.desde("gruesa_13", visible, vx + 11, y + 21 + 2 * v[1], ultimo - 60, VentanaPropia.BLANCO);
		PerfilPropio.interruptor(p, vx + ultimo - 46, y + 5.5F + 2 * v[1], si);
	}

	private void otro(Pintor p, String clave, String t, String figura, float x, float y, float w, String ayuda, Runnable que) {
		float[] l = this.zona(clave, x, y, w, PIE, ayuda, que);
		VentanaPropia.macizo(p, x, y, w, PIE, VentanaPropia.OTRO, VentanaPropia.OTRO2, VentanaPropia.FILO, l[0], l[1]);
		float ancho = Math.min(w - 44, p.mide("gruesa_13", t)), ix = x + (w - ancho - 30) / 2;
		p.figura(figura, ix, y + 4.5F + 2 * l[1], 24);
		p.desde("gruesa_13", t, ix + 30, y + 21 + 2 * l[1], ancho + 2, 0xFFFFFFFF);
	}

	// ---- Lo que se lee encima ----

	/** Lo que explica un botón, junto al ratón y por encima de él, sin salirse de la pantalla. */
	private void ayuda(Pintor p) {
		List<String> l = p.partir("fina_12", this.nota, 230, 4);
		float w = l.stream().mapToInt(t -> p.mide("fina_12", t)).max().orElse(0) + 20, h = 15 * l.size() + 9;
		float x = Mth.clamp(this.ratonX - w / 2, 6, p.ancho - w - 6), y = this.ratonY - h - 10;
		y = y < 6 ? this.ratonY + 20 : y;
		Etiqueta.caja(p, x, y, w, h);
		for (int i = 0; i < l.size(); i++) {
			p.texto("fina_12", l.get(i), x + 10, y + 16 + 15 * i, VentanaPropia.BLANCO);
		}
	}
}
