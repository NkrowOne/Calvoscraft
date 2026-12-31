package gg.calvos.craft.cliente;

import com.mojang.blaze3d.platform.InputConstants;
import gg.calvos.craft.mixin.EditBoxAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;
import net.minecraft.util.Util;

/** Donde se escribe en el mapa: el texto lo lleva una casilla del juego que no está en la pantalla, y aquí se dibuja como las de VentanaPropia. */
final class Campo {
	static final int ALTO = 32;
	private static final int AIRE = 10;
	private final EditBox caja;
	private String pista;
	private float x, y, w, corrida;
	private int[] sitios = {0};

	Campo(String pista, String texto, int largo) {
		this.pista = pista;
		this.caja = new EditBox(Minecraft.getInstance().font, 200, 20, Component.literal(pista));
		this.caja.setMaxLength(largo);
		this.caja.setValue(texto);
	}

	String texto() {
		return this.caja.getValue().strip();
	}

	void pista(String pista) {
		this.pista = pista;
	}

	void vaciar() {
		this.caja.setValue("");
	}

	boolean activo() {
		return this.caja.isFocused();
	}

	void activar(boolean si) {
		this.caja.setFocused(si);
	}

	/** @return si estaba dentro */
	boolean pulsar(float rx, float ry, boolean doble) {
		boolean dentro = rx >= this.x && rx < this.x + this.w && ry >= this.y && ry < this.y + ALTO;
		this.activar(dentro);
		if (dentro && doble) {
			this.caja.moveCursorToEnd(false);
			this.caja.setHighlightPos(0);
		} else if (dentro) {
			this.apuntar(rx, false);
		}
		return dentro;
	}

	/** Lleva el cursor a la letra más cercana. */
	void apuntar(float rx, boolean seleccionar) {
		float en = rx - this.x - AIRE + this.corrida;
		int n = 0;
		while (n < this.sitios.length - 1 && en > (this.sitios[n] + this.sitios[n + 1]) / 2F) {
			n++;
		}
		this.caja.moveCursorTo(n, seleccionar);
	}

	/** Con el cursor dentro, las teclas son para escribir. Esc e Intro, para la ventana. */
	boolean tecla(KeyEvent e) {
		return this.activo() && e.key() != InputConstants.KEY_ESCAPE && !intro(e) && this.caja.keyPressed(e);
	}

	boolean letra(CharacterEvent e) {
		return this.activo() && this.caja.charTyped(e);
	}

	static boolean intro(KeyEvent e) {
		return e.key() == InputConstants.KEY_RETURN || e.key() == InputConstants.KEY_NUMPADENTER;
	}

	void pintar(Pintor p, float x, float y, float w, boolean mal) {
		this.x = x;
		this.y = y;
		this.w = w;
		boolean foco = this.activo();
		p.caja(x, y, w, ALTO, 8, 0xFF0B1226);
		p.borde(x, y, w, ALTO, 8, 1.5F, mal ? VentanaPropia.CORAL : foco ? VentanaPropia.BARRA : VentanaPropia.LINEA);
		String t = this.caja.getValue();
		this.sitios = new int[t.length() + 1];
		for (int i = 1; i <= t.length(); i++) {
			this.sitios[i] = p.mide("fina_12", t.substring(0, i));
		}
		float cabe = w - 2 * AIRE, cursor = this.sitios[Math.min(this.caja.getCursorPosition(), t.length())];
		this.corrida = Math.max(0, Math.min(Math.clamp(this.corrida, Math.max(0, cursor - cabe), cursor), this.sitios[t.length()] - cabe + 2));
		float inicio = x + AIRE - this.corrida;
		p.recortar(x + AIRE - 2, y, cabe + 4, ALTO);
		int otro = Math.min(((EditBoxAccessor) this.caja).calvoscraft$marcado(), t.length());
		if (foco && this.sitios[otro] != cursor) {
			float a = Math.min(cursor, this.sitios[otro]), b = Math.max(cursor, this.sitios[otro]);
			p.caja(inicio + a, y + 7, b - a, ALTO - 14, 2, 0xFF2F65AE);
		}
		if (t.isEmpty()) {
			p.texto("fina_12", p.recortar("fina_12", this.pista, cabe), inicio, y + ALTO / 2F + 4, ARGB.color(foco ? 150 : 255, VentanaPropia.APAGADO));
		}
		p.texto("fina_12", t, inicio, y + ALTO / 2F + 4, VentanaPropia.BLANCO);
		if (foco && Util.getMillis() / 500 % 2 == 0) {
			p.caja(inicio + cursor, y + 8, 1, ALTO - 16, 0, VentanaPropia.BLANCO);
		}
		p.sinRecortar();
	}
}
