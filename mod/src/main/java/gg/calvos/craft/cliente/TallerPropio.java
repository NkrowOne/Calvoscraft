package gg.calvos.craft.cliente;

import gg.calvos.craft.cliente.VentanaPropia.Boton;
import gg.calvos.craft.juego.Texto;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;

/**
 * El Taller de Roque (juego/MenuTaller.java). A la izquierda, lo que se ha puesto sobre el yunque, cómo está y lo que se puede hacer con ello; a la derecha, lo que se lleva encima y los encantamientos que admite.
 * Con los encantamientos pasa como en las tiendas: señalar enseña, pulsar elige, y otro clic o el botón hacen la mejora.
 */
final class TallerPropio extends TiendaPropia {
	private static final float FICHA = 158, CELDA = 36, ENTRE = 4, CARTA = 42, AIRE = 6, PIE = 50, TITULO = 24;
	/** De qué color son los encantamientos: el de los libros encantados. */
	private static final int MAGIA = 0xFF9A5CE0;

	/** Lo bajado en cada lista. Cada vez que el servidor contesta la ventana es otra. */
	private static float objetos, encantos;
	/** Sobre qué se ha trabajado la última vez: con otro, la lista de encantamientos empieza por arriba. */
	private static String deQuien;

	private List<Boton> lleva, mejoras;
	private Boton encima;
	private final Parrafo que = new Parrafo();
	private final Figura yunque = new Figura(new ItemStack(Items.ANVIL));
	private Boton reparar, grabar, desguazar, equipo, mejorar;
	private float sobranObjetos, sobranEncantos;
	private float[] sitioObjetos = new float[4], sitioEncantos = new float[4];

	TallerPropio(VentanaPropia ventana, Map<String, String> marcas) {
		super(ventana, marcas);
		if (!this.sigue || !Objects.equals(deQuien, marcas.get("sobre"))) {
			deQuien = marcas.get("sobre");
			encantos = 0;
		}
		objetos = this.sigue ? objetos : 0;
	}

	@Override
	void preparar() {
		if (this.reparar != null) {
			return;
		}
		super.preparar();
		this.lleva = this.piezas().stream().filter(b -> b.marcas.containsKey("lleva")).toList();
		this.mejoras = this.piezas().stream().filter(b -> b.marcas.containsKey("maximo")).toList();
		this.encima = this.lleva.stream().filter(b -> b.marcas.get("pieza").equals(this.marcas.get("sobre"))).findFirst().orElse(null);
		this.elegida = this.mejoras.stream().filter(b -> b.marcas.get("pieza").equals(this.marcas.get("elegido"))).findFirst().or(() -> this.mejoras.stream().filter(b -> b.marcas.containsKey("cuesta")).findFirst())
			.or(() -> this.mejoras.stream().findFirst()).orElse(this.encima);
		this.reparar = this.nuevo("Reparar", () -> this.tocar("reparar", 0));
		this.grabar = this.nuevo("Grabar nombre", () -> this.tocar("grabar", 0));
		this.desguazar = this.nuevo("Desguazar", () -> this.tocar("desguazar", 0));
		this.equipo = this.nuevo("Reparar todo el equipo", () -> this.tocar("equipo", 0));
		this.mejorar = this.nuevo("Mejorar", () -> this.tocar(this.elegida.marcas.get("pieza"), 0));
	}

	@Override
	boolean es(Boton b) {
		return b == this.elegida || b == this.encima;
	}

	@Override
	boolean alPulsar(Boton b) {
		if (b.marcas.containsKey("lleva")) {
			if (b != this.encima) {
				this.tocar(b.marcas.get("pieza"), 0);
			}
			return true;
		}
		return super.alPulsar(b);
	}

	@Override
	boolean rueda(float cuanto) {
		float y = this.ventana.ratonY;
		if (y >= this.sitioObjetos[1] && y < this.sitioObjetos[1] + this.sitioObjetos[3] && this.sobranObjetos > 0) {
			objetos = Mth.clamp(objetos - (CELDA + ENTRE) * Math.signum(cuanto), 0, this.sobranObjetos);
			return true;
		}
		encantos = Mth.clamp(encantos - (CARTA + AIRE) * Math.signum(cuanto), 0, this.sobranEncantos);
		return this.sobranEncantos > 0;
	}

	@Override
	float[] dibujar(Pintor p, Boton salida) {
		this.preparar();
		int w = Math.min(p.ancho - 32, ANCHO), h = Math.min(p.alto - 24, ALTO), izq = Math.clamp(Math.round(w * .39F), 300, 352);
		float x = Math.round((p.ancho - w) / 2F), y = Math.round((p.alto - h) / 2F), arriba = y + CABECERA + M, alto = h - CABECERA - 2 * M, dx = x + izq + 2 * M, dw = w - izq - 3 * M;
		VentanaPropia.tintar(tinte(this.marcas.get("figura")));
		VentanaPropia.marco(p, x, y, w, h);
		this.toldo(p, x, y, w, salida);
		// Señalar otro objeto lo enseña sobre el yunque; los botones siguen siendo del que está puesto.
		Boton senala = this.senalada(this.lleva), mira = senala == null ? this.encima : senala;
		this.girar();
		this.banco(p, x + M, arriba, izq, alto - FICHA - 10, mira);
		this.trabajos(p, x + M, arriba + alto - FICHA, izq, FICHA, mira);
		this.pestanas(p, dx, arriba, dw);
		float cy = arriba + PESTANA + 8;
		int caben = (int) ((dw - 14 + ENTRE) / (CELDA + ENTRE)), filas = Math.max(1, Math.ceilDiv(this.lleva.size(), caben)), ve = Math.min(filas, alto > 380 ? 3 : 2);
		this.encima(p, dx, cy, dw, caben, filas, ve);
		cy += TITULO + 14 + ve * (CELDA + ENTRE) - ENTRE + 8;
		this.encantamientos(p, dx, cy, dw, arriba + alto - cy);
		return new float[] {x, y, w, h};
	}

	// ---- El yunque ----

	private void banco(Pintor p, float x, float y, float w, float h, Boton mira) {
		int luz = this.luz(mira != null && this.objeto(mira).isEnchanted() ? MAGIA : 0xFFF08A3C);
		this.escena = new float[] {x, y, w, h};
		float medio = x + w / 2, ancha = Math.min(h / 2.5F, w / 2.8F), pies = tarima(p, x, y, w, h, ancha, luz), cabe = pies - y - 14;
		AABB m = this.yunque.medidas;
		boolean ropa = mira != null && seViste(this.objeto(mira)) != null;
		if (!ropa && m != null) {
			float bloque = cabe * .40F, cabeceo = AurasPropias.CABECEO;
			sombra(p, medio, pies, 1.5F * bloque);
			this.pieza(p, this.yunque, x, y, w, h, medio, pies, (float) m.minY, bloque, cabeceo, 118);
			this.brasas(p, medio, pies - bloque, bloque, luz);
			if (mira != null) {
				float sube = 3 * Mth.sin(Util.getMillis() % 3_600_000 / 620F);
				this.posar(p, mira, List.of(), x, y, w, h, medio, pies - 1.02F * bloque - 4 - sube, 1.7F * ancha, cabe - 1.02F * bloque - 6);
			}
		} else if (mira != null) {
			this.posar(p, mira, List.of(), x, y, w, h, medio, pies, ancha, cabe);
		}
		if (this.hay("vales")) {
			chapa(p, this.marcas.get("vales"), x + 10, y + 10, VentanaPropia.VERDE, 0xE0103322);
		}
		if (Math.abs(giro) < 1) {
			p.texto("fina_10", "Arrastra para girar", x + w - 10 - p.mide("fina_10", "Arrastra para girar"), y + h - 9, 0x90FFFFFF);
		}
		enmarcar(p, x, y, w, h, luz);
	}

	/** Unas chispas que suben del yunque. */
	private void brasas(Pintor p, float cx, float cy, float bloque, int luz) {
		float t = Util.getMillis() % 3_600_000 / 1000F;
		for (int k = 0; k < 9; k++) {
			float va = (t * (.34F + .05F * (k % 4)) + .37F * k) % 1, lado = (k * 53 % 100 / 50F - 1) * bloque * (.35F + .6F * va) + 5 * Mth.sin(t * 2.2F + 1.7F * k), mide = 1.4F + .9F * (k % 3) * (1 - va);
			int color = ARGB.color(Math.round(230 * Mth.sin(Mth.PI * va)), ARGB.srgbLerp(va, 0xFFFFE9A6, luz));
			p.caja(cx + lado - mide, cy - va * 1.7F * bloque - mide, 2 * mide, 2 * mide, mide, color);
		}
	}

	private void trabajos(Pintor p, float x, float y, float w, float h, Boton mira) {
		VentanaPropia.hueco(p, x, y, w, h);
		if (mira == null) {
			p.centrado("gruesa_15", this.marcas.get("vacio"), x + w / 2, y + h / 2 - 8, w - 24, VentanaPropia.BLANCO);
			p.centrado("fina_12", this.marcas.get("vacio2"), x + w / 2, y + h / 2 + 12, w - 24, VentanaPropia.SUAVE);
			return;
		}
		ItemStack i = this.objeto(mira);
		String estado = mira.marcas.get("estado");
		boolean rota = estado.equals("Inutilizado");
		int tope = i.getMaxDamage(), queda = rota ? 0 : tope - i.getDamageValue();
		float tx = x + 14, der = x + w - 14, va = tope == 0 ? 1 : (float) queda / tope;
		int color = rota ? 0xFFFF7A6E : va > .5F ? VentanaPropia.VERDE : va > .25F ? VentanaPropia.ORO : 0xFFFF938A;
		Parrafo.enLinea(p, "gruesa_15", nombre(mira), tx, y + 23, w - 28, VentanaPropia.BLANCO, this.ventana.lleva());
		p.texto("gruesa_10", estado, tx, y + 39, color);
		if (tope > 0) {
			String t = Texto.numero(queda) + " de " + Texto.numero(tope);
			p.texto("fina_12", t, der - p.mide("fina_12", t), y + 39.5F, VentanaPropia.ACOMPANA);
		}
		barra(p, tx, y + 46, w - 28, 7, va, color);
		if (this.encima != null) {
			this.accion(p, this.reparar, this.marcas.get("a0"), x + 12, y + 64, w - 24, 40);
			float an = (w - 24 - 7) * .6F;
			this.accion(p, this.grabar, this.marcas.get("grabar"), x + 12, y + 113, an, 32);
			this.accion(p, this.desguazar, this.marcas.get("desguazar"), x + 12 + an + 7, y + 113, w - 24 - 7 - an, 32);
		}
	}

	// ---- Lo que se lleva encima ----

	private void encima(Pintor p, float x, float y, float w, int caben, int filas, int ve) {
		float an = 196;
		VentanaPropia.seccion(p, "Lo que llevas", x + 4, y + 14, w - an - 12);
		this.accion(p, this.equipo, this.marcas.get("equipo"), x + w - an, y - 1, an, 22);
		float py = y + TITULO, h = 14 + ve * (CELDA + ENTRE) - ENTRE, cx = x + (w - caben * (CELDA + ENTRE) + ENTRE) / 2;
		this.sitioObjetos = new float[] {x, py, w, h};
		this.sobranObjetos = (filas - ve) * (CELDA + ENTRE);
		objetos = Mth.clamp(objetos, 0, this.sobranObjetos);
		VentanaPropia.hueco(p, x, py, w, h);
		p.recortar(x + 1, py + 1, w - 2, h - 2);
		for (int pasada = 0; pasada < 2; pasada++) { // El elegido sale por delante de los demás.
			for (int n = 0; n < this.lleva.size(); n++) {
				Boton b = this.lleva.get(n);
				float by = py + 7 + n / caben * (CELDA + ENTRE) - objetos;
				if (b == this.encima != (pasada == 1) || by + CELDA < py || by > py + h) {
					continue;
				}
				this.casilla(p, b, this.objeto(b), cx + n % caben * (CELDA + ENTRE), by, CELDA, true);
			}
		}
		p.sinRecortar();
		if (this.sobranObjetos > 0) {
			float todo = h + this.sobranObjetos, mide = (h - 12) * h / todo;
			p.caja(x + w - 6, py + 6, 3, h - 12, 1.5F, 0x40060A1C);
			p.caja(x + w - 6, py + 6 + (h - 12 - mide) * objetos / this.sobranObjetos, 3, mide, 1.5F, VentanaPropia.FILO);
		}
	}

	// ---- Los encantamientos ----

	private void encantamientos(Pintor p, float x, float y, float w, float h) {
		VentanaPropia.seccion(p, "Encantamientos", x + 4, y + 14, w - 8);
		float py = y + TITULO, alto = h - TITULO;
		if (this.mejoras.isEmpty()) {
			VentanaPropia.hueco(p, x, py, w, alto);
			p.centrado("gruesa_13", this.encima == null ? "Elige antes un objeto" : "No admite encantamientos", x + w / 2, py + alto / 2 + 4, w - 30, VentanaPropia.ACOMPANA);
			return;
		}
		Boton senala = this.senalada(this.mejoras), mira = senala == null ? this.elegida : senala;
		float lista = alto - PIE - 8, an = (w - 2 * AIRE) / 3;
		int filas = Math.ceilDiv(this.mejoras.size(), 3);
		this.sitioEncantos = new float[] {x, py, w, lista};
		this.sobranEncantos = Math.max(0, filas * (CARTA + AIRE) - AIRE - lista + 6);
		encantos = Mth.clamp(encantos, 0, this.sobranEncantos);
		boolean corre = this.sobranEncantos > .5F;
		if (corre) {
			an = (w - 9 - 2 * AIRE) / 3;
			p.recortar(x - 6, py - 2, w + 8, lista + 4);
		}
		for (int pasada = 0; pasada < 2; pasada++) {
			for (int n = 0; n < this.mejoras.size(); n++) {
				Boton b = this.mejoras.get(n);
				float cy = py + 2 + n / 3 * (CARTA + AIRE) - encantos;
				if (b == this.elegida == (pasada == 1) && cy + CARTA > py - 4 && cy < py + lista + 4) {
					this.encanto(p, b, x + n % 3 * (an + AIRE), cy, an, py, py + lista);
				}
			}
		}
		if (corre) {
			p.sinRecortar();
			float mide = Math.max(20, lista * lista / (lista + this.sobranEncantos));
			p.caja(x + w - 4, py, 3, lista, 1.5F, 0x40060A1C);
			p.caja(x + w - 4, py + (lista - mide) * encantos / this.sobranEncantos, 3, mide, 1.5F, VentanaPropia.FILO);
		}
		// Qué hace y lo que cuesta ponerlo.
		float by = y + h - PIE, bw = 190;
		VentanaPropia.hueco(p, x, by, w, PIE);
		p.desde("gruesa_13", nombre(mira), x + 13, by + 18, w - bw - 30, ARGB.srgbLerp(.55F, MAGIA, 0xFFFFFFFF));
		this.que.pintar(p, Objects.requireNonNullElse(mira.ayuda, ""), x + 13, by + 24, w - bw - 32, 1, false, VentanaPropia.BLANCO);
		this.accion(p, this.mejorar, mira.marcas.get("a0"), x + w - bw - 7, by + 7, bw, PIE - 14);
	}

	private void encanto(Pintor p, Boton b, float x, float y, float w, float techo, float suelo) {
		float a = Math.max(y, techo), z = Math.min(y + CARTA, suelo), e = this.destaca(b), s = b.sobre, h = CARTA;
		if (z - a > 4) {
			b.visible = true;
			this.ventana.colocar(b, x, a, w, z - a);
		}
		boolean tope = !b.marcas.containsKey("cuesta");
		int ahora = Integer.parseInt(b.marcas.get("ahora")), maximo = Integer.parseInt(b.marcas.get("maximo"));
		x -= 2 * e;
		y -= 1.5F * e - 1.5F * b.hundido;
		w += 4 * e;
		h += 3 * e;
		float vida = tope ? .35F : 1;
		carta(p, x, y, w, h, 8, MAGIA, ARGB.srgbLerp((.16F + .18F * s) * vida, VentanaPropia.CARTA, MAGIA), ARGB.srgbLerp((.07F + .12F * s) * vida, VentanaPropia.HUNDIDA, MAGIA), ARGB.srgbLerp(s, ARGB.srgbLerp(.35F * vida, VentanaPropia.FILO, MAGIA), 0xFFFFFFFF), e);
		p.desde("gruesa_10", nombre(b), x + 10, y + 16, w - 18, tope ? ARGB.srgbLerp(e, VentanaPropia.SUAVE, 0xFFFFFFFF) : VentanaPropia.BLANCO);
		// Un punto por nivel: los que tiene y, a medio encender, el que ganaría.
		float late = .5F + .5F * Mth.sin(Util.getMillis() / 320F), lado = 7;
		for (int k = 0; k < maximo; k++) {
			float cx = x + 10 + k * (lado + 3), cy = y + h - 15;
			if (k < ahora) {
				p.caja(cx, cy, lado, lado, lado / 2, 0xFFE3C6FF, 0xFFB583F2, false);
			} else {
				p.caja(cx, cy, lado, lado, lado / 2, 0x80060A1C);
				p.borde(cx, cy, lado, lado, lado / 2, 1, k == ahora ? ARGB.srgbLerp(late, 0x90D9B4FF, 0xFFF0DEFF) : 0x50FFFFFF);
			}
		}
		if (tope) {
			p.texto("fina_10", "Al máximo", x + w - 9 - p.mide("fina_10", "Al máximo"), y + h - 8.5F, ARGB.srgbLerp(e, VentanaPropia.SUAVE, 0xFFFFFFFF));
		} else {
			int cuesta = Integer.parseInt(b.marcas.get("cuesta"));
			String t = "¤" + Texto.numero(cuesta);
			p.texto("gruesa_10", t, x + w - 9 - p.mide("gruesa_10", t), y + h - 8, cuesta > this.cuanto("monedas") ? 0xFFFF938A : VentanaPropia.ORO);
		}
	}
}
