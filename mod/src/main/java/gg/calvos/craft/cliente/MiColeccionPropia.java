package gg.calvos.craft.cliente;

import gg.calvos.craft.cliente.VentanaPropia.Boton;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.util.ARGB;
import net.minecraft.world.item.ItemStack;

/** «Mi colección»: a la izquierda, el propio jugador con su título, su gorro, su aura y lo que lleva a la espalda; a la derecha, los apartados, con lo que lleva de cada uno y cuánto ha reunido (juego/VentanaColeccion.java). */
final class MiColeccionPropia extends VitrinaPropia {
	private static final float ENTRE = 8;
	/** El color de un apartado del que no lleva nada. */
	private static final int APAGADO = 0xFF8C86C8;

	/** Lo que lleva a la espalda, cuando ya se ha dibujado. */
	private ItemStack objeto;

	MiColeccionPropia(VentanaPropia ventana, Map<String, String> marcas) {
		super(ventana, marcas);
	}

	private List<Boton> apartados() {
		return this.ventana.botones().stream().filter(b -> b.marcas.containsKey("apartado")).toList();
	}

	/** @return el de esa clase, si lleva algo de ella, o null */
	private static Boton lleva(List<Boton> l, String cual) {
		return l.stream().filter(b -> b.marcas.get("apartado").equals(cual) && b.marcas.containsKey("lleva")).findFirst().orElse(null);
	}

	private static int tono(Boton b) {
		return b == null || !b.marcas.containsKey("color") ? APAGADO : color(b);
	}

	@Override
	float[] pintar(Pintor p, Boton salida) {
		List<Boton> l = this.apartados();
		int w = Math.min(p.ancho - 32, ANCHO), h = Math.min(p.alto - 24, ALTO), izq = Math.clamp(Math.round(w * .42F), 310, 372);
		float x = Math.round((p.ancho - w) / 2F), y = Math.round((p.alto - h) / 2F), arriba = y + CAB + M, alto = h - CAB - 2 * M, dx = x + izq + 2 * M, dw = w - izq - 3 * M;
		VentanaPropia.tintar(Tinte.MORADO);
		VentanaPropia.marco(p, x, y, w, h);
		VentanaPropia.cabecera(p, x, y, w, CAB, "ciudad_c", 420, 52);
		VentanaPropia.bajoCabecera(p, x, y + CAB, w);
		this.cabecera(p, "coleccion", "Mi colección", x, y, w, l, salida);
		this.escena(p, x + M, arriba, izq, alto, l);
		float cada = (alto - (l.size() - 1) * ENTRE) / l.size();
		for (int i = 0; i < l.size(); i++) {
			this.tarjeta(p, l.get(i), dx, arriba + i * (cada + ENTRE), dw, cada);
		}
		return new float[] {x, y, w, h};
	}

	private void escena(Pintor p, float x, float y, float w, float h, List<Boton> l) {
		this.escena = new float[] {x, y, w, h};
		this.girar();
		Boton titulo = lleva(l, "titulos"), gorro = lleva(l, "gorros"), aura = lleva(l, "auras");
		Escenario.Aura a = aura == null ? null : Escenario.Aura.de(aura.marcas.get("lleva"));
		int luz = a != null ? a.color : tono(titulo);
		float bloque = Math.min(h / AurasPropias.ALTOS, w / AurasPropias.ANCHOS), medio = x + w / 2, pies = tarima(p, x, y, w, h, bloque, luz), vuelta = giro * (float) Math.PI / 180;
		sombra(p, medio, pies, bloque);
		if (a != null) {
			Escenario.aura(p, a, medio, pies, bloque, vuelta, false);
		}
		LocalPlayer yo = Minecraft.getInstance().player;
		float suNombre = 2.16F;
		if (yo != null) {
			AvatarRenderState s = con(yo, gorro == null ? null : gorro.marcas.get("gorro"));
			CapaEspalda.preparar(yo, s);
			if (!s.headItem.isEmpty()) { // Por encima del gorro, que el juego pone a un cuarto de bloque del cuello y a 0,625 de su tamaño.
				suNombre = Math.max(suNombre, .9375F * (1.75F + .625F * (float) s.headItem.getModelBoundingBox().maxY) + .24F);
			}
			this.personaje(p, s, x, y, w, h, medio, pies, bloque, AurasPropias.CABECEO, giro, true);
		}
		if (a != null) {
			Escenario.aura(p, a, medio, pies, bloque, vuelta, true);
		}
		letrero(p, titulo == null ? null : titulo.marcas.get("dice"), tono(titulo), medio, Math.max(y + 20, pies - suNombre * bloque), w - 24);
		if (Math.abs(giro) < 1) {
			String t = "Arrastra para girar";
			p.texto("fina_12", t, medio - p.mide("fina_12", t) / 2F, y + h - 9, 0x90FFFFFF);
		}
		enmarcar(p, x, y, w, h, luz);
	}

	/** Un apartado: su figura, lo que lleva de él y cuánto ha reunido. */
	private void tarjeta(Pintor p, Boton b, float x, float y, float w, float h) {
		b.visible = true;
		this.ventana.colocar(b, x, y, w, h);
		boolean lleva = b.marcas.containsKey("lleva");
		int color = tono(b);
		float baja = 1.5F * b.hundido, medio = y + baja + h / 2, lado = Math.min(50, h - 14);
		p.caja(x, y + 2, w, h, 11, 0x70000000);
		p.caja(x, y + baja, w, h - baja, 11, ARGB.srgbLerp((lleva ? .22F : .10F) + .12F * b.sobre, VentanaPropia.CARTA, color), ARGB.srgbLerp((lleva ? .08F : .03F) + .08F * b.sobre, VentanaPropia.HUNDIDA, color), false);
		p.caja(x + 9, y + baja + 1, w - 18, 1, 0, 0x30FFFFFF);
		p.figura(b.marcas.get("apartado"), x + 11, medio - lado / 2 - 1.5F * b.sobre, Math.round(lado));
		// A la derecha, la flecha y cuánto ha reunido; entre medias, el dibujo de lo que lleva.
		float[] va = avance(b);
		float fin = x + w - 30, bw = 84, tx = x + 11 + lado + 12;
		String van = Math.round(va[0]) + " de " + b.marcas.get("todos");
		p.texto("gruesa_13", van, fin - p.mide("gruesa_13", van), medio - 1, VentanaPropia.BLANCO);
		barra(p, fin - bw, medio + 7, bw, 5, va[0] / va[1], va[0] >= va[1] ? VentanaPropia.VERDE : VentanaPropia.ORO);
		p.icono("siguiente", x + w - 15 + 2 * b.sobre, medio, 12, ARGB.srgbLerp(b.sobre, 0x90FFFFFF, 0xFFFFFFFF));
		float dibujo = Math.min(72, h * 1.05F), libre = fin - bw - 12 - tx;
		if (lleva) {
			float cx = fin - bw - 12 - dibujo / 2;
			int halo = Math.round(dibujo * 1.5F);
			p.imagenDe("escena/brillo", cx - halo / 2F, medio - halo / 2F, halo, halo, ARGB.color(Math.round(80 + 60 * b.sobre), color));
			if (b.marcas.get("apartado").equals("objetos")) {
				this.objeto = this.objeto == null ? suObjeto(b) : this.objeto;
				p.objeto(this.objeto, cx, medio - 1.5F * b.sobre, Math.round(h - 12));
			} else {
				DibujoDePieza.pintar(p, b.marcas.get("lleva"), b.marcas.get("apartado").equals("entradas"), cx, medio - 1.5F * b.sobre, dibujo, h - 10, 0xFFFFFFFF);
			}
			libre -= dibujo + 8;
		}
		p.desde("gruesa_18", nombre(b), tx, medio - 1, libre, 0xFFFFFFFF);
		p.matizado("fina_12", b.marcas.get("dice"), tx, medio + 16, libre, lleva ? color : VentanaPropia.ACOMPANA);
		p.borde(x, y + baja, w, h - baja, 11, 1, ARGB.srgbLerp(b.sobre, ARGB.srgbLerp(lleva ? .35F : .12F, VentanaPropia.FILO, color), 0xFFFFFFFF));
	}
}
