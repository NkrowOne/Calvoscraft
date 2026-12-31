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
	private static final float ENTRA = 260, SALE = 260, SEPARA = 8, TECLA = 34;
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
		float cabe = Tarjetas.ANCHO - 64 - TECLA - 22;
		List<String> detalle = Tarjetas.partir(p, que.detalle(), cabe);
		float w = Tarjetas.ANCHO, h = 48 + 15 * detalle.size();
		float[] sitio = sitio(p, w);
		float x = sitio[0] - 26 * (1 - entra) - 26 * sale, y = sitio[1];
		p.alfa = entra * (1 - sale);
		p.caja(x - 1, y + 3, w + 2, h + 1, 13, 0x55000000);
		p.caja(x, y, w, h, 12, Tarjetas.PANEL, Tarjetas.PANEL2, false);
		p.figura(que.figura(), x + 9, y + (h - 50) / 2, 50);
		float ty = y + 26;
		p.texto("gruesa_13", p.recortar("gruesa_13", que.titulo(), cabe), x + 64, ty, Tarjetas.BLANCO);
		ty += 2;
		for (String l : detalle) {
			p.texto("fina_12", l, x + 64, ty += 15, Tarjetas.SUAVE);
		}
		// La que tenga puesta en Controles; si la ha quitado, la orden.
		String tecla = p.recortar("gruesa_15", abre.isUnbound() ? "/perfil" : abre.getTranslatedKeyMessage().getString(), 60);
		float wt = Math.max(TECLA, p.mide("gruesa_15", tecla) + 14), tx = x + w - 12 - wt, alto = 26, ky = y + (h - alto - 14) / 2;
		p.caja(tx, ky + 3, wt, alto, 7, 0xFF122B54);
		p.caja(tx, ky, wt, alto, 7, Tarjetas.AZUL, 0xFF244E89, false);
		p.borde(tx, ky, wt, alto, 7, 1, 0xFF7FB0E6);
		p.texto("gruesa_15", tecla, tx + (wt - p.mide("gruesa_15", tecla)) / 2, ky + 18.5F, Tarjetas.BLANCO);
		p.texto("fina_10", "Abrir", tx + (wt - p.mide("fina_10", "Abrir")) / 2, ky + alto + 13, Tarjetas.CLARO);
		p.alfa = 1;
		p.fin();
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
