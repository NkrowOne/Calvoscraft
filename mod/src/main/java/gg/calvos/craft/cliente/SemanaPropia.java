package gg.calvos.craft.cliente;

import gg.calvos.craft.cliente.VentanaPropia.Boton;
import java.util.List;
import java.util.Map;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;

/** Las misiones semanales (juego/MenuPerfil.java): a la izquierda, quien las propone esta semana y lo que se gana al completarla; a la derecha, las cinco. Las que se hacen en un sitio llevan hasta él. */
final class SemanaPropia extends MenuPropio {
	private static final float TITULO = 23, ENTRE = 7, PREMIO = 148;

	private final int color;
	private final AvatarRenderState vecino;
	private final ItemStack tirada = objeto("premio_tirada"), tragaperras = objeto("premio_tragaperras");

	SemanaPropia(VentanaPropia ventana, Map<String, String> marcas) {
		super(ventana, marcas);
		this.color = 0xFF000000 | this.cuanto("color");
		this.vecino = vecino(marcas.get("quien"));
	}

	@Override
	boolean alPulsar(Boton b) {
		if (b.marcas.containsKey("va")) {
			this.tocar(b.marcas.get("pieza"), 0);
		}
		return true;
	}

	@Override
	float[] dibujar(Pintor p, Boton salida) {
		int w = Math.min(p.ancho - 32, ANCHO), h = Math.min(p.alto - 24, ALTO), izq = Math.clamp(Math.round(w * .36F), 276, 330);
		float x = Math.round((p.ancho - w) / 2F), y = Math.round((p.alto - h) / 2F), arriba = y + CAB + M, alto = h - CAB - 2 * M, dx = x + izq + 2 * M, dw = w - izq - 3 * M;
		VentanaPropia.tintar(Tinte.AZUL);
		VentanaPropia.marco(p, x, y, w, h);
		VentanaPropia.cabecera(p, x, y, w, CAB, "barrio_c", 420, 52);
		VentanaPropia.bajoCabecera(p, x, y + CAB, w);
		this.cabecera(p, "vecinos", VentanaPropia.plano(this.ventana.getTitle()), this.marcas.get("resumen"), x, y, w, salida);
		this.girar();
		this.escena(p, x + M, arriba, izq, alto - PREMIO - 10);
		this.premio(p, x + M, arriba + alto - PREMIO, izq, PREMIO);
		String quedan = this.marcas.get("quedan");
		float an = p.mide("fina_12", quedan);
		VentanaPropia.seccion(p, "Esta semana", dx, arriba + 12, dw - an - 10);
		p.texto("fina_12", quedan, dx + dw - an, arriba + 12, VentanaPropia.SUAVE);
		List<Boton> l = this.piezas();
		float cada = (alto - TITULO - ENTRE * (l.size() - 1)) / l.size();
		for (int i = 0; i < l.size(); i++) {
			this.tarea(p, l.get(i), dx, arriba + TITULO + i * (cada + ENTRE), dw, cada);
		}
		return new float[] {x, y, w, h};
	}

	private void escena(Pintor p, float x, float y, float w, float h) {
		this.escena = new float[] {x, y, w, h};
		float medio = x + w * .74F, bloque = Math.min(h * .50F, w * .34F), pies = y + h + .58F * bloque;
		ciudad(p, x, y, w, h, medio, y + h * .78F, pies, bloque, this.color);
		if (this.vecino != null) {
			this.personaje(p, this.vecino, medio - 1.2F * bloque, y, 2.4F * bloque, h, medio, pies, bloque, 0, this.vuelta() - 14, true);
		}
		this.bocadillo(p, this.marcas.get("habla"), x + 12, y + 12, medio - .58F * bloque - 12 - x, h - 24, medio, pies - 1.45F * bloque);
		enmarcar(p, x, y, w, h, this.color);
	}

	/** Lo que se gana al completar la semana, y cuánto falta. */
	private void premio(Pintor p, float x, float y, float w, float h) {
		VentanaPropia.hueco(p, x, y, w, h);
		boolean completa = this.hay("completa");
		int bastan = this.cuanto("bastan"), van = Math.min(this.cuanto("van"), bastan), faltan = bastan - van;
		p.texto("gruesa_15", completa ? "Semana completa" : "Recompensa semanal", x + 14, y + 25, completa ? VentanaPropia.VERDE : VentanaPropia.BLANCO);
		String cuantas = van + " de " + bastan;
		p.texto("gruesa_13", cuantas, x + w - 14 - p.mide("gruesa_13", cuantas), y + 25, completa ? VentanaPropia.VERDE : VentanaPropia.ORO);
		// Un tramo por misión.
		float cada = (w - 28 - 5 * (bastan - 1)) / bastan, late = .5F + .5F * Mth.sin(Util.getMillis() / 320F);
		for (int i = 0; i < bastan; i++) {
			float cx = x + 14 + i * (cada + 5);
			p.caja(cx, y + 35, cada, 8, 4, 0x80060A1C);
			if (i < van) {
				p.caja(cx, y + 35, cada, 8, 4, completa ? 0xFF8BF0A8 : 0xFFFFE08A, completa ? VentanaPropia.VERDE : VentanaPropia.ORO, false);
			} else if (i == van) {
				p.borde(cx, y + 35, cada, 8, 4, 1, ARGB.srgbLerp(late, 0x70FFCC4D, 0xFFFFE9A8));
			}
		}
		p.desde("fina_12", completa ? "Ya la has recibido." : faltan == 1 ? "Te falta una misión." : "Te faltan " + faltan + " misiones.", x + 14, y + 61, w - 28, VentanaPropia.SUAVE);
		float an = (w - 24 - 2 * 7) / 3, cy = y + 71, alto = h - 83;
		this.celda(p, null, "Monedas", "+" + this.cuanto("extra"), x + 12, cy, an, alto);
		this.celda(p, this.tirada, "Calvomática", this.cuanto("tiradas") + " tiradas", x + 12 + an + 7, cy, an, alto);
		this.celda(p, this.tragaperras, "Tragaperras", this.cuanto("tragaperras") + " tiradas", x + 12 + 2 * (an + 7), cy, an, alto);
	}

	/** @param dibujo el suyo, o null si son monedas */
	private void celda(Pintor p, ItemStack dibujo, String que, String cuanto, float x, float y, float w, float h) {
		boolean suya = this.hay("completa");
		p.caja(x, y, w, h, 8, 0x48060A1C);
		p.borde(x, y, w, h, 8, 1, suya ? 0x9058C47A : 0x30FFCC4D);
		int halo = Math.round(h * 1.1F);
		float medio = x + w / 2;
		p.imagenDe("escena/brillo", medio - halo / 2F, y + 16 - halo / 2F, halo, halo, ARGB.color(70, VentanaPropia.ORO));
		if (dibujo == null) {
			Monedas.fijas(p, this.cuanto("extra"), medio + Monedas.todo(this.cuanto("extra"), 20) / 2, y + 34, 20);
		} else {
			p.objeto(dibujo, medio, y + 18, 30);
			p.centrado("gruesa_10", cuanto, medio, y + h - 18, w - 8, VentanaPropia.BLANCO);
		}
		p.centrado("fina_10", que, medio, y + h - 7, w - 8, VentanaPropia.SUAVE);
	}

	private void tarea(Pintor p, Boton b, float x, float y, float w, float h) {
		b.visible = true;
		this.ventana.colocar(b, x, y, w, h);
		Map<String, String> m = b.marcas;
		boolean hecha = m.containsKey("hecha"), va = m.containsKey("va");
		float s = va ? b.sobre : 0, k = va ? 2 * b.hundido : 0, medio = y + (h - 3) / 2 + k, lado = Math.min(44, h - 14);
		VentanaPropia.tarjeta(p, x, y, w, h, VentanaPropia.CARTA, VentanaPropia.CARTA2, VentanaPropia.FILO, s, va ? b.hundido : 0);
		hueco(p, x + 9, medio - lado / 2, lado, s, true);
		p.objeto(this.objeto(b), x + 9 + lado / 2, medio, Math.round(lado * (.74F + .05F * s)));
		if (hecha) {
			p.caja(x + lado - 4, medio + lado / 2 - 12, 16, 16, 8, 0xFF1E7A43);
			p.borde(x + lado - 4, medio + lado / 2 - 12, 16, 16, 8, 1, 0xFF9AF0B4);
			p.icono("hecho", x + lado + 4, medio + lado / 2 - 4, 9, 0xFFFFFFFF);
		}
		// Lo que paga, todo en la misma columna; si lleva a algún sitio, con su flecha.
		float der = x + w - 12;
		if (va) {
			p.icono("siguiente", der - 4 + 2 * s, medio, 11, ARGB.srgbLerp(s, VentanaPropia.SUAVE, VentanaPropia.BLANCO));
		}
		der -= 18;
		String paga = hecha ? "Cobrada" : "¤" + m.get("paga");
		float an = p.mide("gruesa_13", paga) + 20;
		p.caja(der - an, medio - 13, an, 26, 7, hecha ? 0xFF173A28 : 0x96060A1C);
		p.borde(der - an, medio - 13, an, 26, 7, 1, hecha ? 0x8058C47A : 0x30FFFFFF);
		p.texto("gruesa_13", paga, der - an + 10, medio + 4.8F, hecha ? VentanaPropia.VERDE : VentanaPropia.ORO);
		der -= an + 12;
		float tx = x + lado + 21, cabe = der - tx;
		String de = m.get("de").equals("grupo") ? "En grupo" : m.get("de").equals("todos") ? "Entre todos" : null;
		float chapa = de == null ? 0 : p.mide("gruesa_10", de) + 14;
		float nombre = Math.min(p.mide("gruesa_13", nombre(b)), cabe - chapa - (de == null ? 0 : 8));
		p.desde("gruesa_13", nombre(b), tx, medio - 11, nombre + 1, VentanaPropia.BLANCO);
		if (de != null) {
			boolean grupo = de.equals("En grupo");
			p.caja(tx + nombre + 8, medio - 23, chapa, 16, 8, grupo ? 0xFF7A3F86 : 0xFF2C6B58);
			p.texto("gruesa_10", de, tx + nombre + 15, medio - 11.5F, grupo ? 0xFFF6D3FF : 0xFFC9FFE6);
		}
		Parrafo.enLinea(p, "fina_12", b.ayuda == null ? "" : b.ayuda, tx, medio + 4, cabe, VentanaPropia.SUAVE, this.ventana.lleva());
		if (hecha) {
			p.texto("gruesa_10", "Completada", tx, medio + 20, VentanaPropia.VERDE);
		} else {
			avance(p, m, tx, medio + 20, cabe);
		}
	}
}
