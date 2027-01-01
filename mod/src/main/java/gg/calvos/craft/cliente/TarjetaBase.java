package gg.calvos.craft.cliente;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.red.AsedioPayload;
import gg.calvos.craft.red.AsedioPayload.Alarma;
import gg.calvos.craft.red.AsedioPayload.Que;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.level.Level;
import xaero.common.HudMod;
import xaero.hud.minimap.common.config.option.MinimapProfiledConfigOptions;
import xaero.hud.minimap.config.util.MinimapConfigClientUtils;

/**
 * Al lado del minimapa, mientras atacan o piratean una base propia: hacia dónde está, a qué distancia, qué le pasa y cuánto queda.
 * Ocupa el sitio del recordatorio de entrada, que espera a que esta se vaya. Se retira sola cuando termina.
 */
final class TarjetaBase {
	private static final float ENTRA = 260, ALTO = 62, TEXTO = 60;
	/** Los de lo urgente: el panel, lo que se lee y lo que late. */
	private static final int PANEL = 0xF5451A2C, PANEL2 = 0xF52A1226, ROJO = 0xFFFF9C92, VIVO = 0xFFFF6A5C, SUAVE = 0xFFE5BFC6;
	private static final boolean MINIMAPA = FabricLoader.getInstance().isModLoaded("xaerominimap");
	private static Alarma que;
	private static long llega, seVa;
	/** Lo que ocupa y cuándo se ha dibujado, en puntos de la interfaz: el panel de Jade se aparta. */
	private static float derecha, fondo;
	private static long vista;

	private TarjetaBase() {
	}

	static void registrar() {
		PayloadTypeRegistry.clientboundPlay().register(AsedioPayload.TYPE, AsedioPayload.STREAM_CODEC);
		ClientPlayNetworking.registerGlobalReceiver(AsedioPayload.TYPE, (a, contexto) -> {
			BaseAtacada.recibir(a);
			Alarma peor = BaseAtacada.peor();
			if (peor == null) {
				seVa = que != null && seVa == 0 ? Util.getMillis() : seVa;
				return;
			}
			if (que == null || seVa != 0) {
				llega = Util.getMillis();
			}
			que = peor;
			seVa = 0;
		});
		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "base_atacada"), TarjetaBase::dibujar);
	}

	static void vaciar() {
		que = null;
	}

	/** Si ocupa el sitio de al lado del minimapa: otra tarjeta que salga ahí debe esperar. */
	static boolean visible() {
		return que != null;
	}

	/** Hasta dónde baja, si llega a esa distancia de la izquierda; si no, 0. En puntos de la interfaz. */
	static float debajo(float izquierda) {
		return Util.getMillis() - vista < 150 && izquierda < derecha + 4 ? fondo + 4 : 0;
	}

	private static void dibujar(GuiGraphicsExtractor g, DeltaTracker reloj) {
		Minecraft mc = Minecraft.getInstance();
		long ahora = Util.getMillis();
		if (que == null || mc.player == null) {
			return;
		}
		if (seVa != 0 && ahora - seVa > ENTRA) {
			que = null;
			return;
		}
		if (mc.gui.screen() != null && !(mc.gui.screen() instanceof ChatScreen) || mc.debugEntries.isOverlayVisible()) {
			return;
		}
		Pintor p = new Pintor(g);
		float entra = JuntoAlMapa.suave((ahora - llega) / ENTRA), sale = seVa == 0 ? 0 : JuntoAlMapa.suave((ahora - seVa) / ENTRA);
		float[] sitio = JuntoAlMapa.sitio(p);
		float x = sitio[0], y = sitio[1];
		derecha = (x + JuntoAlMapa.ANCHO) * p.unidad();
		fondo = (y + ALTO) * p.unidad();
		vista = ahora;
		x -= 22 * (1 - entra) + 22 * sale;
		p.alfa = entra * (1 - sale);
		// El borde late despacio, para que se vea de reojo.
		float late = .5F + .5F * Mth.sin(ahora / 1000F * Mth.TWO_PI);
		p.caja(x - 3, y - 3, JuntoAlMapa.ANCHO + 6, ALTO + 6, JuntoAlMapa.RADIO + 3, JuntoAlMapa.con(.12F + .22F * late, VIVO));
		JuntoAlMapa.panel(p, x, y, ALTO, PANEL, PANEL2, JuntoAlMapa.con(.55F + .45F * late, VIVO), 1.5F);
		donde(p, x + 31, y);
		pasa(p, x + TEXTO, y, JuntoAlMapa.ANCHO - TEXTO - 12);
		p.alfa = 1;
		p.fin();
	}

	/** La flecha hacia la base y la distancia. Desde otra dimensión, dónde está. */
	private static void donde(Pintor p, float cx, float y) {
		var j = Minecraft.getInstance().player;
		int bx = que.sitio().getX(), bz = que.sitio().getZ();
		p.caja(cx - 15, y + 6, 30, 30, 15, 0x55000000);
		p.borde(cx - 15, y + 6, 30, 30, 15, 1, 0x50FFFFFF);
		String arriba, debajo;
		if (j.level().dimension() != Level.OVERWORLD) {
			p.figura("base", cx - 12, y + 9, 24);
			arriba = String.valueOf(bx);
			debajo = String.valueOf(bz);
		} else {
			double dx = bx + .5 - j.getX(), dz = bz + .5 - j.getZ();
			float giro = (float) Math.toDegrees(Mth.atan2(-dx, dz)) - (MINIMAPA && Mapa.norteFijo() ? 180 : j.getYRot());
			p.flecha(cx, y + 21, 21, giro, ROJO);
			int lejos = (int) Math.round(Math.hypot(dx, dz));
			arriba = String.valueOf(lejos);
			debajo = lejos == 1 ? "bloque" : "bloques";
		}
		p.texto("gruesa_10", arriba, cx - p.mide("gruesa_10", arriba) / 2F, y + 46, VentanaPropia.BLANCO);
		p.texto("fina_10", debajo, cx - p.mide("fina_10", debajo) / 2F, y + 56, SUAVE);
	}

	/** Qué le pasa, quién es y, si tiene final, lo que le queda. */
	private static void pasa(Pintor p, float x, float y, float w) {
		String titulo = switch (que.que()) {
			case INTRUSO -> "¡Hay un intruso!";
			case PIRATEO -> "¡Te están pirateando!";
			case ABIERTA -> "¡Te están robando!";
		}, hace = switch (que.que()) {
			case INTRUSO -> "Tus torretas le disparan";
			case PIRATEO -> "Intenta abrir tus cofres";
			case ABIERTA -> que.robadas() == 0 ? "Aún no ha robado nada" : "Ha robado " + que.robadas() + (que.robadas() == 1 ? " pila" : " pilas");
		};
		float cabe = w;
		if (que.dura() > 0) {
			float quedan = BaseAtacada.quedan(que);
			int s = Mth.ceil(quedan);
			String t = String.format("%d:%02d", s / 60, s % 60);
			p.texto("gruesa_13", t, x + w - p.mide("gruesa_13", t), y + 18, VentanaPropia.BLANCO);
			cabe -= p.mide("gruesa_13", t) + 8;
			JuntoAlMapa.raya(p, x, y + ALTO - 11, w, Math.clamp(quedan * 20 / que.dura(), 0, 1), VIVO);
		}
		String letra = p.mide("gruesa_13", titulo) <= cabe ? "gruesa_13" : "gruesa_10";
		p.texto(letra, p.recortar(letra, titulo, cabe), x, y + 18, ROJO);
		p.texto("gruesa_10", p.recortar("gruesa_10", que.quien(), w - p.mide("fina_10", que.base()) - 8), x, y + 31.5F, VentanaPropia.BLANCO);
		p.texto("fina_10", que.base(), x + w - p.mide("fina_10", que.base()), y + 31.5F, SUAVE);
		p.texto("fina_10", p.recortar("fina_10", hace, w), x, y + 44, SUAVE);
	}

	/** Aparte, para que sin Xaero no se cargue. */
	private static final class Mapa {
		/** Entonces la flecha apunta como en el mapa; si gira con el jugador, hacia donde hay que mirar. */
		static boolean norteFijo() {
			return MinimapConfigClientUtils.getEffectiveNorthLocked(MinimapConfigClientUtils.getEffectiveMinimapSize(), HudMod.INSTANCE.getHudConfigs().getClientConfigManager().getEffective(MinimapProfiledConfigOptions.SHAPE));
		}
	}
}
