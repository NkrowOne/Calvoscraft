package gg.calvos.craft.cliente;

import gg.calvos.craft.cliente.VentanaPropia.Boton;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;

/**
 * «Mi buzón» (juego/MenuBuzon.java): a la izquierda, la caja abierta con lo que se señala y quién lo ha enviado; a la derecha, lo que hay por recoger y, debajo, el inventario, que es adonde va.
 * La caja sale de herramientas/generar_paquete.py.
 */
final class BuzonPropio extends MenuPropio {
	private static final float FICHA = 62, BOTON = 40, ENTRE = 8, TITULO = 25;
	private static final int COLUMNAS = 8, FILAS = 3, HUECOS = 36, POR_FILA = 9;
	/** Lo que tarda un objeto en salir de la caja y en llegar al inventario, en milisegundos. */
	private static final float SALE = 320, VUELA = 460;
	private static final float CABECEO = 22;

	private record Visto(ItemStack cosa, float x, float y) {
	}

	private record Vuelo(ItemStack cosa, float x, float y, long desde) {
	}

	/** Dónde estaba cada objeto: el que se recoge vuela desde ahí. Cada vez que el servidor contesta la ventana es otra. */
	private static final Map<String, Visto> VISTOS = new HashMap<>();
	private static final List<Vuelo> VUELAN = new ArrayList<>();

	private final int caben;
	private final Figura caja = new Figura(objeto("paquete/abierto"));
	private final Map<Boton, Figura> cosas = new IdentityHashMap<>();
	private List<Boton> todos;
	private Map<String, Boton> remite;
	private Boton hacer, fuera;
	private long desde;

	BuzonPropio(VentanaPropia ventana, Map<String, String> marcas) {
		super(ventana, marcas);
		this.caben = this.cuanto("caben");
	}

	private void preparar() {
		if (this.hacer != null) {
			return;
		}
		this.todos = this.piezas().stream().filter(b -> b.marcas.containsKey("de")).toList();
		this.remite = new HashMap<>();
		this.piezas().stream().filter(b -> !b.marcas.containsKey("de")).forEach(b -> this.remite.put(b.marcas.get("pieza"), b));
		this.hacer = this.nuevo("Recoger", () -> this.tocar(this.todos.isEmpty() ? "enviar" : "todo", 0));
		if (this.sigue) {
			long ahora = Util.getMillis();
			this.todos.forEach(b -> VISTOS.remove(b.marcas.get("pieza")));
			VISTOS.values().forEach(v -> VUELAN.add(new Vuelo(v.cosa, v.x, v.y, ahora)));
		} else {
			VUELAN.clear();
		}
		VISTOS.clear();
		if (!this.todos.isEmpty()) {
			this.mira(this.todos, null);
		}
	}

	/** Un clic en una cosa la recoge. */
	@Override
	boolean alPulsar(Boton b) {
		if (b.marcas.containsKey("de")) {
			this.tocar(b.marcas.get("pieza"), 0);
		}
		return true;
	}

	@Override
	float[] dibujar(Pintor p, Boton salida) {
		this.preparar();
		int w = Math.min(p.ancho - 32, VitrinaPropia.ANCHO), h = Math.min(p.alto - 24, VitrinaPropia.ALTO), izq = Math.clamp(Math.round(w * .44F), 330, 400);
		float x = Math.round((p.ancho - w) / 2F), y = Math.round((p.alto - h) / 2F), arriba = y + CAB + M, alto = h - CAB - 2 * M, dx = x + izq + 2 * M, dw = w - izq - 3 * M;
		VentanaPropia.marco(p, x, y, w, h);
		VentanaPropia.cabecera(p, x, y, w, CAB, "barrio_c", 420, 52);
		VentanaPropia.bajoCabecera(p, x, y + CAB, w);
		this.cabecera(p, "paquetes", "Mi buzón", this.marcas.get("saluda"), x, y, w, salida);
		this.girar();
		Boton senala = this.senalada(this.todos);
		this.elegida = senala == null ? this.elegida : senala;
		float ficha = arriba + alto - BOTON - ENTRE - FICHA;
		this.escenario(p, this.elegida, x + M, arriba, izq, ficha - ENTRE - arriba);
		this.ficha(p, this.elegida, x + M, ficha, izq);
		this.macizo(p, this.hacer, Color.ORO, this.todos.isEmpty() ? "Enviar un paquete" : this.todos.size() == 1 ? "Recoger" : "Recoger todo", x + M, arriba + alto - BOTON, izq, BOTON);
		// Los huecos del inventario, algo más pequeños que los del buzón.
		float lado = Math.min((dw - 24 - 5 * (COLUMNAS - 1)) / COLUMNAS, (alto - ENTRE - 2 * TITULO - 20 - 5 * (FILAS - 1) - 4 * 4 - 5) / (FILAS + 4 * .84F)), hueco = lado * .84F, mitad = TITULO + 10 + FILAS * lado + 5 * (FILAS - 1);
		this.recoger(p, dx, arriba, dw, mitad, lado);
		this.inventario(p, dx, arriba + mitad + ENTRE, dw, alto - mitad - ENTRE, hueco);
		return new float[] {x, y, w, h};
	}

	// ---- La caja ----

	private void escenario(Pintor p, Boton b, float x, float y, float w, float h) {
		this.escena = new float[] {x, y, w, h};
		int luz = this.luz(VentanaPropia.ORO);
		float bloque = h * .47F, medio = x + w / 2, suelo = y + h - 26 - .16F * bloque;
		fondo(p, "barrio", .72F, x, y, w, h, medio, y + h * .70F, suelo + .12F * bloque, bloque, luz);
		AABB m = this.caja.medidas;
		if (m != null) {
			sombra(p, medio, suelo, 1.3F * bloque);
			this.pieza(p, this.caja, x + 1, y + 1, w - 2, h - 2, medio, suelo, (float) m.minY, bloque, CABECEO, this.vuelta() * .35F + 24);
		}
		if (b != null) {
			if (b != this.fuera) {
				this.fuera = b;
				this.desde = Util.getMillis();
			}
			float va = Mth.clamp((Util.getMillis() - this.desde) / SALE, 0, 1), sube = 1 - (1 - va) * (1 - va) * (1 - va), boca = suelo - .52F * bloque, flota = 2.2F * Mth.sin(Util.getMillis() % 100_000 / 520F);
			int halo = Math.round(h * .95F);
			p.imagenDe("escena/brillo", medio - halo / 2F, boca - h * .22F - halo / 2F, halo, halo, ARGB.color(Math.round(120 * sube), 0xFFE2A0));
			Figura f = this.cosas.computeIfAbsent(b, q -> new Figura(this.objeto(q)));
			AABB n = f.medidas;
			if (n != null) {
				float largo = (float) Math.hypot(n.getXsize(), n.getZsize()), mide = (float) n.getYsize() * Mth.cos(CABECEO * Mth.DEG_TO_RAD) + largo * .5F * Mth.sin(CABECEO * Mth.DEG_TO_RAD), cabe = boca - 18 - (y + 36);
				float suyo = Math.min(cabe / mide, w * .46F / largo) * (.25F + .75F * sube);
				this.centrada(p, f, x + 1, y + 1, w - 2, h - 2, medio, boca + 22 - 38 * sube + flota, suyo, CABECEO, this.vuelta() + frente(this.objeto(b)));
			}
		}
		String dice = b == null ? "Buzón vacío" : this.objeto(b).getCount() > 1 ? nombre(b) + " × " + this.objeto(b).getCount() : nombre(b);
		float an = Math.min(w - 40, p.mide("gruesa_13", dice) + 24);
		p.caja(medio - an / 2, y + 9, an, 23, 11.5F, 0xB0081024);
		p.borde(medio - an / 2, y + 9, an, 23, 11.5F, 1, ARGB.color(130, luz));
		if (an < w - 40) {
			p.centrado("gruesa_13", dice, medio, y + 25, an, VentanaPropia.BLANCO);
		} else {
			Parrafo.enLinea(p, "gruesa_13", dice, medio - an / 2 + 12, y + 25, an - 24, VentanaPropia.BLANCO, this.ventana.lleva());
		}
		enmarcar(p, x, y, w, h, luz);
	}

	/** Quién lo ha enviado y cuándo. */
	private void ficha(Pintor p, Boton b, float x, float y, float w) {
		VentanaPropia.hueco(p, x, y, w, FICHA);
		if (b == null) {
			p.desde("gruesa_13", "Envía objetos a otro jugador", x + 14, y + 26, w - 28, VentanaPropia.BLANCO);
			p.desde("fina_12", "Los recogerá en su buzón, aunque ahora no esté conectado.", x + 14, y + 44, w - 28, VentanaPropia.ACOMPANA);
			return;
		}
		Boton de = this.remite.get(b.marcas.get("de"));
		int lado = Math.round(FICHA - 18);
		float tx = x + lado + 22, tw = w - lado - 34;
		p.cara(this.piel(de).body().texturePath(), true, x + 9, y + 9, lado, 7, 0xFF120C20);
		p.texto("fina_10", "Te lo ha enviado", tx, y + 17, VentanaPropia.SUAVE);
		Parrafo.enLinea(p, "gruesa_15", nombre(de), tx, y + 34, tw, VentanaPropia.BLANCO, this.ventana.lleva());
		p.desde("fina_10", "Paquete " + b.marcas.get("numero") + " · " + b.marcas.get("hace"), tx, y + 50, tw, VentanaPropia.ACOMPANA);
	}

	// ---- Lo que hay por recoger y adónde va ----

	private void recoger(Pintor p, float x, float y, float w, float h, float lado) {
		VentanaPropia.hueco(p, x, y, w, h);
		int hay = this.todos.size();
		p.texto("gruesa_13", "Por recoger", x + 12, y + 18, VentanaPropia.BLANCO);
		String cuantos = hay + " de " + this.caben;
		p.texto("gruesa_13", cuantos, x + w - 12 - p.mide("gruesa_13", cuantos), y + 18, hay >= this.caben ? 0xFFFF938A : hay == 0 ? VentanaPropia.APAGADO : VentanaPropia.ORO);
		float ix = x + (w - COLUMNAS * lado - 5 * (COLUMNAS - 1)) / 2, iy = y + TITULO;
		for (int k = this.caben - 1; k >= 0; k--) {
			if (k >= hay) {
				hueco(p, ix + k % COLUMNAS * (lado + 5), iy + k / COLUMNAS * (lado + 5), lado, 0, false);
			}
		}
		for (Boton b : this.todos) {
			if (b != this.elegida) {
				this.uno(p, b, ix, iy, lado);
			}
		}
		if (this.elegida != null) { // La última: sale hacia delante y tapa un poco a las de al lado.
			this.uno(p, this.elegida, ix, iy, lado);
		}
	}

	private void uno(Pintor p, Boton b, float ix, float iy, float lado) {
		int k = this.todos.indexOf(b);
		float cx = ix + k % COLUMNAS * (lado + 5), cy = iy + k / COLUMNAS * (lado + 5);
		int cara = Math.round(lado * .27F);
		this.casilla(p, b, this.objeto(b), cx, cy, lado, true);
		p.cara(this.piel(this.remite.get(b.marcas.get("de"))).body().texturePath(), true, cx + 3.5F, cy + 3.5F, cara, 2, 0xFF120C20);
		VISTOS.put(b.marcas.get("pieza"), new Visto(this.objeto(b), cx + lado / 2, cy + lado / 2));
	}

	private static ItemStack lleva(int k) {
		Minecraft mc = Minecraft.getInstance();
		return mc.player == null ? ItemStack.EMPTY : mc.player.getInventory().getItem(k);
	}

	private void inventario(Pintor p, float x, float y, float w, float h, float lado) {
		VentanaPropia.hueco(p, x, y, w, h);
		int libres = 0;
		for (int k = 0; k < HUECOS; k++) {
			libres += lleva(k).isEmpty() ? 1 : 0;
		}
		p.texto("gruesa_13", "Tu inventario", x + 12, y + 18, VentanaPropia.BLANCO);
		String quedan = libres == 0 ? "Sin huecos libres" : libres == 1 ? "1 hueco libre" : libres + " huecos libres";
		p.texto("fina_12", quedan, x + w - 12 - p.mide("fina_12", quedan), y + 18, libres == 0 ? 0xFFFF938A : VentanaPropia.ACOMPANA);
		float ix = x + (w - POR_FILA * lado - 4 * (POR_FILA - 1)) / 2, iy = y + TITULO;
		float rx = this.ventana.ratonX, ry = this.ventana.ratonY;
		for (int k = 0; k < HUECOS; k++) {
			float[] s = sitio(k, ix, iy, lado);
			ItemStack i = lleva(k);
			boolean encima = rx >= s[0] && ry >= s[1] && rx < s[0] + lado && ry < s[1] + lado;
			hueco(p, s[0], s[1], lado, encima ? 1 : 0, false);
			objeto(p, i, s[0], s[1], lado);
			if (encima && !i.isEmpty()) {
				this.apuntado = i;
			}
		}
		long ahora = Util.getMillis();
		VUELAN.removeIf(v -> ahora - v.desde > VUELA);
		for (Vuelo v : VUELAN) {
			float va = (ahora - v.desde) / VUELA, e = va * va * (3 - 2 * va);
			int k = llega(v.cosa);
			float[] s = k < 0 ? new float[] {x + w / 2 - lado / 2, y + h / 2 - lado / 2} : sitio(k, ix, iy, lado);
			float cx = Mth.lerp(e, v.x, s[0] + lado / 2), cy = Mth.lerp(e, v.y, s[1] + lado / 2) - 34 * Mth.sin(va * Mth.PI);
			int halo = Math.round(lado * 1.9F);
			p.imagenDe("escena/brillo", cx - halo / 2F, cy - halo / 2F, halo, halo, ARGB.color(Math.round(190 * (1 - va * .5F)), 0xFFE2A0));
			p.objeto(v.cosa, cx, cy, Math.round(lado * (.95F - .2F * va)));
		}
	}

	/** Como en el juego: las tres filas y, algo separada, la que se lleva en la mano. */
	private static float[] sitio(int k, float x, float y, float lado) {
		int fila = k < POR_FILA ? 3 : k / POR_FILA - 1;
		return new float[] {x + k % POR_FILA * (lado + 4), y + fila * (lado + 4) + (fila == 3 ? 5 : 0)};
	}

	/** El hueco en el que ha caído, o -1. */
	private static int llega(ItemStack i) {
		for (int k = 0; k < HUECOS; k++) {
			if (ItemStack.isSameItem(i, lleva(k))) {
				return k;
			}
		}
		return -1;
	}
}
