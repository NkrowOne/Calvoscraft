package gg.calvos.craft.cliente;

import gg.calvos.craft.cliente.VentanaPropia.Boton;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;

/**
 * Los postes de viaje (juego/MenuPostes.java y juego/MenuPostesCerca.java) sobre la ciudad vista desde el aire: al elegir uno, se vuela hasta él, y una línea de luces lo une con quien mira.
 * Junto a un poste se viaja a los demás; desde «Mi perfil», una flecha lleva hasta ellos.
 */
final class PostesPropio extends MenuPropio {
	private static final float FICHA = 62, TITULO = 22, FILA = 30, AIRE = 4;
	/** El cielo de cada barrio, como en los postes de la calle. */
	private static final Map<String, Integer> COLORES = Map.of("centro", 0xFFF2B63A, "norte", 0xFF8B54D6, "sur", 0xFFE8842F, "este", 0xFF43B66C, "oeste", 0xFF3E94E8, "artes", 0xFFD0405E);

	private final PlanoAereo plano;
	private final Map<Boton, Boton> pines = new IdentityHashMap<>();
	private List<Boton> postes;
	private Boton hacer;
	private float bajado, sobra;

	PostesPropio(VentanaPropia ventana, Map<String, String> marcas) {
		super(ventana, marcas);
		this.plano = new PlanoAereo(ventana);
	}

	private void preparar() {
		if (this.hacer != null) {
			return;
		}
		this.postes = this.piezas();
		for (Boton b : this.postes) {
			this.pines.put(b, this.nuevo("Ver en el plano", () -> this.elegir(b)));
		}
		this.hacer = this.nuevo("Hacer", () -> this.tocar(this.elegida.marcas.get("pieza"), 0));
		this.elegida = this.postes.stream().filter(b -> b.marcas.get("pieza").equals(this.marcas.get("elegido"))).findFirst().orElse(this.postes.getFirst());
	}

	private static int colorDe(Boton b) {
		return COLORES.getOrDefault(b.marcas.get("barrio"), 0xFF3E94E8);
	}

	private static float en(Boton b, int eje) {
		return Float.parseFloat(b.marcas.get(eje == 0 ? "x" : eje == 1 ? "y" : "z"));
	}

	@Override
	boolean alPulsar(Boton b) {
		if (b == this.elegida) {
			this.tocar(b.marcas.get("pieza"), 0);
		} else {
			this.elegir(b);
		}
		return true;
	}

	private void elegir(Boton b) {
		this.elegida = b;
		this.volar();
	}

	private void volar() {
		this.plano.volar(this.plano.encima(en(this.elegida, 0), en(this.elegida, 1) + 6, en(this.elegida, 2), 3), this.elegida.marcas.get("pieza"), 0);
	}

	@Override
	boolean coger(float x, float y) {
		return this.plano.coger(x, y);
	}

	@Override
	boolean arrastrar(float dx, float dy) {
		return this.plano.arrastrar(dx, dy);
	}

	@Override
	void soltar() {
		this.plano.soltar();
	}

	@Override
	boolean rueda(float cuanto) {
		if (this.plano.rueda(cuanto)) {
			return true;
		}
		this.bajado = Mth.clamp(this.bajado - 34 * cuanto, 0, this.sobra);
		return this.sobra > .5F;
	}

	// ---- El dibujo ----

	@Override
	float[] dibujar(Pintor p, Boton salida) {
		this.preparar();
		int w = Math.min(p.ancho - 32, ANCHO), h = Math.min(p.alto - 24, ALTO), lista = Math.clamp(Math.round(w * .33F), 262, 300);
		float x = Math.round((p.ancho - w) / 2F), y = Math.round((p.alto - h) / 2F), arriba = y + CAB + M, alto = h - CAB - 2 * M, mw = w - lista - 3 * M, lx = x + w - M - lista;
		VentanaPropia.tintar(Tinte.INDIGO);
		VentanaPropia.marco(p, x, y, w, h);
		VentanaPropia.cabecera(p, x, y, w, CAB, "ciudad_c", 420, 52);
		VentanaPropia.bajoCabecera(p, x, y + CAB, w);
		this.cabecera(p, "poste", this.marcas.get("titulo"), this.marcas.get("saluda"), x, y, w, salida);
		this.plano.poner(p, x + M, arriba, mw, alto, FICHA + PlanoAereo.DENTRO);
		this.ciudad(p);
		this.ficha(p, x + M + PlanoAereo.DENTRO, arriba + alto - PlanoAereo.DENTRO - FICHA, mw - 2 * PlanoAereo.DENTRO, FICHA);
		this.plano.rematar(p);
		this.lista(p, lx, arriba, lista, alto);
		return new float[] {x, y, w, h};
	}

	private void ciudad(Pintor p) {
		if (!this.plano.pintar(p)) {
			return;
		}
		if (this.plano.lejosDe(this.elegida.marcas.get("pieza"))) {
			this.volar();
		}
		float cx = this.plano.x(en(this.elegida, 0)), cy = this.plano.y(en(this.elegida, 1), en(this.elegida, 2)), llega = this.plano.llega();
		this.camino(p, cx, cy, colorDe(this.elegida));
		this.plano.yo(p);
		// El elegido: un haz de luz que sube del suelo.
		float late = Util.getMillis() % 2200 / 2200F;
		int color = colorDe(this.elegida);
		for (int k = 0; k < 2; k++) {
			float va = (late + .5F * k) % 1, r = 8 + 30 * va;
			p.borde(cx - r, cy - r * .6F, 2 * r, 1.2F * r, .6F * r, 2, ARGB.color(Math.round(200 * (1 - va) * llega), ARGB.srgbLerp(.4F, color, 0xFFFFFFFF)));
		}
		p.foco(cx, cy - 118, cy + 3, 20, 9, ARGB.color(Math.round(190 * llega), ARGB.srgbLerp(.35F, color, 0xFFFFFFFF)));
		Boton senala = this.postes.stream().filter(b -> b.sobre > .3F || this.pines.get(b).sobre > .3F).findFirst().orElse(null);
		for (Boton b : this.postes) {
			if (b != this.elegida && b != senala) {
				this.pin(p, b, 0);
			}
		}
		this.pin(p, this.elegida, 1);
		if (senala != null && senala != this.elegida) {
			this.pin(p, senala, Math.max(senala.sobre, this.pines.get(senala).sobre));
		}
		this.plano.acabar(p);
		for (Boton b : this.postes) {
			boolean esta = b == this.elegida;
			this.plano.punto(p, en(b, 0), en(b, 1), en(b, 2), esta ? 3.5F : 2.4F + 1.5F * b.sobre, ARGB.srgbLerp(esta ? 0 : .2F, colorDe(b), 0xFFFFFFFF), esta);
		}
		this.plano.enmarcar(p);
	}

	/** Unas luces que van de quien mira al elegido, por el aire. */
	private void camino(Pintor p, float cx, float cy, int color) {
		LocalPlayer yo = Minecraft.getInstance().player;
		if (yo == null || yo.level().dimension() != net.minecraft.world.level.Level.OVERWORLD || this.elegida.marcas.containsKey("aqui")) {
			return;
		}
		float ax = this.plano.x((float) yo.getX()), ay = this.plano.y((float) yo.getY(), (float) yo.getZ()), lejos = Mth.length(cx - ax, cy - ay), sube = Math.min(90, lejos * .28F), pasa = Util.getMillis() % 1000 / 1000F;
		int n = Math.clamp(Math.round(lejos / 11), 4, 90);
		for (int k = 0; k < n; k++) {
			float t = (k + pasa) / n, px = Mth.lerp(t, ax, cx), py = Mth.lerp(t, ay, cy) - 4 * sube * t * (1 - t), r = 2.1F;
			p.caja(px - r - .8F, py - r + .6F, 2 * r + 1.6F, 2 * r + 1.6F, r + .8F, 0x60000000);
			p.caja(px - r, py - r, 2 * r, 2 * r, r, ARGB.color(Math.round(255 * Math.min(1, 6 * Math.min(t, 1 - t))), ARGB.srgbLerp(.55F, color, 0xFFFFFFFF)));
		}
	}

	/** El cristal de un poste sobre el plano y, del que se mira, su nombre. */
	private void pin(Pintor p, Boton b, float e) {
		float cx = this.plano.x(en(b, 0)), cy = this.plano.y(en(b, 1), en(b, 2));
		if (!this.plano.cabe(cx, cy, -20)) {
			return;
		}
		int color = colorDe(b);
		float r = 8 + 4 * e, alto = cy - 17 - 7 * e + 2 * Mth.sin(Util.getMillis() % 3_600_000 / 420F + cx * .02F);
		p.imagenDe("escena/brillo", cx - 13, cy - 5, 26, 10, 0xC0000000);
		p.caja(cx - 1.2F, alto, 2.4F, cy - alto, 1, 0xFFE9EDF8, 0xFF9AA4BE, false);
		cristal(p, cx, alto, r, color);
		if (e > .2F) {
			String t = nombre(b);
			float an = p.mide("gruesa_10", t) + 18, y = alto - r - 24;
			p.caja(cx - an / 2, y + 1.5F, an, 19, 9.5F, 0x80000000);
			p.caja(cx - an / 2, y, an, 19, 9.5F, ARGB.srgbLerp(.24F, color, 0xFFFFFFFF), color, false);
			p.borde(cx - an / 2, y, an, 19, 9.5F, 1, 0xFFFFFFFF);
			p.texto("gruesa_10", t, cx - an / 2 + 9, y + 13, 0xFFFFFFFF);
		}
		Boton pin = this.pines.get(b);
		if (this.plano.cabe(cx, cy, 12)) {
			pin.visible = true;
			this.ventana.colocar(pin, cx - 12, alto - 12, 24, cy - alto + 16);
		}
	}

	/** El bloque de cielo de un poste, de punta: con su cara iluminada, la otra en sombra y su marco. */
	private static void cristal(Pintor p, float cx, float cy, float r, int color) {
		p.girar(cx, cy, 1, Mth.PI / 4);
		float l = r * .78F;
		p.caja(-l - 1.4F, -l - 1.4F, 2 * l + 2.8F, 2 * l + 2.8F, 2.6F, 0xFFF6EFE0);
		p.caja(-l, -l, 2 * l, 2 * l, 1.6F, ARGB.srgbLerp(.55F, color, 0xFFFFFFFF), ARGB.srgbLerp(.12F, color, 0xFF0A1026), true);
		p.caja(-l + 1.6F, -l + 1.6F, l * .7F, l * .7F, 1, 0x90FFFFFF);
		p.soltar();
	}

	private void ficha(Pintor p, float x, float y, float w, float h) {
		Boton b = this.elegida;
		p.velo(x - 12, y - 8, w + 24, h + 24, 0xC0000000);
		p.caja(x, y, w, h, 11, ARGB.color(246, ARGB.srgbLerp(.25F, VentanaPropia.HUNDIDA, VentanaPropia.PANEL)), ARGB.color(250, VentanaPropia.HUNDIDA), false);
		p.borde(x, y, w, h, 11, 1, 0x38FFFFFF);
		float bw = 188, an = w - bw - 74;
		cristal(p, x + 31, y + h / 2, 17, colorDe(b));
		p.desde("gruesa_18", nombre(b), x + 60, y + 28, an, VentanaPropia.BLANCO);
		p.desde("fina_12", b.ayuda, x + 60, y + 46, an, VentanaPropia.ACOMPANA);
		this.accion(p, this.hacer, b.marcas.get("a0"), x + w - bw - 11, y + 12, bw, h - 24);
	}

	private void lista(Pintor p, float x, float y, float w, float h) {
		VentanaPropia.hueco(p, x, y, w, h);
		VentanaPropia.seccion(p, this.marcas.get("lista"), x + 10, y + 19, w - 20);
		float ly = y + TITULO + 7, lh = h - TITULO - 9, fila = Mth.clamp((lh - 4) / this.postes.size() - AIRE, FILA - 4, FILA + 8);
		this.sobra = Math.max(0, this.postes.size() * (fila + AIRE) + 2 - lh);
		this.bajado = Mth.clamp(this.bajado, 0, this.sobra);
		float fw = w - 16 - (this.sobra > .5F ? 7 : 0);
		p.recortar(x + 1, ly, w - 2, lh);
		for (int pasada = 0; pasada < 2; pasada++) { // El elegido sale por delante de los demás.
			for (int k = 0; k < this.postes.size(); k++) {
				Boton b = this.postes.get(k);
				float fy = ly + 2 + k * (fila + AIRE) - this.bajado;
				if (b == this.elegida == (pasada == 1) && fy + fila > ly && fy < ly + lh) {
					this.fila(p, b, x + 8, fy, fw, fila, ly, ly + lh);
				}
			}
		}
		p.sinRecortar();
		if (this.sobra > .5F) {
			float mide = Math.max(28, lh * lh / (lh + this.sobra));
			p.caja(x + w - 8, ly, 3, lh - 6, 1.5F, 0x40060A1C);
			p.caja(x + w - 8, ly + (lh - 6 - mide) * this.bajado / this.sobra, 3, mide, 1.5F, VentanaPropia.FILO);
		}
	}

	private void fila(Pintor p, Boton b, float x, float y, float w, float h, float techo, float suelo) {
		float a = Math.max(y, techo), z = Math.min(y + h, suelo), e = this.destaca(b), s = Math.max(b.sobre, this.pines.get(b).sobre);
		if (z - a > 4) {
			b.visible = true;
			this.ventana.colocar(b, x, a, w, z - a);
		}
		int color = colorDe(b);
		x -= 2 * e;
		y -= e - 1.5F * b.hundido;
		w += 4 * e;
		h += 2 * e;
		carta(p, x, y, w, h, 8, color, ARGB.srgbLerp(.10F + .14F * s, VentanaPropia.CARTA, color), ARGB.srgbLerp(.04F + .1F * s, VentanaPropia.HUNDIDA, color), ARGB.srgbLerp(s, ARGB.srgbLerp(.2F, VentanaPropia.FILO, color), 0xFFFFFFFF), e);
		float cy = y + h / 2;
		cristal(p, x + 16, cy, 8.5F, color);
		String lejos = b.marcas.get("lejos");
		boolean aqui = b.marcas.containsKey("aqui");
		float an = p.mide("gruesa_10", lejos);
		p.texto("gruesa_10", lejos, x + w - 11 - an, cy + 3.5F, aqui ? VentanaPropia.VERDE : ARGB.srgbLerp(e, VentanaPropia.ACOMPANA, 0xFFFFFFFF));
		p.desde("gruesa_13", nombre(b), x + 32, cy + 4.5F, w - an - 52, Objects.equals(b.marcas.get("sigue"), "1") ? VentanaPropia.ORO : VentanaPropia.BLANCO);
	}
}
