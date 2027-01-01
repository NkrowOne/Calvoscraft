package gg.calvos.craft.cliente;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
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
 * Los efectos de las pociones y los faros. En el inventario van dentro, debajo de la fabricación ({@link #dentro}).
 * En el modo creativo, a la derecha de la ventana: un solo panel de su color, y en cada renglón el dibujo del efecto, su nombre y lo que le queda. Si ahí está la lista de objetos, solo caben el dibujo y el tiempo; el nombre sale al pasar por encima.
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
		if (n == 0 || dentro(s)) {
			return List.of();
		}
		Panel l = panel(s, n, estrecho, 1000);
		return List.of(new int[]{l.x, l.y, l.ancho, l.alto()});
	}

	/** Hasta dónde llega sin los nombres, para que la lista de objetos empiece después. Cero si no hay ninguno. */
	public static int derecha(AbstractContainerScreen<?> s) {
		if (!Recipiente.lleva(s) || dentro(s) || !s.showsActiveEffects() || Minecraft.getInstance().player.getActiveEffects().isEmpty()) {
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
			int plazo = acaba(e) ? Recipiente.FALTA_LETRA : Recipiente.BLANCO;
			if (i > 0) {
				p.caja(x + 8, y - .5F, w - 16, 1, 0, ARGB.color(110, t.contorno));
			}
			if (!q.estrecho) {
				float desde = 2 * (dibujo + ICONO) + 10, sitio = x + w - 10 - desde;
				p.desde("gruesa_13", nombres.get(i), desde, y + 21, sitio, Recipiente.BLANCO);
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
			if (perjudica(l.get(i))) {
				Recipiente.signoFalta(r, 2 * (dibujo + ICONO) - 32, 2 * arriba(q, i) + 1);
			}
		}
		r.fin();
		int cual = (altura - q.y - BORDE) / q.renglon;
		if (raton >= q.x && raton < q.x + q.ancho && altura >= q.y + BORDE && cual < l.size() && (q.estrecho || q.ancho < ancho)) {
			g.setTooltipForNextFrame(Minecraft.getInstance().font, List.of(Component.literal(nombres.get(cual)), Component.literal(plazos.get(cual)).withColor(0xC2CEE8)), Optional.empty(), raton, altura);
		}
	}

	// ---- Dentro del inventario ----

	/** El sitio que les queda debajo de la fabricación, en puntos y desde donde empieza la ventana: cuatro casillas alineadas con las suyas. */
	private static final float X = 97.5F, Y = 57.5F, PASO = 18, LADO = 17, ALTO = 21;
	private static final int CABEN = 4;
	/** Lo que hace cada uno, para quien no se sabe los dibujos. */
	private static final Map<String, String> QUE = Map.ofEntries(
		Map.entry("speed", "Te mueves más rápido."), Map.entry("slowness", "Te mueves más despacio."), Map.entry("haste", "Picas y atacas más rápido."),
		Map.entry("mining_fatigue", "Picas y atacas más despacio."), Map.entry("strength", "Haces más daño cuerpo a cuerpo."), Map.entry("weakness", "Haces menos daño cuerpo a cuerpo."),
		Map.entry("jump_boost", "Saltas más alto y las caídas te hacen menos daño."), Map.entry("nausea", "La vista se te tambalea."), Map.entry("regeneration", "Recuperas salud poco a poco."),
		Map.entry("resistance", "Recibes menos daño."), Map.entry("fire_resistance", "Ni el fuego ni la lava te hacen daño."), Map.entry("water_breathing", "Respiras bajo el agua."),
		Map.entry("invisibility", "No se te ve, pero sí tu armadura y lo que llevas en la mano."), Map.entry("blindness", "Apenas ves a tu alrededor."), Map.entry("night_vision", "Ves en la oscuridad y bajo el agua."),
		Map.entry("hunger", "Te entra hambre más deprisa."), Map.entry("poison", "Pierdes salud poco a poco, sin llegar a morir."), Map.entry("wither", "Pierdes salud poco a poco y puedes morir."),
		Map.entry("health_boost", "Tienes más corazones."), Map.entry("absorption", "Tienes corazones dorados, que se gastan antes que los tuyos."), Map.entry("saturation", "Te quita el hambre."),
		Map.entry("glowing", "Tu silueta se ve a través de las paredes."), Map.entry("levitation", "Asciendes sin poder evitarlo."), Map.entry("luck", "Consigues mejores objetos al pescar y en algunos cofres."),
		Map.entry("unluck", "Consigues peores objetos al pescar y en algunos cofres."), Map.entry("slow_falling", "Caes despacio y sin hacerte daño."), Map.entry("conduit_power", "Bajo el agua respiras, ves mejor y picas más rápido."),
		Map.entry("dolphins_grace", "Nadas más rápido."), Map.entry("bad_omen", "Si entras en una aldea, la atacarán los saqueadores."), Map.entry("raid_omen", "Cuando se acabe, los saqueadores atacarán esta aldea."),
		Map.entry("trial_omen", "Las cámaras de desafíos son más difíciles y dan mejores premios."), Map.entry("hero_of_the_village", "Los aldeanos te hacen descuento."), Map.entry("darkness", "La vista se te oscurece a ratos."),
		Map.entry("wind_charged", "Si mueres, sueltas una ráfaga de viento."), Map.entry("weaving", "Si mueres, aparecen telarañas. Te frenan menos."), Map.entry("oozing", "Si mueres, aparecen dos slimes."),
		Map.entry("infested", "Cuando te hacen daño, pueden salir lepismas.")
	);

	/** Si van dentro de esa ventana, y no a su lado: así la lista de objetos no pierde columnas. */
	public static boolean dentro(Screen s) {
		return Recipiente.lleva(s) && Recipiente.de() == Estacion.INVENTARIO;
	}

	/** Cada uno en su casilla, con lo que le queda debajo; si no caben, la última dice cuántos más hay. */
	static void dentro(GuiGraphicsExtractor g, float x0, float y0, int raton, int altura) {
		List<MobEffectInstance> l = Minecraft.getInstance().player.getActiveEffects().stream().sorted().toList();
		if (l.isEmpty()) {
			return;
		}
		Tinte t = Recipiente.color();
		int sueltos = l.size() > CABEN ? CABEN - 1 : l.size(), casillas = Math.min(CABEN, l.size());
		float a = raton - x0 - X, b = altura - y0 - Y;
		int encima = b >= 0 && b < ALTO && a >= 0 && a % PASO < LADO && (int) (a / PASO) < casillas ? (int) (a / PASO) : -1;
		Pintor p = Pintor.enPuntos(g);
		for (int i = 0; i < casillas; i++) {
			float x = 2 * (x0 + X + i * PASO), y = 2 * (y0 + Y), w = 2 * LADO, h = 2 * ALTO;
			boolean malo = i < sueltos && perjudica(l.get(i));
			p.caja(x, y, w, h, 6.4F, malo ? ARGB.color(150, 0xFF7C2B3A) : ARGB.color(encima == i ? 190 : 130, t.casilla));
			p.borde(x, y, w, h, 6.4F, encima == i ? 2 : 1, encima == i ? 0xFFFFFFFF : malo ? ARGB.color(170, Recipiente.FALTA) : ARGB.color(Recipiente.FILO_BAJO, t.contorno));
			if (i < sueltos) {
				MobEffectInstance e = l.get(i);
				if (e.isInfiniteDuration()) {
					infinito(p, x + w / 2, y + h - 9.5F);
					continue;
				}
				String plazo = plazo(e);
				p.centrado(p.mide("gruesa_13", plazo) <= w - 4 ? "gruesa_13" : "gruesa_10", plazo, x + w / 2, y + h - 5, w - 3, acaba(e) ? Recipiente.FALTA_LETRA : Recipiente.BLANCO);
			} else {
				p.centrado("gruesa_18", "+" + (l.size() - sueltos), x + w / 2, y + h / 2 + 6, w - 4, Recipiente.BLANCO);
			}
		}
		p.fin();
		// Su dibujo, al tamaño que no le deforma los puntos.
		float escala = Minecraft.getInstance().getWindow().getGuiScale(), lado = escala < 3 ? 13.5F : 18 * Math.round(13.5F * escala / 18) / escala;
		for (int i = 0; i < sueltos; i++) {
			g.pose().pushMatrix();
			g.pose().translate(x0 + X + i * PASO + (LADO - lado) / 2, y0 + Y + 7.6F - lado / 2);
			g.pose().scale(lado / ICONO);
			g.blitSprite(RenderPipelines.GUI_TEXTURED, Hud.getMobEffectSprite(l.get(i).getEffect()), 0, 0, ICONO, ICONO);
			g.pose().popMatrix();
		}
		if (encima >= 0) {
			g.setComponentTooltipForNextFrame(Minecraft.getInstance().font, encima < sueltos ? explicar(l.get(encima)) : l.subList(sueltos, l.size()).stream().<Component>map(e -> Component.literal(nombre(e) + "  ").withColor(perjudica(e) ? 0xFFB3A8 : 0xFFFFFF).append(Component.literal(plazo(e)).withColor(0xB8C4DE))).toList(), raton, altura);
		}
	}

	/** El signo de los que no se acaban, que no está en la letra: un ocho tumbado, de una sola línea. */
	private static void infinito(Pintor p, float cx, float cy) {
		int n = 41;
		float[] x = new float[n], y = new float[n], grosor = new float[n];
		int[] color = new int[n];
		for (int i = 0; i < n; i++) {
			double t = 2 * Math.PI * i / (n - 1), d = 1 + Math.sin(t) * Math.sin(t);
			x[i] = cx + (float) (9 * Math.cos(t) / d);
			y[i] = cy + (float) (10.5 * Math.sin(t) * Math.cos(t) / d);
			grosor[i] = 2.1F;
			color[i] = Recipiente.BLANCO;
		}
		p.cinta(x, y, grosor, color, n);
	}

	private static boolean perjudica(MobEffectInstance e) {
		return e.getEffect().value().getCategory() == MobEffectCategory.HARMFUL;
	}

	private static boolean acaba(MobEffectInstance e) {
		return !e.isInfiniteDuration() && e.getDuration() < SE_ACABA;
	}

	private static List<Component> explicar(MobEffectInstance e) {
		List<Component> r = new ArrayList<>();
		r.add(Component.literal(nombre(e)).withColor(perjudica(e) ? 0xFFB3A8 : 0x84DE9E));
		String que = e.getEffect().unwrapKey().map(k -> QUE.get(k.identifier().getPath())).orElse(null);
		if (que != null) {
			PanelVestidor.renglones(que).forEach(x -> r.add(Component.literal(x).withColor(0xFFFFFF)));
		}
		r.add(Component.literal(e.isInfiniteDuration() ? "No se acaba" : "Le quedan " + plazo(e)).withColor(0xB8C4DE));
		return r;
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
