package gg.calvos.craft.cliente;

import gg.calvos.craft.cliente.VentanaPropia.Boton;
import gg.calvos.craft.juego.Espalda;
import gg.calvos.craft.red.EspaldaPayload.Puesta;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;

/**
 * Una tienda (juego/MenuEscaparate.java, juego/Mercado.java): el toldo y quien atiende; a la izquierda, el artículo que se mira, en 3D o puesto, y lo que se puede hacer con él; a la derecha, todos en sus estantes, con el precio debajo.
 * Señalar otro lo enseña, pulsarlo lo elige, y otro clic o el botón grande hacen lo principal. Con muchos, los estantes van por secciones y el nombre solo se lee a la izquierda.
 */
class TiendaPropia extends MenuPropio {
	/** Lo que mide la cabecera, que aquí lleva el toldo, y lo que sobresale él de la ventana. */
	static final float CABECERA = 68;
	private static final float SALE = 7;
	static final float PESTANA = 30;
	/** Lo que mide la ficha sin contar la explicación, lo que añaden los botones pequeños y la barra de lo que se lleva, y lo menos que se deja para la escena. */
	private static final float FICHA = 92, OTROS = 36, LLEVA = 20, ESCENA = 148;
	/** Lo que ocupan sobre los estantes los colores de las telas y, debajo de ellos, los demás botones; lo que mide el título de una sección. */
	private static final float TELAS = 30, PIE = 44, SECCION = 18;
	/** Un dibujo más pequeño que esto pide sitio: se quitan los nombres. */
	private static final float CHICO = 36;
	/** La balda, la etiqueta que cuelga de ella, un renglón del nombre y lo más que mide un dibujo. */
	private static final float BALDA = 8, ETIQUETA = 15, RENGLON = 11, DIBUJO = 92;
	/** Si no hay más que estos, van en una sola balda y más grandes. */
	private static final int POCOS = 3;
	private static final float AMPLIO = 144;
	/** Lo que vuela: se enseña en el aire. */
	private static final Set<String> VUELAN = Set.of("avion", "platillo", "cometa_tiburon", "dragon_papel");
	private static final int MADERA = 0xFFC08A54, MADERA2 = 0xFF8A5A33, CANTO = 0xFFE3B47C, CREMA = 0xFFF8F1E2, NO_LLEGA = 0xFFFF938A;

	final int color;
	private final AvatarRenderState tendero;
	private final List<Boton> pestanas = new ArrayList<>(), tintes = new ArrayList<>(), acciones = new ArrayList<>(), otros = new ArrayList<>(), hojas = new ArrayList<>();
	private Boton encargo;
	private final Map<Boton, List<Boton>> contenidos = new IdentityHashMap<>();
	/** Lo que dice cada sección; ninguna, si van todos seguidos. */
	private final String[] secciones;
	/** El reparto de los estantes, que solo se calcula al cambiar de tamaño: columnas, renglones de los nombres, líneas de la ficha y lo que mide un dibujo. */
	private float[] reparto;
	private float repartida;

	TiendaPropia(VentanaPropia ventana, Map<String, String> marcas) {
		super(ventana, marcas);
		this.color = 0xFF000000 | Integer.parseInt(marcas.get("color"));
		this.tendero = vecino(marcas.get("quien"));
		this.secciones = marcas.containsKey("secciones") ? marcas.get("secciones").split("/") : new String[0];
	}

	void preparar() {
		if (!this.acciones.isEmpty()) {
			return;
		}
		this.varios(this.pestanas, this.marcas.get("pestanas"), "pestana");
		this.varios(this.tintes, this.marcas.get("colores"), "tinte");
		this.varios(this.otros, this.marcas.get("otros"), "otros");
		this.varios(this.hojas, this.hay("hoja") ? "Página anterior/Página siguiente" : null, "hoja");
		if (this.hay("mision")) {
			this.encargo = this.nuevo(this.marcas.get("mision"), () -> this.tocar("mision", 0));
		}
		for (int k = 0; k < 5; k++) {
			int cual = k;
			this.acciones.add(this.nuevo("Hacer", () -> this.tocar(this.elegida.marcas.get("pieza"), cual)));
		}
	}

	/** @param cuales lo que dicen, entre barras, o null. @param cosa lo que se le cuenta al servidor */
	final void varios(List<Boton> l, String cuales, String cosa) {
		String[] t = cuales == null ? new String[0] : cuales.split("/");
		for (int k = 0; k < t.length; k++) {
			int cual = k;
			l.add(this.nuevo(t[k], () -> this.tocar(cosa, cual)));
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
		List<Boton> l = this.piezas().stream().filter(b -> !b.marcas.containsKey("de")).toList();
		Boton mira = l.isEmpty() ? null : this.mira(l, this.marcas.get("elegido"));
		int w = Math.min(p.ancho - 32, ANCHO), h = Math.min(p.alto - 24, ALTO), izq = Math.clamp(Math.round(w * .39F), 300, 352);
		float x = Math.round((p.ancho - w) / 2F), y = Math.round((p.alto - h) / 2F), arriba = y + CABECERA + M, alto = h - CABECERA - 2 * M, dx = x + izq + 2 * M, dw = w - izq - 3 * M;
		VentanaPropia.tintar(tinte(this.marcas.get("figura")));
		VentanaPropia.marco(p, x, y, w, h);
		this.toldo(p, x, y, w, salida);
		// La ficha mide lo mismo con todos los de la pestaña: así nada se mueve al pasar de uno a otro.
		float ficha = FICHA + (l.stream().anyMatch(b -> b.marcas.containsKey("a1")) ? OTROS : 0) + (l.stream().anyMatch(b -> b.marcas.containsKey("lleva")) ? LLEVA : 0);
		float telas = this.pestanas.size() > 1 ? PESTANA + 9 : 0, baja = telas + (this.hay("lee") ? TELAS : 0), pie = this.hay("otros") || this.hay("tope") ? PIE : 0;
		if (this.reparto == null || this.repartida != w * 10_000 + h) {
			this.repartida = w * 10_000 + h;
			this.reparto = this.repartir(p, l, dw - 12, alto - baja - pie - 10);
			this.reparto[3] = Math.clamp(l.stream().filter(b -> !this.telas(b)).mapToInt(b -> Parrafo.lineas(p, b.ayuda, izq - 26)).max().orElse(2), 2, (int) Math.max(2, (alto - 10 - ESCENA - ficha) / Parrafo.LINEA));
		}
		int lineas = (int) this.reparto[3];
		ficha += lineas * Parrafo.LINEA;
		this.girar();
		this.escena(p, x + M, arriba, izq, alto - ficha - 10, mira);
		this.ficha(p, x + M, arriba + alto - ficha, izq, ficha, lineas, mira);
		if (telas > 0) {
			this.pestanas(p, dx, arriba, dw);
		}
		if (baja > telas) {
			this.telas(p, dx, arriba + telas, dw);
		}
		if (l.isEmpty() && this.secciones.length == 0) {
			this.nada(p, dx, arriba + baja, dw, alto - baja - pie);
		} else if (this.hay("casillas")) {
			this.casillas(p, dx, arriba + baja, dw, alto - baja - pie, l);
		} else {
			this.estantes(p, dx, arriba + baja, dw, alto - baja - pie, l);
		}
		if (this.hay("tope")) {
			this.hoy(p, dx, arriba + alto - PIE + 8, dw, PIE - 8);
		} else if (pie > 0) {
			this.pie(p, dx, arriba + alto - PIE + 8, dw, PIE - 8);
		}
		return new float[] {x, y, w, h};
	}

	static Tinte tinte(String tienda) {
		return switch (tienda) {
			case "instrumentos" -> Tinte.MUSICA;
			case "barra" -> Tinte.ROJO;
			default -> Tinte.por(tienda);
		};
	}

	// ---- La cabecera ----

	final void toldo(Pintor p, float x, float y, float w, Boton salida) {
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
		String nombre = VentanaPropia.plano(this.ventana.getTitle());
		p.desde("gruesa_18", nombre, tx, y + 41, libre, 0xFFFFFFFF);
		if (this.encargo != null) {
			String t = this.marcas.get("mision");
			float mx = tx + p.mide("gruesa_18", nombre) + 12, an = p.mide("gruesa_10", t) + 24, k = this.encargo.hundido, s = this.encargo.sobre;
			this.encargo.visible = true;
			this.ventana.colocar(this.encargo, mx, y + 26, an, 20);
			p.caja(mx, y + 28, an, 19, 7, 0x70000000);
			p.caja(mx, y + 26.5F + k, an, 19, 7, ARGB.srgbLerp(.5F * s, 0xFFFFDC7C, 0xFFFFFFFF), ARGB.srgbLerp(.4F * s, 0xFFF2AE38, 0xFFFFFFFF), false);
			p.texto("gruesa_13", "!", mx + 8, y + 40.5F + k, VentanaPropia.TINTA);
			p.texto("gruesa_10", t, mx + 16, y + 39.5F + k, VentanaPropia.TINTA);
		}
		String dice = this.marcas.getOrDefault("dice", this.marcas.getOrDefault("saluda", ""));
		Parrafo.enLinea(p, "fina_12", dice, tx, y + 57, libre, this.hay("dice") ? VentanaPropia.ORO : VentanaPropia.ACOMPANA, this.ventana.lleva());
	}

	// ---- El artículo ----

	private void escena(Pintor p, float x, float y, float w, float h, Boton mira) {
		int luz = this.luz(mira != null && (this.marcas.get("figura").equals("arsenal") || mira.marcas.containsKey("fondo")) ? color(mira) : this.color);
		this.escena = new float[] {x, y, w, h};
		LocalPlayer yo = Minecraft.getInstance().player;
		String espalda = mira == null ? null : mira.marcas.get("espalda"), vista = mira == null ? null : mira.marcas.get("vista");
		float cabeceo = AurasPropias.CABECEO, medio = x + w / 2, ancha = Math.min(h / 2.5F, w / 2.8F), pies = tarima(p, x, y, w, h, ancha, luz), cabe = pies - y - 14;
		if (mira == null) { // No hay nada que enseñar: quien atiende.
			if (this.tendero != null) {
				float bloque = cabe / 2.05F;
				sombra(p, medio, pies, bloque);
				this.personaje(p, this.tendero, x, y, w, h, medio, pies, bloque, cabeceo, this.vuelta(), true);
			}
		} else if (vista == null && espalda == null) {
			this.posar(p, mira, this.contenido(mira), x, y, w, h, medio, pies, ancha, cabe);
		} else if (espalda != null && yo != null) {
			String[] q = espalda.split(",");
			float bloque = cabe / 2.1F;
			sombra(p, medio, pies, bloque);
			Espalda.Colgado c2 = Espalda.COLGADOS.get(q[0]);
			this.personaje(p, CapaEspalda.probar(yo, new Puesta(yo.getUUID(), q[0], Integer.parseInt(q[1]), Float.parseFloat(q[2]))), x, y, w, h, medio, pies, bloque, cabeceo, this.vuelta() + (c2 != null && c2.y() < 0 ? 0 : 150), true);
		} else {
			AABB m = this.medidas("escaparate/" + vista);
			if (m != null) {
				boolean vuela = VUELAN.contains(vista);
				float largo = (float) Math.hypot(m.getXsize(), m.getZsize()), alto = (float) m.getYsize() * Mth.cos(cabeceo * Mth.DEG_TO_RAD) + Math.min(largo, 1.2F * (float) Math.max(m.getXsize(), m.getZsize())) * .3F * Mth.sin(cabeceo * Mth.DEG_TO_RAD);
				float bloque = Math.min(cabe / alto, TARIMA * ancha * .86F / largo), sube = vuela ? Math.max(0, (cabe - alto * bloque) * .6F) + 5 * Mth.sin(Util.getMillis() % 3_600_000 / 700F) : 0;
				sombra(p, medio, pies, Math.min(largo * bloque * .9F, TARIMA * ancha * .8F));
				this.pieza(p, x, y, w, h, medio, pies - sube, bloque, cabeceo, 180);
			}
		}
		if (mira != null && mira.marcas.containsKey("suyo")) {
			tuyo(p, x + w - 12, y + 12);
		}
		if (Math.abs(giro) < 1) {
			p.texto("fina_10", "Arrastra para girar", x + w - 10 - p.mide("fina_10", "Arrastra para girar"), y + h - 9, 0x90FFFFFF);
		}
		enmarcar(p, x, y, w, h, luz);
	}

	/** Sobre la escena: ya lo tiene. @param der dónde acaba */
	private static void tuyo(Pintor p, float der, float y) {
		float an = p.mide("gruesa_10", "Tuyo") + 28;
		p.caja(der - an, y, an, 20, 10, 0xE0103322);
		p.borde(der - an, y, an, 20, 10, 1, ARGB.color(150, VentanaPropia.VERDE));
		p.icono("hecho", der - an + 13, y + 10, 10, VentanaPropia.VERDE);
		p.texto("gruesa_10", "Tuyo", der - an + 20, y + 13.5F, VentanaPropia.VERDE);
	}

	private void ficha(Pintor p, float x, float y, float w, float h, int lineas, Boton mira) {
		VentanaPropia.hueco(p, x, y, w, h);
		if (mira == null) {
			p.centrado("gruesa_15", this.marcas.get("vacio"), x + w / 2, y + h / 2 - 8, w - 28, VentanaPropia.BLANCO);
			p.centrado("fina_12", this.marcas.get("vacio2"), x + w / 2, y + h / 2 + 12, w - 28, VentanaPropia.SUAVE);
			return;
		}
		Map<String, String> m = mira.marcas;
		float tx = x + 14, der = x + w - 14;
		// A la derecha del nombre, qué es; si es de comer, lo que alimenta.
		int medios = Integer.parseInt(m.getOrDefault("hambre", "0"));
		if (medios > 0) {
			int muslos = Math.ceilDiv(medios, 2);
			for (int k = 0; k < muslos; k++) {
				float cx = der - 13 * (muslos - k);
				p.imagenDeMinecraft(hambre("empty"), cx, y + 15, 12);
				p.imagenDeMinecraft(hambre(medios - 2 * k > 1 ? "full" : "half"), cx, y + 15, 12);
			}
			der -= 13 * muslos + 8;
		} else {
			boolean rebaja = m.containsKey("antes");
			String tipo = rebaja ? "Antes, ¤" + gg.calvos.craft.juego.Texto.numero(Integer.parseInt(m.get("antes"))) : m.get("tipo");
			float an = Math.min(p.mide("fina_12", tipo), (w - 28) * .55F);
			p.desde("fina_12", tipo, der - an, y + 26, an + 1, rebaja ? VentanaPropia.VERDE : m.containsKey("color") ? letra(mira) : VentanaPropia.ACOMPANA);
			der -= an + 10;
		}
		this.grande(p, nombre(mira), tx, y + 26, der - tx);
		if (this.telas(mira)) {
			this.tintes(p, tx, y + 38, w - 28);
		} else {
			this.explicacion.pintar(p, mira.ayuda == null ? "" : mira.ayuda, x + 13, y + 36, w - 26, lineas, false, VentanaPropia.BLANCO);
		}
		if (m.containsKey("lleva")) {
			avance(p, m, tx, y + h - 50 - LLEVA + 12, w - 28);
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

	/** Si en su ficha van los colores en lugar de su explicación. Lo que ya es suyo no cambia de color aquí. */
	private boolean telas(Boton b) {
		return this.hay("tinte") && !this.hay("lee") && !b.marcas.containsKey("suyo");
	}

	/** Los colores de las telas. */
	private void tintes(Pintor p, float x, float y, float w) {
		String[] c = this.marcas.get("tintes").split("/");
		int puesto = this.cuanto("tinte");
		float cada = w / c.length, lado = Math.min(22, cada - 3);
		for (int k = 0; k < c.length; k++) {
			Boton b = this.tintes.get(k);
			float mide = k == puesto ? Math.min(lado + 5, cada + 2) : lado, cx = x + k * cada + (cada - mide) / 2, cy = y + (lado - mide) / 2, sobre = b.sobre;
			int tela = 0xFF000000 | Integer.parseInt(c[k]);
			b.visible = true;
			this.ventana.colocar(b, x + k * cada, y - 2, cada, lado + 4);
			if (k == puesto) {
				p.velo(cx - 8, cy - 4, mide + 16, mide + 14, 0xF0000000);
			}
			p.caja(cx, cy + 1.5F, mide, mide, 6, 0x80000000);
			p.caja(cx, cy, mide, mide, 6, ARGB.srgbLerp(.18F + .2F * sobre, tela, 0xFFFFFFFF), ARGB.srgbLerp(.12F, tela, 0xFF000000), false);
			p.borde(cx, cy, mide, mide, 6, 1, ARGB.srgbLerp(sobre, k == puesto ? 0xB0FFFFFF : 0x50FFFFFF, 0xFFFFFFFF));
			if (k == puesto) { // El puesto, con su marca: clara u oscura, la que se lea.
				boolean clara = (.2126F * ARGB.red(tela) + .7152F * ARGB.green(tela) + .0722F * ARGB.blue(tela)) / 255 > .55F;
				p.icono("hecho", cx + mide / 2, cy + mide / 2, 12, clara ? 0xFF1B2233 : 0xFFFFFFFF);
			}
		}
	}

	// ---- Todos ----

	final void pestanas(Pintor p, float x, float y, float w) {
		int n = this.pestanas.size(), esta = this.cuanto("pestana");
		float an = (w - 7 * (n - 1)) / n;
		// Todas con la misma letra: la grande, si caben.
		String letra = this.pestanas.stream().allMatch(b -> p.mide("gruesa_13", VentanaPropia.plano(b.getMessage())) <= an - 10) ? "gruesa_13" : NOMBRE;
		for (int k = 0; k < n; k++) {
			Boton b = this.pestanas.get(k);
			float cx = x + k * (an + 7);
			b.visible = true;
			this.ventana.colocar(b, cx, y, an, PESTANA);
			VentanaPropia.tarjeta(p, cx, y, an, PESTANA, k == esta ? VentanaPropia.OTRO2 : VentanaPropia.CARTA, k == esta ? VentanaPropia.OTRO : VentanaPropia.CARTA2, VentanaPropia.FILO, k == esta ? 1 : b.sobre, k == esta ? 0 : b.hundido);
			p.centrado(letra, VentanaPropia.plano(b.getMessage()), cx + an / 2, y + 18, an - 8, k == esta ? VentanaPropia.ORO : VentanaPropia.BLANCO);
			if (k == esta) {
				p.caja(cx + 12, y + PESTANA - 6.5F, an - 24, 2, 1, VentanaPropia.ORO);
			}
		}
	}

	/** Las columnas con las que el dibujo queda más grande, siempre que los nombres quepan enteros: en un renglón o en dos. Si aun así queda pequeño, sin nombres. */
	private float[] repartir(Pintor p, List<Boton> l, float w, float h) {
		if (!l.isEmpty() && l.stream().noneMatch(b -> this.contenido(b).isEmpty())) { // Solo lotes: uno por estante.
			return new float[] {JUNTOS, 0, this.lado(l, JUNTOS, 0, w, h), 2};
		}
		float[] mejor = {7, 2, 0, 2};
		for (int c = Math.clamp(l.size(), 1, 3); c <= 7; c++) {
			int van = renglones(p, l, w / c - 4);
			float lado = this.lado(l, c, van, w, h);
			if (van <= 2 && lado > mejor[2] + .5F) {
				mejor = new float[] {c, van, lado, 2};
			}
		}
		for (int c = 4; c <= 9 && mejor[2] < CHICO || c <= 9 && c > 4 && mejor[1] == 0; c++) {
			float lado = this.lado(l, c, 0, w, h);
			if (lado > mejor[2] + .5F) {
				mejor = new float[] {c, 0, lado, 2};
			}
		}
		return mejor;
	}

	/** Cuántos dibujos caben a lo ancho en el estante de un lote, con su precio al final. */
	private static final int JUNTOS = 9;

	/** Lo que lleva un lote de varias cosas. Si no hay más que lotes, cada uno ocupa un estante entero. */
	private List<Boton> contenido(Boton b) {
		return this.contenidos.computeIfAbsent(b, q -> this.piezas().stream().filter(o -> q.marcas.get("pieza").equals(o.marcas.get("de"))).toList());
	}

	/** Lo que puede medir un dibujo con esas columnas. */
	private float lado(List<Boton> l, int columnas, int van, float w, float h) {
		return Math.min(l.size() <= POCOS ? AMPLIO : DIBUJO, Math.min(w / columnas * (van == 0 ? .9F : .82F), (h - SECCION * this.secciones.length) / this.filas(l, columnas).size() - bajo(van) - 8));
	}

	/** Lo que va en cada estante, de arriba abajo. @param seccion la que empieza en él, o -1 */
	private record Fila(int seccion, List<Boton> cosas) {
	}

	private List<Fila> filas(List<Boton> l, int columnas) {
		List<Fila> r = new ArrayList<>();
		for (int s = 0; s < Math.max(1, this.secciones.length); s++) {
			String cual = String.valueOf(s);
			List<Boton> suyos = this.secciones.length == 0 ? l : l.stream().filter(b -> cual.equals(b.marcas.get("sec"))).toList();
			for (int n = 0; n == 0 || n < suyos.size(); n += columnas) {
				r.add(new Fila(n > 0 || this.secciones.length == 0 ? -1 : s, suyos.subList(n, Math.min(suyos.size(), n + columnas))));
			}
		}
		if (r.size() == 1 && l.size() > POCOS) { // Dos como poco, aunque el de abajo esté vacío.
			r.add(new Fila(-1, List.of()));
		}
		return r;
	}

	private void estantes(Pintor p, float x, float y, float w, float h, List<Boton> l) {
		VentanaPropia.hueco(p, x, y, w, h);
		int columnas = (int) this.reparto[0];
		List<Fila> filas = this.filas(l, columnas);
		float ancho = (w - 12) / columnas, alto = (h - 10 - SECCION * this.secciones.length) / filas.size(), hasta = alto - bajo((int) this.reparto[1]), cy = y + 5;
		if (filas.size() == 1) { // La única, a media altura.
			float sobra = Math.max(0, hasta - this.reparto[2] - 46);
			hasta -= sobra;
			alto -= sobra;
			cy += sobra * .45F;
		}
		float[] sitio = new float[filas.size()];
		for (int f = 0; f < filas.size(); f++) {
			int s = filas.get(f).seccion;
			if (s >= 0) {
				VentanaPropia.seccion(p, this.secciones[s], x + 10, cy + 14, w - 20);
				cy += SECCION;
			}
			sitio[f] = cy;
			this.estante(p, x + 1, cy, w - 2, hasta);
			cy += alto;
		}
		for (int f = 0; f < filas.size(); f++) {
			List<Boton> q = filas.get(f).cosas;
			if (q.isEmpty() && filas.get(f).seccion >= 0 && this.hay("vacias")) {
				p.centrado("fina_12", this.marcas.get("vacias").split("/")[filas.get(f).seccion], x + w / 2, sitio[f] + hasta / 2 + 4, w - 40, VentanaPropia.SUAVE);
			}
			if (columnas == JUNTOS && !q.isEmpty() && !this.contenido(q.getFirst()).isEmpty()) {
				this.lote(p, q.getFirst(), x + 6, sitio[f], w - 12, alto, hasta, this.reparto[2]);
				continue;
			}
			for (int i = 0; i < q.size(); i++) {
				if (q.get(i) != this.elegida) {
					this.articulo(p, q.get(i), x + 6 + i * ancho, sitio[f], ancho, alto, hasta, this.reparto[2]);
				}
			}
		}
		for (int f = 0; f < filas.size(); f++) { // La elegida sale por delante de las demás.
			int i = filas.get(f).cosas.indexOf(this.elegida);
			if (i >= 0 && (columnas != JUNTOS || this.contenido(this.elegida).isEmpty())) {
				this.articulo(p, this.elegida, x + 6 + i * ancho, sitio[f], ancho, alto, hasta, this.reparto[2]);
			}
		}
	}

	/** Varias cosas que se venden juntas: todo el estante es el botón. */
	private void lote(Pintor p, Boton b, float x, float y, float w, float h, float hasta, float lado) {
		b.visible = true;
		this.ventana.colocar(b, x, y, w, h);
		float e = this.destaca(b), base = y + hasta, paso = w / JUNTOS, luz = Math.max(e, .4F * b.sobre);
		p.foco(x + w / 2, y + 1, base + 1, w * .9F, w * 1.15F, ARGB.color(Math.round(150 * luz), this.foco(this.color)));
		this.iluminar(p, x - 6, base, w + 12, luz);
		List<Boton> q = this.contenido(b);
		for (int k = 0; k < q.size(); k++) {
			this.cosa(p, this.objeto(q.get(k)), x + (k + .5F) * paso, base, lado, e, b, agotado(b));
		}
		this.etiqueta(p, b.marcas, x + w - paso * .8F, base, e);
	}

	/** El color de la luz que cae sobre lo elegido: casi blanca, con algo del de la tienda. */
	private int foco(int color) {
		return ARGB.srgbLerp(.72F, color, 0xFFFFFFFF);
	}

	/** El trozo de balda que queda bajo el foco. */
	private void iluminar(Pintor p, float x, float base, float w, float cuanto) {
		p.caja(x, base, w, BALDA, 0, ARGB.color(Math.round(90 * cuanto), 0xFFFFF1D6));
	}

	/** Lo que ahora no se puede comprar: el artículo se ve apagado. */
	private static boolean agotado(Boton b) {
		return b.marcas.getOrDefault("rotulo", "").startsWith("GRIS");
	}

	/** Un objeto sobre la balda, con su sombra y cuántos van. El elegido es más grande y flota. @param e cuánto destaca */
	private void cosa(Pintor p, ItemStack i, float cx, float base, float lado, float e, Boton b, boolean agotado) {
		int tinte = agotado ? ARGB.srgbLerp(.55F * e, APAGADO, 0xFFFFFFFF) : 0xFFFFFFFF;
		float crece = 1 + .18F * e, grande = lado * crece, sube = this.sube(b, e);
		p.imagenDe("escena/brillo", cx - grande * .5F, base - lado * .09F, Math.round(grande), Math.round(lado * .2F), ARGB.color(Math.round(176 - 40 * e), 0xFF000000));
		p.objeto(i, cx, base - grande / 2 + 1 - sube, Math.round(grande), tinte);
		if (i.getCount() > 1) {
			String t = String.valueOf(i.getCount());
			p.contorno("gruesa_13", t, cx + grande * .44F - p.mide("gruesa_13", t) / 2F + 3, base - 4 - sube, 1.3F, agotado ? 0xFF9A98A6 : 0xFFFFFFFF);
		}
	}

	/** Lo que se levanta de la balda: un poco al señalarlo; el elegido se queda en el aire. */
	private float sube(Boton b, float e) {
		return 3 * b.sobre * (1 - e) + (4.5F + 1.2F * Mth.sin(Util.getMillis() % 3_600_000 / 520F)) * e - 1.5F * b.hundido;
	}

	/** Lo que lleva encima, como en el inventario: abajo, lo que tiene a mano. */
	private void casillas(Pintor p, float x, float y, float w, float h, List<Boton> l) {
		VentanaPropia.hueco(p, x, y, w, h);
		float entre = 4, lado = Math.min((w - 24 - 8 * entre) / 9, (h - 34 - 3 * entre) / 4), cx = x + (w - 9 * lado - 8 * entre) / 2, cy = y + (h - 4 * lado - 3 * entre - 10) / 2;
		Runnable ultima = () -> {
		};
		for (int n = 0; n < 36; n++) {
			String cual = String.valueOf(n);
			float bx = cx + n % 9 * (lado + entre), by = cy + (n < 9 ? 3 * (lado + entre) + 10 : (n / 9 - 1) * (lado + entre));
			Boton b = l.stream().filter(q -> cual.equals(q.marcas.get("hueco"))).findFirst().orElse(null);
			if (b == null) {
				hueco(p, bx, by, lado, 0, false);
			} else if (b == this.elegida) { // Sale por delante de las demás.
				ultima = () -> this.casilla(p, b, this.objeto(b), bx, by, lado, true);
			} else {
				this.casilla(p, b, this.objeto(b), bx, by, lado, true);
			}
		}
		ultima.run();
	}

	/** Estantes sin nada. */
	private void nada(Pintor p, float x, float y, float w, float h) {
		VentanaPropia.hueco(p, x, y, w, h);
		float alto = (h - 10) / 2;
		for (int f = 0; f < 2; f++) {
			this.estante(p, x + 1, y + 5 + f * alto, w - 2, alto - bajo(0));
		}
	}

	// ---- Alrededor de los estantes ----

	/** El color de todo lo que se tiñe en la página. Al señalar otro se lee su nombre. */
	private void telas(Pintor p, float x, float y, float w) {
		String cual = VentanaPropia.plano(this.tintes.stream().filter(b -> b.sobre > .5F).findFirst().orElse(this.tintes.get(this.cuanto("tinte"))).getMessage());
		p.desde("gruesa_10", "Color: " + cual, x + 4, y + 14.5F, 104, VentanaPropia.ACOMPANA);
		this.tintes(p, x + 112, y, w - 112);
	}

	/** Cuánto se ha ganado hoy de lo que se puede. */
	private void hoy(Pintor p, float x, float y, float w, float h) {
		int van = this.cuanto("hoy"), tope = this.cuanto("tope");
		boolean lleno = van >= tope;
		String t = "¤" + gg.calvos.craft.juego.Texto.numero(van) + " de ¤" + gg.calvos.craft.juego.Texto.numero(tope);
		VentanaPropia.hueco(p, x, y, w, h);
		p.texto("gruesa_10", lleno ? "Has llegado al máximo de hoy" : "Ganado hoy con tus ventas", x + 14, y + 15, lleno ? VentanaPropia.VERDE : VentanaPropia.BLANCO);
		p.texto("gruesa_10", t, x + w - 14 - p.mide("gruesa_10", t), y + 15, VentanaPropia.ORO);
		barra(p, x + 14, y + 22, w - 28, 7, (float) van / tope, lleno ? VentanaPropia.VERDE : VentanaPropia.ORO);
	}

	/** Los demás botones y, si hay más de una, las páginas. */
	private void pie(Pintor p, float x, float y, float w, float h) {
		String[] q = this.marcas.get("otros").split("/");
		float paginas = this.hojas.isEmpty() ? 0 : 124, an = (w - paginas - 8 * (q.length - 1)) / q.length;
		for (int k = 0; k < q.length; k++) {
			this.accion(p, this.otros.get(k), q[k], x + k * (an + 8), y, an, h);
		}
		for (int k = 0; k < this.hojas.size(); k++) {
			Boton b = this.hojas.get(k);
			float bx = k == 0 ? x + w - paginas + 12 : x + w - 32;
			b.visible = true;
			this.ventana.colocar(b, bx, y, 32, h);
			VentanaPropia.tarjeta(p, bx, y, 32, h, VentanaPropia.CARTA, VentanaPropia.CARTA2, VentanaPropia.FILO, b.sobre, b.hundido);
			p.icono(k == 0 ? "anterior" : "siguiente", bx + 16, y + h / 2 - 1 + 1.5F * b.hundido, 12, VentanaPropia.BLANCO);
		}
		if (paginas > 0) {
			p.centrado("gruesa_13", this.marcas.get("hoja") + "/" + this.marcas.get("hojas"), x + w - paginas / 2 + 6, y + h / 2 + 4, 44, VentanaPropia.BLANCO);
		}
	}

	/** Lo que hay desde la balda hasta el estante de abajo. @param renglones los del nombre */
	private static float bajo(int renglones) {
		return ETIQUETA + 6 + renglones * RENGLON;
	}

	/** En cuántos caben todos los nombres; 9 si en ninguno. Una palabra larga puede encoger un poco. */
	private static int renglones(Pintor p, List<Boton> l, float ancho) {
		int mas = 1;
		for (Boton b : l) {
			mas = Math.max(mas, Arrays.stream(nombre(b).split(" ")).anyMatch(t -> p.mide(NOMBRE, t) * .88F > ancho) ? 9 : enRenglones(p, nombre(b), ancho).size());
		}
		return mas;
	}

	/** Por palabras, aunque una no quepa del todo: al escribirla encoge. */
	private static List<String> enRenglones(Pintor p, String t, float ancho) {
		List<String> l = new ArrayList<>();
		for (String palabra : t.split(" ")) {
			if (!l.isEmpty() && p.mide(NOMBRE, l.getLast() + " " + palabra) <= ancho) {
				l.set(l.size() - 1, l.getLast() + " " + palabra);
			} else {
				l.add(palabra);
			}
		}
		return l;
	}

	private static final String NOMBRE = "gruesa_10";

	/** Una balda de lado a lado, con la luz que le cae y la sombra que echa. @param alto hasta ella */
	private void estante(Pintor p, float x, float y, float w, float alto) {
		float base = y + alto;
		p.caja(x, y, w, alto, 0, 0x00000000, ARGB.color(34, ARGB.srgbLerp(.5F, this.color, 0xFFFFFFFF)), false);
		p.caja(x, base, w, 3, 0, ARGB.srgbLerp(.10F, CANTO, this.color));
		p.caja(x, base + 3, w, BALDA - 3, 0, ARGB.srgbLerp(.14F, MADERA, this.color), ARGB.srgbLerp(.14F, MADERA2, this.color), false);
		p.caja(x, base + BALDA, w, 7, 0, 0x66000000, 0x00000000, false);
	}

	/** @param hasta a qué altura está la balda */
	private void articulo(Pintor p, Boton b, float x, float y, float w, float h, float hasta, float lado) {
		ItemStack i = this.objeto(b);
		if (this.hay("describe")) {
			this.leer(b, i, x, y, w, h);
		} else {
			b.visible = true;
			this.ventana.colocar(b, x, y, w, h);
		}
		Map<String, String> m = b.marcas;
		float e = this.destaca(b), base = y + hasta, cx = x + w / 2, vivo = Math.max(e, .5F * b.sobre);
		int luz = m.containsKey("fondo") ? 0xFF000000 | Integer.parseInt(m.get("fondo")) : this.color, halo = Math.round(lado * 1.7F);
		boolean agotado = agotado(b);
		p.imagenDe("escena/brillo", cx - halo / 2F, base - lado * .5F - halo / 2F, halo, halo, ARGB.color(Math.round((m.containsKey("fondo") ? 110 : agotado ? 10 : 36) + 70 * vivo), ARGB.srgbLerp(.35F, luz, 0xFFFFFFFF)));
		float ancho = Math.min(w * 1.5F, lado * 2.1F);
		p.foco(cx, y + 1, base + 1, ancho * .36F, ancho, ARGB.color(Math.round(225 * e), this.foco(luz)));
		p.imagenDe("escena/brillo", cx - ancho * .5F, base - 4, Math.round(ancho), 16, ARGB.color(Math.round(230 * e + 50 * b.sobre * (1 - e)), 0xFFFFF1D6));
		List<Boton> lleva = this.contenido(b);
		if (lleva.isEmpty()) {
			this.cosa(p, i, cx, base, lado, e, b, agotado);
		} else { // Varias cosas: las cuatro primeras, juntas.
			float sube = this.sube(b, e), grande = lado * (1 + .18F * e);
			p.imagenDe("escena/brillo", cx - grande * .5F, base - lado * .09F, Math.round(grande), Math.round(lado * .2F), 0xA0000000);
			for (int k = 0; k < Math.min(4, lleva.size()); k++) {
				p.objeto(this.objeto(lleva.get(k)), cx + (k % 2 - .5F) * grande * .5F, base - grande * (k < 2 ? .74F : .25F) - sube, Math.round(grande * .54F), agotado ? APAGADO : 0xFFFFFFFF);
			}
		}
		if (m.containsKey("oferta")) {
			String t = m.get("oferta");
			float an = p.mide("gruesa_10", t) + 9, ox = Math.min(cx + lado * .55F, x + w - 4) - an, oy = base - lado - 1;
			p.caja(ox, oy + 1.5F, an, 14, 5, 0x70000000);
			p.caja(ox, oy, an, 14, 5, 0xFFE0523F, 0xFFB9352B, false);
			p.texto("gruesa_10", t, ox + 4.5F, oy + 10.5F, 0xFFFFFFFF);
		}
		this.etiqueta(p, m, cx, base, e);
		List<String> q = this.reparto[1] == 0 ? List.of() : enRenglones(p, nombre(b), w - 4);
		for (int k = 0; k < q.size(); k++) {
			p.centrado(NOMBRE, q.get(k), cx, base + ETIQUETA + 9 + k * RENGLON, w - 6, ARGB.srgbLerp(Math.max(e, b.sobre), agotado ? VentanaPropia.SUAVE : VentanaPropia.ACOMPANA, VentanaPropia.BLANCO));
		}
	}

	/** La que cuelga de la balda: lo que cuesta, o que ya es suyo. La de lo elegido es de papel. @param e cuánto destaca */
	private void etiqueta(Pintor p, Map<String, String> m, float cx, float base, float e) {
		// Lo que diga el servidor, si dice algo: de qué color y qué.
		String dice = m.getOrDefault("rotulo", "");
		int corte = dice.indexOf(' ');
		boolean suyo = m.containsKey("suyo") || dice.startsWith("HECHO"), vale = m.containsKey("cuesta");
		int precio = Integer.parseInt(m.getOrDefault("cuesta", "0"));
		if (!suyo && !vale && corte < 0 && !m.containsKey("cuenta")) {
			return;
		}
		String que = corte > 0 ? dice.substring(corte + 1) : suyo ? "Tuyo" : precio > 0 ? "¤" + gg.calvos.craft.juego.Texto.numero(precio) : vale ? "Premio" : m.get("cuenta").replace("/", " de ");
		int letra = suyo || m.containsKey("antes") || dice.startsWith("VERDE") ? VentanaPropia.VERDE : dice.startsWith("ORO") ? VentanaPropia.ORO : precio == 0 ? VentanaPropia.ACOMPANA : precio > this.cuanto("monedas") ? NO_LLEGA : VentanaPropia.ORO;
		float an = p.mide(NOMBRE, que) + (suyo ? 24 : 14) + 4 * e, x = cx - an / 2, y = base - 1, alto = ETIQUETA + e;
		p.caja(x, y + 1.5F + e, an, alto, 5, ARGB.color(Math.round(102 + 40 * e), 0xFF000000));
		p.caja(x, y, an, alto, 5, ARGB.srgbLerp(e, suyo ? 0xFF173A28 : 0xFF2B1D10, 0xFFFFFAF0), ARGB.srgbLerp(e, suyo ? 0xFF0F2B1D : 0xFF1C1209, 0xFFEFE0C4), false);
		p.borde(x, y, an, alto, 5, 1, ARGB.srgbLerp(e, ARGB.color(suyo ? 130 : 90, suyo ? VentanaPropia.VERDE : CANTO), 0x00FFFFFF));
		int tinta = ARGB.srgbLerp(e, letra, suyo || letra == VentanaPropia.VERDE ? 0xFF1E7A43 : letra == NO_LLEGA ? 0xFFB3372C : 0xFF3A2712);
		if (suyo) {
			p.icono("hecho", x + 11 + 2 * e, y + alto / 2, 8, tinta);
		}
		if (e > .5F && que.startsWith("¤")) { // La moneda no se tiñe de tinta: sigue siendo de oro.
			String cuanto = que.substring(1);
			float mide = p.mide(NOMBRE, "¤") + p.mide(NOMBRE, cuanto), tx = cx - mide / 2;
			p.texto(NOMBRE, "¤", tx, y + 11 + .5F * e, VentanaPropia.ORO);
			p.texto(NOMBRE, cuanto, tx + p.mide(NOMBRE, "¤"), y + 11 + .5F * e, tinta);
		} else {
			p.centrado(NOMBRE, que, cx + (suyo ? 5 : 0), y + 11 + .5F * e, an - 6, tinta);
		}
	}
}
