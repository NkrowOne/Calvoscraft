package gg.calvos.craft.cliente;

import com.mojang.blaze3d.platform.cursor.CursorTypes;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;
import net.minecraft.util.Util;

/** Un botón de nuestros menús a pantalla completa. Se coloca y se dibuja en las unidades de {@link Pintor}; el foco con el teclado, el sonido y la narración son los del juego. */
final class BotonPropio extends AbstractButton {
	/** El principal, uno normal, el que se sale de algún sitio, una tarjeta con su figura encima del nombre, un aviso con lo que hace escrito a la derecha, y solo las letras. */
	enum Clase { DORADO, NORMAL, SALIR, TARJETA, AVISO, LETRAS }

	private static final int PELIGRO = 0xFF7A3040, PELIGRO2 = 0xFF552232;

	private final Clase clase;
	private final String nombre, figura;
	/** La tecla que hace lo mismo, o vacío. */
	private final Supplier<String> tecla;
	private final Runnable que;
	/** Cuándo se puede pulsar, si cambia con la ventana abierta. */
	BooleanSupplier sirve = () -> true;
	/** Una segunda línea, más pequeña, o vacío. */
	Supplier<String> frase = () -> "";
	private float x, y, w, h;
	/** Si lo coloca una pantalla del juego, en sus puntos, y no {@link #colocar}. */
	private boolean enPuntos;
	/** Cuánto está encendido y hundido, de 0 a 1. */
	private float sobre;
	private long antes = Util.getMillis();

	BotonPropio(Clase clase, String nombre, String figura, Supplier<String> tecla, Runnable que) {
		super(0, 0, 0, 0, Component.literal(nombre));
		this.clase = clase;
		this.nombre = nombre;
		this.figura = figura;
		this.tecla = tecla;
		this.que = que;
	}

	void colocar(float x, float y, float w, float h, float unidad) {
		this.x = x;
		this.y = y;
		this.w = w;
		this.h = h;
		this.setRectangle(Math.round(w * unidad), Math.round(h * unidad), Math.round(x * unidad), Math.round(y * unidad));
	}

	/** Uno para una pantalla de Minecraft, que lo pone donde quiera. */
	static BotonPropio enPuntos(Clase clase, String nombre, int ancho, int alto, Runnable que) {
		BotonPropio b = new BotonPropio(clase, nombre, null, () -> "", que);
		b.setSize(ancho, alto);
		b.enPuntos = true;
		return b;
	}

	@Override
	protected void extractContents(GuiGraphicsExtractor g, int raton, int altura, float a) {
		if (this.enPuntos) {
			float u = Pintor.Medida.ahora().unidad();
			this.x = this.getX() / u;
			this.y = this.getY() / u;
			this.w = this.getWidth() / u;
			this.h = this.getHeight() / u;
		}
		long ahora = Util.getMillis();
		boolean encima = this.isHoveredOrFocused() && this.active;
		this.sobre = Math.clamp(this.sobre + (encima ? 1 : -1) * (ahora - this.antes) / 110F, 0, 1);
		this.antes = ahora;
		Pintor p = new Pintor(g);
		p.alfa = this.active ? this.alpha : .45F * this.alpha;
		switch (this.clase) {
			case DORADO -> VentanaPropia.dorado(p, this.x, this.y, this.w, this.h, this.sobre, 0);
			case NORMAL, AVISO -> VentanaPropia.macizo(p, this.x, this.y, this.w, this.h, VentanaPropia.OTRO, VentanaPropia.OTRO2, VentanaPropia.FILO_BOTON, this.sobre, 0);
			case SALIR -> VentanaPropia.macizo(p, this.x, this.y, this.w, this.h, PELIGRO, PELIGRO2, 0xFFC46A78, this.sobre, 0);
			case TARJETA -> VentanaPropia.tarjeta(p, this.x, this.y, this.w, this.h, VentanaPropia.CARTA, VentanaPropia.CARTA2, VentanaPropia.BARRA, this.sobre, 0);
			case LETRAS -> p.texto("fina_12", this.nombre, this.x, this.y + this.h / 2 + 4, ARGB.srgbLerp(this.sobre, 0xB8FFFFFF, 0xFFFFFFFF));
		}
		String t = this.tecla.get();
		if (this.clase == Clase.TARJETA) {
			this.tarjeta(p, t);
		} else if (this.clase == Clase.AVISO) {
			this.aviso(p, t);
		} else if (this.clase != Clase.LETRAS) {
			this.enLinea(p, t);
		}
		p.fin();
		if (this.isHovered() && this.active) {
			g.requestCursor(CursorTypes.POINTING_HAND);
		}
	}

	private void tarjeta(Pintor p, String t) {
		float lado = Math.min(64, this.h - 34), cx = this.x + this.w / 2;
		VentanaPropia.posada(p, this.figura, cx, this.y + 9 + lado / 2, lado, this.sobre);
		p.centrado("gruesa_13", this.nombre, cx, this.y + this.h - 14, this.w - 12, VentanaPropia.BLANCO);
		if (!t.isEmpty()) {
			float ancho = Math.max(17, p.mide("gruesa_10", t) + 10);
			tecla(p, t, this.x + this.w - ancho - 7, this.y + 7, ancho);
		}
	}

	private void aviso(Pintor p, String t) {
		float medio = this.y + (this.h - 3) / 2, w = p.mide("gruesa_13", t) + 20, x = this.x + this.w - w - 6;
		p.figura(this.figura, this.x + 9, medio - 12, 24);
		p.desde("gruesa_13", this.nombre, this.x + 42, medio + 4.5F, x - this.x - 50, 0xFFFFFFFF);
		p.caja(x, medio - 10.5F, w, 21, 6, 0xFFFFDC7C, 0xFFF2AE38, false);
		p.centrado("gruesa_13", t, x + w / 2, medio + 4.5F, w, VentanaPropia.TINTA);
	}

	private void enLinea(Pintor p, String t) {
		boolean oro = this.clase == Clase.DORADO;
		int tinta = oro ? VentanaPropia.TINTA : 0xFFFFFFFF, lado = this.figura == null ? 0 : 28;
		String frase = this.frase.get(), letra = this.h < 36 ? "gruesa_13" : oro ? this.h > 52 ? "gruesa_21" : "gruesa_18" : "gruesa_15";
		float ancho = p.mide(letra, this.nombre) + (lado == 0 ? 0 : lado + 8), tx = this.x + (this.w - ancho) / 2, medio = this.y + (this.h - 3) / 2;
		if (!frase.isEmpty()) {
			p.centrado("fina_12", frase, this.x + this.w / 2, medio + 19, this.w - 24, oro ? 0xFF6B4713 : VentanaPropia.ACOMPANA);
			medio -= 7;
		}
		if (lado > 0) {
			p.figura(this.figura, tx, medio - lado / 2F, lado);
			tx += lado + 8;
		}
		p.texto(letra, this.nombre, tx, medio + (this.h < 36 ? 4.5F : oro ? 6.5F : 5.5F), tinta);
		if (!t.isEmpty()) {
			float w = p.mide("gruesa_10", t) + 12, x = this.x + this.w - w - 12;
			if (oro) {
				p.caja(x, medio - 9, w, 18, 5, 0x33402000);
				p.centrado("gruesa_10", t, x + w / 2, medio + 3.5F, w, 0xFF6B4713);
			} else {
				tecla(p, t, x, medio - 8.5F, w);
			}
		}
	}

	/** Una tecla dibujada. */
	static void tecla(Pintor p, String t, float x, float y, float w) {
		p.caja(x, y + 1.5F, w, 16, 5, 0x80060C1C);
		p.caja(x, y, w, 15.5F, 5, ARGB.srgbLerp(.25F, VentanaPropia.CARTA2, 0xFFFFFFFF), VentanaPropia.CARTA2, false);
		p.borde(x, y, w, 15.5F, 5, 1, 0x50FFFFFF);
		p.centrado("gruesa_10", t, x + w / 2, y + 11.2F, w - 4, VentanaPropia.BLANCO);
	}

	@Override
	public void onPress(InputWithModifiers i) {
		this.que.run();
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput o) {
		this.defaultButtonNarrationText(o);
	}
}
