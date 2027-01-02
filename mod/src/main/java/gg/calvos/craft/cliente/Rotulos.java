package gg.calvos.craft.cliente;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.Precio;
import gg.calvos.craft.juego.Texto;
import gg.calvos.craft.red.RotuloPayload;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.BossEvent;

/**
 * Lo que Minecraft escribe en grande, con nuestro diseño y semitransparente, para no tapar la partida (elegido por el dueño).
 * El rótulo de los juegos, como el de un telediario, en la parte baja: el logo del juego, su nombre, el aviso y nuestro logo. Sube si el chat le estorba.
 * Las barras de arriba (oleadas, misiones, jefes): las pone mixin/BossHealthOverlayMixin en el sitio de las de Minecraft.
 */
public final class Rotulos {
	private static final int FONDO = 0xC4131D38, FONDO2 = 0xA00F172D, PESTANA = 0xE02B5C9E, PESTANA2 = 0xE01C3F75, CLARO = 0xFFC9DBF5, BLANCO = 0xFFFFFFFF, CIELO = 0xFF7FB0E6;
	/** El rótulo: la pestaña con el nombre y la franja. */
	private static final int PESTANA_ALTO = 21, FRANJA = 58, MINIMO = 400, TEXTO = 92, LOGO = 83, LOGO_ALTO = 18, FIGURA = 74;
	/** Lo que hay debajo, en puntos de la interfaz: los objetos, la vida, la armadura y la línea de avisos. */
	private static final int SUELO = 80;
	private static final int ENTRA = 180;
	/** Las barras de arriba. */
	private static final int BARRA = 34, SIN_BARRA = 23, BARRA_ANCHO = 230;
	/** Lo que baja una con su propio dibujo, como el aviso de reinicio, desde donde empieza su nombre, en puntos de la interfaz. */
	private static final int AJENA = 18;
	private static final FontDescription RUMBO = new FontDescription.Resource(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "rumbo"));

	private record Tramo(String texto, int color, Component propio) {
	}

	private static RotuloPayload rotulo;
	private static long llega, desde;
	private static float altura = Float.NaN, anchura;
	/** Hasta dónde llegan las barras hacia abajo y hacia los lados, en unidades de Pintor, y cuándo se han dibujado. */
	private static float fondoBarras, medioBarras;
	private static long vistas;

	private Rotulos() {
	}

	static void registrar() {
		PayloadTypeRegistry.clientboundPlay().register(RotuloPayload.TYPE, RotuloPayload.STREAM_CODEC);
		ClientPlayNetworking.registerGlobalReceiver(RotuloPayload.TYPE, (que, contexto) -> {
			long ahora = Util.getMillis();
			// Si ya hay uno a la vista, solo cambia el texto: en la cuenta atrás no entra y sale cada segundo.
			if (rotulo == null || ahora >= fin()) {
				llega = ahora;
				altura = Float.NaN;
				anchura = 0;
			}
			rotulo = que;
			desde = ahora;
		});
		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "rotulo"), Rotulos::dibujar);
	}

	static void vaciar() {
		rotulo = null;
	}

	private static long fin() {
		return desde + 50L * (rotulo.entra() + rotulo.dura() + rotulo.sale());
	}

	private static List<Tramo> tramos(Component texto) {
		List<Tramo> l = new ArrayList<>();
		Precio.recorrer(texto, (estilo, s) -> l.add(new Tramo(s, estilo.getColor() == null ? BLANCO : viva(estilo.getColor().getValue()), estilo.getFont().equals(RUMBO) ? Component.literal(s).withStyle(estilo) : null)));
		return l;
	}

	/** Los colores de Minecraft, en los de la interfaz. */
	private static int viva(int color) {
		return switch (color) {
			case 0xFFFF55 -> 0xFFFFE08A;
			case 0xFFAA00 -> 0xFFFFC94A;
			case 0x55FF55 -> 0xFF7CEBA0;
			case 0xFF5555 -> 0xFFF77575;
			case 0x55FFFF -> 0xFF8FD3FF;
			case 0xAAAAAA, 0x555555 -> 0xFFA5B4D4;
			default -> 0xFF000000 | color;
		};
	}

	private static float mide(Pintor p, String letra, List<Tramo> l) {
		float w = 0;
		for (Tramo t : l) {
			w += t.propio != null ? p.mide(t.propio) : p.mide(letra, t.texto);
		}
		return w;
	}

	private static void escribir(Pintor p, String letra, List<Tramo> l, float x, float base, float cabe) {
		float fin = x + cabe;
		for (Tramo t : l) {
			if (t.propio != null) {
				x += p.texto(t.propio, x, base);
				continue;
			}
			if (fin - x < 8) {
				return;
			}
			x += p.texto(letra, p.recortar(letra, t.texto, fin - x + 1), x, base, t.color);
		}
	}

	// ---- El rótulo ----

	private static void dibujar(GuiGraphicsExtractor g, DeltaTracker reloj) {
		long ahora = Util.getMillis();
		if (rotulo == null || Minecraft.getInstance().player == null) {
			return;
		}
		if (ahora >= fin()) {
			rotulo = null;
			return;
		}
		Pintor p = new Pintor(g);
		List<Tramo> titulo = tramos(Texto.de(rotulo.titulo())), debajo = tramos(Texto.de(rotulo.debajo()));
		if (titulo.isEmpty()) {
			titulo = debajo;
			debajo = List.of();
		}
		float maximo = Math.min(p.ancho - 20, 560), sobra = TEXTO + 34 + LOGO + 16;
		String letra = mide(p, "gruesa_26", titulo) + sobra <= maximo ? "gruesa_26" : "gruesa_18";
		float w = Math.clamp(Math.max(mide(p, letra, titulo), mide(p, "fina_14", debajo)) + sobra, Math.min(Math.max(MINIMO, anchura), maximo), maximo), h = PESTANA_ALTO + FRANJA;
		anchura = w; // Mientras siga a la vista no encoge: en la cuenta atrás daría saltos.
		float x = (p.ancho - w) / 2, fondo = p.alto - SUELO / p.unidad();
		// El chat está en la misma parte de la pantalla: el rótulo se pone encima y, si el chat es muy alto, al lado.
		float chat = ChatPropio.cima() / p.unidad(), borde = ChatPropio.derecha() / p.unidad();
		if (borde > x && chat - 5 < fondo) {
			if (chat - 5 >= p.alto * 0.62F) {
				fondo = chat - 5;
			} else {
				x = Math.max(x, Math.min(borde + 6, p.ancho - w - 8));
			}
		}
		altura = Float.isNaN(altura) || Math.abs(altura - fondo) < 0.5F ? fondo : altura + (fondo - altura) * Math.min(1, reloj.getRealtimeDeltaTicks() * 0.45F);
		float entra = suave((ahora - llega) / (float) ENTRA), sale = Math.clamp((fin() - ahora) / Math.max(150F, rotulo.sale() * 50F), 0, 1);
		float y = altura - h + 14 * (1 - entra);
		p.alfa = entra * sale;
		int color = titulo.isEmpty() || titulo.getFirst().color == BLANCO ? CIELO : titulo.getFirst().color;

		float franja = y + PESTANA_ALTO, logo = x + w - 16 - LOGO;
		int wn = p.mide("gruesa_13", rotulo.nombre()) + 28;
		p.caja(x - 1, franja + 3, w + 2, FRANJA, 13, 0x38000000);
		// Las esquinas de abajo se cortan: se verían a través de la franja.
		p.recortar(x, y - 2, w, PESTANA_ALTO + 2);
		p.caja(x + TEXTO - 14, y, wn, PESTANA_ALTO + 8, 8, PESTANA, PESTANA2, true);
		p.sinRecortar();
		p.caja(x, franja, w, FRANJA, 12, FONDO, FONDO2, true);
		p.borde(x, franja, w, FRANJA, 12, 1, 0x407FB0E6);
		p.texto("gruesa_13", rotulo.nombre(), x + TEXTO, y + 15, CLARO);
		// La línea de color nace bajo el texto y se deshace hacia nuestro logo.
		p.caja(x + TEXTO, franja + FRANJA - 4, w - TEXTO - 16, 2, 1, color, color & 0xFFFFFF, true);
		p.figura(rotulo.figura(), x + 9, y + 1, FIGURA);
		p.caja(logo - 14, franja + 14, 1, FRANJA - 28, 0, 0x507FB0E6);
		p.imagen("logo", logo, franja + (FRANJA - LOGO_ALTO) / 2F, LOGO, LOGO_ALTO, 0xF0FFFFFF);
		float cabe = w - sobra + 6;
		boolean grande = letra.equals("gruesa_26");
		if (debajo.isEmpty()) {
			escribir(p, letra, titulo, x + TEXTO, franja + FRANJA / 2F + (grande ? 8 : 5), cabe);
		} else {
			escribir(p, letra, titulo, x + TEXTO, franja + (grande ? 28 : 25), cabe);
			escribir(p, "fina_14", debajo, x + TEXTO, franja + 47, cabe);
		}
		p.alfa = 1;
		p.fin();
	}

	private static float suave(float k) {
		k = Math.clamp(k, 0, 1);
		return 1 - (1 - k) * (1 - k);
	}

	// ---- Las barras ----

	/** Si se dibuja aquí. No, si trae su propio dibujo, como el aviso de reinicio (juego/Reinicio). */
	public static boolean propia(BossEvent b) {
		return b.getName().visit((estilo, s) -> s.isEmpty() || estilo.getFont().equals(FontDescription.DEFAULT) || estilo.getFont().equals(RUMBO) ? Optional.empty() : Optional.of(true), Style.EMPTY).isEmpty();
	}

	private static boolean soloTexto(BossEvent b) {
		return b.getColor() == BossEvent.BossBarColor.BLUE; // Construir.java
	}

	/** Lo que ocupa hacia abajo, con su separación, en puntos de la interfaz. */
	public static int paso(GuiGraphicsExtractor g, BossEvent b) {
		Pintor p = new Pintor(g);
		p.fin();
		return (int) Math.ceil(((soloTexto(b) ? SIN_BARRA : BARRA) + 4) * p.unidad());
	}

	/** @param arriba donde empieza, en puntos de la interfaz */
	public static void barra(GuiGraphicsExtractor g, BossEvent b, int arriba) {
		Pintor p = new Pintor(g);
		List<Tramo> texto = tramos(b.getName());
		boolean solo = soloTexto(b);
		float mide = mide(p, "gruesa_13", texto), w = Math.min(Math.max(mide + 28, solo ? 0 : BARRA_ANCHO), p.ancho - 20), h = solo ? SIN_BARRA : BARRA, x = (p.ancho - w) / 2, y = arriba / p.unidad();
		p.caja(x, y, w, h, 10, FONDO, FONDO2, false);
		escribir(p, "gruesa_13", texto, x + Math.max(14, (w - mide) / 2), y + 16, w - 26);
		if (!solo) {
			float largo = w - 24, lleno = largo * Math.clamp(b.getProgress(), 0, 1);
			p.caja(x + 12, y + 23, largo, 5, 2.5F, 0xB00A1022);
			if (lleno > 1) {
				int[] c = colores(b.getColor());
				p.caja(x + 12, y + 23, Math.max(5, lleno), 5, 2.5F, c[0], c[1], true);
			}
			int partes = switch (b.getOverlay()) {
				case PROGRESS -> 1;
				case NOTCHED_6 -> 6;
				case NOTCHED_10 -> 10;
				case NOTCHED_12 -> 12;
				case NOTCHED_20 -> 20;
			};
			for (int i = 1; i < partes; i++) {
				p.caja(x + 12 + largo * i / partes - 0.5F, y + 23, 1, 5, 0, 0xC00A1022);
			}
		}
		p.fin();
		anotar(w / 2, y + h, arriba);
	}

	/** Una que trae su propio dibujo: no se pinta aquí, pero las tarjetas tampoco deben taparla. @param ancho y arriba, en puntos de la interfaz */
	public static void ajena(GuiGraphicsExtractor g, int ancho, int arriba) {
		Pintor p = new Pintor(g);
		p.fin();
		anotar(ancho / p.unidad() / 2, (arriba + AJENA) / p.unidad(), arriba);
	}

	/** @param medio la mitad de lo que mide de ancho */
	private static void anotar(float medio, float fondo, int arriba) {
		medioBarras = arriba <= 3 ? medio : Math.max(medioBarras, medio);
		fondoBarras = fondo;
		vistas = Util.getMillis();
	}

	private static int[] colores(BossEvent.BossBarColor c) {
		return switch (c) {
			case PINK -> new int[]{0xFFFFA9D6, 0xFFE2609F};
			case BLUE, WHITE -> new int[]{0xFF9CC7F2, 0xFF3F74BD};
			case RED -> new int[]{0xFFFF9A8A, 0xFFE04848};
			case GREEN -> new int[]{0xFF7CEBA0, 0xFF3FBF6B};
			case YELLOW -> new int[]{0xFFFFE08A, 0xFFFFB92E};
			case PURPLE -> new int[]{0xFFCDA6FF, 0xFF8F57E0};
		};
	}

	/** Hasta dónde bajan las barras, si llegan a menos de esa distancia del centro; si no, 0. */
	static float debajoDeBarras(float distancia) {
		return Util.getMillis() - vistas < 150 && distancia < medioBarras + 6 ? fondoBarras : 0;
	}
}
