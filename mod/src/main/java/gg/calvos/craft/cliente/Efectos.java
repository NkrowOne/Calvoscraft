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
 * Los efectos de las pociones y los faros, a la derecha del inventario: cada uno en su tarjeta, con el color de la ventana, su nombre y lo que le queda.
 * Si ahí está la lista de objetos, solo caben el dibujo y el tiempo; el nombre sale al pasar por encima.
 */
public final class Efectos {
	/** Desde el dibujo de Minecraft hasta las tarjetas: lo que sobresale nuestro marco y tres puntos de aire. */
	public static final int SEPARA = Recipiente.LADO + 5;
	/** Lo que mide una tarjeta con nombre y otra sin él, lo que hay entre dos, y el dibujo. */
	private static final int ALTO = 24, ESTRECHA = 24, ALTA = 31, ENTRE = 4, ICONO = 18, MARGEN = 3;
	/** Por debajo de este ancho, el juego y JEI piden solo los dibujos. */
	private static final int JUSTO = 32;
	/** Cuando le quedan menos de diez segundos. */
	private static final int SE_ACABA = 200;
	/** Lo que miden con el nombre entero: todas lo mismo, lo que pida la más larga. */
	private static int ancho = 96;

	private Efectos() {
	}

	/** Dónde va cada una en la pantalla: izquierda, arriba, ancho y alto. */
	private static List<int[]> sitios(Screen s, int cuantos, boolean estrechas, int cabe) {
		int[] m = Recipiente.marco(s);
		int alto = estrechas ? ALTA : ALTO, w = estrechas ? ESTRECHA : Math.min(ancho, cabe);
		// Si no caben una debajo de otra, se montan.
		float paso = cuantos < 2 ? 0 : Math.min(alto + ENTRE, (m[3] - 2F - alto) / (cuantos - 1));
		return IntStream.range(0, cuantos).mapToObj(i -> new int[]{m[0] + m[2] + SEPARA - Recipiente.LADO - 1, m[1] + 1 + Math.round(paso * i), w, alto}).toList();
	}

	/** Lo que ocupan, para que la lista de objetos les deje sitio. */
	public static List<int[]> zonas(Screen s, boolean estrechas) {
		int n = Minecraft.getInstance().player.getActiveEffects().size();
		return sitios(s, n, estrechas, 1000).stream().map(m -> new int[]{m[0] - 1, m[1] - 1, m[2] + 2, m[3] + 2}).toList();
	}

	/** Hasta dónde llegan las estrechas, para que la lista de objetos empiece después. Cero si no hay ninguna. */
	public static int derecha(AbstractContainerScreen<?> s) {
		if (!Recipiente.lleva(s) || !s.showsActiveEffects() || Minecraft.getInstance().player.getActiveEffects().isEmpty()) {
			return 0;
		}
		int[] m = sitios(s, 1, true, ESTRECHA).getFirst();
		return m[0] + m[2];
	}

	/** @param cabe lo que puede medir de ancho cada una */
	public static void pintar(GuiGraphicsExtractor g, Screen s, Collection<MobEffectInstance> efectos, int raton, int altura, int cabe) {
		Tinte t = Recipiente.color();
		List<MobEffectInstance> l = efectos.stream().sorted().toList();
		List<String> nombres = l.stream().map(Efectos::nombre).toList(), plazos = l.stream().map(Efectos::plazo).toList();
		Pintor regla = Pintor.enPuntos(g);
		ancho = 2 * MARGEN + ICONO + 6 + (IntStream.range(0, l.size()).map(i -> Math.max(regla.mide("gruesa_13", nombres.get(i)), regla.mide("gruesa_13", plazos.get(i)))).max().orElse(0) + 1) / 2;
		regla.fin();
		boolean estrechas = cabe <= JUSTO;
		List<int[]> sitios = sitios(s, l.size(), estrechas, cabe);
		for (int i = 0; i < l.size(); i++) {
			MobEffectInstance e = l.get(i);
			int[] m = sitios.get(i);
			float x = 2 * m[0], y = 2 * m[1], w = 2 * m[2], h = 2 * m[3], d = 2 * MARGEN;
			boolean malo = e.getEffect().value().getCategory() == MobEffectCategory.HARMFUL;
			int plazo = !e.isInfiniteDuration() && e.getDuration() < SE_ACABA ? Recipiente.FALTA_LETRA : t.rotulo;
			Pintor p = Pintor.enPuntos(g);
			Recipiente.marco(p, t, t.cuerpo, t.cuerpo2, x, y, w, h);
			p.caja(x + d, y + d, 2 * ICONO, 2 * ICONO, 8, malo ? ARGB.srgbLerp(.55F, t.casilla, 0xFFB93A33) : t.casilla);
			p.borde(x + d, y + d, 2 * ICONO, 2 * ICONO, 8, 1, malo ? ARGB.color(190, Recipiente.FALTA) : ARGB.color(Recipiente.FILO, t.contorno));
			if (estrechas) {
				p.centrado(p.mide("gruesa_13", plazos.get(i)) <= w - 4 ? "gruesa_13" : "gruesa_10", plazos.get(i), x + w / 2, y + h - 7, w - 4, plazo);
			} else {
				float desde = x + 2 * d + 2 * ICONO, sitio = x + w - 9 - desde;
				p.texto("gruesa_13", p.recortar("gruesa_13", nombres.get(i), sitio), desde, y + 21, Recipiente.BLANCO);
				p.texto("gruesa_13", plazos.get(i), desde, y + 38, plazo);
			}
			p.fin();
			g.blitSprite(RenderPipelines.GUI_TEXTURED, Hud.getMobEffectSprite(e.getEffect()), m[0] + MARGEN, m[1] + MARGEN, ICONO, ICONO);
			if (raton >= m[0] && raton < m[0] + m[2] && altura >= m[1] && altura < m[1] + m[3] && (estrechas || m[2] < ancho)) {
				g.setTooltipForNextFrame(Minecraft.getInstance().font, List.of(Component.literal(nombres.get(i)), Component.literal(plazos.get(i)).withColor(0xC2CEE8)), Optional.empty(), raton, altura);
			}
		}
	}

	private static String nombre(MobEffectInstance e) {
		String n = e.getEffect().value().getDisplayName().getString();
		return e.getAmplifier() < 1 || e.getAmplifier() > 9 ? n : n + " " + Component.translatable("enchantment.level." + (e.getAmplifier() + 1)).getString();
	}

	private static String plazo(MobEffectInstance e) {
		return e.isInfiniteDuration() ? "Siempre" : MobEffectUtil.formatDuration(e, 1, Minecraft.getInstance().level.tickRateManager().tickrate()).getString();
	}
}
