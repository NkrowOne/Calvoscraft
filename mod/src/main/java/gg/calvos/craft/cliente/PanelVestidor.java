package gg.calvos.craft.cliente;

import com.mojang.blaze3d.platform.InputConstants;
import gg.calvos.craft.mixin.AbstractContainerScreenAccessor;
import gg.calvos.craft.red.VestidorClic;
import gg.calvos.craft.red.VestidorPayload;
import gg.calvos.craft.red.VestidorPayload.Pieza;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.ARGB;

/**
 * El título y el aura, en el inventario: dos casillas junto al personaje y, al pulsarlas, la lista para elegir en el sitio de la fabricación. Lo que se señala se ve puesto en el personaje antes de elegirlo.
 * Aquí solo se dibuja y se dice qué se ha pulsado; lo que pasa lo decide el servidor (juego/Vestidor.java).
 */
final class PanelVestidor {
	/** La columna de la derecha del personaje, desde donde empieza la ventana. Debajo van la mochila y la segunda mano. */
	static final int COLUMNA = 76, TITULO_Y = 7, AURA_Y = 25, MOCHILA_Y = 43, CASILLA = 18;
	/** El sitio de la fabricación, que pasa a ser el de la lista. */
	static final float X = 97.5F, Y = 7.5F, ANCHO = 71, ALTO = 71;
	private static final int NADA = -1, CASILLA_TITULO = -2, CASILLA_AURA = -3, CERRAR = -4, TODOS = -5, RANGO = -6;
	/** La cuadrícula de las auras y los renglones de los títulos. */
	private static final float LADO = 22.33F, AIRE = 2, REJILLA_Y = 18, RENGLON = 11, PIE_Y = 67.5F, PIE = 11;
	private static final int COLUMNAS = 3, FILAS = 2, RENGLONES = 4;
	private static final int ORO = 0xFFCC4D, GRIS = 0xB8C4DE;
	private static VestidorPayload tiene = VestidorPayload.NADA;
	/** Lo que se está eligiendo: VestidorClic.AURA, VestidorClic.TITULO o NADA. */
	private static int eligiendo = NADA, fila;
	/** Lo que se ha señalado en el último fotograma: el personaje lo lleva puesto mientras tanto. */
	private static Pieza senalada;
	private static int cerca = NADA;
	/** Si el clic empezó aquí, el juego no debe ver cuándo se suelta. */
	private static boolean pulsando;

	private PanelVestidor() {
	}

	static void registrar() {
		PayloadTypeRegistry.clientboundPlay().register(VestidorPayload.TYPE, VestidorPayload.STREAM_CODEC);
		PayloadTypeRegistry.serverboundPlay().register(VestidorClic.TYPE, VestidorClic.STREAM_CODEC);
		ClientPlayNetworking.registerGlobalReceiver(VestidorPayload.TYPE, (m, contexto) -> recibir(m));
		ScreenEvents.AFTER_INIT.register((mc, pantalla, ancho, alto) -> {
			if (pantalla instanceof InventoryScreen p) {
				pulsando = false;
				senalada = null;
				ScreenEvents.afterBackground(p).register((s, g, x, y, parte) -> pintar(p, g, x, y));
				ScreenEvents.remove(p).register(s -> elegir(null, NADA));
				ScreenMouseEvents.allowMouseClick(p).register((s, e) -> !pulsar(p, e));
				ScreenMouseEvents.allowMouseRelease(p).register((s, e) -> {
					boolean era = pulsando;
					pulsando = false;
					return !era;
				});
				ScreenMouseEvents.allowMouseScroll(p).register((s, x, y, lado, cuanto) -> !rueda(p, x, y, cuanto));
			}
		});
	}

	static void olvidar() {
		tiene = VestidorPayload.NADA;
	}

	private static void recibir(VestidorPayload m) {
		tiene = m;
		if (!m.dice().isEmpty() && Minecraft.getInstance().gui.screen() instanceof InventoryScreen p) {
			Recipiente.decir(p.getMenu(), m.dice());
		}
	}

	/** En otro servidor, o sin nuestro marco, no hay nada que elegir. */
	private static boolean hay(InventoryScreen p) {
		return Recipiente.lleva(p) && !tiene.auras().isEmpty() && ClientPlayNetworking.canSend(VestidorClic.TYPE);
	}

	/** Si la lista ocupa el sitio de la fabricación. */
	static boolean eligiendo() {
		return eligiendo != NADA;
	}

	/** Abre una lista, o vuelve a la fabricación con NADA. Las casillas de fabricar se apartan mientras tanto: lo que tengan se queda en ellas. */
	private static void elegir(InventoryScreen p, int que) {
		if (eligiendo == que) {
			return;
		}
		eligiendo = que;
		fila = 0;
		if (p != null) {
			Recipiente.releer(p);
			if (que != NADA) {
				ClientPlayNetworking.send(new VestidorClic(VestidorClic.MIRAR, ""));
			}
		}
	}

	private static Pieza puesta(List<Pieza> l) {
		return l.stream().filter(Pieza::puesta).findFirst().orElse(null);
	}

	/** El aura que se ve en el personaje: la señalada o la que lleva. */
	static Escenario.Aura aura() {
		Pieza a = eligiendo == VestidorClic.AURA && senalada != null ? senalada : puesta(tiene.auras());
		return a == null ? null : Escenario.Aura.de(a.clave());
	}

	/** Su rango de vecino, aunque aún no tenga ninguno, o null en otro servidor. */
	static Pieza rango() {
		return tiene.titulos().stream().filter(q -> q.clave().equals(VestidorPayload.RANGO)).findFirst().orElse(null);
	}

	static boolean enElRango() {
		return cerca == RANGO;
	}

	/** Lo que se puede elegir: las auras, todas; los títulos, solo los suyos, que los demás están en «Mi colección». */
	private static List<Pieza> lista() {
		return eligiendo == VestidorClic.AURA ? tiene.auras() : tiene.titulos().stream().filter(Pieza::suya).toList();
	}

	private static int filas(int cuantas) {
		return eligiendo == VestidorClic.AURA ? (cuantas + COLUMNAS - 1) / COLUMNAS : cuantas;
	}

	private static int caben() {
		return eligiendo == VestidorClic.AURA ? FILAS : RENGLONES;
	}

	// ---- El ratón ----

	private static float izquierda(InventoryScreen p) {
		return ((AbstractContainerScreenAccessor) p).calvoscraft$izquierda();
	}

	private static float arriba(InventoryScreen p) {
		return ((AbstractContainerScreenAccessor) p).calvoscraft$arriba();
	}

	private static boolean en(double x, double y, float a, float b, float w, float h) {
		return x >= a && x < a + w && y >= b && y < b + h;
	}

	/** Lo que hay bajo el ratón: uno de la lista, desde 0, o una de las constantes. */
	private static int donde(InventoryScreen p, double raton, double altura) {
		double x = raton - izquierda(p), y = altura - arriba(p);
		if (en(x, y, COLUMNA, TITULO_Y, CASILLA, CASILLA)) {
			return CASILLA_TITULO;
		}
		if (en(x, y, COLUMNA, AURA_Y, CASILLA, CASILLA)) {
			return CASILLA_AURA;
		}
		if (!eligiendo()) {
			return Recipiente.enElRango(raton, altura) ? RANGO : NADA;
		}
		if (en(x, y, X + ANCHO - 10, Y - 1, 11, 10)) {
			return CERRAR;
		}
		if (eligiendo == VestidorClic.TITULO && en(x, y, X, PIE_Y, ANCHO, PIE)) {
			return TODOS;
		}
		List<Pieza> l = lista();
		if (eligiendo == VestidorClic.AURA) {
			int c = (int) Math.floor((x - X) / (LADO + AIRE)), f = (int) Math.floor((y - REJILLA_Y) / (LADO + AIRE)), n = (f + fila) * COLUMNAS + c;
			return c >= 0 && c < COLUMNAS && f >= 0 && f < FILAS && n < l.size() && x - X - c * (LADO + AIRE) < LADO && y - REJILLA_Y - f * (LADO + AIRE) < LADO ? n : NADA;
		}
		int f = (int) Math.floor((y - REJILLA_Y) / (RENGLON + 1));
		return x >= X && x < X + ANCHO && f >= 0 && f < RENGLONES && f + fila < l.size() && y - REJILLA_Y - f * (RENGLON + 1) < RENGLON ? f + fila : NADA;
	}

	private static boolean pulsar(InventoryScreen p, MouseButtonEvent e) {
		if (!hay(p)) {
			return false;
		}
		int d = donde(p, e.x(), e.y());
		if (d == NADA) {
			return pulsando = eligiendo() && en(e.x() - izquierda(p), e.y() - arriba(p), X, Y, ANCHO, ALTO);
		}
		pulsando = true;
		if (e.button() != InputConstants.MOUSE_BUTTON_LEFT || !p.getMenu().getCarried().isEmpty()) {
			return true;
		}
		Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1));
		switch (d) {
			case CASILLA_TITULO, CASILLA_AURA -> {
				int que = d == CASILLA_TITULO ? VestidorClic.TITULO : VestidorClic.AURA;
				Recipiente.cerrarLibro(p, e);
				elegir(p, eligiendo == que ? NADA : que);
			}
			case CERRAR -> elegir(p, NADA);
			case TODOS -> ordenar("perfil titulos");
			case RANGO -> ordenar("rango");
			default -> {
				Pieza q = lista().get(d);
				if (q.suya()) {
					ClientPlayNetworking.send(new VestidorClic(eligiendo, q.clave()));
				} else {
					// Lo que aún no tiene se consigue en «Mi colección», con su precio y su premio a la vista.
					ordenar("perfil auras");
				}
			}
		}
		return true;
	}

	/** Lo que sigue está en una ventana del servidor. */
	private static void ordenar(String orden) {
		if (Minecraft.getInstance().getConnection() != null) {
			Minecraft.getInstance().getConnection().sendCommand(orden);
		}
	}

	private static boolean rueda(InventoryScreen p, double x, double y, double cuanto) {
		if (!hay(p) || !eligiendo() || !en(x - izquierda(p), y - arriba(p), X, Y, ANCHO, ALTO)) {
			return false;
		}
		fila = Math.clamp(fila - (int) Math.signum(cuanto), 0, Math.max(0, filas(lista().size()) - caben()));
		return true;
	}

	// ---- El dibujo ----

	private static void pintar(InventoryScreen pantalla, GuiGraphicsExtractor g, int raton, int altura) {
		if (!Recipiente.lleva(pantalla)) {
			return;
		}
		if (eligiendo() && (!hay(pantalla) || Libro.abierto(pantalla) != null)) {
			elegir(pantalla, NADA);
		}
		float x0 = izquierda(pantalla), y0 = arriba(pantalla);
		int d = hay(pantalla) ? donde(pantalla, raton, altura) : NADA;
		List<Pieza> l = eligiendo() ? lista() : List.of();
		senalada = d >= 0 && d < l.size() ? l.get(d) : null;
		cerca = d;
		Pintor p = Pintor.enPuntos(g);
		Tinte t = Recipiente.color();
		Escenario.delante(p, x0, y0, aura());
		if (hay(pantalla)) {
			casilla(p, x0 + COLUMNA, y0 + TITULO_Y, puesta(tiene.titulos()), d == CASILLA_TITULO, eligiendo == VestidorClic.TITULO, true);
			casilla(p, x0 + COLUMNA, y0 + AURA_Y, puesta(tiene.auras()), d == CASILLA_AURA, eligiendo == VestidorClic.AURA, false);
		}
		if (eligiendo()) {
			lista(p, t, x0, y0, l, d);
		}
		p.fin();
		if (!eligiendo()) {
			Efectos.dentro(g, x0, y0, raton, altura);
		}
		if (!eligiendo() && (d == CASILLA_AURA || d == CASILLA_TITULO || d == RANGO) && pantalla.getMenu().getCarried().isEmpty()) {
			g.setComponentTooltipForNextFrame(Minecraft.getInstance().font, d == RANGO ? explicarRango() : explicar(d == CASILLA_AURA), raton, altura);
		}
	}

	/** Con algo puesto, del color de lo que lleva y más clara, como la de la mochila. */
	private static void casilla(Pintor p, float x, float y, Pieza lleva, boolean encima, boolean abierta, boolean titulo) {
		Tinte t = Recipiente.color();
		Escenario.Aura a = titulo || lleva == null ? null : Escenario.Aura.de(lleva.clave());
		int color = lleva == null ? t.casilla : ARGB.srgbLerp(.38F, t.casilla, a == null ? 0xFF000000 | lleva.color() : a.color);
		Recipiente.casilla(p, 2 * x, 2 * y, color, ARGB.color(Recipiente.FILO, t.contorno));
		if (lleva == null) {
			p.imagenDe("recipiente/" + (titulo ? "titulo" : "aura"), 2 * x + 4, 2 * y + 4, 28, 0xC8FFFFFF);
		} else if (titulo) {
			p.figura("titulos", 2 * x + 3, 2 * y + 3, 30);
		} else {
			dibujo(p, a, 2 * x + 18, 2 * y + 18, 24, 0xFFFFFFFF);
		}
		if (encima || abierta) {
			p.caja(2 * x + 1, 2 * y + 1, 34, 34, 6.4F, encima ? 0x40FFFFFF : 0);
			p.borde(2 * x + 1, 2 * y + 1, 34, 34, 6.4F, 2, abierta ? Recipiente.ORO : 0xFFFFFFFF);
		}
	}

	/** El dibujo de un aura, con su luz detrás. */
	private static void dibujo(Pintor p, Escenario.Aura a, float cx, float cy, float lado, int color) {
		if (a == null) {
			return;
		}
		int brillo = Math.round(lado * 1.7F);
		p.imagenDe("escena/brillo", cx - brillo / 2F, cy - brillo / 2F, brillo, ARGB.color(ARGB.alpha(color) * 150 / 255, a.color));
		if (a == Escenario.Aura.PETALOS) {
			// Un pétalo solo mide tres puntos: se dibujan tres.
			p.particula(a.dibujo(), cx - lado * .2F, cy - lado * .17F, lado * .42F, .3F, color);
			p.particula(a.dibujo(), cx + lado * .23F, cy - lado * .02F, lado * .36F, 1.1F, color);
			p.particula(a.dibujo(), cx - lado * .05F, cy + lado * .27F, lado * .38F, -.5F, color);
		} else if (a == Escenario.Aura.ESTRELLAS) {
			p.particula(a.dibujo(), cx - lado * .1F, cy + lado * .08F, lado * .7F, 0, color);
			p.particula(a.dibujo(), cx + lado * .34F, cy - lado * .28F, lado * .36F, 0, color);
			p.particula(a.dibujo(), cx + lado * .3F, cy + lado * .36F, lado * .26F, 0, color);
		} else {
			p.particula(a.dibujo(), cx, cy, lado, 0, a == Escenario.Aura.MUSICA ? ARGB.color(ARGB.alpha(color), a.color) : color);
		}
	}

	/** La lista, en el sitio de la fabricación. */
	private static void lista(Pintor p, Tinte t, float x0, float y0, List<Pieza> l, int encima) {
		boolean auras = eligiendo == VestidorClic.AURA;
		float x = 2 * (x0 + X), y = 2 * y0, w = 2 * ANCHO;
		p.texto("gruesa_13", auras ? "Elige tu aura" : "Elige tu título", x, y + 27, t.rotulo);
		boolean cierra = encima == CERRAR;
		p.caja(x + w - 19, y + 14, 19, 19, 6, cierra ? 0xB0081024 : 0x60081024);
		p.borde(x + w - 19, y + 14, 19, 19, 6, 1, cierra ? 0x90FFFFFF : 0x30FFFFFF);
		p.icono("cerrar", x + w - 9.5F, y + 23.5F, 10, Recipiente.BLANCO);
		if (auras) {
			for (int i = fila * COLUMNAS; i < Math.min(l.size(), (fila + FILAS) * COLUMNAS); i++) {
				Pieza a = l.get(i);
				int n = i - fila * COLUMNAS;
				float cx = x + 2 * (n % COLUMNAS) * (LADO + AIRE), cy = y + 2 * (REJILLA_Y + n / COLUMNAS * (LADO + AIRE));
				ficha(p, t, cx, cy, 2 * LADO, 2 * LADO, a, encima == i);
				dibujo(p, Escenario.Aura.de(a.clave()), cx + LADO, cy + LADO, 26, a.suya() ? 0xFFFFFFFF : 0xA8FFFFFF);
				if (!a.suya()) {
					p.figura("candado", cx + 2 * LADO - 19, cy + 2 * LADO - 19, 17);
				}
			}
			Pieza dice = senalada != null ? senalada : puesta(l);
			p.centrado("gruesa_13", dice == null ? "Sin aura" : dice.nombre(), x + w / 2, y + 2 * PIE_Y + 15, w, dice == null ? t.acompana : 0xFF000000 | dice.color());
			return;
		}
		if (l.isEmpty()) {
			p.centrado("gruesa_13", "Aún no tienes", x + w / 2, y + 74, w, t.rotulo);
			p.centrado("gruesa_13", "ningún título", x + w / 2, y + 90, w, t.rotulo);
		}
		boolean barra = l.size() > RENGLONES;
		for (int i = fila; i < Math.min(l.size(), fila + RENGLONES); i++) {
			Pieza a = l.get(i);
			float cy = y + 2 * (REJILLA_Y + (i - fila) * (RENGLON + 1)), ancho = w - (barra ? 9 : 0);
			ficha(p, t, x, cy, ancho, 2 * RENGLON, a, encima == i);
			p.centrado("gruesa_13", a.nombre(), x + ancho / 2, cy + 15, ancho - 14, 0xFF000000 | a.color());
		}
		if (barra) {
			float alto = 2 * (RENGLONES * (RENGLON + 1) - 1), largo = alto * RENGLONES / l.size();
			p.caja(x + w - 5, y + 2 * REJILLA_Y, 5, alto, 2.5F, 0x38000000);
			p.caja(x + w - 5, y + 2 * REJILLA_Y + (alto - largo) * fila / (l.size() - RENGLONES), 5, largo, 2.5F, t.contorno);
		}
		VentanaPropia.macizo(p, x, y + 2 * PIE_Y, w, 2 * PIE - 1, t.boton, t.boton2, t.filo, encima == TODOS ? 1 : 0, 0);
		p.centrado("gruesa_13", "Ver todos", x + w / 2, y + 2 * PIE_Y + 15, w - 10, Recipiente.BLANCO);
	}

	/** Una para elegir: la que lleva, con el borde de oro. */
	private static void ficha(Pintor p, Tinte t, float x, float y, float w, float h, Pieza a, boolean encima) {
		int fondo = !a.suya() ? ARGB.srgbLerp(encima ? .5F : .68F, t.casilla, t.pie2) : ARGB.srgbLerp(encima ? .28F : .22F, t.casilla, encima ? 0xFFFFFFFF : t.pie2);
		p.caja(x, y, w, h, 6, fondo);
		p.borde(x, y, w, h, 6, a.puesta() || encima ? 2 : 1, a.puesta() ? Recipiente.ORO : encima ? 0xFFFFFFFF : ARGB.color(80, t.contorno));
	}

	/** Lo que se lee en la cabecera mientras se elige: así no hay un cartel encima del personaje ni de la lista. */
	static String frase() {
		boolean aura = eligiendo == VestidorClic.AURA;
		Pieza q = senalada;
		if (q == null) {
			return cerca == CERRAR ? "Volver a la fabricación" : cerca == TODOS ? "Los títulos que existen y cómo conseguirlos" : aura ? "Las partículas que te acompañan" : "Lo que se lee junto a tu nombre";
		}
		return !q.suya() ? "Aún no la tienes: haz clic para verla" : q.puesta() ? "Haz clic para " + (aura ? "quitártela" : "quitártelo") : "Haz clic para " + (aura ? "ponértela" : "ponértelo");
	}

	/** Las dos casillas, con la lista cerrada. */
	private static List<Component> explicar(boolean aura) {
		Pieza q = puesta(aura ? tiene.auras() : tiene.titulos());
		String que = aura ? "Las partículas que te acompañan" : "Se lee junto a tu nombre";
		return q == null ? List.of(texto(aura ? "Tu aura" : "Tu título", ORO), texto(que, GRIS), texto(aura ? "Haz clic para elegirla" : "Haz clic para elegirlo", ORO))
			: List.of(Component.literal(aura ? "Tu aura: " : "Tu título: ").append(texto(q.nombre(), q.color())), texto(que, GRIS), texto(aura ? "Haz clic para cambiarla" : "Haz clic para cambiarlo", ORO));
	}

	private static List<Component> explicarRango() {
		Pieza q = rango();
		return List.of(
			q.suya() ? texto(q.nombre(), q.color()) : texto("Rango de vecino", ORO), texto(q.suya() ? "Tu rango de vecino en la ciudad" : "Sube con las misiones y los lugares que descubres", GRIS), texto(q.que(), 0xFFFFFF),
			texto(q.suya() ? "Haz clic para ver cómo subir" : "Haz clic para ver cómo conseguirlo", ORO)
		);
	}

	/** Un texto largo, en renglones de unas treinta y cuatro letras. */
	static List<String> renglones(String t) {
		List<String> l = new ArrayList<>();
		for (String palabra : t.split(" ")) {
			int u = l.size() - 1;
			if (u >= 0 && l.get(u).length() + palabra.length() < 34) {
				l.set(u, l.get(u) + " " + palabra);
			} else {
				l.add(palabra);
			}
		}
		return l;
	}

	private static Component texto(String t, int color) {
		return Component.literal(t).withColor(color);
	}
}
