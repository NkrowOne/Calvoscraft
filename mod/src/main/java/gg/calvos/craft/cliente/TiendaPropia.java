package gg.calvos.craft.cliente;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.cliente.VentanaPropia.Boton;
import gg.calvos.craft.juego.Espalda;
import gg.calvos.craft.red.EspaldaPayload.Puesta;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.core.ClientAsset;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;

/**
 * Una tienda (juego/MenuEscaparate.java): el toldo y quien atiende; a la izquierda, el artículo que se mira, en 3D o puesto, y lo que se puede hacer con él; a la derecha, todos en sus estantes, con el precio debajo.
 * Señalar otro lo enseña, pulsarlo lo elige, y otro clic o el botón grande hacen lo principal.
 */
final class TiendaPropia extends MenuPropio {
	/** Lo que mide la cabecera, que aquí lleva el toldo, y lo que sobresale él de la ventana. */
	private static final float CABECERA = 68, SALE = 7;
	private static final float PESTANA = 30, FICHA = 146, OTROS = 36;
	/** Lo que ocupan en un estante la balda y lo que va escrito debajo, y lo más que mide uno. */
	private static final float BALDA = 8, ESCRITO = 37, ESTANTE = 168;
	/** Lo que vuela: se enseña en el aire. */
	private static final Set<String> VUELAN = Set.of("avion", "platillo", "cometa_tiburon", "dragon_papel");
	private static final int MADERA = 0xFFC08A54, MADERA2 = 0xFF8A5A33, CANTO = 0xFFE3B47C, CREMA = 0xFFF8F1E2, NO_LLEGA = 0xFFF2A7A7;

	private final int color;
	private final AvatarRenderState tendero;
	private final List<Boton> pestanas = new ArrayList<>(), tintes = new ArrayList<>(), acciones = new ArrayList<>();
	private int tono, antes;
	private long desde;

	TiendaPropia(VentanaPropia ventana, Map<String, String> marcas) {
		super(ventana, marcas);
		this.color = 0xFF000000 | Integer.parseInt(marcas.get("color"));
		this.tendero = vecino(marcas.get("quien"));
	}

	/** Un vecino, como en la calle: con su piel y lo que lleva en la cabeza. */
	private static AvatarRenderState vecino(String cual) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) {
			return null;
		}
		AvatarRenderState s = CapaEspalda.solo(mc.player);
		s.skin = PlayerSkin.insecure(new ClientAsset.ResourceTexture(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "entity/vecino_" + cual)), null, null, PlayerModelType.WIDE);
		s.showHat = s.showJacket = s.showLeftSleeve = s.showRightSleeve = true;
		mc.getItemModelResolver().updateForLiving(s.headItem, objeto("vecinos/" + cual), ItemDisplayContext.HEAD, mc.player);
		return s;
	}

	private void preparar() {
		if (!this.acciones.isEmpty()) {
			return;
		}
		String[] p = this.marcas.get("pestanas").split("/");
		for (int k = 0; k < p.length; k++) {
			int cual = k;
			this.pestanas.add(this.nuevo(p[k], () -> this.tocar("pestana", cual)));
		}
		if (this.hay("tintes")) {
			String[] c = this.marcas.get("colores").split("/");
			for (int k = 0; k < c.length; k++) {
				int cual = k;
				this.tintes.add(this.nuevo(c[k], () -> this.tocar("tinte", cual)));
			}
		}
		for (int k = 0; k < 5; k++) {
			int cual = k;
			this.acciones.add(this.nuevo("Hacer", () -> this.tocar(this.elegida.marcas.get("pieza"), cual)));
		}
	}

	@Override
	boolean alPulsar(Boton b) {
		if (b == this.elegida) {
			this.tocar(b.marcas.get("pieza"), 0);
			return true;
		}
		boolean espera = this.elegida.marcas.values().stream().anyMatch(t -> t.startsWith("VERDE "));
		this.elegida = b;
		if (espera) {
			this.tocar("elige", 0); // El otro esperaba el segundo clic: ya no.
		}
		return true;
	}

	@Override
	float[] dibujar(Pintor p, Boton salida) {
		this.preparar();
		List<Boton> l = this.piezas();
		Boton mira = this.mira(l, this.marcas.get("elegido"));
		int w = Math.min(p.ancho - 32, ANCHO), h = Math.min(p.alto - 24, ALTO), izq = Math.clamp(Math.round(w * .39F), 300, 352);
		float x = Math.round((p.ancho - w) / 2F), y = Math.round((p.alto - h) / 2F), arriba = y + CABECERA + M, alto = h - CABECERA - 2 * M, dx = x + izq + 2 * M, dw = w - izq - 3 * M;
		VentanaPropia.tintar(tinte(this.marcas.get("figura")));
		VentanaPropia.marco(p, x, y, w, h);
		this.toldo(p, x, y, w, salida);
		// La ficha mide lo mismo con todos los de la pestaña: así nada se mueve al pasar de uno a otro.
		boolean otros = l.stream().anyMatch(b -> b.marcas.containsKey("a1"));
		float ficha = FICHA + (otros ? OTROS : 0);
		this.girar();
		this.escena(p, x + M, arriba, izq, alto - ficha - 10, mira);
		this.ficha(p, x + M, arriba + alto - ficha, izq, ficha, mira);
		float baja = this.pestanas.size() > 1 ? PESTANA + 9 : 0;
		if (baja > 0) {
			this.pestanas(p, dx, arriba, dw);
		}
		this.estantes(p, dx, arriba + baja, dw, alto - baja, l);
		return new float[] {x, y, w, h};
	}

	private static Tinte tinte(String tienda) {
		return switch (tienda) {
			case "instrumentos" -> Tinte.MUSICA;
			case "barra" -> Tinte.ROJO;
			default -> Tinte.por(tienda);
		};
	}

	// ---- La cabecera ----

	private void toldo(Pintor p, float x, float y, float w, Boton salida) {
		VentanaPropia.cabecera(p, x, y, w, CABECERA, null, 0, 0);
		VentanaPropia.bajoCabecera(p, x, y + CABECERA, w);
		float der = x + w - M, tx = x + 18, sy = y + 25;
		// El toldo sobresale por los lados, como en la calle.
		float ax = x - SALE, ay = y - SALE, aw = w + 2 * SALE, techo = 12, cae = 12;
		int n = Math.round(aw / 74) * 2 + 1;
		float cada = aw / n;
		p.caja(ax + 6, ay + techo + cae - 2, aw - 12, 12, 0, 0x59000000, 0x00000000, false);
		for (int i = 0; i < n; i++) {
			int c = i % 2 == 0 ? this.color : CREMA;
			p.caja(ax + i * cada, ay + techo - 8, cada, cae + 8, 7, ARGB.srgbLerp(.10F, c, 0xFF000000), ARGB.srgbLerp(.26F, c, 0xFF000000), false);
		}
		for (int i = 0; i < n; i++) {
			int c = i % 2 == 0 ? this.color : CREMA;
			p.caja(ax + i * cada, ay + 2, cada, techo, 0, ARGB.srgbLerp(.30F, c, 0xFFFFFFFF), c, false);
		}
		p.caja(ax, ay + techo + 1.5F, aw, 1.5F, 0, 0x2E000000);
		p.caja(ax - 1, ay - 1, aw + 2, 5, 2.5F, ARGB.srgbLerp(.25F, this.color, 0xFFFFFFFF), ARGB.srgbLerp(.45F, this.color, 0xFF000000), false);
		if (salida != null) {
			boolean vuelve = salida.marcas.containsKey("volver");
			float sx = vuelve ? x + 16 : der - 32, k = salida.hundido;
			salida.visible = true;
			this.ventana.colocar(salida, sx, sy, 32, 32);
			p.caja(sx + k, sy + k, 32 - 2 * k, 32 - 2 * k, 8, ARGB.srgbLerp(salida.sobre, 0x90081024, 0xC8081024));
			p.borde(sx + k, sy + k, 32 - 2 * k, 32 - 2 * k, 8, 1, ARGB.srgbLerp(salida.sobre, 0x38FFFFFF, 0xA0FFFFFF));
			p.icono(vuelve ? "flecha" : "cerrar", sx + 16, sy + 16, 14, 0xFFFFFFFF);
			tx += vuelve ? 42 : 0;
			der -= vuelve ? 0 : 42;
		}
		int monedas = this.cuanto("monedas");
		float ancho = Monedas.todo(monedas, 22);
		p.caja(der - ancho - 20, sy - 1, ancho + 20, 34, 9, 0x70081024);
		Monedas.pintar(p, monedas, der - 10, sy + 27, 22, 0);
		if (this.tendero != null) {
			float bloque = 58, bx = tx - 4, medio = bx + 42;
			p.imagenDe("escena/brillo", medio - 62, y - 30, 124, 124, ARGB.color(90, this.color));
			this.personaje(p, this.tendero, bx - 6, ay - 4, 96, y + CABECERA - 1 - ay + 4, medio, y + CABECERA + .96F * bloque, bloque, 0, 0, true);
			tx += 92;
		}
		float libre = der - ancho - 34 - tx;
		p.desde("gruesa_18", VentanaPropia.plano(this.ventana.getTitle()), tx, y + 41, libre, 0xFFFFFFFF);
		String dice = this.marcas.getOrDefault("dice", this.marcas.getOrDefault("saluda", ""));
		Parrafo.enLinea(p, "fina_12", dice, tx, y + 57, libre, this.hay("dice") ? VentanaPropia.ORO : VentanaPropia.ACOMPANA, this.ventana.lleva());
	}

	// ---- El artículo ----

	private void escena(Pintor p, float x, float y, float w, float h, Boton mira) {
		long ahora = Util.getMillis();
		int c = this.marcas.get("figura").equals("arsenal") || mira.marcas.containsKey("fondo") ? color(mira) : this.color;
		if (c != this.tono) {
			this.antes = this.tono == 0 ? c : this.tono;
			this.tono = c;
			this.desde = ahora;
		}
		int luz = ARGB.srgbLerp(Mth.clamp((ahora - this.desde) / CAMBIA, 0, 1), this.antes, this.tono);
		this.escena = new float[] {x, y, w, h};
		LocalPlayer yo = Minecraft.getInstance().player;
		String espalda = mira.marcas.get("espalda"), vista = mira.marcas.get("vista");
		float cabeceo = AurasPropias.CABECEO, medio = x + w / 2, ancha = Math.min(h / 2.5F, w / 2.8F), pies = tarima(p, x, y, w, h, ancha, luz), cabe = pies - y - 14;
		if (espalda != null && yo != null) {
			String[] q = espalda.split(",");
			float bloque = cabe / 2.1F;
			sombra(p, medio, pies, bloque);
			Espalda.Colgado c2 = Espalda.COLGADOS.get(q[0]);
			this.personaje(p, CapaEspalda.probar(yo, new Puesta(yo.getUUID(), q[0], Integer.parseInt(q[1]), Integer.parseInt(q[2]))), x, y, w, h, medio, pies, bloque, cabeceo, this.vuelta() + (c2 != null && c2.y() < 0 ? 0 : 150), true);
		} else {
			AABB m = this.medidas("escaparate/" + vista);
			if (m != null) {
				boolean vuela = VUELAN.contains(vista);
				float largo = (float) Math.hypot(m.getXsize(), m.getZsize()), alto = (float) m.getYsize() * Mth.cos(cabeceo * Mth.DEG_TO_RAD) + Math.min(largo, 1.2F * (float) Math.max(m.getXsize(), m.getZsize())) * .3F * Mth.sin(cabeceo * Mth.DEG_TO_RAD);
				float bloque = Math.min(cabe / alto, TARIMA * ancha * .86F / largo), sube = vuela ? Math.max(0, (cabe - alto * bloque) * .6F) + 5 * Mth.sin(ahora % 3_600_000 / 700F) : 0;
				sombra(p, medio, pies, Math.min(largo * bloque * .9F, TARIMA * ancha * .8F));
				this.pieza(p, x, y, w, h, medio, pies - sube, bloque, cabeceo);
			}
		}
		if (Math.abs(giro) < 1) {
			p.texto("fina_10", "Arrastra para girar", x + w - 10 - p.mide("fina_10", "Arrastra para girar"), y + h - 9, 0x90FFFFFF);
		}
		enmarcar(p, x, y, w, h, luz);
	}

	private void ficha(Pintor p, float x, float y, float w, float h, Boton mira) {
		VentanaPropia.hueco(p, x, y, w, h);
		Map<String, String> m = mira.marcas;
		float tx = x + 14, tw = w - 28, der = x + w - 14;
		if (m.containsKey("suyo")) {
			float ancho = p.mide("gruesa_13", "Tuyo") + 16;
			p.icono("hecho", der - ancho + 5, y + 20, 11, VentanaPropia.VERDE);
			p.texto("gruesa_13", "Tuyo", der - ancho + 16, y + 24, VentanaPropia.VERDE);
			tw -= ancho + 10;
		}
		p.desde("gruesa_18", nombre(mira), tx, y + 26, tw, VentanaPropia.BLANCO);
		tw = w - 28;
		int medios = Integer.parseInt(m.getOrDefault("hambre", "0"));
		if (medios > 0) {
			float ancho = Math.ceilDiv(medios, 2) * 13;
			for (int k = 0; 2 * k < medios; k++) {
				float cx = der - ancho + 13 * k;
				p.imagenDeMinecraft(hambre("empty"), cx, y + 33, 12);
				p.imagenDeMinecraft(hambre(medios - 2 * k > 1 ? "full" : "half"), cx, y + 33, 12);
			}
			tw -= ancho + 8;
		}
		p.desde("fina_12", m.containsKey("antes") ? "Antes, ¤" + m.get("antes") : m.get("tipo"), tx, y + 43, tw, m.containsKey("antes") ? VentanaPropia.VERDE : letra(mira));
		if (this.hay("tinte")) {
			this.tintes(p, tx, y + 54, w - 28);
		} else {
			this.explicacion.pintar(p, mira.ayuda == null ? "" : mira.ayuda, x + 13, y + 52, w - 26, 2, false, VentanaPropia.BLANCO);
		}
		List<String> otros = new ArrayList<>();
		for (int k = 1; k < this.acciones.size() && m.containsKey("a" + k); k++) {
			otros.add(m.get("a" + k));
		}
		float an = (w - 24 - 7 * (otros.size() - 1)) / Math.max(1, otros.size());
		for (int k = 0; k < otros.size(); k++) {
			this.accion(p, this.acciones.get(k + 1), otros.get(k), x + 12 + k * (an + 7), y + h - 50 - OTROS, an, 30);
		}
		this.accion(p, this.acciones.getFirst(), m.get("a0"), x + 12, y + h - 50, w - 24, 40);
	}

	private static Identifier hambre(String cual) {
		return Identifier.withDefaultNamespace("textures/gui/sprites/hud/food_" + cual + ".png");
	}

	private void accion(Pintor p, Boton b, String que, float x, float y, float w, float h) {
		int corte = que.indexOf(' ');
		this.macizo(p, b, switch (que.substring(0, corte)) {
			case "ORO" -> Color.ORO;
			case "VERDE" -> Color.VERDE;
			case "GRIS" -> Color.GRIS;
			default -> Color.OTRO;
		}, que.substring(corte + 1), x, y, w, h);
	}

	/** Los colores de las telas. */
	private void tintes(Pintor p, float x, float y, float w) {
		String[] c = this.marcas.get("tintes").split("/");
		int puesto = this.cuanto("tinte");
		float cada = w / c.length, lado = Math.min(22, cada - 3);
		for (int k = 0; k < c.length; k++) {
			Boton b = this.tintes.get(k);
			float cx = x + k * cada + (cada - lado) / 2, sobre = b.sobre;
			int tela = 0xFF000000 | Integer.parseInt(c[k]);
			b.visible = true;
			this.ventana.colocar(b, x + k * cada, y - 2, cada, lado + 4);
			p.caja(cx, y + 1.5F, lado, lado, 6, 0x80000000);
			p.caja(cx, y, lado, lado, 6, ARGB.srgbLerp(.18F + .2F * sobre, tela, 0xFFFFFFFF), ARGB.srgbLerp(.12F, tela, 0xFF000000), false);
			p.borde(cx, y, lado, lado, 6, k == puesto ? 2.5F : 1, k == puesto ? VentanaPropia.ORO : ARGB.srgbLerp(sobre, 0x50FFFFFF, 0xFFFFFFFF));
		}
	}

	// ---- Todos ----

	private void pestanas(Pintor p, float x, float y, float w) {
		int n = this.pestanas.size(), esta = this.cuanto("pestana");
		float an = (w - 7 * (n - 1)) / n;
		for (int k = 0; k < n; k++) {
			Boton b = this.pestanas.get(k);
			float cx = x + k * (an + 7);
			b.visible = true;
			this.ventana.colocar(b, cx, y, an, PESTANA);
			VentanaPropia.tarjeta(p, cx, y, an, PESTANA, k == esta ? VentanaPropia.OTRO2 : VentanaPropia.CARTA, k == esta ? VentanaPropia.OTRO : VentanaPropia.CARTA2, VentanaPropia.FILO, k == esta ? 1 : b.sobre, k == esta ? 0 : b.hundido);
			p.centrado("gruesa_13", VentanaPropia.plano(b.getMessage()), cx + an / 2, y + 18, an - 12, k == esta ? VentanaPropia.ORO : VentanaPropia.BLANCO);
			if (k == esta) {
				p.caja(cx + 12, y + PESTANA - 6.5F, an - 24, 2, 1, VentanaPropia.ORO);
			}
		}
	}

	private void estantes(Pintor p, float x, float y, float w, float h, List<Boton> l) {
		VentanaPropia.hueco(p, x, y, w, h);
		// Las columnas con las que el dibujo queda más grande.
		int columnas = 1, n = l.size();
		float mejor = 0, aw = w - 12, ah = h - 12;
		for (int c = Math.min(3, n); c <= 7; c++) {
			float alto = Math.min(ESTANTE, ah / Math.ceilDiv(n, c)), lado = Math.min(aw / c * .78F, alto - BALDA - ESCRITO - 6);
			if (lado > mejor + .5F) {
				mejor = lado;
				columnas = c;
			}
		}
		int filas = Math.ceilDiv(n, columnas);
		float alto = Math.min(ESTANTE, ah / filas), ancho = aw / columnas, lado = Math.min(76, mejor);
		for (int f = 0; f < filas; f++) {
			this.estante(p, x + 1, y + 6 + f * alto, w - 2, alto);
		}
		for (int i = 0; i < n; i++) {
			this.articulo(p, l.get(i), x + 6 + i % columnas * ancho, y + 6 + i / columnas * alto, ancho, alto, lado);
		}
	}

	/** Una balda de lado a lado, con la luz que le cae y la sombra que echa. */
	private void estante(Pintor p, float x, float y, float w, float alto) {
		float base = y + alto - ESCRITO - BALDA;
		p.caja(x, y, w, base - y, 0, 0x00000000, ARGB.color(34, ARGB.srgbLerp(.5F, this.color, 0xFFFFFFFF)), false);
		p.caja(x, base, w, 3, 0, ARGB.srgbLerp(.10F, CANTO, this.color));
		p.caja(x, base + 3, w, BALDA - 3, 0, ARGB.srgbLerp(.14F, MADERA, this.color), ARGB.srgbLerp(.14F, MADERA2, this.color), false);
		p.caja(x, base + BALDA, w, 7, 0, 0x66000000, 0x00000000, false);
	}

	private void articulo(Pintor p, Boton b, float x, float y, float w, float h, float lado) {
		b.visible = true;
		this.ventana.colocar(b, x, y, w, h);
		Map<String, String> m = b.marcas;
		boolean esta = b == this.elegida;
		float base = y + h - ESCRITO - BALDA, cx = x + w / 2, vivo = Math.max(b.sobre, esta ? .8F : 0), sube = 3 * b.sobre - 1.5F * b.hundido;
		int luz = m.containsKey("fondo") ? 0xFF000000 | Integer.parseInt(m.get("fondo")) : this.color, halo = Math.round(lado * 1.7F);
		p.imagenDe("escena/brillo", cx - halo / 2F, base - lado * .5F - halo / 2F, halo, halo, ARGB.color(Math.round((m.containsKey("fondo") ? 110 : 36) + 110 * vivo), ARGB.srgbLerp(.35F, luz, 0xFFFFFFFF)));
		p.imagenDe("escena/brillo", cx - lado * .5F, base - lado * .09F, Math.round(lado), Math.round(lado * .2F), 0xB0000000);
		p.objeto(this.objeto(b), cx, base - lado / 2 + 1 - sube, Math.round(lado * (1 + .05F * b.sobre)));
		p.centrado("gruesa_10", nombre(b), cx, base + BALDA + 14, w - 6, esta ? VentanaPropia.ORO : VentanaPropia.BLANCO);
		float by = base + BALDA + 29;
		if (m.containsKey("suyo")) {
			float an = p.mide("gruesa_10", "Tuyo") + 13;
			p.icono("hecho", cx - an / 2 + 4, by - 4, 9, VentanaPropia.VERDE);
			p.texto("gruesa_10", "Tuyo", cx - an / 2 + 13, by, VentanaPropia.VERDE);
		} else if (m.containsKey("cuesta")) {
			int precio = Integer.parseInt(m.get("cuesta"));
			if (precio == 0) {
				p.centrado("gruesa_10", "Premio", cx, by, w - 6, VentanaPropia.ACOMPANA);
			} else {
				p.centrado("gruesa_13", "¤" + gg.calvos.craft.juego.Texto.numero(precio), cx, by + 1, w - 6, precio > this.cuanto("monedas") ? NO_LLEGA : m.containsKey("antes") ? VentanaPropia.VERDE : VentanaPropia.ORO);
			}
		} else if (m.containsKey("cuenta")) {
			p.centrado("gruesa_10", m.get("cuenta").replace("/", " de "), cx, by, w - 6, VentanaPropia.SUAVE);
		}
		if (esta || b.sobre > .02F) {
			p.borde(x + 2, y + 1, w - 4, h - 3, 9, esta ? 2 : 1, esta ? VentanaPropia.ORO : ARGB.color(Math.round(200 * b.sobre), 0xFFFFFFFF));
		}
	}
}
