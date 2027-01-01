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
import net.minecraft.world.effect.MobEffectInstance;
import org.joml.Vector2f;

/**
 * La pantalla de juego: la barra de objetos, la experiencia, los corazones, la comida, la armadura, el aire y los efectos, con las formas de nuestras ventanas.
 * No mueve nada de sitio y respeta el paquete de recursos de cada uno: las piezas que traiga se quedan como están.
 */
public final class Marcador {
	/** Las láminas de herramientas/generar_marcador.py: cuántos dibujos por fila, cuántas filas y las escalas de la interfaz para las que hay una. */
	private static final int COLUMNAS = 8, FILAS = 4;
	private static final int[] ESCALAS = {2, 3, 4, 5, 6, 8};
	private static final Identifier[] HOJAS = new Identifier[9];
	/** Con las medidas del de Xaero, pero con las esquinas redondeadas. */
	public static final Identifier MARCO_DEL_MAPA = Identifier.fromNamespaceAndPath(CalvosCraft.ID, "textures/gui/hud/marco_mapa.png");
	/** Lo que no es un icono: o lo dibuja esta clase con formas, o se queda el de Minecraft. */
	private static final int FORMA = -1, SUYA = -2;
	private static final Map<String, Integer> ICONOS = new HashMap<>();
	private static final Map<Identifier, Integer> CUAL = new HashMap<>();
	private static final int CORAZON_BLANCO = 14, COMIDA_VACIA = 16, SATURACION = 22;
	private static final String ALIMENTOS = "appleskin";
	private static final int ARRIBA = 0xDB20386F, ABAJO = 0xE6101C3B, FILO = 0xFF49679F, TINTA = 0xF00A1430;
	private static final int BIEN = 0xFF6FA0EA, MAL = 0xFFF0796C;
	/** Lo que tarda en llegar el marco dorado a la casilla elegida, en milisegundos. */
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
			case "hotbar" -> {
				panel(p, a + 1, b + 1, 2 * w - 2, 2 * h - 2, 10, FILO, 1.5F);
				for (int i = 0; i < 9; i++) {
					casilla(p, a + 4 + 40 * i, b + 4);
				}
			}
			case "hotbar_selection" -> {
				float c = 2 * corre(x) + 4, d = b + 4;
				p.caja(c - 2, d - 1, 44, 43, 10, 0x38FFCC4D);
				p.caja(c + 2, d + 2, 36, 36, 6, 0x24FFFFFF);
				p.borde(c, d, 40, 40, 8, 3, VentanaPropia.ORO);
			}
			case "hotbar_offhand_left" -> mano(p, a + 2, b + 3);
			case "hotbar_offhand_right" -> mano(p, a + 2 * w - 42, b + 3);
			case "hotbar_attack_indicator_background" -> {
				p.caja(a + 2, b + 2, 2 * w - 4, 2 * h - 4, 8, ABAJO);
				p.borde(a + 2, b + 2, 2 * w - 4, 2 * h - 4, 8, 1.5F, FILO);
			}
			case "experience_bar_background", "jump_bar_background", "locator_bar_background" -> barra(p, a, b, 2 * w);
			case "jump_bar_cooldown" -> {
				barra(p, a, b, 2 * w);
				p.caja(a + 2, b + 3, 2 * w - 4, 5, 2.5F, 0xFF55627F);
			}
			// Hacia dónde están los demás jugadores: cuanto más cerca, más grande.
			case "locator_bar_dot/default_0" -> punto(p, a + w, b + h, 6.5F, color);
			case "locator_bar_dot/default_1" -> punto(p, a + w, b + h, 5.5F, color);
			case "locator_bar_dot/default_2" -> punto(p, a + w, b + h, 4.5F, color);
			case "locator_bar_dot/default_3" -> punto(p, a + w, b + h, 3.5F, color);
			case "locator_bar_arrow_up" -> p.flecha(a + w, b + h + 1, 11, 0, VentanaPropia.BLANCO);
			case "locator_bar_arrow_down" -> p.flecha(a + w, b + h - 1, 11, 180, VentanaPropia.BLANCO);
			default -> panel(p, a, b, 2 * w, 2 * h, 9, FILO, 1.5F);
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
			case "hotbar_attack_indicator_progress" -> p.caja(a + 5, b, 2 * w - 10, Math.max(0, 2 * h - 5), 5, 0xFFDCE7FB, 0xFF8FB2EA, false);
			default -> {
			}
		}
		p.fin();
		return true;
	}

	private static void panel(Pintor p, float x, float y, float w, float h, float radio, int filo, float grosor) {
		p.caja(x - 1, y + 1, w + 2, h + 1, radio + 1, 0x48000000);
		p.caja(x, y, w, h, radio, ARRIBA, ABAJO, false);
		p.caja(x + radio, y + 1, w - 2 * radio, 1, 0, 0x26FFFFFF);
		p.borde(x, y, w, h, radio, grosor, filo);
	}

	/** Como las del inventario, pero se ve el juego detrás. */
	private static void casilla(Pintor p, float x, float y) {
		float antes = p.alfa;
		p.alfa *= .62F;
		Recipiente.casilla(p, x, y, Tinte.AZUL.casilla, ARGB.color(Recipiente.FILO, Tinte.AZUL.contorno));
		p.alfa = antes;
	}

	private static void mano(Pintor p, float x, float y) {
		panel(p, x, y, 42, 42, 10, FILO, 1.5F);
		casilla(p, x + 3, y + 3);
	}

	private static void barra(Pintor p, float x, float y, float w) {
		p.caja(x, y + 1, w, 9, 4.5F, TINTA);
		p.borde(x, y + 1, w, 9, 4.5F, 1, 0xB04A679F);
	}

	private static void punto(Pintor p, float cx, float cy, float radio, int color) {
		int c = ARGB.opaque(color);
		p.caja(cx - radio - 1.5F, cy - radio - 1.5F, 2 * radio + 3, 2 * radio + 3, radio + 1.5F, TINTA);
		p.caja(cx - radio, cy - radio, 2 * radio, 2 * radio, radio, ARGB.srgbLerp(.35F, c, 0xFFFFFFFF), c, false);
	}

	private static void lleno(Pintor p, float x, float y, int w, int claro, int vivo) {
		float ancho = Math.min(360, 2 * w - 4);
		if (ancho > 0) {
			p.caja(x + 2, y + 3, Math.max(5, ancho), 5, 2.5F, claro, vivo, false);
		}
	}

	/** El marco se desliza hasta la casilla elegida en lugar de saltar. @return dónde va ahora, en puntos de la interfaz */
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

	/** Con un contorno oscuro, para que se lea encima de cualquier cosa. */
	static void contorno(Pintor p, String letra, String t, float cx, float base, float grosor, int color) {
		float x = cx - p.mide(letra, t) / 2F;
		for (int i = 0; i < 8; i++) {
			double giro = Math.PI / 4 * i;
			p.texto(letra, t, x + grosor * (float) Math.cos(giro), base + grosor * (float) Math.sin(giro), 0xFF0A1430);
		}
		p.texto(letra, t, x, base, color);
	}

	/** El nivel de experiencia, sobre su barra. @return si ya está escrito */
	public static boolean nivel(GuiGraphicsExtractor g, int cual) {
		if (!Piel.sirve() || !nuestra("experience_bar_background")) {
			return false;
		}
		Pintor p = Pintor.enPuntos(g);
		contorno(p, "gruesa_18", String.valueOf(cual), g.guiWidth(), 2 * g.guiHeight() - 55, 2, 0xFFC4F56E);
		p.fin();
		return true;
	}

	/** El nombre del objeto que se acaba de coger y los mensajes que salen encima de la barra. @param centro y arriba, donde empieza la línea, en puntos */
	public static boolean letrero(GuiGraphicsExtractor g, Component texto, float centro, int arriba, int color) {
		if (!Piel.sirve()) {
			return false;
		}
		Font f = Piel.gruesa();
		int w = f.width(texto);
		if (w == 0) {
			return true;
		}
		Pintor p = Pintor.enPuntos(g);
		p.alfa = ARGB.alpha(color) / 255F;
		p.caja(2 * centro - w - 13, 2 * arriba - 5, 2 * w + 26, 25, 12.5F, 0x30000000);
		p.caja(2 * centro - w - 12, 2 * arriba - 5, 2 * w + 24, 23, 11.5F, 0xB81B3160, 0xC4101C3B, false);
		p.fin();
		g.pose().pushMatrix();
		g.pose().translate(centro - w / 2F, arriba);
		g.text(f, Piel.vestir(texto.getVisualOrderText()), 0, 0, color, false);
		g.pose().popMatrix();
		return true;
	}

	/** Un dato de los que van debajo del minimapa, que tiene su propia escala. @param x y arriba, donde lo pondría Xaero, en sus puntos */
	public static boolean dato(GuiGraphicsExtractor g, Font suya, Component texto, int x, int y, int color) {
		String t = texto.getString();
		if (!Pintor.tiene(t)) {
			return false;
		}
		Vector2f centro = g.pose().transformPosition(x + suya.width(texto) / 2F, y + 4, new Vector2f());
		g.pose().pushMatrix();
		g.pose().identity();
		Pintor p = new Pintor(g);
		contorno(p, "gruesa_10", t, centro.x / p.unidad(), centro.y / p.unidad() + 4, 1.25F, ARGB.opaque(color));
		p.fin();
		g.pose().popMatrix();
		return true;
	}

	/** Si las letras de la brújula del minimapa son las nuestras. */
	public static boolean conBrujula() {
		return Piel.sirve();
	}

	/** Norte, este, sur y oeste, en el borde del minimapa y con el norte en dorado. @param medio la mitad de lo que mide el mapa, sin el marco, en puntos @param giro hacia dónde mira el mapa, en radianes, como lo cuenta Xaero */
	public static void brujula(GuiGraphicsExtractor g, float cx, float cy, float medio, double giro, boolean redondo, String[] letras) {
		g.pose().pushMatrix();
		g.pose().identity();
		Pintor p = new Pintor(g);
		float u = p.unidad(), r = medio / u - 8;
		for (int i = 0; i < 4; i++) {
			double a = giro + Math.PI / 2 * i, x = -Math.cos(a), y = -Math.sin(a), k = redondo ? 1 : Math.max(Math.abs(x), Math.abs(y));
			contorno(p, "gruesa_10", letras[i], cx / u + (float) (x / k) * r, cy / u + (float) (y / k) * r + 3.5F, 1.25F, i == 0 ? 0xFFFFCF4A : 0xFFE4ECFF);
		}
		p.fin();
		g.pose().popMatrix();
	}

	// ---- Los efectos ----

	/** El cuadro de un efecto, con lo que le queda: azul si ayuda y rojo si perjudica. */
	public static boolean efecto(GuiGraphicsExtractor g, MobEffectInstance e, int x, int y) {
		if (!Piel.sirve() || !nuestra("effect_background")) {
			return false;
		}
		boolean ayuda = e.getEffect().value().isBeneficial();
		Pintor p = Pintor.enPuntos(g);
		panel(p, 2 * x, 2 * y, 48, 48, 10, ayuda ? BIEN : MAL, e.isAmbient() ? 1 : 2);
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
			int s = (e.getDuration() + 19) / 20;
			Pintor p = Pintor.enPuntos(g);
			contorno(p, "gruesa_10", s >= 3600 ? s / 3600 + " h" : s >= 60 ? s / 60 + ":" + (s % 60 < 10 ? "0" : "") + s % 60 : s + " s", 2 * x + 24, 2 * y + 43, 1.5F, s <= 10 ? 0xFFFFD27A : 0xFFFFFFFF);
			p.fin();
		}
	}
}
