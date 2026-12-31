package gg.calvos.craft.cliente;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.red.RecordatorioPayload;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import xaero.hud.minimap.BuiltInHudModules;

/**
 * El recordatorio de «Mi perfil» al entrar (juego/Recordatorio): lo pendiente y la tecla que lo abre, arriba a la izquierda, al lado del minimapa.
 * No se contesta. Su tiempo solo corre mientras se ve: con una ventana abierta, espera.
 */
final class TarjetaMenu {
	private static final float ENTRA = 260, SALE = 260, SEPARA = 10;
	/** Lo que miden sus partes; una cosa pendiente sola va a lo ancho y es más baja. */
	private static final float CABECERA = 36, AIRE = 10, SOLA = 60, VARIAS = 84, TECLA = 27;
	private static final boolean MINIMAPA = FabricLoader.getInstance().isModLoaded("xaerominimap");
	private static KeyMapping abre;
	private static RecordatorioPayload que;
	/** Lo que lleva a la vista y desde cuándo se va, en milisegundos. */
	private static float visto;
	private static long antes, seVa;

	private TarjetaMenu() {
	}

	static void registrar(KeyMapping tecla) {
		abre = tecla;
		PayloadTypeRegistry.clientboundPlay().register(RecordatorioPayload.TYPE, RecordatorioPayload.STREAM_CODEC);
		ClientPlayNetworking.registerGlobalReceiver(RecordatorioPayload.TYPE, (r, contexto) -> {
			if (r.quedan() > 0) {
				que = r;
				visto = 0;
				seVa = 0;
			} else if (que != null && seVa == 0) {
				seVa = Util.getMillis();
			}
		});
		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "recordatorio"), TarjetaMenu::dibujar);
	}

	static void vaciar() {
		que = null;
	}

	private static void dibujar(GuiGraphicsExtractor g, DeltaTracker reloj) {
		Minecraft mc = Minecraft.getInstance();
		long ahora = Util.getMillis();
		float paso = Math.min(100, ahora - antes);
		antes = ahora;
		if (que == null || mc.player == null) {
			return;
		}
		if (seVa != 0 && ahora - seVa > SALE) {
			que = null;
			return;
		}
		if (seVa == 0 && (mc.gui.screen() != null && !(mc.gui.screen() instanceof ChatScreen) || mc.debugEntries.isOverlayVisible())) {
			return;
		}
		visto += paso;
		if (seVa == 0 && visto > que.quedan() * 50F) {
			seVa = ahora;
		}
		Pintor p = new Pintor(g);
		float entra = suave(visto / ENTRA), sale = seVa == 0 ? 0 : suave((ahora - seVa) / SALE);
		List<RecordatorioPayload.Cosa> cosas = que.cosas();
		float w = Tarjetas.ANCHO, cosa = cosas.size() == 1 ? SOLA : VARIAS, h = CABECERA + AIRE + cosa + 9 + TECLA + 9;
		float[] sitio = sitio(p, w);
		float x = sitio[0] - 26 * (1 - entra) - 26 * sale, y = sitio[1];
		p.alfa = entra * (1 - sale);
		// Los mismos relieves, colores y paisaje que «Mi perfil».
		VentanaPropia.tintar(Tinte.AZUL);
		VentanaPropia.marco(p, x, y, w, h);
		p.recortar(x, y, w, h);
		VentanaPropia.cabecera(p, x, y, w, CABECERA, null, 0, 0);
		// Más grande que la cabecera y corrido, para que el sol salga a la derecha del título y no detrás.
		int paisaje = 420, alto = Math.round(72 * paisaje / 780F);
		p.imagenDe("escena/" + Tinte.AZUL.escena, x + w - 34 - .577F * paisaje, y + CABECERA - alto, paisaje, alto, 0xCCFFFFFF);
		VentanaPropia.bajoCabecera(p, x, y + CABECERA, w);
		p.sinRecortar();
		p.texto("gruesa_15", p.recortar("gruesa_15", que.titulo(), w - 28), x + 14, y + 24.5F, 0x70000000);
		p.texto("gruesa_15", p.recortar("gruesa_15", que.titulo(), w - 28), x + 14, y + 23, VentanaPropia.BLANCO);
		float ancho = (w - 2 * AIRE - 8 * (cosas.size() - 1)) / cosas.size(), cx = x + AIRE, cy = y + CABECERA + AIRE;
		for (int i = 0; i < cosas.size(); i++) {
			// Una detrás de otra, cada una sale hacia fuera.
			float k = suave((visto - 160 - 90 * i) / 240F);
			if (k > 0) {
				float antes = p.alfa;
				p.alfa = antes * k;
				p.girar(cx + ancho / 2, cy + cosa / 2, .8F + .2F * k, 0);
				cosa(p, cosas.get(i), -ancho / 2, -cosa / 2, ancho, cosa);
				p.soltar();
				p.alfa = antes;
			}
			cx += ancho + 8;
		}
		// La que tenga puesta en Controles; si la ha quitado, la orden.
		boolean sin = abre.isUnbound();
		String nombre = sin ? "/perfil" : abre.getTranslatedKeyMessage().getString(), letra = p.mide("gruesa_15", nombre) > 64 ? "gruesa_10" : "gruesa_15";
		String tecla = p.recortar(letra, nombre, 96), pulsa = sin ? "Escribe" : "Pulsa", para = sin ? "en el chat" : "para abrir tu perfil";
		float wt = Math.max(TECLA + 2, p.mide(letra, tecla) + 16), total = p.mide("fina_12", pulsa) + 8 + wt + 8 + p.mide("fina_12", para), tx = x + (w - total) / 2, ty = y + h - 9 - TECLA;
		p.texto("fina_12", pulsa, tx, ty + 16.5F, VentanaPropia.BLANCO);
		tx += p.mide("fina_12", pulsa) + 8;
		VentanaPropia.dorado(p, tx, ty, wt, TECLA, 0, 0);
		p.texto(letra, tecla, tx + (wt - p.mide(letra, tecla)) / 2, ty + (letra.equals("gruesa_15") ? 17 : 15.5F), VentanaPropia.TINTA);
		p.texto("fina_12", para, tx + wt + 8, ty + 16.5F, VentanaPropia.BLANCO);
		p.alfa = 1;
		p.fin();
	}

	/** Una cosa pendiente, en relieve: su figura, su nombre y qué hacer con ella. Si es la única, a lo ancho. */
	private static void cosa(Pintor p, RecordatorioPayload.Cosa c, float x, float y, float w, float h) {
		VentanaPropia.tarjeta(p, x, y, w, h, VentanaPropia.CARTA, VentanaPropia.CARTA2, VentanaPropia.FILO, 0, 0);
		boolean sola = w > 200;
		float lado = sola ? 44 : 40, fx = sola ? x + 36 : x + w / 2, fy = sola ? y + h / 2 - 2 : y + 27;
		VentanaPropia.posada(p, c.figura(), fx, fy, lado, 0);
		if (sola) {
			p.texto("gruesa_15", p.recortar("gruesa_15", c.nombre(), w - 82), x + 70, y + h / 2 - 3, VentanaPropia.BLANCO);
			p.texto("fina_12", p.recortar("fina_12", c.debajo(), w - 82), x + 70, y + h / 2 + 13, VentanaPropia.SUAVE);
		} else {
			String n = p.recortar("gruesa_10", c.nombre(), w - 6), d = p.recortar("fina_10", c.debajo(), w - 6);
			p.texto("gruesa_10", n, x + (w - p.mide("gruesa_10", n)) / 2, y + 60, VentanaPropia.BLANCO);
			p.texto("fina_10", d, x + (w - p.mide("fina_10", d)) / 2, y + 73, VentanaPropia.SUAVE);
		}
		if (c.cuantas() > 1) {
			String n = Integer.toString(c.cuantas());
			float wn = Math.max(18, p.mide("gruesa_10", n) + 10), nx = fx + lado / 2 + 2, ny = fy - lado / 2 + 7;
			p.caja(nx - wn / 2, ny - 8, wn, 18, 9, 0x70000000);
			p.caja(nx - wn / 2, ny - 9, wn, 18, 9, 0xFFFF6B62, 0xFFD93A3A, false);
			p.texto("gruesa_10", n, nx - p.mide("gruesa_10", n) / 2F, ny + 3.5F, 0xFFFFFFFF);
		}
	}

	/** A la derecha del minimapa si está en esta esquina; si no, en la propia esquina. En una ventana estrecha, debajo de las barras del centro. */
	private static float[] sitio(Pintor p, float w) {
		float x = Tarjetas.MARGEN, y = Tarjetas.MARGEN;
		if (MINIMAPA) {
			float[] m = Mapa.caja();
			if (m != null && m[0] / p.unidad() < x + w && m[1] / p.unidad() < 120) {
				x = m[2] / p.unidad() + SEPARA;
				y = Math.max(y, m[1] / p.unidad());
			}
		}
		x = Math.min(x, p.ancho - w - Tarjetas.MARGEN);
		float barras = Rotulos.debajoDeBarras(p.ancho / 2F - x - w);
		return new float[] {x, barras == 0 ? y : Math.max(y, barras + Tarjetas.HUECO)};
	}

	private static float suave(float k) {
		k = Math.clamp(k, 0, 1);
		return 1 - (1 - k) * (1 - k);
	}

	/** Aparte, para que sin Xaero no se cargue. */
	private static final class Mapa {
		/** Izquierda, arriba y derecha del minimapa, en puntos de la interfaz, o null si no se ve. */
		static float[] caja() {
			var sesion = BuiltInHudModules.MINIMAP.getCurrentSession();
			if (sesion == null || !sesion.isActive()) {
				return null;
			}
			var v = Minecraft.getInstance().getWindow();
			double escala = v.getGuiScale();
			int x = sesion.getEffectiveX(v.getGuiScaledWidth(), escala), y = sesion.getEffectiveY(v.getGuiScaledHeight(), escala);
			return new float[] {x, y, x + sesion.getWidth(escala)};
		}
	}
}
