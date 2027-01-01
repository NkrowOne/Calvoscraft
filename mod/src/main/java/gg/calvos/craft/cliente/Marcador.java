package gg.calvos.craft.cliente;

import gg.calvos.craft.CalvosCraft;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.ARGB;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.effect.MobEffectInstance;

/**
 * La pantalla de juego: la barra de objetos, la experiencia, los corazones, la comida, la armadura, el aire y los efectos, con las formas de nuestras ventanas.
 * No mueve nada de sitio y respeta el paquete de recursos de cada uno: las piezas que traiga se quedan como están.
 */
public final class Marcador {
	/** Las láminas de herramientas/generar_marcador.py: cuántos dibujos por fila, cuántas filas y las escalas de la interfaz para las que hay una. */
	private static final int COLUMNAS = 8, FILAS = 4;
	private static final int[] ESCALAS = {2, 3, 4, 5, 6, 8};
	private static final Identifier[] HOJAS = new Identifier[9];
	/** Con las medidas del de Xaero, pero más fino. */
	public static final Identifier MARCO_DEL_MAPA = Identifier.fromNamespaceAndPath(CalvosCraft.ID, "textures/gui/hud/marco_mapa.png");
	/** Lo que no es un icono: o lo dibuja esta clase con formas, o se queda el de Minecraft. */
	private static final int FORMA = -1, SUYA = -2;
	private static final Map<String, Integer> ICONOS = new HashMap<>();
	private static final Map<Identifier, Integer> CUAL = new HashMap<>();
	private static final int CORAZON_BLANCO = 14, COMIDA_VACIA = 16, SATURACION = 22;
	private static final String ALIMENTOS = "appleskin";
	private static final int ARRIBA = 0xDB20386F, ABAJO = 0xE6101C3B, FILO = 0xFF49679F, TINTA = 0xF00A1430;
	private static final int BIEN = 0xFF6FA0EA, MAL = 0xFFF0796C;
	/** Lo que tarda en llegar el recuadro dorado a la casilla elegida, en milisegundos. */
	private static final float DESLIZA = 28;
	private static float elegida;
	private static long antes;

	static {
		for (int i = 0, e = 0; i < HOJAS.length; i++) {
			e = ESCALAS[e] < i ? e + 1 : e;
			HOJAS[i] = Identifier.fromNamespaceAndPath(CalvosCraft.ID, "textures/gui/hud/piezas_" + ESCALAS[e] + ".png");
		}
		String[] corazones = {"", "poisoned_", "withered_", "absorbing_", "frozen_"};
		for (int i = 0; i < corazones.length; i++) {
			for (String vida : new String[] {"", "hardcore_"}) {
				String c = "heart/" + corazones[i] + vida;
				ICONOS.put(c + "full", 2 + 2 * i);
				ICONOS.put(c + "half", 3 + 2 * i);
				ICONOS.put(c + "full_blinking", CORAZON_BLANCO);
				ICONOS.put(c + "half_blinking", CORAZON_BLANCO + 1);
			}
		}
		for (String vida : new String[] {"", "_hardcore"}) {
			ICONOS.put("heart/container" + vida, 0);
			ICONOS.put("heart/container" + vida + "_blinking", 1);
		}
		ICONOS.put("heart/vehicle_container", 0);
		ICONOS.put("heart/vehicle_full", 12);
		ICONOS.put("heart/vehicle_half", 13);
		ICONOS.put("food_empty", COMIDA_VACIA);
		ICONOS.put("food_full", 17);
		ICONOS.put("food_half", 18);
		ICONOS.put("food_empty_hunger", 19);
		ICONOS.put("food_full_hunger", 20);
		ICONOS.put("food_half_hunger", 21);
		ICONOS.put("armor_empty", 24);
		ICONOS.put("armor_half", 25);
		ICONOS.put("armor_full", 26);
		ICONOS.put("air", 27);
		ICONOS.put("air_bursting", 28);
		ICONOS.put("air_empty", 29);
		for (String f : new String[] {"hotbar", "hotbar_selection", "hotbar_offhand_left", "hotbar_offhand_right", "hotbar_attack_indicator_background", "hotbar_attack_indicator_progress", "experience_bar_background", "experience_bar_progress",
			"jump_bar_background", "jump_bar_cooldown", "jump_bar_progress", "locator_bar_background", "locator_bar_arrow_up", "locator_bar_arrow_down", "locator_bar_dot/default_0", "locator_bar_dot/default_1", "locator_bar_dot/default_2", "locator_bar_dot/default_3",
			"effect_background", "effect_background_ambient"}) {
			ICONOS.put(f, FORMA);
		}
	}

	private Marcador() {
	}

	static void registrar() {
		ResourceLoader.get(PackType.CLIENT_RESOURCES).registerReloadListener(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "marcador"), (ResourceManagerReloadListener) r -> CUAL.clear());
	}

	private static int buscar(Identifier cual) {
		Integer n = cual.getNamespace().equals("minecraft") ? ICONOS.get(cual.getPath().substring(4)) : null;
		return n != null && Contenedores.delJuego("sprites/" + cual.getPath()) ? n : SUYA;
	}

	private static int numero(Identifier cual) {
		return cual.getPath().startsWith("hud/") ? CUAL.computeIfAbsent(cual, Marcador::buscar) : SUYA;
	}

	/** Si esa parte de la pantalla de juego la dibujamos nosotros. */
	private static boolean nuestra(String pieza) {
		return numero(Identifier.withDefaultNamespace("hud/" + pieza)) != SUYA;
	}

	// ---- Los iconos ----

	private static void icono(GuiGraphicsExtractor g, int n, int x, int y, int w, int h, int color) {
		g.blit(RenderPipelines.GUI_TEXTURED, hoja(), x, y, n % COLUMNAS * 9, n / COLUMNAS * 9, w, h, 9, 9, COLUMNAS * 9, FILAS * 9, color);
	}

	private static Identifier hoja() {
		return HOJAS[Math.clamp(Minecraft.getInstance().getWindow().getGuiScale(), 0, 8)];
	}

	/** Una pieza entera de Minecraft. @return si ya está dibujada */
	public static boolean pieza(GuiGraphicsExtractor g, Identifier cual, int x, int y, int w, int h, int color) {
		int n = numero(cual);
		if (n == SUYA) {
			return false;
		}
		if (n >= 0) {
			icono(g, n, x, y, w, h, color);
			return true;
		}
		Pintor p = Pintor.enPuntos(g);
		p.alfa = ARGB.alpha(color) / 255F;
		float a = 2 * x, b = 2 * y;
		switch (cual.getPath().substring(4)) {
			case "hotbar" -> fila(p, a, b, 9);
			case "hotbar_selection" -> {
				float c = 2 * corre(x) + 4, d = b + 4;
				p.caja(c, d, 40, 40, 0, 0x2EFFFFFF);
				p.borde(c, d, 40, 40, 0, 2, VentanaPropia.ORO);
			}
			case "hotbar_offhand_left" -> fila(p, a, b + 2, 1);
			case "hotbar_offhand_right" -> fila(p, a + 2 * w - 44, b + 2, 1);
			case "hotbar_attack_indicator_background" -> panel(p, a + 2, b + 2, 2 * w - 4, 2 * h - 4, FILO);
			case "experience_bar_background", "jump_bar_background", "locator_bar_background" -> barra(p, a, b, 2 * w);
			case "jump_bar_cooldown" -> {
				barra(p, a, b, 2 * w);
				p.caja(a + 2, b + 2, 2 * w - 4, 6, 0, 0xFF55627F);
			}
			// Hacia dónde están los demás jugadores: cuanto más cerca, más grande.
			case "locator_bar_dot/default_0" -> punto(p, a + w, b + h, 6.5F, color);
			case "locator_bar_dot/default_1" -> punto(p, a + w, b + h, 5.5F, color);
			case "locator_bar_dot/default_2" -> punto(p, a + w, b + h, 4.5F, color);
			case "locator_bar_dot/default_3" -> punto(p, a + w, b + h, 3.5F, color);
			case "locator_bar_arrow_up" -> p.flecha(a + w, b + h + 1, 11, 0, VentanaPropia.BLANCO);
			case "locator_bar_arrow_down" -> p.flecha(a + w, b + h - 1, 11, 180, VentanaPropia.BLANCO);
			default -> panel(p, a, b, 2 * w, 2 * h, FILO);
		}
		p.fin();
		return true;
	}

	/** Solo una parte, como lo que se ha llenado de una barra. */
	public static boolean parte(GuiGraphicsExtractor g, Identifier cual, int x, int y, int w, int h, int color) {
		if (numero(cual) != FORMA) {
			return false;
		}
		Pintor p = Pintor.enPuntos(g);
		p.alfa = ARGB.alpha(color) / 255F;
		float a = 2 * x, b = 2 * y;
		switch (cual.getPath().substring(4)) {
			case "experience_bar_progress" -> lleno(p, a, b, w, 0xFFC9F77A, 0xFF6BC93C);
			case "jump_bar_progress" -> lleno(p, a, b, w, 0xFFFFE38A, 0xFFF2A238);
			case "hotbar_attack_indicator_progress" -> p.caja(a + 4, b, 2 * w - 8, Math.max(0, 2 * h - 4), 0, 0xFFDCE7FB, 0xFF8FB2EA, false);
			default -> {
			}
		}
		p.fin();
		return true;
	}

	/** Lo que mide una línea fina: medio punto de la interfaz, en píxeles enteros para que no se emborrone. */
	private static float fina() {
		int e = Math.max(1, Minecraft.getInstance().getWindow().getGuiScale());
		return 2F * Math.max(1, Math.round(e / 2F)) / e;
	}

	private static void panel(Pintor p, float x, float y, float w, float h, int filo) {
		p.caja(x, y, w, h, 0, ARRIBA, ABAJO, false);
		p.borde(x, y, w, h, 0, fina(), filo);
	}

	/** Las casillas de la barra, cuadradas y una junto a otra, como las del inventario. Entre ellas y alrededor queda un punto de azul oscuro. */
	private static void fila(Pintor p, float x, float y, int cuantas) {
		p.caja(x, y, 40 * cuantas + 4, 44, 0, 0xD80A1430);
		float linea = fina();
		int fondo = ARGB.color(168, Tinte.AZUL.casilla), bajo = ARGB.color(168, ARGB.scaleRGB(Tinte.AZUL.casilla, .86F)), filo = ARGB.color(104, Tinte.AZUL.contorno);
		for (int i = 0; i < cuantas; i++) {
			float a = x + 3 + 40 * i;
			p.caja(a, y + 3, 38, 38, 0, fondo, bajo, false);
			p.borde(a, y + 3, 38, 38, 0, linea, filo);
		}
	}

	private static void barra(Pintor p, float x, float y, float w) {
		p.caja(x, y, w, 10, 0, TINTA);
		p.caja(x + 2, y + 2, w - 4, 6, 0, 0xFF1D2F5C);
	}

	private static void punto(Pintor p, float cx, float cy, float radio, int color) {
		int c = ARGB.opaque(color);
		p.caja(cx - radio - 1.5F, cy - radio - 1.5F, 2 * radio + 3, 2 * radio + 3, radio + 1.5F, TINTA);
		p.caja(cx - radio, cy - radio, 2 * radio, 2 * radio, radio, ARGB.srgbLerp(.35F, c, 0xFFFFFFFF), c, false);
	}

	private static void lleno(Pintor p, float x, float y, int w, int claro, int vivo) {
		float ancho = Math.min(360, 2 * w - 4);
		if (ancho > 0) {
			p.caja(x + 2, y + 2, ancho, 6, 0, claro, vivo, false);
		}
	}

	/** El recuadro se desliza hasta la casilla elegida en lugar de saltar. @return dónde va ahora, en puntos de la interfaz */
	private static float corre(int meta) {
		long ahora = System.nanoTime();
		float pasan = (ahora - antes) / 1e6F;
		antes = ahora;
		elegida = pasan > 250 || Math.abs(meta - elegida) < .1F ? meta : meta + (elegida - meta) * (float) Math.exp(-pasan / DESLIZA);
		return elegida;
	}

	// ---- AppleSkin: cuánto alimenta cada cosa ----

	/** Sus dibujos van en una lámina de 256 puntos: la saturación y, en los carteles de la comida, la que da. El cansancio, una sombra detrás de la comida que no se entendía, no se dibuja. */
	public static boolean alimento(GuiGraphicsExtractor g, Identifier cual, int x0, int x1, int y0, int y1, float u0, float v0, int color) {
		if (!cual.getNamespace().equals(ALIMENTOS) || !cual.getPath().equals("textures/icons.png") || !nuestra("food_full")) {
			return false;
		}
		int u = Math.round(u0 * 256), v = Math.round(v0 * 256), w = x1 - x0, h = y1 - y0;
		if (v == 0 || v == 9) {
			saciado(g, x0, y0, w, h, Math.min(4, u / 9 + 1), v == 9 ? ARGB.multiply(color, MAL) : color);
		} else if (v == 27 || v == 34) {
			icono(g, COMIDA_VACIA, x0, y0, w, h, ARGB.color(ARGB.alpha(color) * 3 / 4, 0xFFFFFF));
			if (u < 28) {
				saciado(g, x0, y0, w, h, u / 7 + 1, v == 34 ? ARGB.multiply(color, MAL) : color);
			}
		}
		return true;
	}

	/** El borde dorado de la comida, más o menos completo. @param cuartos de 1 a 4 */
	private static void saciado(GuiGraphicsExtractor g, int x, int y, int w, int h, int cuartos, int color) {
		float desde = 9 * (4 - cuartos) / 4F, ancho = 9 - desde;
		int e = Math.max(1, Minecraft.getInstance().getWindow().getGuiScale());
		g.pose().pushMatrix();
		g.pose().translate(x + desde * w / 9, y);
		g.pose().scale(1F / e);
		g.blit(RenderPipelines.GUI_TEXTURED, hoja(), 0, 0, SATURACION % COLUMNAS * 9 + desde, SATURACION / COLUMNAS * 9, Math.round(ancho * w / 9 * e), h * e, Math.round(ancho), 9, COLUMNAS * 9, FILAS * 9, color);
		g.pose().popMatrix();
	}

	// ---- Los textos ----

	/** Los números y las letras sueltas: con la letra de Minecraft y un contorno oscuro, como el nivel de experiencia. @param punto cuántos píxeles de la pantalla ocupa cada uno de los suyos; (cx, cy), el centro, en píxeles */
	private static void suelto(GuiGraphicsExtractor g, String t, float cx, float cy, int punto, int color) {
		Font f = Minecraft.getInstance().font;
		float e = Math.max(1, Minecraft.getInstance().getWindow().getGuiScale());
		g.pose().pushMatrix();
		g.pose().identity();
		g.pose().scale(1 / e);
		g.pose().translate(Math.round(cx - (f.width(t) - 1) * punto / 2F), Math.round(cy - 3.5F * punto));
		g.pose().scale(punto);
		perfilado(g, t, 0, 0, color);
		g.pose().popMatrix();
	}

	/** El contorno va por los ocho lados: el de Minecraft deja huecos en las esquinas y, sobre un suelo claro, un 27 parece un 37. */
	private static void perfilado(GuiGraphicsExtractor g, String t, int x, int y, int color) {
		Font f = Minecraft.getInstance().font;
		for (int i = 0; i < 9; i++) {
			if (i != 4) {
				g.text(f, t, x + i % 3 - 1, y + i / 3 - 1, 0xFF0A1430, false);
			}
		}
		g.text(f, t, x, y, color, false);
	}

	/** El nivel de experiencia, con el color, la letra y el sitio de Minecraft. @return si ya está escrito */
	public static boolean nivel(GuiGraphicsExtractor g, int cual) {
		if (!nuestra("experience_bar_background")) {
			return false;
		}
		String t = String.valueOf(cual);
		perfilado(g, t, (g.guiWidth() - Minecraft.getInstance().font.width(t)) / 2, g.guiHeight() - 35, 0xFF80FF20);
		return true;
	}

	/** El nombre del objeto que se acaba de coger y los mensajes que salen encima de la barra: sin fondo, con un contorno oscuro para que se lean encima de cualquier cosa. @param centro y arriba, donde empieza la línea, en puntos */
	public static boolean letrero(GuiGraphicsExtractor g, Component texto, float centro, int arriba, int color) {
		if (!Piel.sirve()) {
			return false;
		}
		Font f = Piel.gruesa();
		FormattedCharSequence t = Piel.vestir(texto.getVisualOrderText()), sombra = salida -> t.accept((i, s, letra) -> salida.accept(i, s.withColor(TINTA & 0xFFFFFF), letra));
		g.pose().pushMatrix();
		g.pose().translate(centro - f.width(texto) / 2F, arriba);
		for (int i = 0; i < 9; i++) {
			double giro = Math.PI / 4 * i;
			g.pose().pushMatrix();
			g.pose().translate(i == 8 ? 0 : .7F * (float) Math.cos(giro), i == 8 ? 1.3F : .7F * (float) Math.sin(giro));
			g.text(f, sombra, 0, 0, ARGB.color(ARGB.alpha(color), TINTA), false);
			g.pose().popMatrix();
		}
		g.text(f, t, 0, 0, color, false);
		g.pose().popMatrix();
		return true;
	}

	/** Si las letras de la brújula del minimapa son las nuestras. */
	public static boolean conBrujula() {
		return Piel.sirve();
	}

	/** Norte, este, sur y oeste, en el borde del minimapa y con el norte en dorado. @param medio la mitad de lo que mide el mapa, sin el marco, en puntos @param giro hacia dónde mira el mapa, en radianes, como lo cuenta Xaero */
	public static void brujula(GuiGraphicsExtractor g, float cx, float cy, float medio, double giro, boolean redondo, String[] letras) {
		int e = Math.max(1, Minecraft.getInstance().getWindow().getGuiScale()), punto = Math.max(1, Math.round(.75F * Pintor.tamano(Minecraft.getInstance().getWindow())));
		float r = medio * e - 6 * punto;
		for (int i = 0; i < 4; i++) {
			double a = giro + Math.PI / 2 * i, x = -Math.cos(a), y = -Math.sin(a), k = redondo ? 1 : Math.max(Math.abs(x), Math.abs(y));
			suelto(g, letras[i], cx * e + (float) (x / k) * r, cy * e + (float) (y / k) * r, punto, i == 0 ? 0xFFFFCF4A : 0xFFE4ECFF);
		}
	}

	// ---- Los efectos ----

	/** El cuadro de un efecto, con lo que le queda: azul si ayuda y rojo si perjudica. */
	public static boolean efecto(GuiGraphicsExtractor g, MobEffectInstance e, int x, int y) {
		if (!Piel.sirve() || !nuestra("effect_background")) {
			return false;
		}
		boolean ayuda = e.getEffect().value().isBeneficial();
		Pintor p = Pintor.enPuntos(g);
		panel(p, 2 * x, 2 * y, 48, 48, ayuda ? BIEN : MAL);
		p.fin();
		return true;
	}

	/** Cuánto sube su dibujo para dejarle sitio al tiempo. */
	public static int sube(MobEffectInstance e) {
		return conTiempo(e) && Piel.sirve() && nuestra("effect_background") ? 2 : 0;
	}

	/** El de un faro se renueva solo: no se acaba. */
	private static boolean conTiempo(MobEffectInstance e) {
		return !e.isInfiniteDuration() && !e.isAmbient();
	}

	/** Encima del dibujo. */
	public static void tiempo(GuiGraphicsExtractor g, MobEffectInstance e, int x, int y) {
		if (sube(e) > 0) {
			int s = (e.getDuration() + 19) / 20, escala = Minecraft.getInstance().getWindow().getGuiScale();
			suelto(g, s >= 3600 ? s / 3600 + " h" : s >= 60 ? s / 60 + ":" + (s % 60 < 10 ? "0" : "") + s % 60 : s + " s", (x + 12) * escala, (y + 19) * escala, Math.max(1, escala - 1), s <= 10 ? 0xFFFFD27A : 0xFFFFFFFF);
		}
	}
}
