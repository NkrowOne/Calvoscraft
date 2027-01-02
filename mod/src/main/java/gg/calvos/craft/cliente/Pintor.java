package gg.calvos.craft.cliente;

import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.textures.FilterMode;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.Matiz;
import gg.calvos.craft.Precio;
import gg.calvos.craft.mixin.GuiGraphicsExtractorAccessor;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.gui.BlitRenderState;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fc;

/**
 * Dibuja con formas redondeadas y letra nítida, en unidades propias: una pantalla mide unas 540 de alto (más, si es estrecha) sea cual sea la escala de interfaz elegida.
 * Cada unidad equivale a un número de píxeles que tiene su propia letra (herramientas/generar_lista.py), para que nada se emborrone.
 */
final class Pintor {
	private static final int TRAMOS = 7;
	private static final float ALTO = 540;
	private static final float ANCHO = 720;
	final int ancho;
	final int alto;
	private final GuiGraphicsExtractor g;
	private final Font letra = Minecraft.getInstance().font;
	private final float escala;
	private final float porUnidad;
	private final int tamano;
	private ScreenRectangle recorte;
	/** Opacidad de todo lo que se dibuja a continuación, de 0 a 1. */
	float alfa = 1;

	Pintor(GuiGraphicsExtractor g) {
		this(g, tamano(Minecraft.getInstance().getWindow()) / 2F);
	}

	/** Para las ventanas con objetos (Recipiente): cada unidad es medio punto de la interfaz del juego, y así todo cae justo donde él pone sus casillas. */
	static Pintor enPuntos(GuiGraphicsExtractor g) {
		return new Pintor(g, Math.max(1, Minecraft.getInstance().getWindow().getGuiScale()) / 2F);
	}

	private Pintor(GuiGraphicsExtractor g, float escala) {
		this.g = g;
		var ventana = Minecraft.getInstance().getWindow();
		this.escala = escala;
		this.tamano = entre(Math.round(escala * 2));
		this.porUnidad = this.escala / ventana.getGuiScale();
		this.ancho = Math.round(ventana.getWidth() / this.escala);
		this.alto = Math.round(ventana.getHeight() / this.escala);
		g.pose().pushMatrix();
		g.pose().scale(this.porUnidad);
	}

	/** Lo que mide la pantalla en estas unidades, y cuántos puntos de la interfaz son cada una: para colocar los botones antes de dibujar. */
	record Medida(int ancho, int alto, float unidad) {
		static Medida ahora() {
			Window v = Minecraft.getInstance().getWindow();
			float escala = tamano(v) / 2F;
			return new Medida(Math.round(v.getWidth() / escala), Math.round(v.getHeight() / escala), escala / v.getGuiScale());
		}
	}

	/** Los puntos de la pantalla que ocupa cada unidad, por dos: el número con el que acaban los nombres de las letras. */
	static int tamano(Window ventana) {
		return entre(Math.round(Math.min(ventana.getHeight() / ALTO, ventana.getWidth() / ANCHO) * 2));
	}

	/** El mismo número, en las ventanas con objetos. */
	static int tamanoEnPuntos(Window ventana) {
		return entre(ventana.getGuiScale());
	}

	/** Los tamaños que hay dibujados (herramientas/generar_lista.py). */
	private static int entre(int tamano) {
		return Math.clamp(tamano, 2, 8);
	}

	void fin() {
		this.g.pose().popMatrix();
	}

	/** Lo que se dibuje a continuación solo se ve dentro de ese rectángulo. Lo que sobresale de la pantalla se descarta: el juego se cerraría. */
	void recortar(float x, float y, float w, float h) {
		int x0 = Math.clamp(Math.round(x), 0, this.ancho - 1), y0 = Math.clamp(Math.round(y), 0, this.alto - 1);
		int x1 = Math.clamp(Math.round(x + w), x0 + 1, this.ancho), y1 = Math.clamp(Math.round(y + h), y0 + 1, this.alto);
		this.g.enableScissor(x0, y0, x1, y1);
		this.recorte = new ScreenRectangle(x0, y0, x1 - x0, y1 - y0).transformAxisAligned(this.g.pose());
	}

	/** Para otro Pintor mientras el recorte de este sigue puesto: las formas no lo saben por su cuenta. */
	void dentroDe(Pintor otro) {
		this.recorte = otro.recorte;
	}

	void sinRecortar() {
		this.g.disableScissor();
		this.recorte = null;
	}

	private int color(int c) {
		return ARGB.color(Math.round(ARGB.alpha(c) * this.alfa), c);
	}

	/** El punto entero de la pantalla que le queda más cerca. */
	float encajar(float v) {
		return Math.round(v * this.escala) / this.escala;
	}

	void caja(float x, float y, float w, float h, float radio, int color) {
		this.caja(x, y, w, h, radio, color, color, false);
	}

	/** Con degradado de un color a otro, hacia abajo o hacia la derecha. */
	void caja(float x, float y, float w, float h, float radio, int desde, int hasta, boolean derecha) {
		this.poner(new Forma(new Matrix3x2f(this.g.pose()), this.recorte, this.encajar(x), this.encajar(y), this.encajar(x + w), this.encajar(y + h), radio, 0, 1 / this.escala, this.color(desde), this.color(hasta), derecha));
	}

	/** Una sombra que se deshace hacia los cuatro lados. */
	void velo(float x, float y, float w, float h, int color) {
		this.poner(new Velo(new Matrix3x2f(this.g.pose()), this.recorte, x, y, x + w, y + h, this.color(color)));
	}

	/** La luz de un foco: cae abriéndose y se deshace por los lados. @param estrecho lo que mide arriba. @param ancho lo que mide abajo */
	void foco(float medio, float arriba, float abajo, float estrecho, float ancho, int color) {
		if (ARGB.alpha(color) > 2) {
			this.poner(new Foco(new Matrix3x2f(this.g.pose()), this.recorte, medio, arriba, abajo, estrecho / 2, ancho / 2, this.color(color)));
		}
	}

	/** Con las esquinas rectas, el grosor va en puntos enteros de la pantalla: así los cuatro lados miden lo mismo. */
	void borde(float x, float y, float w, float h, float radio, float grosor, int color) {
		if (radio == 0) {
			float a = this.encajar(x), b = this.encajar(y), c = this.encajar(x + w), d = this.encajar(y + h), t = Math.max(1, Math.round(grosor * this.escala)) / this.escala;
			this.caja(a, b, c - a, t, 0, color);
			this.caja(a, d - t, c - a, t, 0, color);
			this.caja(a, b + t, t, d - b - 2 * t, 0, color);
			this.caja(c - t, b + t, t, d - b - 2 * t, 0, color);
			return;
		}
		this.poner(new Forma(new Matrix3x2f(this.g.pose()), this.recorte, this.encajar(x), this.encajar(y), this.encajar(x + w), this.encajar(y + h), radio, grosor, 1 / this.escala, this.color(color), this.color(color), false));
	}

	/** Tapa las cuatro esquinas de un cuadrado para que parezca redondeado. */
	private void esquinas(float x, float y, float lado, float radio, int color) {
		this.esquinas(x, y, lado, lado, radio, color, color);
	}

	/** Las de un rectángulo, sobre un fondo que cambia de un color a otro hacia abajo. */
	void esquinas(float x, float y, float w, float h, float radio, int desde, int hasta) {
		this.poner(new Forma(new Matrix3x2f(this.g.pose()), this.recorte, x, y, x + w, y + h, radio, -1, 1 / this.escala, this.color(desde), this.color(hasta), false));
	}

	private void poner(GuiElementRenderState f) {
		((GuiGraphicsExtractorAccessor) this.g).calvoscraft$estado().addGuiElement(f);
	}

	/** Lo siguiente se dibuja alrededor de ese punto, que pasa a ser el (0, 0), a otro tamaño y girado (en radianes), hasta {@link #soltar}. */
	void girar(float x, float y, float cuanto, float giro) {
		this.g.pose().pushMatrix();
		this.g.pose().translate(x, y);
		this.g.pose().rotate(giro);
		this.g.pose().scale(cuanto);
	}

	/** Lo siguiente, más estrecho: una carta que se gira. Dentro de un {@link #girar}. */
	void estrechar(float cuanto) {
		this.g.pose().scale(cuanto, 1);
	}

	void soltar() {
		this.g.pose().popMatrix();
	}

	void cara(Identifier piel, boolean gorro, float x, float y, int lado, float radio, int fondo) {
		x = this.encajar(x);
		y = this.encajar(y);
		this.g.pose().pushMatrix();
		this.g.pose().translate(x, y);
		PlayerFaceExtractor.extractRenderState(this.g, piel, 0, 0, lado, gorro, false, this.color(0xFFFFFFFF));
		this.g.pose().popMatrix();
		this.esquinas(x, y, lado, radio, fondo);
	}

	/** Una punta de flecha centrada ahí. Con 0 grados apunta hacia arriba; giran como las agujas del reloj. */
	void flecha(float x, float y, float lado, float grados, int color) {
		this.girar(x, y, lado / 32, (float) Math.toRadians(grados));
		this.g.blit(RenderPipelines.GUI_TEXTURED, archivo("ventana/rumbo"), -16, -16, 0, 0, 32, 32, 32, 32, this.color(color));
		this.soltar();
	}

	void imagen(String cual, float x, float y, int w, int h, int color) {
		this.textura("lista/" + cual, x, y, w, h, color);
	}

	/** La figura que acompaña al título de una ventana (herramientas/generar_iconos_titulo.py). */
	void figura(String cual, float x, float y, int lado) {
		this.textura("titulo/" + cual, x, y, lado, lado, 0xFFFFFFFF);
	}

	/** Un dibujo cuadrado de textures/gui. */
	void imagenDe(String cual, float x, float y, int lado, int color) {
		this.textura(cual, x, y, lado, lado, color);
	}

	void imagenDe(String cual, float x, float y, int w, int h, int color) {
		this.textura(cual, x, y, w, h, color);
	}

	private void textura(String cual, float x, float y, int w, int h, int color) {
		this.g.pose().pushMatrix();
		this.g.pose().translate(this.encajar(x), this.encajar(y));
		this.g.blit(RenderPipelines.GUI_TEXTURED, archivo(cual), 0, 0, 0, 0, w, h, w, h, this.color(color));
		this.g.pose().popMatrix();
	}

	/** Un dibujo de una tira que los lleva uno al lado de otro, todos iguales. @param cual por cuál va, desde 0. @param de cuántos hay en ella */
	void fotograma(String tira, int cual, int de, float x, float y, int w, int h, int color) {
		this.g.pose().pushMatrix();
		this.g.pose().translate(this.encajar(x), this.encajar(y));
		this.g.blit(RenderPipelines.GUI_TEXTURED, archivo(tira), 0, 0, cual * w, 0, w, h, de * w, h, this.color(color));
		this.g.pose().popMatrix();
	}

	/** Un trozo de una lámina de textures/font, sin que se noten sus puntos al cambiarlo de tamaño. @param u, v desde dónde y hasta dónde, de 0 a 1 */
	void trozo(String lamina, float x, float y, int w, int h, float u0, float v0, float u1, float v1, int color) {
		var t = Minecraft.getInstance().getTextureManager().getTexture(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "textures/font/" + lamina + ".png"));
		Matrix3x2f sitio = new Matrix3x2f(this.g.pose()).translate(this.encajar(x), this.encajar(y));
		TextureSetup como = TextureSetup.singleTexture(t.getTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
		this.poner(new BlitRenderState(RenderPipelines.GUI_TEXTURED, como, sitio, 0, 0, w, h, u0, u1, v0, v1, this.color(color), this.recorte));
	}

	/** Cuántas veces es más ancha que alta una foto. */
	static final float FOTO = 3.2F;

	/**
	 * Una foto (Fotos) que se funde hacia la izquierda con lo que haya debajo.
	 * @param pleno desde dónde se ve del todo, y centro, dónde queda lo que importa, los dos en el mismo eje que x
	 * @param opaco lo que se ve donde más, de 0 a 1
	 */
	void foto(String cual, float x, float y, float w, float h, float radio, float pleno, float centro, float opaco) {
		var t = Minecraft.getInstance().getTextureManager().getTexture(Fotos.archivo(cual));
		this.poner(new Foto(new Matrix3x2f(this.g.pose()), this.recorte, TextureSetup.singleTexture(t.getTextureView(), t.getSampler()), x, y, x + w, y + h, radio, pleno, centro, opaco * this.alfa));
	}

	/** El dibujo de un objeto de Minecraft, al tamaño más cercano que no deforme sus píxeles. */
	void objeto(String cual, float x, float centro, int lado) {
		this.deMinecraft("item/" + cual, x, centro, lado);
	}

	/** Un dibujo de 16 × 16 de Minecraft, con sus puntos enteros. @param cual con su carpeta: «item/diamond», «block/gold_ore» */
	void deMinecraft(String cual, float x, float centro, int lado) {
		this.deMinecraft(cual, x, centro, lado, 0xFFFFFFFF);
	}

	/** Con canto, como los dibujos en relieve de las tragaperras: el mismo, más oscuro, unas cuantas veces por detrás. */
	void conRelieve(String cual, float x, float centro, int lado) {
		for (int i = 4; i > 0; i--) {
			this.deMinecraft(cual, x + i * 0.5F, centro + i * 0.5F, lado, i == 4 ? 0xFF2C2630 : 0xFF7C7480);
		}
		this.deMinecraft(cual, x, centro, lado);
	}

	void deMinecraft(String cual, float x, float centro, int lado, int color) {
		float real = 16 * Math.max(1, Math.round(lado * this.escala / 16)) / this.escala;
		this.g.pose().pushMatrix();
		this.g.pose().translate(this.encajar(x + (lado - real) / 2), this.encajar(centro - real / 2));
		this.g.pose().scale(real / 16);
		this.g.blit(RenderPipelines.GUI_TEXTURED, Identifier.withDefaultNamespace("textures/" + cual + ".png"), 0, 0, 0, 0, 16, 16, 16, 16, this.color(color));
		this.g.pose().popMatrix();
	}

	/** Una partícula de Minecraft, centrada ahí y girada (en radianes). */
	void particula(Identifier cual, float x, float y, float lado, float giro, int color) {
		this.g.pose().pushMatrix();
		this.g.pose().translate(x, y);
		this.g.pose().rotate(giro);
		this.g.pose().scale(lado / 16);
		this.g.blit(RenderPipelines.GUI_TEXTURED, cual, -8, -8, 0, 0, 16, 16, 16, 16, this.color(color));
		this.g.pose().popMatrix();
	}

	/** El dibujo de un paquete de recursos, con sus puntos enteros. */
	void imagenDeMinecraft(Identifier cual, float x, float y, int lado) {
		this.g.pose().pushMatrix();
		this.g.pose().translate(this.encajar(x), this.encajar(y));
		this.g.blit(RenderPipelines.GUI_TEXTURED, cual, 0, 0, 0, 0, lado, lado, lado, lado, this.color(0xFFFFFFFF));
		this.g.pose().popMatrix();
	}

	void imagenDeMinecraft(Identifier cual, float x, float y, int w, int h) {
		this.g.pose().pushMatrix();
		this.g.pose().translate(this.encajar(x), this.encajar(y));
		this.g.blit(RenderPipelines.GUI_TEXTURED, cual, 0, 0, 0, 0, w, h, w, h, this.color(0xFFFFFFFF));
		this.g.pose().popMatrix();
	}

	/** Si nuestra letra tiene todos sus signos. Un nombre con unos signos de cada letra queda peor que entero en la de Minecraft. */
	static boolean tiene(String texto) {
		return texto.chars().allMatch(c -> c >= ' ' && c <= '~' || "¡ª«·º»¿ÁÉÍÑÓ×ÚÜáéíñóúü…".indexOf(c) >= 0);
	}

	/** Centrado y con un contorno oscuro en lugar de un fondo, para que se lea encima de cualquier cosa. */
	void contorno(String letra, String t, float cx, float base, float grosor, int color) {
		float x = cx - this.mide(letra, t) / 2F;
		for (int i = 0; i < 8; i++) {
			double giro = Math.PI / 4 * i;
			this.texto(letra, t, x + grosor * (float) Math.cos(giro), base + grosor * (float) Math.sin(giro), 0xFF0A1430);
		}
		this.texto(letra, t, x, base, color);
	}

	/** Centrado, con la letra de Minecraft. */
	void centradoDeMinecraft(String texto, float x, float medio, int color) {
		Font f = Minecraft.getInstance().font;
		float k = Math.max(1, Math.round(1.5F * this.escala)) / this.escala;
		this.g.pose().pushMatrix();
		this.g.pose().translate(this.encajar(x - f.width(texto) * k / 2), this.encajar(medio - 4 * k));
		this.g.pose().scale(k);
		this.g.text(f, texto, 0, 0, this.color(color), false);
		this.g.pose().popMatrix();
	}

	/** Lo que medirá un texto, para repartir el sitio antes de dibujar. */
	static int medir(String cual, String texto) {
		return Minecraft.getInstance().font.width(letra(cual, tamano(Minecraft.getInstance().getWindow()), texto));
	}

	/** Un texto ya preparado para dibujarlo, y lo que mide. */
	private record Escrito(FormattedCharSequence orden, int ancho) {
	}

	/**
	 * Los textos de una ventana son los mismos en todos sus fotogramas, y prepararlos gastaba la mitad de la memoria que costaba dibujarla.
	 * Van por tamaños: las ventanas con objetos pueden llevar uno distinto que lo demás de la pantalla.
	 */
	private static final int CABEN = 2000;
	private static final List<Map<String, Map<String, Escrito>>> ESCRITOS = IntStream.rangeClosed(0, 8).<Map<String, Map<String, Escrito>>>mapToObj(t -> new HashMap<>()).toList();
	private static final Map<String, Identifier> IMAGENES = new HashMap<>();
	private static int guardados;

	/** Con otras letras o en otro idioma, lo preparado ya no vale. */
	static void olvidar() {
		ESCRITOS.forEach(Map::clear);
		guardados = 0;
	}

	private Escrito letra(String cual, String texto) {
		Map<String, Escrito> suyos = ESCRITOS.get(this.tamano).get(cual);
		Escrito e = suyos == null ? null : suyos.get(texto);
		if (e == null) {
			if (guardados >= CABEN) {
				olvidar();
			}
			Component c = letra(cual, this.tamano, texto);
			e = new Escrito(c.getVisualOrderText(), this.letra.width(c));
			ESCRITOS.get(this.tamano).computeIfAbsent(cual, k -> new HashMap<>()).put(texto, e);
			guardados++;
		}
		return e;
	}

	static Component letra(String cual, int tamano, String texto) {
		return Component.literal(texto).withStyle(s -> s.withFont(new FontDescription.Resource(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "lista/" + cual + "_" + tamano))));
	}

	private static Identifier archivo(String cual) {
		return IMAGENES.computeIfAbsent(cual, c -> Identifier.fromNamespaceAndPath(CalvosCraft.ID, "textures/gui/" + c + ".png"));
	}

	int mide(String cual, String texto) {
		if (Precio.lleva(texto)) {
			int[] n = {0};
			Precio.repartir(texto, t -> n[0] += this.mide(cual, t), t -> n[0] += this.mide(cual, String.valueOf(Precio.MONEDA)) + this.mide(cual, t));
			return n[0];
		}
		return this.letra(cual, texto).ancho;
	}

	/** Escribe con la línea base en y. Devuelve lo que ocupa. */
	int texto(String cual, String texto, float x, float base, int color) {
		if (Precio.lleva(texto)) {
			int[] n = {0};
			Precio.repartir(texto, t -> n[0] += this.texto(cual, t, x + n[0], base, color), t -> {
				n[0] += this.texto(cual, String.valueOf(Precio.MONEDA), x + n[0], base, color & 0xFF000000 | Precio.moneda(color));
				n[0] += this.texto(cual, t, x + n[0], base, Precio.tono(color));
			});
			return n[0];
		}
		Escrito e = this.letra(cual, texto);
		this.g.pose().pushMatrix();
		this.g.pose().translate(this.encajar(x), this.encajar(base) - 7);
		this.g.text(this.letra, e.orden, 0, 0, this.color(color), false);
		this.g.pose().popMatrix();
		return e.ancho;
	}

	/** Una cinta de bordes suaves que pasa por los n primeros puntos, cada uno con su grosor y su color. */
	void cinta(float[] x, float[] y, float[] grosor, int[] color, int n) {
		if (n > 1) {
			int[] tintes = new int[n];
			for (int i = 0; i < n; i++) {
				tintes[i] = this.color(color[i]);
			}
			this.poner(new Cinta(new Matrix3x2f(this.g.pose()), this.recorte, Arrays.copyOf(x, n), Arrays.copyOf(y, n), Arrays.copyOf(grosor, n), tintes, 1 / this.escala));
		}
	}

	/** Lo mismo, pero hecha de luz: fuerte en el centro y sin borde. */
	void luz(float[] x, float[] y, float[] ancho, int[] color, int n) {
		if (n > 1) {
			int[] tintes = new int[n];
			for (int i = 0; i < n; i++) {
				tintes[i] = this.color(color[i]);
			}
			this.poner(new Cinta(new Matrix3x2f(this.g.pose()), this.recorte, Arrays.copyOf(x, n), Arrays.copyOf(y, n), Arrays.copyOf(ancho, n), tintes, 0));
		}
	}

	/** Una línea centrada en x. Si no cabe por poco, un poco más pequeña; si no, con puntos suspensivos. @return si está entera */
	boolean centrado(String cual, String texto, float x, float base, float ancho, int color) {
		return this.ajustado(cual, texto, x, base, ancho, color, .5F);
	}

	/** Lo mismo, pero empezando en x. Con la interfaz pequeña cada letra ocupa casi una décima más, y lo que cabía justo se cortaba. */
	boolean desde(String cual, String texto, float x, float base, float ancho, int color) {
		return this.ajustado(cual, texto, x, base, ancho, color, 0);
	}

	/** @param lado qué punto de la línea cae en x: 0, donde empieza; .5, el centro; 1, donde acaba */
	boolean ajustado(String cual, String texto, float x, float base, float ancho, int color, float lado) {
		float k = Math.min(1, ancho / Math.max(1, this.mide(cual, texto)));
		boolean entera = k > .88F;
		String t = entera ? texto : this.recortar(cual, texto, ancho);
		if (!entera || k == 1) {
			this.texto(cual, t, x - this.mide(cual, t) * lado, base, color);
			return entera;
		}
		Escrito e = this.letra(cual, t);
		this.g.pose().pushMatrix();
		this.g.pose().translate(this.encajar(x - e.ancho * k * lado), this.encajar(base));
		this.g.pose().scale(k);
		this.g.text(this.letra, e.orden, 0, -7, this.color(color), false);
		this.g.pose().popMatrix();
		return true;
	}

	/** Como {@link #desde}, y si el color es el de un título con dos, pasando de uno a otro. */
	void matizado(String cual, String texto, float x, float base, float ancho, int color) {
		if (!Matiz.tiene(color)) {
			this.desde(cual, texto, x, base, ancho, color);
			return;
		}
		float k = Math.max(.88F, Math.min(1, ancho / Math.max(1, this.mide(cual, texto))));
		String t = k > .88F ? texto : this.recortar(cual, texto, ancho / k);
		MutableComponent c = Component.empty();
		for (int i = 0; i < t.length(); i++) {
			int suyo = Matiz.de(color, i, t.length());
			c.append(letra(cual, this.tamano, t.substring(i, i + 1)).copy().withColor(suyo & 0xFFFFFF));
		}
		this.g.pose().pushMatrix();
		this.g.pose().translate(this.encajar(x), this.encajar(base));
		this.g.pose().scale(k);
		this.g.text(this.letra, c, 0, -7, this.color(color | 0xFF000000), false);
		this.g.pose().popMatrix();
	}

	/** Lo que se lee sobre la cabeza de un jugador: con la letra de Minecraft, a un tamaño que no la deforme, y su fondo. */
	void letrero(Component c, float x, float medio, float ancho, int fondo) {
		Font f = Minecraft.getInstance().font;
		int mide = f.width(c);
		float k = Math.clamp((int) Math.floor((ancho - 8) * this.escala / mide), 1, Math.max(1, Math.round(1.5F * this.escala))) / this.escala;
		this.caja(x - mide * k / 2 - 3 * k, medio - 6 * k, mide * k + 6 * k, 12 * k, 0, fondo);
		this.g.pose().pushMatrix();
		this.g.pose().translate(this.encajar(x - mide * k / 2), this.encajar(medio - 4 * k));
		this.g.pose().scale(k);
		this.g.text(f, c, 0, 0, this.color(0xFFFFFFFF), false);
		this.g.pose().popMatrix();
	}

	/** Un texto en varias líneas; si no cabe en esas, la última acaba en puntos suspensivos. */
	List<String> partir(String cual, String t, float ancho, int lineas) {
		List<String> l = new ArrayList<>();
		String queda = t;
		while (!queda.isEmpty()) {
			if (l.size() == lineas - 1 || this.mide(cual, queda) <= ancho) {
				l.add(this.recortar(cual, queda, ancho));
				break;
			}
			int corte = queda.length();
			while (corte > 0 && this.mide(cual, queda.substring(0, corte)) > ancho) {
				corte = queda.lastIndexOf(' ', corte - 1);
			}
			if (corte <= 0) {
				l.add(this.recortar(cual, queda, ancho));
				break;
			}
			l.add(queda.substring(0, corte));
			queda = queda.substring(corte + 1);
		}
		return l;
	}

	/** Un dibujo de una letra propia, al tamaño que tiene en la interfaz del juego, no en estas unidades. */
	int mide(Component c) {
		return Math.round(this.letra.width(c) / this.porUnidad);
	}

	/** Con la línea base en ese punto. @return lo que ocupa */
	int texto(Component c, float x, float base) {
		this.g.pose().pushMatrix();
		this.g.pose().translate(this.encajar(x), this.encajar(base));
		this.g.pose().scale(1 / this.porUnidad);
		this.g.text(this.letra, c, 0, -7, this.color(0xFFFFFFFF), false);
		this.g.pose().popMatrix();
		return this.mide(c);
	}

	/** Recorta con puntos suspensivos lo que no quepa. */
	String recortar(String cual, String texto, float ancho) {
		if (this.mide(cual, texto) <= ancho) {
			return texto;
		}
		int n = texto.length();
		while (n > 1 && this.mide(cual, texto.substring(0, n) + "…") > ancho) {
			n--;
		}
		return texto.substring(0, n) + "…";
	}

	/** La línea más fina que se ve bien: un píxel de la pantalla, o dos con la interfaz muy ampliada. */
	float hilo() {
		return Math.max(1, Math.round(2 * this.escala) / 3) / this.escala;
	}

	/** Cuántos píxeles de la pantalla mide una unidad. */
	float escala() {
		return this.escala;
	}

	/** Cuántos puntos de la interfaz del juego mide una unidad. */
	float unidad() {
		return this.porUnidad;
	}

	/** Un objeto, como en el inventario, centrado en ese punto y sin deformar sus píxeles: mide lo más cercano a ese lado. */
	void objeto(ItemStack que, float x, float y, int lado) {
		this.objeto(que, x, y, lado, 0xFFFFFFFF);
	}

	/** @param tinte por qué color se multiplican los suyos: con un gris, apagado */
	void objeto(ItemStack que, float x, float y, int lado, int tinte) {
		// Cada punto del objeto ocupa un número entero de píxeles de la pantalla, sea cual sea el tamaño de la interfaz.
		int interfaz = Math.max(1, Minecraft.getInstance().getWindow().getGuiScale());
		float real = 16 / this.porUnidad, k = Math.max(1, Math.round(lado / real * interfaz)) / (float) interfaz;
		this.g.pose().pushMatrix();
		this.g.pose().translate(this.encajar(x - real * k / 2), this.encajar(y - real * k / 2));
		this.g.pose().scale(k / this.porUnidad);
		int c = this.color(tinte);
		ObjetoTenido.Ahora.tinte = ARGB.scaleRGB(c, ARGB.alpha(c) / 255F);
		this.g.fakeItem(que, 0, 0);
		ObjetoTenido.Ahora.tinte = -1;
		this.g.pose().popMatrix();
	}

	/** Una imagen hecha al vuelo, entera. @param escala lo que mide cada uno de sus puntos */
	void lamina(Identifier cual, float x, float y, int w, int h, float escala, int color) {
		this.g.pose().pushMatrix();
		this.g.pose().translate(this.encajar(x), this.encajar(y));
		this.g.pose().scale(escala);
		this.g.blit(RenderPipelines.GUI_TEXTURED, cual, 0, 0, 0, 0, w, h, w, h, this.color(color));
		this.g.pose().popMatrix();
	}

	/** Un icono de las ventanas (herramientas/generar_ventanas.py), centrado en ese punto. */
	void icono(String cual, float x, float y, int lado, int color) {
		this.g.pose().pushMatrix();
		this.g.pose().translate(this.encajar(x - lado / 2F), this.encajar(y - lado / 2F));
		this.g.blit(RenderPipelines.GUI_TEXTURED, archivo("ventana/" + cual), 0, 0, 0, 0, lado, lado, lado, lado, this.color(color));
		this.g.pose().popMatrix();
	}

	/** Una foto, transparente a la izquierda. A la derecha, con las esquinas redondeadas o, con radio 0, también fundida. Lo que no cabe a lo ancho se recorta alrededor de su centro, que es lo que importa. */
	private record Foto(Matrix3x2fc pose, ScreenRectangle scissorArea, TextureSetup textureSetup, float x0, float y0, float x1, float y1, float radio, float pleno, float centro, float opaco) implements GuiElementRenderState {
		private static final int COLUMNAS = 24, ESQUINA = 6;

		@Override
		public void buildVertices(VertexConsumer v) {
			float antes = this.x0;
			for (int i = 1; i <= COLUMNAS + ESQUINA; i++) {
				// En la esquina, columnas más estrechas que siguen la curva.
				float x = i <= COLUMNAS ? this.x0 + (this.x1 - this.radio - this.x0) * i / COLUMNAS : this.x1 - this.radio * (1 - (float) Math.sin(Math.PI / 2 * (i - COLUMNAS) / ESQUINA));
				this.punto(v, antes, false);
				this.punto(v, antes, true);
				this.punto(v, x, true);
				this.punto(v, x, false);
				antes = x;
			}
		}

		private void punto(VertexConsumer v, float x, boolean abajo) {
			float w = this.x1 - this.x0, h = this.y1 - this.y0, d = Math.max(0, x - this.x1 + this.radio);
			float mete = this.radio - (float) Math.sqrt(Math.max(0, this.radio * this.radio - d * d)), y = abajo ? this.y1 - mete : this.y0 + mete;
			// Cuánto de la imagen se ve a lo ancho y a lo alto.
			float largo = Math.min(1, w / h / FOTO), alto = Math.min(1, h * FOTO / w);
			float u = Math.clamp(.5F - (this.centro - this.x0) / w * largo, 0, 1 - largo) + (x - this.x0) / w * largo, s = .5F + ((y - this.y0) / h - .5F) * alto;
			float k = Math.clamp((x - this.x0) / (this.pleno - this.x0), 0, 1), l = this.radio > 0 ? 1 : Math.clamp((this.x1 - x) / (w * .3F), 0, 1);
			v.addVertexWith2DPose(this.pose, x, y).setUv(u, s).setColor(ARGB.color(Math.round(255 * this.opaco * k * k * (3 - 2 * k) * l * l * (3 - 2 * l)), 0xFFFFFF));
		}

		@Override
		public RenderPipeline pipeline() {
			return RenderPipelines.GUI_TEXTURED;
		}

		@Override
		public ScreenRectangle bounds() {
			int x = (int) Math.floor(this.x0), y = (int) Math.floor(this.y0);
			ScreenRectangle todo = new ScreenRectangle(x, y, (int) Math.ceil(this.x1) - x, (int) Math.ceil(this.y1) - y).transformMaxBounds(this.pose);
			return this.scissorArea == null ? todo : this.scissorArea.intersection(todo);
		}
	}

	private record Velo(Matrix3x2fc pose, ScreenRectangle scissorArea, float x0, float y0, float x1, float y1, int color) implements GuiElementRenderState {
		private static final int COLUMNAS = 20, FILAS = 12;

		@Override
		public void buildVertices(VertexConsumer v) {
			for (int i = 0; i < COLUMNAS; i++) {
				for (int j = 0; j < FILAS; j++) {
					this.punto(v, i, j);
					this.punto(v, i, j + 1);
					this.punto(v, i + 1, j + 1);
					this.punto(v, i + 1, j);
				}
			}
		}

		private static float cuanto(float x, float borde) {
			float k = Math.min(1, Math.min(x, 1 - x) / borde);
			return k * k * (3 - 2 * k);
		}

		private void punto(VertexConsumer v, int i, int j) {
			float a = i / (float) COLUMNAS, b = j / (float) FILAS;
			v.addVertexWith2DPose(this.pose, this.x0 + (this.x1 - this.x0) * a, this.y0 + (this.y1 - this.y0) * b)
				.setColor(ARGB.color(Math.round(ARGB.alpha(this.color) * cuanto(a, .32F) * cuanto(b, .5F)), this.color));
		}

		@Override
		public RenderPipeline pipeline() {
			return RenderPipelines.GUI;
		}

		@Override
		public TextureSetup textureSetup() {
			return TextureSetup.noTexture();
		}

		@Override
		public ScreenRectangle bounds() {
			int x = (int) Math.floor(this.x0), y = (int) Math.floor(this.y0);
			ScreenRectangle todo = new ScreenRectangle(x, y, (int) Math.ceil(this.x1) - x, (int) Math.ceil(this.y1) - y).transformMaxBounds(this.pose);
			return this.scissorArea == null ? todo : this.scissorArea.intersection(todo);
		}
	}

	private record Foco(Matrix3x2fc pose, ScreenRectangle scissorArea, float medio, float arriba, float abajo, float estrecho, float ancho, int color) implements GuiElementRenderState {
		private static final int COLUMNAS = 18, FILAS = 8;

		@Override
		public void buildVertices(VertexConsumer v) {
			for (int i = 0; i < COLUMNAS; i++) {
				for (int j = 0; j < FILAS; j++) {
					this.punto(v, i, j);
					this.punto(v, i, j + 1);
					this.punto(v, i + 1, j + 1);
					this.punto(v, i + 1, j);
				}
			}
		}

		private void punto(VertexConsumer v, int i, int j) {
			float a = 2 * i / (float) COLUMNAS - 1, b = j / (float) FILAS, k = 1 - Math.abs(a);
			// Arriba nace poco a poco y, al bajar, pierde algo de fuerza.
			float fuerza = k * k * (3 - 2 * k) * Math.min(1, 3 * b) * (1 - .35F * b);
			v.addVertexWith2DPose(this.pose, this.medio + a * (this.estrecho + (this.ancho - this.estrecho) * b), this.arriba + (this.abajo - this.arriba) * b).setColor(ARGB.color(Math.round(ARGB.alpha(this.color) * fuerza), this.color));
		}

		@Override
		public RenderPipeline pipeline() {
			return RenderPipelines.GUI;
		}

		@Override
		public TextureSetup textureSetup() {
			return TextureSetup.noTexture();
		}

		@Override
		public ScreenRectangle bounds() {
			float lado = Math.max(this.estrecho, this.ancho);
			int x = (int) Math.floor(this.medio - lado), y = (int) Math.floor(this.arriba);
			ScreenRectangle todo = new ScreenRectangle(x, y, (int) Math.ceil(this.medio + lado) - x, (int) Math.ceil(this.abajo) - y).transformMaxBounds(this.pose);
			return this.scissorArea == null ? todo : this.scissorArea.intersection(todo);
		}
	}

	/** @param suave lo que mide el borde, o 0 si el color se va apagando desde el centro */
	private record Cinta(Matrix3x2fc pose, ScreenRectangle scissorArea, float[] x, float[] y, float[] grosor, int[] color, float suave) implements GuiElementRenderState {
		@Override
		public void buildVertices(VertexConsumer v) {
			int n = this.x.length;
			float[] nx = new float[n], ny = new float[n];
			for (int i = 0; i < n; i++) {
				int a = Math.max(0, i - 1), b = Math.min(n - 1, i + 1);
				float dx = this.x[b] - this.x[a], dy = this.y[b] - this.y[a], largo = Math.max(1e-3F, (float) Math.sqrt(dx * dx + dy * dy));
				nx[i] = -dy / largo;
				ny[i] = dx / largo;
			}
			for (int i = 0; i + 1 < n; i++) {
				this.tira(v, nx, ny, i, -1, 0, -1, 1);
				if (this.suave > 0) {
					this.tira(v, nx, ny, i, -1, 1, 1, 1);
				}
				this.tira(v, nx, ny, i, 1, 1, 1, 0);
			}
		}

		/** Entre dos distancias al centro, cada una en su lado: dentro, donde llega el color, o fuera, donde ya no se ve. */
		private void tira(VertexConsumer v, float[] nx, float[] ny, int i, int unLado, int unoOpaco, int otroLado, int otroOpaco) {
			float a = unLado, b = otroLado;
			this.punto(v, nx, ny, i, a, unoOpaco);
			this.punto(v, nx, ny, i, b, otroOpaco);
			this.punto(v, nx, ny, i + 1, b, otroOpaco);
			this.punto(v, nx, ny, i + 1, a, unoOpaco);
		}

		private void punto(VertexConsumer v, float[] nx, float[] ny, int i, float lado, int opaco) {
			float d = lado * (this.suave > 0 ? this.grosor[i] / 2 + (opaco == 1 ? -this.suave / 2 : this.suave / 2) : opaco == 1 ? 0 : this.grosor[i] / 2);
			v.addVertexWith2DPose(this.pose, this.x[i] + nx[i] * d, this.y[i] + ny[i] * d).setColor(opaco == 1 ? this.color[i] : this.color[i] & 0xFFFFFF);
		}

		@Override
		public RenderPipeline pipeline() {
			return RenderPipelines.GUI;
		}

		@Override
		public TextureSetup textureSetup() {
			return TextureSetup.noTexture();
		}

		@Override
		public ScreenRectangle bounds() {
			float x0 = Float.MAX_VALUE, y0 = Float.MAX_VALUE, x1 = -Float.MAX_VALUE, y1 = -Float.MAX_VALUE;
			for (int i = 0; i < this.x.length; i++) {
				float g = this.grosor[i] / 2 + 1;
				x0 = Math.min(x0, this.x[i] - g);
				y0 = Math.min(y0, this.y[i] - g);
				x1 = Math.max(x1, this.x[i] + g);
				y1 = Math.max(y1, this.y[i] + g);
			}
			int a = (int) Math.floor(x0), b = (int) Math.floor(y0);
			ScreenRectangle todo = new ScreenRectangle(a, b, (int) Math.ceil(x1) - a, (int) Math.ceil(y1) - b).transformMaxBounds(this.pose);
			return this.scissorArea == null ? todo : this.scissorArea.intersection(todo);
		}
	}

	/** Un rectángulo redondeado de bordes suaves. Grosor 0: relleno; positivo: solo el borde; negativo: solo lo que queda fuera de las esquinas. */
	private record Forma(Matrix3x2fc pose, ScreenRectangle scissorArea, float x0, float y0, float x1, float y1, float radio, float grosor, float suave, int desde, int hasta, boolean derecha) implements GuiElementRenderState {
		@Override
		public void buildVertices(VertexConsumer v) {
			if (this.radio == 0) {
				this.punto(v, this.x0, this.y0, 1);
				this.punto(v, this.x0, this.y1, 1);
				this.punto(v, this.x1, this.y1, 1);
				this.punto(v, this.x1, this.y0, 1);
				return;
			}
			float r = Math.min(this.radio, Math.min(this.x1 - this.x0, this.y1 - this.y0) / 2);
			int n = 4 * (TRAMOS + 1);
			float[] cx = new float[n], cy = new float[n], dx = new float[n], dy = new float[n];
			// En el sentido que pide el juego: arriba a la izquierda, abajo a la izquierda, abajo a la derecha y arriba a la derecha.
			for (int e = 0; e < 4; e++) {
				for (int t = 0; t <= TRAMOS; t++) {
					int i = e * (TRAMOS + 1) + t;
					double a = -Math.PI / 2 - Math.PI / 2 * (e + t / (double) TRAMOS);
					cx[i] = e < 2 ? this.x0 + r : this.x1 - r;
					cy[i] = e == 0 || e == 3 ? this.y0 + r : this.y1 - r;
					dx[i] = (float) Math.cos(a);
					dy[i] = (float) Math.sin(a);
				}
			}
			float m = this.suave / 2;
			if (this.grosor < 0) {
				for (int i = 0; i < n; i++) {
					if (i % (TRAMOS + 1) == TRAMOS) {
						continue;
					}
					int e = i / (TRAMOS + 1), j = i + 1;
					float px = e < 2 ? this.x0 : this.x1, py = e == 0 || e == 3 ? this.y0 : this.y1;
					this.punto(v, px, py, 1);
					this.punto(v, cx[i] + dx[i] * (r + m), cy[i] + dy[i] * (r + m), 1);
					this.punto(v, cx[j] + dx[j] * (r + m), cy[j] + dy[j] * (r + m), 1);
					this.punto(v, px, py, 1);
					this.punto(v, px, py, 1);
					this.punto(v, cx[j] + dx[j] * (r + m), cy[j] + dy[j] * (r + m), 1);
					this.punto(v, cx[i] + dx[i] * (r + m), cy[i] + dy[i] * (r + m), 1);
					this.punto(v, px, py, 1);
					this.tira(v, cx, cy, dx, dy, i, j, r - m, 0, r + m, 1);
				}
				return;
			}
			float ex = (this.x0 + this.x1) / 2, ey = (this.y0 + this.y1) / 2;
			for (int i = 0; i < n; i++) {
				int j = (i + 1) % n;
				if (this.grosor == 0) {
					this.punto(v, ex, ey, 1);
					this.punto(v, cx[i] + dx[i] * (r - m), cy[i] + dy[i] * (r - m), 1);
					this.punto(v, cx[j] + dx[j] * (r - m), cy[j] + dy[j] * (r - m), 1);
					this.punto(v, ex, ey, 1);
				} else {
					this.tira(v, cx, cy, dx, dy, i, j, r - this.grosor - m, 0, r - this.grosor + m, 1);
					this.tira(v, cx, cy, dx, dy, i, j, r - this.grosor + m, 1, r - m, 1);
				}
				this.tira(v, cx, cy, dx, dy, i, j, r - m, 1, r + m, 0);
			}
		}

		private void tira(VertexConsumer v, float[] cx, float[] cy, float[] dx, float[] dy, int i, int j, float dentro, float a, float fuera, float b) {
			this.punto(v, cx[i] + dx[i] * dentro, cy[i] + dy[i] * dentro, a);
			this.punto(v, cx[i] + dx[i] * fuera, cy[i] + dy[i] * fuera, b);
			this.punto(v, cx[j] + dx[j] * fuera, cy[j] + dy[j] * fuera, b);
			this.punto(v, cx[j] + dx[j] * dentro, cy[j] + dy[j] * dentro, a);
		}

		private void punto(VertexConsumer v, float x, float y, float opaco) {
			float t = Math.clamp(this.derecha ? (x - this.x0) / (this.x1 - this.x0) : (y - this.y0) / (this.y1 - this.y0), 0, 1);
			int c = ARGB.srgbLerp(t, this.desde, this.hasta);
			v.addVertexWith2DPose(this.pose, x, y).setColor(ARGB.color(Math.round(ARGB.alpha(c) * opaco), c));
		}

		@Override
		public RenderPipeline pipeline() {
			return RenderPipelines.GUI;
		}

		@Override
		public TextureSetup textureSetup() {
			return TextureSetup.noTexture();
		}

		@Override
		public ScreenRectangle bounds() {
			int x = (int) Math.floor(this.x0 - 1), y = (int) Math.floor(this.y0 - 1);
			ScreenRectangle todo = new ScreenRectangle(x, y, (int) Math.ceil(this.x1 + 1) - x, (int) Math.ceil(this.y1 + 1) - y).transformMaxBounds(this.pose);
			return this.scissorArea == null ? todo : this.scissorArea.intersection(todo);
		}
	}
}
