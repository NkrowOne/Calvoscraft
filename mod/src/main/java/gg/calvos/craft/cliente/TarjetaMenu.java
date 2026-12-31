package gg.calvos.craft.cliente;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.red.RecordatorioPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;

/**
 * El recordatorio de «Mi perfil» al entrar (juego/Recordatorio): un tablón al lado del minimapa, con una nota por asunto pendiente y la tecla que abre el menú.
 * No se contesta. Su tiempo solo corre mientras se ve: con una ventana abierta, espera.
 */
final class TarjetaMenu {
	private static final float ENTRA = 240, SALE = 240, TECLA = 22;
	/** Cuándo se clava la primera nota, lo que tarda y lo que espera la siguiente. */
	private static final float PRIMERA = 160, CLAVA = 240, OTRA = 110;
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
		if (seVa == 0 && (mc.gui.screen() != null && !(mc.gui.screen() instanceof ChatScreen) || mc.debugEntries.isOverlayVisible() || TarjetaBase.visible())) {
			return;
		}
		visto += paso;
		if (seVa == 0 && visto > que.quedan() * 50F) {
			seVa = ahora;
		}
		Pintor p = new Pintor(g);
		float[] sitio = Tablon.sitio(p);
		// Las que caben sin tapar las barras de jefe ni las tarjetas de la derecha: casi siempre, todas.
		int caben = que.notas().size(), mas = que.mas();
		while (caben > 1 && (sitio[0] + Tablon.ancho(caben) > derecha(p) || Rotulos.debajoDeBarras(p.ancho / 2F - sitio[0] - Tablon.ancho(caben)) != 0)) {
			caben--;
			mas++;
		}
		// La que tenga puesta en Controles; si la ha quitado, la orden.
		boolean sin = abre.isUnbound();
		String nombre = sin ? "/perfil" : abre.getTranslatedKeyMessage().getString(), letra = nombre.length() > 1 ? "gruesa_10" : "gruesa_13", tecla = p.recortar(letra, nombre, 96);
		String dice = sin ? "Escribe" : caben == 1 ? "Mi perfil" : "Abre tu perfil", otros = mas == 0 ? "" : "y " + mas + " más";
		float ancho = Math.max(TECLA + 2, p.mide(letra, tecla) + 14), pie = ancho + 7 + p.mide("gruesa_13", dice), resto = otros.isEmpty() ? 0 : p.mide("fina_12", otros) + 12;
		float w = Math.max(Tablon.ancho(caben), pie + resto + 20), h = Tablon.ALTO, y = sitio[1], barras = Rotulos.debajoDeBarras(p.ancho / 2F - sitio[0] - w);
		if (barras != 0) {
			y = Math.max(y, barras + Tarjetas.HUECO);
		}
		float entra = suave(visto / ENTRA), sale = seVa == 0 ? 0 : suave((ahora - seVa) / SALE), x = sitio[0] - 26 * (1 - entra) - 26 * sale;
		p.alfa = entra * (1 - sale);
		Tablon.tabla(p, x, y, w, h);
		float nx = x + (w - Tablon.ancho(caben)) / 2 + Tablon.MARCO + Tablon.SEPARA, alto = h - Tablon.MARCO - Tablon.PIE - 15;
		for (int i = 0; i < caben; i++) {
			float k = suave((visto - PRIMERA - OTRA * i) / CLAVA);
			if (k > 0) {
				Tablon.nota(p, que.notas().get(i).figura(), que.notas().get(i).texto(), nx, y + Tablon.MARCO + 8, Tablon.NOTA, alto, i % 3, k);
			}
			nx += Tablon.NOTA + Tablon.SEPARA;
		}
		float tx = otros.isEmpty() ? x + (w - pie) / 2 : x + 12, ty = y + h - Tablon.PIE + 2;
		float donde = sin ? tx + p.mide("gruesa_13", dice) + 7 : tx;
		VentanaPropia.dorado(p, donde, ty, ancho, TECLA, 0, 0);
		p.texto(letra, tecla, donde + (ancho - p.mide(letra, tecla)) / 2, ty + (letra.equals("gruesa_13") ? 14.5F : 13.5F), VentanaPropia.TINTA);
		float dx = sin ? tx : tx + ancho + 7;
		p.texto("gruesa_13", dice, dx, ty + 16, 0x90000000);
		p.texto("gruesa_13", dice, dx, ty + 15, Tablon.CREMA);
		if (!otros.isEmpty()) {
			p.texto("fina_12", otros, x + w - 12 - p.mide("fina_12", otros), ty + 15, 0xFFF3D9B0);
		}
		p.alfa = 1;
		p.fin();
	}

	/** Hasta dónde puede llegar: si hay tarjetas en la otra esquina, hasta ellas. */
	private static float derecha(Pintor p) {
		return p.ancho - Tarjetas.MARGEN - (Tarjetas.vacia() ? 0 : Tarjetas.ANCHO + Tarjetas.HUECO);
	}

	private static float suave(float k) {
		k = Math.clamp(k, 0, 1);
		return 1 - (1 - k) * (1 - k);
	}
}
