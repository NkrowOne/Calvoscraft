package gg.calvos.craft.cliente;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffectUtil;

/**
 * Los efectos de las pociones y los faros, a la derecha del inventario: un solo panel con el color de la ventana, y en cada renglón el dibujo del efecto, su nombre y lo que le queda.
 * Si ahí está la lista de objetos, solo caben el dibujo y el tiempo; el nombre sale al pasar por encima.
 */
public final class Efectos {
	/** Lo que separa el panel del marco, su borde, y el dibujo de un efecto. */
	private static final int AIRE = 4, BORDE = 4, ICONO = 18;
	/** Lo mismo desde el dibujo de Minecraft, que no cuenta lo que sobresale nuestro marco. */
	public static final int SEPARA = Recipiente.LADO + AIRE;
	/** Lo que mide un renglón con nombre, otra con el dibujo encima del tiempo y otra con el dibujo solo; y lo que mide de ancho el panel sin nombres. */
	private static final int CON_NOMBRE = 24, CON_TIEMPO = 31, SOLO = ICONO + 2, ESTRECHO = 28;
	/** Por debajo de este ancho, el juego y JEI piden solo los dibujos. */
	private static final int JUSTO = 32;
	/** Cuando le quedan menos de diez segundos. */
	private static final int SE_ACABA = 200;
	/** Lo que mide con los nombres enteros. */
	private static int ancho = 96;

	private Efectos() {
	}

	/** Dónde va el panel, en puntos de la pantalla, y lo que mide cada renglón. */
	private record Panel(int x, int y, int ancho, int renglon, int cuantos, boolean estrecho) {
		int alto() {
			return this.cuantos * this.renglon + 2 * BORDE;
		}

		int renglon(int cual) {
			return this.y + BORDE + cual * this.renglon;
		}

		boolean conTiempo() {
			return !this.estrecho || this.renglon >= CON_TIEMPO;
		}
	}

	private static Panel panel(Screen s, int cuantos, boolean estrecho, int cabe) {
		int[] m = Recipiente.marco(s);
		int quiere = estrecho ? CON_TIEMPO : CON_NOMBRE, hay = (m[3] - 2 * BORDE) / Math.max(1, cuantos);
		// Con muchos efectos a la vez, se quedan en los dibujos; y si ni así caben a lo alto de la ventana, se montan.
		return new Panel(m[0] + m[2] + AIRE, m[1], estrecho ? ESTRECHO : Math.min(ancho, cabe), hay >= quiere ? quiere : Math.min(hay, estrecho ? SOLO : quiere), cuantos, estrecho);
	}

	/** Lo que ocupan, para que la lista de objetos les deje sitio. */
	public static List<int[]> zonas(Screen s, boolean estrecho) {
		int n = Minecraft.getInstance().player.getActiveEffects().size();
		if (n == 0) {
			return List.of();
		}
		Panel l = panel(s, n, estrecho, 1000);
		return List.of(new int[]{l.x, l.y, l.ancho, l.alto()});
	}

	/** Hasta dónde llega sin los nombres, para que la lista de objetos empiece después. Cero si no hay ninguno. */
	public static int derecha(AbstractContainerScreen<?> s) {
		if (!Recipiente.lleva(s) || !s.showsActiveEffects() || Minecraft.getInstance().player.getActiveEffects().isEmpty()) {
			return 0;
		}
		Panel l = panel(s, 1, true, ESTRECHO);
		return l.x + l.ancho;
	}

	/** @param cabe lo que puede medir de ancho */
	public static void pintar(GuiGraphicsExtractor g, Screen s, Collection<MobEffectInstance> efectos, int raton, int altura, int cabe) {
		if (efectos.isEmpty()) {
			return;
		}
		Tinte t = Recipiente.color();
		List<MobEffectInstance> l = efectos.stream().sorted().toList();
		List<String> nombres = l.stream().map(Efectos::nombre).toList(), plazos = l.stream().map(Efectos::plazo).toList();
		Pintor p = Pintor.enPuntos(g);
		ancho = 2 * BORDE + ICONO + 10 + (IntStream.range(0, l.size()).map(i -> Math.max(p.mide("gruesa_13", nombres.get(i)), p.mide("gruesa_13", plazos.get(i)))).max().orElse(0) + 1) / 2;
		Panel q = panel(s, l.size(), cabe <= JUSTO, cabe);
		float x = 2 * q.x, w = 2 * q.ancho;
		int dibujo = q.x + (q.estrecho ? (ESTRECHO - ICONO) / 2 : BORDE + 2);
		Recipiente.marco(p, t, t.pie, t.pie2, x, 2 * q.y, w, 2 * q.alto());
		for (int i = 0; i < l.size(); i++) {
			MobEffectInstance e = l.get(i);
			float y = 2 * q.renglon(i);
			int plazo = !e.isInfiniteDuration() && e.getDuration() < SE_ACABA ? Recipiente.FALTA_LETRA : Recipiente.BLANCO;
			if (i > 0) {
				p.caja(x + 8, y - .5F, w - 16, 1, 0, ARGB.color(110, t.contorno));
			}
			if (!q.estrecho) {
				float desde = 2 * (dibujo + ICONO) + 10, sitio = x + w - 10 - desde;
				p.texto("gruesa_13", p.recortar("gruesa_13", nombres.get(i), sitio), desde, y + 21, Recipiente.BLANCO);
				p.texto("gruesa_13", plazos.get(i), desde, y + 37, plazo == Recipiente.BLANCO ? t.rotulo : plazo);
			} else if (q.conTiempo()) {
				p.centrado(p.mide("gruesa_13", plazos.get(i)) <= w - 6 ? "gruesa_13" : "gruesa_10", plazos.get(i), x + w / 2, y + 53, w - 6, plazo);
			}
		}
		p.fin();
		for (int i = 0; i < l.size(); i++) {
			g.blitSprite(RenderPipelines.GUI_TEXTURED, Hud.getMobEffectSprite(l.get(i).getEffect()), dibujo, arriba(q, i), ICONO, ICONO);
		}
		// Los que perjudican llevan una señal, para distinguirlos sin saberse los dibujos.
		Pintor r = Pintor.enPuntos(g);
		for (int i = 0; i < l.size(); i++) {
			if (l.get(i).getEffect().value().getCategory() == MobEffectCategory.HARMFUL) {
				Recipiente.signoFalta(r, 2 * (dibujo + ICONO) - 32, 2 * arriba(q, i) + 1);
			}
		}
		r.fin();
		int cual = (altura - q.y - BORDE) / q.renglon;
		if (raton >= q.x && raton < q.x + q.ancho && altura >= q.y + BORDE && cual < l.size() && (q.estrecho || q.ancho < ancho)) {
			g.setTooltipForNextFrame(Minecraft.getInstance().font, List.of(Component.literal(nombres.get(cual)), Component.literal(plazos.get(cual)).withColor(0xC2CEE8)), Optional.empty(), raton, altura);
		}
	}

	private static int arriba(Panel q, int cual) {
		return q.renglon(cual) + (q.estrecho ? 1 : (q.renglon - ICONO) / 2);
	}

	private static String nombre(MobEffectInstance e) {
		String n = e.getEffect().value().getDisplayName().getString();
		return e.getAmplifier() < 1 || e.getAmplifier() > 9 ? n : n + " " + Component.translatable("enchantment.level." + (e.getAmplifier() + 1)).getString();
	}

	private static String plazo(MobEffectInstance e) {
		return e.isInfiniteDuration() ? "Siempre" : MobEffectUtil.formatDuration(e, 1, Minecraft.getInstance().level.tickRateManager().tickrate()).getString();
	}
}
