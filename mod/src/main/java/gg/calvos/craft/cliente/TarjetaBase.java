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
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.level.Level;
import xaero.common.HudMod;
import xaero.hud.minimap.common.config.option.MinimapProfiledConfigOptions;
import xaero.hud.minimap.config.util.MinimapConfigClientUtils;

/**
 * Al lado del minimapa, mientras atacan o piratean una base propia: hacia dónde está, a qué distancia, qué le pasa y cuánto queda.
 * Son dos notas en el mismo tablón que el recordatorio de entrada, que espera a que este se vaya. Se retira solo cuando termina.
 */
final class TarjetaBase {
	private static final float ENTRA = 260, ANCHO = Tablon.ancho(3), LARGA = 2 * Tablon.NOTA + Tablon.SEPARA;
	/** El color de lo urgente sobre el papel. */
	private static final int ROJO = 0xFFC4342B;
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
		float w = ANCHO, h = Tablon.ALTO, entra = suave((ahora - llega) / ENTRA), sale = seVa == 0 ? 0 : suave((ahora - seVa) / ENTRA);
		float[] sitio = Tablon.sitio(p);
		float x = Math.max(0, Math.min(sitio[0], p.ancho - w - Tarjetas.MARGEN)), y = sitio[1], barras = Rotulos.debajoDeBarras(p.ancho / 2F - x - w);
		if (barras != 0) {
			y = Math.max(y, barras + Tarjetas.HUECO);
		}
		derecha = (x + w) * p.unidad();
		fondo = (y + h) * p.unidad();
		vista = ahora;
		x -= 26 * (1 - entra) + 26 * sale;
		p.alfa = entra * (1 - sale);
		// Un borde rojo que late despacio, para que se vea de reojo.
		float late = .5F + .5F * Mth.sin(ahora / 1000F * Mth.TWO_PI);
		p.caja(x - 3, y - 3, w + 6, h + 5, 5, ARGB.color(Math.round(70 + 150 * late), 0xFF4A3D));
		Tablon.tabla(p, x, y, w, h);
		float nx = x + Tablon.MARCO + Tablon.SEPARA, ny = y + Tablon.MARCO + 8, alto = h - Tablon.MARCO - Tablon.PIE - 15;
		donde(p, nx, ny, Tablon.NOTA, alto);
		pasa(p, nx + Tablon.NOTA + Tablon.SEPARA, ny, LARGA, alto);
		pie(p, x + 14, y + h - Tablon.PIE, w - 28);
		p.alfa = 1;
		p.fin();
	}

	/** La flecha hacia la base y la distancia. Desde otra dimensión, dónde está. */
	private static void donde(Pintor p, float x, float y, float w, float h) {
		var j = Minecraft.getInstance().player;
		int bx = que.sitio().getX(), bz = que.sitio().getZ();
		if (j.level().dimension() != Level.OVERWORLD) {
			Tablon.nota(p, "base", bx + ", " + bz, x, y, w, h, 2, 1);
			return;
		}
		p.girar(x + w / 2, y + h / 2, 1, 0);
		Tablon.papel(p, w, h, 2);
		double dx = bx + .5 - j.getX(), dz = bz + .5 - j.getZ();
		float giro = (float) Math.toDegrees(Mth.atan2(-dx, dz)) - (MINIMAPA && Mapa.norteFijo() ? 180 : j.getYRot());
		p.flecha(1, -6.5F, 34, giro, 0x40000000);
		p.flecha(0, -8, 34, giro, ROJO);
		String lejos = Puntos.distancia(bx, bz);
		p.texto("gruesa_10", lejos, -p.mide("gruesa_10", lejos) / 2F, h / 2 - 9, Tablon.TINTA);
		Tablon.chincheta(p, h, 0);
		p.soltar();
	}

	private static void pasa(Pintor p, float x, float y, float w, float h) {
		String titulo = switch (que.que()) {
			case INTRUSO -> "¡Hay un intruso!";
			case PIRATEO -> "¡Te están pirateando!";
			case ABIERTA -> "¡Te están robando!";
		}, hace = switch (que.que()) {
			case INTRUSO -> "Tus torretas le disparan";
			case PIRATEO -> "Intenta abrir tus cofres";
			case ABIERTA -> que.robadas() == 0 ? "Aún no ha robado nada" : "Ha robado " + que.robadas() + (que.robadas() == 1 ? " pila" : " pilas");
		};
		p.girar(x + w / 2, y + h / 2, 1, 0);
		Tablon.papel(p, w, h, 0);
		float cabe = w - 16;
		centrar(p, "gruesa_15", titulo, -h / 2 + 25, cabe, ROJO);
		centrar(p, "gruesa_13", que.quien(), -h / 2 + 46, cabe, Tablon.TINTA);
		centrar(p, "fina_12", hace, -h / 2 + 62, cabe, Tablon.TINTA);
		Tablon.chincheta(p, h, 0);
		p.soltar();
	}

	private static void centrar(Pintor p, String letra, String texto, float base, float cabe, int color) {
		String t = p.recortar(letra, texto, cabe);
		p.texto(letra, t, -p.mide(letra, t) / 2F, base, color);
	}

	/** El listón de abajo: qué base es y, si tiene final, lo que le queda. */
	private static void pie(Pintor p, float x, float y, float w) {
		p.texto("gruesa_13", que.base(), x, y + 18, 0x90000000);
		p.texto("gruesa_13", que.base(), x, y + 17, Tablon.CREMA);
		if (que.dura() == 0) {
			String sitio = que.sitio().getX() + ", " + que.sitio().getZ();
			p.texto("fina_12", sitio, x + w - p.mide("fina_12", sitio), y + 17, 0xFFF3D9B0);
			return;
		}
		float quedan = BaseAtacada.quedan(que), bx = x + p.mide("gruesa_13", que.base()) + 12, largo = x + w - 36 - bx, lleno = largo * Math.clamp(quedan * 20 / que.dura(), 0, 1);
		p.caja(bx, y + 9, largo, 8, 4, 0xB03A2212);
		if (lleno > 1) {
			p.caja(bx, y + 9, Math.max(8, lleno), 8, 4, 0xFFFF8A78, 0xFFDB4137, false);
		}
		int s = Mth.ceil(quedan);
		String t = String.format("%d:%02d", s / 60, s % 60);
		p.texto("gruesa_13", t, x + w - p.mide("gruesa_13", t), y + 18, 0x90000000);
		p.texto("gruesa_13", t, x + w - p.mide("gruesa_13", t), y + 17, Tablon.CREMA);
	}

	private static float suave(float k) {
		k = Math.clamp(k, 0, 1);
		return 1 - (1 - k) * (1 - k);
	}

	/** Aparte, para que sin Xaero no se cargue. */
	private static final class Mapa {
		/** Entonces la flecha apunta como en el mapa; si gira con el jugador, hacia donde hay que mirar. */
		static boolean norteFijo() {
			return MinimapConfigClientUtils.getEffectiveNorthLocked(MinimapConfigClientUtils.getEffectiveMinimapSize(), HudMod.INSTANCE.getHudConfigs().getClientConfigManager().getEffective(MinimapProfiledConfigOptions.SHAPE));
		}
	}
}
