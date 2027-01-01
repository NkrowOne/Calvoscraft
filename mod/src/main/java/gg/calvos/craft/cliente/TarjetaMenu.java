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
 * El recordatorio de «Mi perfil» al entrar (juego/Recordatorio): una tarjeta pequeña al lado del minimapa que enseña, de uno en uno, lo que hay pendiente y la tecla que abre el menú.
 * No se contesta. Su tiempo solo corre mientras se ve: con una ventana abierta, espera.
 */
final class TarjetaMenu {
	private static final float ALTO = 42, ENTRA = 260, SALE = 240, PASA = 280, TECLA = 22;
	/** Lo que ocupa la figura, y dónde empieza el texto. */
	private static final float FIGURA = 30, TEXTO = 48;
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
		int n = que.notas().size(), todos = n + que.mas();
		float turno = que.quedan() * 50F / n;
		int toca = Math.clamp((int) (visto / turno), 0, n - 1);
		float lleva = visto - toca * turno, pasa = toca == 0 ? 1 : JuntoAlMapa.suave(lleva / PASA);
		Pintor p = new Pintor(g);
		float[] sitio = JuntoAlMapa.sitio(p, ALTO);
		float entra = JuntoAlMapa.suave(visto / ENTRA), sale = seVa == 0 ? 0 : JuntoAlMapa.suave((ahora - seVa) / SALE), x = sitio[0] - 22 * (1 - entra) - 22 * sale, y = sitio[1], ver = entra * (1 - sale);
		p.alfa = ver;
		JuntoAlMapa.panel(p, x, y, ALTO, Tarjetas.PANEL, Tarjetas.PANEL2, 0x805B8BD6, 1);
		// La que tenga puesta en Controles; si la ha quitado, la orden.
		String nombre = abre.isUnbound() ? "/perfil" : abre.getTranslatedKeyMessage().getString(), letra = nombre.length() > 1 ? "gruesa_10" : "gruesa_13", tecla = p.recortar(letra, nombre, 70);
		float ancho = Math.max(TECLA + 2, p.mide(letra, tecla) + 14), tx = x + JuntoAlMapa.ANCHO - 9 - ancho, ty = y + 8;
		VentanaPropia.dorado(p, tx, ty, ancho, TECLA, 0, 0);
		p.texto(letra, tecla, tx + (ancho - p.mide(letra, tecla)) / 2, ty + (letra.equals("gruesa_13") ? 14.5F : 13.5F), VentanaPropia.TINTA);
		float cabe = tx - 8 - x - TEXTO;
		p.recortar(x + 4, y + 2, tx - x - 8, ALTO - 9);
		if (pasa < 1) {
			nota(p, que.notas().get(toca - 1), x, y - 16 * pasa, cabe, toca, todos, ver * (1 - pasa), 1);
		}
		nota(p, que.notas().get(toca), x, y + 16 * (1 - pasa), cabe, toca + 1, todos, ver * pasa, toca == 0 ? .7F + .3F * JuntoAlMapa.suave((visto - 90) / 260) : 1);
		p.sinRecortar();
		p.alfa = ver;
		// Una raya por asunto: se llena la del que se lee.
		float largo = (JuntoAlMapa.ANCHO - 24 - 4 * (n - 1)) / n;
		for (int i = 0; i < n; i++) {
			JuntoAlMapa.raya(p, x + 12 + i * (largo + 4), y + ALTO - 6, largo, i < toca ? 1 : i > toca ? 0 : Math.min(1, lleva / turno), VentanaPropia.ORO);
		}
		p.alfa = 1;
		p.fin();
	}

	/** Un asunto: su figura, qué hacer y dónde. @param cual cuál es de todos, desde 1 */
	private static void nota(Pintor p, RecordatorioPayload.Nota q, float x, float y, float cabe, int cual, int todos, float ver, float tamano) {
		p.alfa = ver;
		VentanaPropia.posada(p, q.figura(), x + 26, y + 19, FIGURA * tamano, 0);
		String letra = p.mide("gruesa_13", q.texto()) <= cabe ? "gruesa_13" : "gruesa_10";
		p.texto(letra, p.recortar(letra, q.texto(), cabe), x + TEXTO, y + 17.5F, VentanaPropia.BLANCO);
		p.texto("fina_10", todos > 1 ? "Mi perfil · " + cual + " de " + todos : "Mi perfil", x + TEXTO, y + 29.5F, Tarjetas.SUAVE);
	}
}
