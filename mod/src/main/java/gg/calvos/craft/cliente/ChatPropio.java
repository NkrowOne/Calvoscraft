package gg.calvos.craft.cliente;

import com.google.common.collect.MapMaker;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.juego.Fallos;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ActiveTextCollector;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.TextAlignment;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import org.joml.Matrix3x2f;
import org.jspecify.annotations.Nullable;

/**
 * Los mensajes del chat del modpack: la cara o el icono en una columna y el texto en otra, aire entre un mensaje y el siguiente
 * y un solo fondo que se desvanece hacia la derecha. Quien escribe varias veces seguidas no repite ni la cara ni el nombre.
 * Las partes de cada mensaje se reconocen por las claves que pone juego/Chat.java; sin ellas, en otro servidor, salen como avisos.
 */
public final class ChatPropio {
	private static final Identifier FONDO = dibujo("fondo"), ARRIBA = dibujo("arriba"), ESQUINA = dibujo("esquina");
	private static final Style LETRA = Style.EMPTY.withFont(CajaDelChat.LETRA);
	/** En píxeles del juego. COLUMNA, la misma que en generar_chat.py. */
	private static final int COLUMNA = 12, IZQUIERDA = 8, FILA = 10, VACIA = 5, FUNDIDO = 64, SUBE = 16;
	/** Lo que tarda un mensaje en irse de la pantalla y cuántas filas puede llevar un grupo antes de repetir el nombre. */
	private static final int DURA = 200, JUNTAS = 6;
	/** Lo que se sabe de cada mensaje. Cuando el juego lo olvida, desaparece de aquí. */
	private static final Map<GuiMessage, Ficha> FICHAS = new MapMaker().weakKeys().makeMap();

	/**
	 * @param autor vacío en los avisos
	 * @param baja lo que hay que bajar el dibujo: el juego pinta la cara de los jugadores un píxel más arriba que los iconos
	 * @param banda el color que lo destaca, o 0
	 * @param hueco lo que se separa del mensaje anterior
	 * @param desde cuándo llegó el primero del grupo, que es el que lleva el nombre
	 * @param filas las que lleva ya el grupo con este mensaje
	 */
	private record Ficha(String autor, FormattedCharSequence dibujo, int baja, int banda, int hueco, int desde, int filas) {
		boolean seguido() {
			return this.hueco < 3 && !this.autor.isEmpty();
		}
	}

	/** Un mensaje ya colocado. @param filas de arriba abajo */
	private record Puesto(Ficha ficha, List<FormattedCharSequence> filas, int y, int alto, float visible, boolean entero) {
	}

	/** Lo que se va separando de un mensaje al leerlo. */
	private static final class Partes {
		private String autor = "";
		private Component dibujo;
		private int banda, baja;
		private boolean empezado;
	}

	private ChatPropio() {
	}

	private static Identifier dibujo(String cual) {
		return Identifier.fromNamespaceAndPath(CalvosCraft.ID, "chat/" + cual);
	}

	/** Las filas que caben con seguridad, para que al subir se llegue siempre al primer mensaje. */
	public static int porPagina(int alto) {
		return Math.max(1, alto / (FILA + 3));
	}

	/** El aviso de JEI de que el servidor no le envía recetas: no sirve al jugador, y quien instaló el modpack hace tiempo aún lo tiene activado. */
	public static boolean sobra(Component c) {
		return c.getContents() instanceof TranslatableContents t && t.getKey().startsWith("jei.message.server.recipe.sync") && CajaDelChat.enCalvosCraft()
			|| c.getSiblings().stream().anyMatch(ChatPropio::sobra);
	}

	/** Los errores que escriben los mods en este ordenador, con el aspecto de los demás. Lo que dice el chat de voz, sin su nombre delante. */
	public static Component propio(Component c) {
		if (!CajaDelChat.enCalvosCraft()) {
			return c;
		}
		List<Component> partes = c.getSiblings();
		boolean voz = partes.size() == 3 && partes.getLast().getContents() instanceof TranslatableContents t && t.getKey().startsWith("message.voicechat.");
		return Fallos.vestir(voz ? Component.empty().withStyle(c.getStyle()).append(partes.getLast()) : c);
	}

	/** Parte un mensaje en filas, sin el dibujo de delante ni la banda, que se pintan aparte. */
	public static List<FormattedCharSequence> filas(GuiMessage m, @Nullable GuiMessage anterior, Font letra, int ancho) {
		Partes p = new Partes();
		Component texto = separar(m.content(), Style.EMPTY, p);
		Ficha antes = anterior == null ? null : FICHAS.get(anterior);
		int hueco = 3, desde = m.addedTime(), llevaba = 0;
		if (antes != null && p.autor.equals(antes.autor)) {
			boolean mismo = !p.autor.isEmpty() && m.addedTime() - antes.desde < DURA && antes.filas < JUNTAS;
			// Las líneas sin icono que llegan a la vez que la anterior son la misma lista.
			if (mismo || p.autor.isEmpty() && p.dibujo == null && m.addedTime() == anterior.addedTime()) {
				hueco = mismo ? 1 : 0;
				desde = antes.desde;
				llevaba = antes.filas;
			}
		}
		if (hueco == 1) {
			// El texto es lo último de lo que dice alguien.
			texto = texto.getSiblings().getLast();
		}
		List<FormattedCharSequence> filas = letra.split(Component.empty().withStyle(LETRA).append(texto), ancho - COLUMNA);
		FICHAS.put(m, new Ficha(p.autor, p.dibujo == null ? FormattedCharSequence.EMPTY : p.dibujo.getVisualOrderText(), p.baja, p.banda, hueco, desde, llevaba + filas.size()));
		return filas;
	}

	private static MutableComponent separar(Component c, Style heredado, Partes p) {
		Style s = c.getStyle().applyTo(heredado);
		MutableComponent m = c.plainCopy().withStyle(c.getStyle());
		if (c.getContents() instanceof TranslatableContents t && t.getKey().startsWith("calvoscraft.")) {
			String clave = t.getKey().substring("calvoscraft.".length());
			if (clave.equals("chat.banda")) {
				p.banda = s.getColor() == null ? 0 : s.getColor().getValue();
				m = Component.empty();
			} else if ((clave.startsWith("icono.") || clave.startsWith("cara")) && !p.empezado) {
				p.dibujo = Component.empty().withStyle(s).append(c.plainCopy());
				p.baja = t.getArgs().length;
				p.empezado = true;
				m = Component.empty().withStyle(c.getStyle());
			} else if (clave.startsWith("chat.") && t.getArgs().length == 4) {
				Component[] a = IntStream.range(0, 4).mapToObj(i -> t.getArgs()[i] instanceof Component x ? x : Component.literal(String.valueOf(t.getArgs()[i]))).toArray(Component[]::new);
				boolean privado = clave.equals("chat.privado");
				p.dibujo = Component.empty().withStyle(s).append(a[0]);
				p.baja = a[0].toString().contains("calvoscraft.cara'") ? 1 : 0;
				p.empezado = true;
				p.autor = privado ? a[1].getString() + " → " + a[2].getString() : a[2].getString();
				Component nombre = privado ? Component.empty().append(a[1]).append(" → ").append(a[2]) : Component.empty().append(a[2]).append(a[1].getString().isEmpty() ? "" : " ").append(a[1]);
				// Todo va en un componente, con el texto al final: así se puede quedar solo.
				return Component.empty().withStyle(c.getStyle()).append(nombre).append(privado || a[1].getString().isEmpty() ? "  " : " ").append(a[3]);
			}
		} else if (!c.plainCopy().getString().isBlank()) {
			p.empezado = true;
		}
		for (Component h : c.getSiblings()) {
			boolean habia = !p.autor.isEmpty();
			MutableComponent parte = separar(h, s, p);
			if (!habia && !p.autor.isEmpty()) {
				return parte;
			}
			m.append(parte);
		}
		return m;
	}

	/** Lo que ocupan ahora los mensajes a la vista, en puntos de la interfaz, para no ponerse encima. */
	private static int arribaDelTodo, borde;

	static int cima() {
		return arribaDelTodo;
	}

	/** Hasta dónde llegan, o 0 si no hay ninguno. */
	static int derecha() {
		return borde;
	}

	/**
	 * Coloca los mensajes de abajo arriba.
	 * @param g donde se pintan; si falta, solo se busca en qué texto se ha hecho clic
	 * @param lineas las del juego: la primera es la más reciente
	 * @param arriba el aviso de que la cuenta no puede escribir, si toca
	 * @param abajo cuántos mensajes hay en espera, si los hay
	 */
	public static void dibuja(ActiveTextCollector texto, @Nullable GuiGraphicsExtractor g, List<GuiMessage.Line> lineas, int desde, int alto, int pantalla, int tic, boolean abierto, @Nullable Component arriba, @Nullable Component abajo) {
		Minecraft juego = Minecraft.getInstance();
		Font letra = juego.font;
		float escala = juego.options.chatScale().get().floatValue(), opaco = juego.options.chatOpacity().get().floatValue() * 0.9F + 0.1F;
		// Con el ajuste de serie, 0,5: 0,62 jugando y 0,7 con el chat abierto.
		float fondo = Math.min(1, juego.options.textBackgroundOpacity().get().floatValue() * (abierto ? 1.4F : 1.24F));
		int suelo = Mth.floor((pantalla - 40) / escala);
		List<Puesto> puestos = colocar(lineas, desde, suelo, alto, tic, abierto);
		int maximo = Mth.ceil(ChatComponent.getWidth(juego.options.chatWidth().get()) / escala);
		Matrix3x2f base = new Matrix3x2f(texto.defaultParameters().pose()).scale(escala);
		int cima = puestos.isEmpty() ? suelo : puestos.getLast().y;
		if (g != null) {
			arribaDelTodo = Math.round((cima - SUBE) * escala);
			borde = 0;
		}
		if (g != null) {
			g.pose().pushMatrix();
			g.pose().scale(escala);
			// Jugando, el fondo solo llega hasta donde hay texto; la línea más larga se lo va dejando a las demás al desaparecer.
			float ancho = abierto ? maximo : 0;
			for (Puesto p : abierto ? List.<Puesto>of() : puestos) {
				ancho = Math.max(ancho, p.visible * (COLUMNA + p.filas.stream().mapToInt(letra::width).max().orElse(0)));
			}
			int firme = IZQUIERDA + Math.round(ancho) - 6;
			borde = puestos.isEmpty() ? 0 : Math.round((firme + FUNDIDO) * escala);
			for (Puesto p : puestos) {
				franja(g, p.y, p.y + p.alto, firme, FUNDIDO, ARGB.color(p.visible * fondo, CajaDelChat.NOCHE));
			}
			// Por arriba también se deshace, en vez de acabar en un corte.
			int color = ARGB.color(puestos.isEmpty() ? 0 : puestos.getLast().visible * fondo, CajaDelChat.NOCHE);
			g.blitSprite(RenderPipelines.GUI_TEXTURED, ARRIBA, 0, cima - SUBE, firme, SUBE, color);
			g.blitSprite(RenderPipelines.GUI_TEXTURED, ESQUINA, firme, cima - SUBE, FUNDIDO, SUBE, color);
			for (Puesto p : puestos) {
				if (p.ficha.banda != 0) {
					// El color, más vivo donde empieza el mensaje: el resto del texto se lee mejor sobre el fondo oscuro.
					int vivo = firme / 4;
					franja(g, p.y + p.ficha.hueco / 2, p.y + p.alto - 1, vivo, firme + FUNDIDO - vivo, ARGB.color(p.visible * Math.min(1, fondo * 1.15F), p.ficha.banda));
				}
			}
			if (abierto && lineas.size() > porPagina(alto)) {
				int mide = suelo - cima, barra = Math.max(8, mide * porPagina(alto) / lineas.size());
				int y = suelo - (mide - barra) * desde / Math.max(1, lineas.size() - porPagina(alto));
				g.fill(2, y - barra, 3, y, ARGB.color(desde > 0 ? 0.9F : 0.5F, CajaDelChat.AZUL));
			}
			g.pose().popMatrix();
		}
		for (Puesto p : puestos) {
			ActiveTextCollector.Parameters como = texto.defaultParameters().withPose(base).withOpacity(p.visible * opaco);
			int y = p.y + p.ficha.hueco / 2 + 1;
			if (p.entero && !p.ficha.seguido()) {
				texto.accept(TextAlignment.LEFT, IZQUIERDA, y + p.ficha.baja, como, p.ficha.dibujo);
			}
			for (FormattedCharSequence fila : p.filas) {
				texto.accept(TextAlignment.LEFT, IZQUIERDA + COLUMNA, y, como, fila);
				y += alto(fila);
			}
		}
		ActiveTextCollector.Parameters como = texto.defaultParameters().withPose(base).withOpacity(opaco);
		if (arriba != null) {
			texto.accept(TextAlignment.LEFT, IZQUIERDA, cima - FILA, como, arriba.getVisualOrderText());
		}
		if (abajo != null) {
			texto.accept(TextAlignment.LEFT, IZQUIERDA, suelo + 2, como, abajo.getVisualOrderText());
		}
	}

	private static int alto(FormattedCharSequence fila) {
		return Minecraft.getInstance().font.width(fila) == 0 ? VACIA : FILA;
	}

	private static List<Puesto> colocar(List<GuiMessage.Line> lineas, int desde, int suelo, int alto, int tic, boolean abierto) {
		List<Puesto> puestos = new ArrayList<>();
		float debajo = 0;
		for (int i = desde, y = suelo; i < lineas.size(); ) {
			GuiMessage m = lineas.get(i).parent();
			Ficha f = FICHAS.get(m);
			List<FormattedCharSequence> filas = new ArrayList<>();
			boolean entero = false;
			int ocupa = f.hueco;
			for (; i < lineas.size() && lineas.get(i).parent() == m && (!puestos.isEmpty() || ocupa + FILA <= alto); i++) {
				filas.addFirst(lineas.get(i).content());
				ocupa += alto(filas.getFirst());
				entero = i + 1 == lineas.size() || lineas.get(i + 1).parent() != m;
			}
			// Un grupo se va entero, con su último mensaje: así nunca queda una frase sin el nombre de quien la dice.
			float visible = abierto ? 1 : Math.max(debajo, Mth.square(Mth.clamp((1 - (tic - m.addedTime()) / (float) DURA) * 10, 0, 1)));
			if (visible < 0.01F || !puestos.isEmpty() && suelo - y + ocupa > alto) {
				break;
			}
			y -= ocupa;
			puestos.add(new Puesto(f, filas, y, ocupa, visible, entero));
			if (!entero) {
				break;
			}
			debajo = f.seguido() ? visible : 0;
		}
		// Si arriba no cabe el nombre de quien habla, tampoco se enseña lo que dijo después.
		while (!puestos.isEmpty() && puestos.getLast().ficha.seguido() && puestos.stream().anyMatch(p -> !p.ficha.seguido())) {
			puestos.removeLast();
		}
		return puestos;
	}

	/** Un trozo de fondo: entero hasta donde se diga y, después, desvaneciéndose. */
	private static void franja(GuiGraphicsExtractor g, int y, int y2, int firme, int fundido, int color) {
		if (y2 > y) {
			g.fill(0, y, firme, y2, color);
			g.blitSprite(RenderPipelines.GUI_TEXTURED, FONDO, firme, y, fundido, y2 - y, color);
		}
	}
}
