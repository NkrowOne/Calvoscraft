package gg.calvos.craft.cliente;

import gg.calvos.craft.cliente.VentanaPropia.Boton;
import java.util.List;
import java.util.Map;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;

/** «Muebles» (juego/MenuMuebles.java), los del modo creativo. El índice, el buscador y la lista son los de las recetas; a la derecha, el mueble en su tarima, en qué otros colores está y los botones para cogerlo. */
final class MueblesPropios extends RecetasPropias {
	private static final float PORTADA = 58, BOTON = 42, ROTULO = 22, MUESTRA = 38, ENTRE = 3;
	/** Las muestras de color que van en una fila antes de hacer otra, y las filas que caben. */
	private static final int EN_FILA = 8, FILAS = 3;

	private Boton uno, varios;

	MueblesPropios(VentanaPropia ventana, Map<String, String> marcas) {
		super(ventana, marcas, "Busca un mueble");
	}

	@Override
	void preparar() {
		super.preparar();
		if (this.uno == null) {
			this.uno = this.nuevo("Coger uno", () -> this.tocar("coger", 0));
			this.varios = this.nuevo("Coger " + this.cuanto("monton"), () -> this.tocar("coger", 1));
		}
	}

	@Override
	String figura() {
		return "cama";
	}

	@Override
	String paisaje() {
		return "barrio_c";
	}

	@Override
	String titulo() {
		return "Muebles";
	}

	@Override
	String frase() {
		return this.lista.isEmpty() ? "Busca un mueble o elige un apartado." : "Son gratis en el modo creativo. Haz doble clic en uno para cogerlo.";
	}

	@Override
	float primera() {
		return 0;
	}

	@Override
	String[] nada() {
		return new String[] {"spyglass", "No hay ningún mueble así", "Prueba con una palabra más corta o elige un apartado."};
	}

	/** El segundo clic de un doble clic cae en el que ya está elegido. */
	@Override
	boolean alPulsar(Boton b) {
		if (b.marcas.containsKey("este")) {
			this.tocar("coger", 0);
			return true;
		}
		return super.alPulsar(b);
	}

	/** La foto de la estancia, con su nombre. */
	@Override
	float cabeza(Pintor p, float x, float y, float w) {
		String foto = this.marcas.get("foto");
		if (foto == null || !Fotos.hay(foto)) {
			return super.cabeza(p, x, y, w);
		}
		float bx = x + 5, by = y + 5, bw = w - 10;
		p.caja(bx, by, bw, PORTADA, 8, ARGB.srgbLerp(.55F, VentanaPropia.HUNDIDA, VentanaPropia.OTRO2), VentanaPropia.HUNDIDA, false);
		p.foto(foto, bx + bw * .26F, by, bw * .74F, PORTADA, 8, bx + bw * .60F, bx + bw * .66F, 1);
		p.borde(bx, by, bw, PORTADA, 8, 1, ARGB.srgbLerp(.5F, VentanaPropia.LINEA, VentanaPropia.OTRO));
		p.contorno("gruesa_18", this.marcas.get("lista"), bx + 11 + p.mide("gruesa_18", this.marcas.get("lista")) / 2F, by + 25, 1.4F, VentanaPropia.BLANCO);
		Parrafo.enLinea(p, "fina_10", this.marcas.get("ayuda"), bx + 11, by + 42, bw * .52F, VentanaPropia.ACOMPANA, this.ventana.lleva());
		String t = this.cuantos();
		float mide = p.mide("gruesa_10", t) + 14;
		p.caja(bx + bw - mide - 5, by + PORTADA - 21, mide, 16, 8, 0xB0081024);
		p.texto("gruesa_10", t, bx + bw - mide + 2, by + PORTADA - 9.5F, VentanaPropia.BLANCO);
		return PORTADA + 7;
	}

	@Override
	void ficha(Pintor p, float x, float y, float w, float h) {
		if (!this.hay("objeto")) {
			VentanaPropia.hueco(p, x, y, w, h);
			p.objeto(VentanaPropia.objeto("red_bed"), x + w / 2, y + h * .40F, 74, 0xFF8A8898);
			p.centrado("gruesa_13", "Aquí verás el mueble", x + w / 2, y + h * .40F + 62, w - 24, VentanaPropia.ACOMPANA);
			return;
		}
		Parrafo.enLinea(p, "gruesa_18", this.marcas.get("objeto"), x + 2, y + 18, w - 4, VentanaPropia.BLANCO, this.ventana.lleva());
		String de = this.marcas.get("de"), cuales = this.hay("cuales") ? "En " + this.marcas.get("cuales") : "";
		float mide = p.mide("gruesa_10", de);
		p.texto("gruesa_10", de, x + 2, y + 36.5F, VentanaPropia.ORO);
		if (!cuales.isEmpty()) {
			p.desde("fina_10", "· " + cuales, x + 7 + mide, y + 36.5F, w - mide - 12, VentanaPropia.ACOMPANA);
		}
		int son = this.otros.size(), filas = Mth.clamp(Mth.positiveCeilDiv(son, EN_FILA), 1, FILAS), columnas = Mth.positiveCeilDiv(son, filas);
		float lado = son == 0 ? 0 : Math.min(MUESTRA, (w - 16 + ENTRE) / columnas - ENTRE), muestras = son == 0 ? 0 : ROTULO + filas * (lado + ENTRE) + 6;
		float ly = y + NOMBRE, alto = h - NOMBRE - BOTON - 8 - (son == 0 ? 0 : muestras + 6);
		this.escena(p, x, ly, w, alto);
		ly += alto + 6;
		if (son > 0) {
			this.muestras(p, x, ly, w, muestras, lado, columnas);
		}
		int monton = this.cuanto("monton");
		float by = y + h - BOTON, ancho = monton > 1 ? Math.round((w - 8) * .58F) : w;
		this.accion(p, this.uno, "ORO Coger uno", x, by, ancho, BOTON);
		if (monton > 1) {
			this.accion(p, this.varios, "OTRO Coger " + monton, x + ancho + 8, by, w - ancho - 8, BOTON);
		}
	}

	/** El mueble en la tarima, que se puede girar. */
	private void escena(Pintor p, float x, float y, float w, float h) {
		float ancha = Math.min(w * .66F, h * .95F), bloque = ancha / TARIMA, medio = x + w / 2, pies = y + h - 20 - ancha * .19F;
		this.escena = new float[] {x, y, w, h};
		int luz = this.luz(VentanaPropia.OTRO);
		fondo(p, "barrio", .72F, x, y, w, h, medio, y + h * .70F, pies, bloque * 1.2F, luz);
		podio(p, medio, pies, bloque, luz);
		Boton b = this.otros.stream().filter(q -> q.marcas.containsKey("este")).findFirst().orElse(this.elegida);
		if (b != null) {
			this.posar(p, b, List.of(), x + 1, y + 1, w - 2, h - 2, medio, pies, bloque * 1.15F, pies - y - 16);
		}
		enmarcar(p, x, y, w, h, luz);
		int lleva = this.cuanto("lleva");
		if (lleva > 0) {
			String t = "Llevas " + lleva;
			float mide = p.mide("gruesa_10", t) + 16;
			p.caja(x + w - mide - 8, y + 8, mide, 18, 9, 0xB0081024);
			p.texto("gruesa_10", t, x + w - mide, y + 20.5F, VentanaPropia.VERDE);
		}
	}

	/** Los demás colores o maderas del mismo mueble. */
	private void muestras(Pintor p, float x, float y, float w, float h, float lado, int columnas) {
		VentanaPropia.hueco(p, x, y, w, h);
		p.texto("gruesa_10", "Elige entre " + this.marcas.get("cuales"), x + 11, y + 15, VentanaPropia.BLANCO);
		float izq = x + (w - columnas * (lado + ENTRE) + ENTRE) / 2;
		for (int pasada = 0; pasada < 2; pasada++) { // La elegida sale por delante de las demás.
			for (int k = 0; k < this.otros.size(); k++) {
				Boton b = this.otros.get(k);
				if (b.marcas.containsKey("este") == (pasada == 1)) {
					this.casilla(p, b, this.objeto(b), izq + k % columnas * (lado + ENTRE), y + ROTULO + k / columnas * (lado + ENTRE), lado, true);
				}
			}
		}
	}
}
