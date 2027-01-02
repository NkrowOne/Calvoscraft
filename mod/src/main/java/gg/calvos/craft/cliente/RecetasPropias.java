package gg.calvos.craft.cliente;

import gg.calvos.craft.cliente.VentanaPropia.Boton;
import java.util.List;
import java.util.Map;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;

/**
 * «Recetas» (juego/MenuRecetas.java), todo a la vez: a la izquierda, el índice; en medio, el buscador y la lista; a la derecha, la receta de lo que se elija, con lo que hace falta, en qué otros colores está y para qué sirve.
 * «Muebles» ({@link MueblesPropios}) es igual, con otra cosa a la derecha.
 */
class RecetasPropias extends MenuPropio {
	static final float NOMBRE = 46;
	private static final float FILA = 27, SUYA = 20, CAMPO = 30, TITULO = 24, TIRA = 46, ENTRE = 8, HUECO = 5;
	/** Lo que se espera desde la última letra para buscar, en milisegundos, y cuántas hacen falta. */
	private static final int ESPERA = 380, LETRAS = 3, MAXIMAS = 40;
	private static final int FALTA = 0xFFFF938A;

	/** Lo bajado en el índice y en la lista, qué lista era y lo que se está escribiendo. Cada vez que el servidor contesta la ventana es otra. */
	private static float bajado, indiceBajado;
	private static String era = "", escrito = "", buscado = "";
	private static boolean escribe;

	private final VentanaPropia.Casilla campo;
	private final List<String> temas, iconos, apartados;
	private final int tema, apartado;
	private ItemStack[] dibujos;
	List<Boton> lista, otros;
	private List<Boton> casillas, materiales, salen, usos;
	private Boton donde;
	private Boton[] botonTema, botonSuyo;
	private Boton ahora, anterior, siguiente, masOtros, masUsos;
	private String pedido;
	private long tecla;
	private float sobra, indiceSobra, listaX, listaY, listaW, listaH;

	RecetasPropias(VentanaPropia ventana, Map<String, String> marcas) {
		this(ventana, marcas, "Busca un objeto");
	}

	/** @param pista lo que se lee en el buscador antes de escribir */
	RecetasPropias(VentanaPropia ventana, Map<String, String> marcas, String pista) {
		super(ventana, marcas);
		this.temas = List.of(marcas.get("temas").split("/"));
		this.iconos = List.of(marcas.get("iconos").split("/"));
		this.apartados = this.hay("apartados") ? List.of(marcas.get("apartados").split("/")) : List.of();
		this.tema = this.cuanto("tema");
		this.apartado = this.cuanto("apartado");
		indiceBajado = this.sigue ? indiceBajado : 0;
		this.pedido = marcas.getOrDefault("busca", "");
		if (!this.sigue || !escribe || !this.pedido.strip().equals(buscado)) { // No contesta a lo que se está escribiendo.
			escrito = this.pedido;
			escribe = false;
		}
		if (!this.sigue || !era.equals(marcas.get("lista"))) {
			bajado = 0;
		}
		era = marcas.get("lista");
		this.campo = ventana.casilla(pista, escrito, MAXIMAS);
	}

	/** Una sola vez, al empezar a dibujar. */
	void preparar() {
		if (this.ahora != null) {
			return;
		}
		List<Boton> todo = this.piezas();
		this.lista = de(todo, "l");
		this.otros = de(todo, "v");
		this.casillas = de(todo, "g");
		this.materiales = de(todo, "m");
		this.salen = de(todo, "s");
		this.usos = de(todo, "u");
		this.donde = de(todo, "d").stream().findFirst().orElse(null);
		this.dibujos = this.iconos.stream().map(VentanaPropia::objeto).toArray(ItemStack[]::new);
		this.botonTema = this.varios(this.temas, "tema");
		this.botonSuyo = this.varios(this.apartados, "apartado");
		this.ahora = this.nuevo("Puedo fabricar", () -> this.indice("ahora", 0));
		this.anterior = this.nuevo("Receta anterior", () -> this.tocar("hoja", 0));
		this.siguiente = this.nuevo("Receta siguiente", () -> this.tocar("hoja", 1));
		this.masOtros = this.nuevo("Ver todos", () -> this.indice("variantes", 0));
		this.masUsos = this.nuevo("Ver todos sus usos", () -> this.indice("usos", 0));
		this.elegida = this.lista.stream().filter(b -> b.marcas.containsKey("este")).findFirst().orElse(this.lista.isEmpty() ? null : this.lista.getFirst());
		if (!escribe) {
			this.ventana.setFocused(null);
		}
	}

	private static List<Boton> de(List<Boton> l, String sec) {
		return l.stream().filter(b -> sec.equals(b.marcas.get("sec"))).toList();
	}

	private Boton[] varios(List<String> l, String cosa) {
		Boton[] b = new Boton[l.size()];
		for (int k = 0; k < b.length; k++) {
			int n = k;
			b[k] = this.nuevo(l.get(k), () -> this.indice(cosa, n));
		}
		return b;
	}

	/** Otra lista: lo escrito en el buscador ya no cuenta. */
	private void indice(String cosa, int cual) {
		escrito = "";
		escribe = false;
		this.campo.caja.setValue("");
		this.pedido = "";
		this.tocar(cosa, cual);
	}

	@Override
	boolean es(Boton b) {
		return b == this.elegida || b.marcas.containsKey("este") || b == this.ahora && this.hay("ahora");
	}

	@Override
	boolean alPulsar(Boton b) {
		String sec = b.marcas.get("sec");
		if ("l".equals(sec) || "v".equals(sec) || "u".equals(sec) || b.marcas.containsKey("ir")) {
			escribe = false;
			this.tocar(b.marcas.get("pieza"), 0);
		}
		return true;
	}

	@Override
	boolean rueda(float cuanto) {
		if (this.ventana.ratonX < this.listaX) {
			indiceBajado = Mth.clamp(indiceBajado - 30 * Math.signum(cuanto), 0, this.indiceSobra);
		} else if (this.ventana.ratonX < this.listaX + this.listaW) {
			bajado = Mth.clamp(bajado - 49 * Math.signum(cuanto), 0, this.sobra);
		}
		return true;
	}

	// ---- El buscador ----

	/** Con Intro se busca ya, aunque sean pocas letras. */
	@Override
	boolean intro() {
		this.buscar(this.campo.caja.getValue());
		return true;
	}

	private void buscar(String que) {
		this.pedido = que;
		buscado = que.strip();
		escribe = true;
		this.escribir("buscar", que);
	}

	private void escribiendo() {
		String t = this.campo.caja.getValue();
		long ya = Util.getMillis();
		if (!t.equals(escrito)) {
			escrito = t;
			escribe = true;
			this.tecla = ya;
		}
		if (this.tecla != 0 && ya - this.tecla > ESPERA) {
			this.tecla = 0;
			if (!t.strip().equals(this.pedido.strip()) && (t.strip().length() >= LETRAS || t.isBlank())) {
				this.buscar(t);
			}
		}
	}

	// ---- La ventana ----

	/** La figura de la cabecera, su paisaje, el nombre de la ventana y lo que se lee debajo mientras no conteste nada. */
	String figura() {
		return "recetas";
	}

	String paisaje() {
		return "taller_c";
	}

	String titulo() {
		return "Recetas";
	}

	String frase() {
		return this.lista.isEmpty() ? "Busca un objeto o elige un apartado." : "Elige un objeto para ver cómo se fabrica.";
	}

	@Override
	final float[] dibujar(Pintor p, Boton salida) {
		this.preparar();
		this.escribiendo();
		int w = Math.min(p.ancho - 32, VitrinaPropia.ANCHO), h = Math.min(p.alto - 24, VitrinaPropia.ALTO);
		float x = Math.round((p.ancho - w) / 2F), y = Math.round((p.alto - h) / 2F), arriba = y + CAB + M, alto = h - CAB - 2 * M, cabe = w - 2 * M - 20;
		float an = Math.round(cabe * .221F), bn = Math.round(cabe * .335F), cn = cabe - an - bn;
		VentanaPropia.marco(p, x, y, w, h);
		VentanaPropia.cabecera(p, x, y, w, CAB, this.paisaje(), 420, 52);
		VentanaPropia.bajoCabecera(p, x, y + CAB, w);
		this.cabecera(p, this.figura(), this.titulo(), this.frase(), x, y, w, salida);
		this.girar();
		this.listaX = x + M + an + 10;
		this.listaW = bn;
		this.indice(p, x + M, arriba, an, alto);
		this.campo.pintar(p, this.listaX, arriba, bn);
		this.lista(p, this.listaX, arriba + CAMPO + ENTRE, bn, alto - CAMPO - ENTRE);
		this.ficha(p, this.listaX + bn + 10, arriba, cn, alto);
		return new float[] {x, y, w, h};
	}

	/** Lo que ocupa en el índice, antes de los temas, lo que se puede fabricar ya. */
	float primera() {
		return FILA + 6;
	}

	/** Los temas y, debajo del que se mira, sus apartados. */
	private void indice(Pintor p, float x, float y, float w, float h) {
		VentanaPropia.hueco(p, x, y, w, h);
		float todo = 12 + this.primera() + this.temas.size() * FILA + this.apartados.size() * SUYA + (this.apartados.isEmpty() ? 0 : 5);
		this.indiceSobra = Math.max(0, todo - h);
		indiceBajado = Mth.clamp(indiceBajado, 0, this.indiceSobra);
		p.recortar(x + 1, y + 1, w - 2, h - 2);
		float ly = y + 6 - indiceBajado;
		if (this.primera() > 0) {
			this.fila(p, this.ahora, "crafting_table", "Puedes fabricar", this.hay("ahora"), VentanaPropia.VERDE, x + 5, ly, w - 10, y, y + h);
			p.caja(x + 12, ly + FILA + 2, w - 24, 1, 0, 0x28FFFFFF);
			ly += this.primera();
		}
		for (int k = 0; k < this.temas.size(); k++) {
			this.fila(p, this.botonTema[k], null, this.temas.get(k), k == this.tema, VentanaPropia.OTRO, x + 5, ly, w - 10, y, y + h);
			p.objeto(this.dibujos[k], x + 5 + 14, ly + FILA / 2 - .5F, 17);
			ly += FILA;
			if (k == this.tema && !this.apartados.isEmpty()) {
				p.caja(x + 18, ly + 3, 1, this.apartados.size() * SUYA - 4, 0, 0x40FFFFFF);
				for (int n = 0; n < this.apartados.size(); n++) {
					this.suya(p, this.botonSuyo[n], this.apartados.get(n), n == this.apartado, x + 23, ly, w - 29, y, y + h);
					ly += SUYA;
				}
				ly += 5;
			}
		}
		p.sinRecortar();
	}

	/** Dónde responde al ratón, sin lo que tape el desplazamiento. */
	private void sitio(Boton b, float x, float y, float w, float h, float techo, float suelo) {
		float a = Math.max(y, techo), z = Math.min(y + h, suelo);
		b.visible = z - a > 2;
		this.ventana.colocar(b, x, a, w, Math.max(0, z - a));
	}

	private void fila(Pintor p, Boton b, String icono, String t, boolean esta, int color, float x, float y, float w, float techo, float suelo) {
		this.sitio(b, x, y, w, FILA - 2, techo, suelo);
		float s = b.sobre, k = 1.2F * b.hundido;
		if (esta) {
			carta(p, x, y + k, w, FILA - 2, 8, color, ARGB.srgbLerp(.55F + .2F * s, VentanaPropia.CARTA, color), ARGB.srgbLerp(.35F + .2F * s, VentanaPropia.HUNDIDA, color), ARGB.srgbLerp(s, ARGB.srgbLerp(.7F, VentanaPropia.LINEA, color), 0xFFFFFFFF), 0);
		} else if (s > .02F) {
			p.caja(x, y + k, w, FILA - 2, 8, ARGB.color(Math.round(150 * s), VentanaPropia.CARTA2));
		}
		if (icono != null) {
			p.objeto(VentanaPropia.objeto(icono), x + 14, y + k + FILA / 2 - .5F, 17);
		}
		Parrafo.enLinea(p, "gruesa_10", t, x + 28, y + k + FILA / 2 + 2.8F, w - 33, esta || s > .5F ? VentanaPropia.BLANCO : VentanaPropia.ACOMPANA, this.ventana.lleva());
	}

	private void suya(Pintor p, Boton b, String t, boolean esta, float x, float y, float w, float techo, float suelo) {
		this.sitio(b, x, y, w, SUYA - 1, techo, suelo);
		float s = b.sobre;
		if (esta || s > .02F) {
			p.caja(x, y, w, SUYA - 2, 6, esta ? ARGB.srgbLerp(.3F * s, VentanaPropia.OTRO2, VentanaPropia.OTRO) : ARGB.color(Math.round(130 * s), VentanaPropia.CARTA2));
		}
		if (esta) {
			p.caja(x - 6, y + 2, 2.5F, SUYA - 6, 1.2F, VentanaPropia.ORO);
		}
		Parrafo.enLinea(p, esta ? "gruesa_10" : "fina_10", t, x + 7, y + SUYA / 2 + 2.6F, w - 11, esta || s > .5F ? VentanaPropia.BLANCO : VentanaPropia.ACOMPANA, this.ventana.lleva());
	}

	/** El nombre de la lista y cuántos son. @return lo que ocupa de alto */
	float cabeza(Pintor p, float x, float y, float w) {
		String t = this.cuantos();
		float mide = p.mide("fina_10", t);
		Parrafo.enLinea(p, "gruesa_13", this.marcas.get("lista"), x + 11, y + 17, w - 30 - mide, VentanaPropia.BLANCO, this.ventana.lleva());
		p.texto("fina_10", t, x + w - 11 - mide, y + 16.5F, VentanaPropia.ACOMPANA);
		return TITULO;
	}

	final String cuantos() {
		int hay = this.cuanto("cuantos");
		return hay == 0 ? "" : hay == 1 ? "1 objeto" : hay + " objetos";
	}

	/** Lo que se lee donde iría la lista cuando no hay nada. */
	String[] nada() {
		return this.hay("ahora") ? new String[] {"crafting_table", "Te faltan materiales", "Con lo que llevas encima no puedes fabricar nada."}
			: new String[] {"spyglass", "No hay ninguna receta", "Prueba con una palabra más corta o elige un apartado."};
	}

	private void lista(Pintor p, float x, float y, float w, float h) {
		VentanaPropia.hueco(p, x, y, w, h);
		float titulo = this.cabeza(p, x, y, w), gy = y + titulo, gh = h - titulo - 1;
		this.listaY = gy;
		this.listaH = gh;
		if (this.lista.isEmpty()) {
			String[] nada = this.nada();
			p.objeto(VentanaPropia.objeto(nada[0]), x + w / 2, gy + gh * .32F, 46, 0xFF8A8898);
			p.centrado("gruesa_13", nada[1], x + w / 2, gy + gh * .32F + 48, w - 24, VentanaPropia.BLANCO);
			float ly = gy + gh * .32F + 68;
			for (String t : Parrafo.partir(p, nada[2], w - 40)) {
				p.centrado("fina_12", t, x + w / 2, ly, w - 24, VentanaPropia.ACOMPANA);
				ly += Parrafo.LINEA;
			}
			return;
		}
		int columnas = Math.max(3, (int) ((w - 14) / 49));
		float lado = (w - 22 - HUECO * (columnas - 1)) / columnas, todo = Math.ceilDiv(this.lista.size(), columnas) * (lado + HUECO) + 8;
		this.sobra = Math.max(0, todo - gh);
		bajado = Mth.clamp(bajado, 0, this.sobra);
		p.recortar(x + 1, gy, w - 2, gh);
		for (int pasada = 0; pasada < 2; pasada++) { // La elegida sale por delante de las demás.
			for (int k = 0; k < this.lista.size(); k++) {
				Boton b = this.lista.get(k);
				float cx = x + 8 + k % columnas * (lado + HUECO), cy = gy + 4 - bajado + k / columnas * (lado + HUECO);
				if (b == this.elegida == (pasada == 1) && cy + lado > gy && cy < gy + gh) {
					this.casilla(p, b, this.objeto(b), cx, cy, lado, true);
					this.recorta(b, gy, gy + gh);
					if (b.marcas.containsKey("varios")) {
						String n = "+" + (Integer.parseInt(b.marcas.get("varios")) - 1);
						p.contorno("fina_10", n, cx + lado - 4 - p.mide("fina_10", n) / 2F, cy + 11, 1.2F, VentanaPropia.ACOMPANA);
					}
				}
			}
		}
		p.sinRecortar();
		if (this.sobra > 0) {
			float barra = Math.max(24, (gh - 10) * gh / (gh + this.sobra));
			p.caja(x + w - 6, gy + 3, 3, gh - 10, 1.5F, 0x40060A1C);
			p.caja(x + w - 6, gy + 3 + (gh - 10 - barra) * bajado / this.sobra, 3, barra, 1.5F, VentanaPropia.FILO);
		}
	}

	/** Lo que asoma a medias solo responde en lo que se ve. */
	private void recorta(Boton b, float techo, float suelo) {
		float u = this.ventana.medida(), a = Math.max(b.getY() / u, techo), z = Math.min((b.getY() + b.getHeight()) / u, suelo);
		this.ventana.colocar(b, b.getX() / u, a, b.getWidth() / u, Math.max(0, z - a));
		if (this.ventana.ratonY < techo || this.ventana.ratonY > suelo) {
			this.apuntado = b.isMouseOver(this.ventana.ratonX * u, this.ventana.ratonY * u) ? this.apuntado : this.apuntado == this.objeto(b) ? ItemStack.EMPTY : this.apuntado;
		}
	}

	// ---- La receta ----

	/** Lo de la derecha: lo que se ha elegido. */
	void ficha(Pintor p, float x, float y, float w, float h) {
		if (!this.hay("objeto")) {
			VentanaPropia.hueco(p, x, y, w, h);
			p.objeto(VentanaPropia.objeto("crafting_table"), x + w / 2, y + h * .40F, 74, 0xFF8A8898);
			p.centrado("gruesa_13", "Aquí verás cómo se fabrica", x + w / 2, y + h * .40F + 62, w - 24, VentanaPropia.ACOMPANA);
			return;
		}
		int columnas = Mth.clamp(this.materiales.size(), 1, this.materiales.size() > 6 ? 3 : 2), filas = Math.ceilDiv(this.materiales.size(), columnas);
		float mat = filas == 0 ? 0 : 25 + filas * 20, tiras = (this.otros.isEmpty() ? 0 : TIRA + 6) + (this.usos.isEmpty() ? 0 : TIRA + 6), ly = y;
		this.titulo(p, x, ly, w);
		ly += NOMBRE;
		float alto = h - NOMBRE - tiras - (mat == 0 ? 0 : mat + 6);
		this.mesa(p, x, ly, w, alto);
		ly += alto + 6;
		if (mat > 0) {
			this.materiales(p, x, ly, w, mat, columnas);
			ly += mat + 6;
		}
		if (!this.otros.isEmpty()) {
			this.tira(p, this.otros, this.otros.size(), "Elige entre " + this.marcas.get("cuales"), this.masOtros, x, ly, w);
			ly += TIRA + 6;
		}
		if (!this.usos.isEmpty()) {
			int son = this.cuanto("usos");
			this.tira(p, this.usos, son, son == 1 ? "Sirve para fabricar 1 objeto" : "Sirve para fabricar " + son + " objetos", this.masUsos, x, ly, w);
		}
	}

	/** El nombre, dónde se fabrica y, si hay varias recetas, cuál es. */
	private void titulo(Pintor p, float x, float y, float w) {
		float libre = w - 4;
		if (this.cuanto("hojas") > 1) {
			String t = "Receta " + this.marcas.get("hoja") + " de " + this.marcas.get("hojas");
			float mide = p.mide("gruesa_10", t), a = x + w - mide - 60;
			this.flecha(p, this.anterior, "anterior", a, y + 1);
			p.texto("gruesa_10", t, a + 30, y + 15.5F, VentanaPropia.BLANCO);
			this.flecha(p, this.siguiente, "siguiente", x + w - 24, y + 1);
			libre -= mide + 70;
		}
		Parrafo.enLinea(p, "gruesa_18", this.marcas.get("objeto"), x + 2, y + 18, libre, VentanaPropia.BLANCO, this.ventana.lleva());
		if (this.donde != null) {
			p.objeto(this.objeto(this.donde), x + 11, y + 33, 17);
			String t = nombre(this.donde), notas = this.marcas.getOrDefault("notas", "");
			float mide = p.mide("gruesa_10", t);
			p.desde("gruesa_10", t, x + 25, y + 36.5F, w - 30, VentanaPropia.ORO);
			if (!notas.isEmpty() && w - mide - 46 > 40) {
				Parrafo.enLinea(p, "fina_10", "· " + notas, x + 30 + mide, y + 36.5F, w - mide - 34, VentanaPropia.ACOMPANA, this.ventana.lleva());
			}
		}
	}

	private void flecha(Pintor p, Boton b, String icono, float x, float y) {
		b.visible = true;
		this.ventana.colocar(b, x, y, 24, 22);
		p.caja(x, y + b.hundido, 24, 22, 7, ARGB.srgbLerp(b.sobre, VentanaPropia.CARTA, VentanaPropia.OTRO));
		p.borde(x, y + b.hundido, 24, 22, 7, 1, ARGB.srgbLerp(b.sobre, VentanaPropia.LINEA, 0xFFFFFFFF));
		p.icono(icono, x + 12, y + 11 + b.hundido, 11, VentanaPropia.BLANCO);
	}

	/** La cuadrícula y lo que sale de ella, en 3D. */
	private void mesa(Pintor p, float x, float y, float w, float h) {
		float lado = Math.min(45, (h - 20 - 2 * 4) / 3), caja = 3 * lado + 8, izq = x + 14 + caja + 32, ancha = Math.min(x + w - 10 - izq, h * .8F), medio = (izq + x + w - 10) / 2, pies = y + h - 20 - ancha * .19F, bloque = ancha / TARIMA;
		this.escena = new float[] {izq, y, x + w - izq, h};
		int luz = this.luz(VentanaPropia.ORO);
		fondo(p, "taller", .69F, x, y, w, h, medio, y + h * .70F, pies, bloque * 1.2F, luz);
		float gx = x + 14, gy = y + (h - caja) / 2;
		if (this.casillas.isEmpty()) {
			new Parrafo().pintar(p, "Este objeto no se fabrica.", gx, y + h / 2, caja, 3, true, VentanaPropia.ACOMPANA);
		} else {
			boolean mesa = this.hay("mesa");
			if (mesa) {
				p.caja(gx - 6, gy - 6, caja + 12, caja + 12, 10, 0x8A0A0E20);
				p.borde(gx - 6, gy - 6, caja + 12, caja + 12, 10, 1, 0x28FFFFFF);
			}
			for (int k = 0; mesa && k < 9; k++) {
				hueco(p, gx + k % 3 * (lado + 4), gy + k / 3 * (lado + 4), lado, 0, true);
			}
			for (Boton b : this.casillas) {
				float cx = gx + Integer.parseInt(b.marcas.get("c")) * (lado + 4), cy = gy + Integer.parseInt(b.marcas.get("f")) * (lado + 4);
				boolean basta = b.marcas.containsKey("basta"), va = b.marcas.containsKey("ir");
				this.leer(b, this.objeto(b), cx, cy, lado, lado);
				hueco(p, cx, cy + (va ? b.hundido : 0), lado, va ? b.sobre : .5F * b.sobre, true);
				p.caja(cx + 1, cy + 1, lado - 2, lado - 2, 6, ARGB.color(26, basta ? VentanaPropia.VERDE : FALTA));
				objeto(p, this.objeto(b), cx, cy + (va ? b.hundido : 0), lado);
				p.caja(cx + 5, cy + 5, 5, 5, 2.5F, basta ? VentanaPropia.VERDE : FALTA);
			}
		}
		p.icono("siguiente", gx + caja + 21 + 1.5F * Mth.sin(Util.getMillis() % 100_000 / 300F), y + h / 2, 26, VentanaPropia.ORO);
		podio(p, medio, pies, bloque, luz);
		if (!this.salen.isEmpty()) {
			Boton b = this.salen.getFirst();
			this.posar(p, b, List.of(), izq - 14, y + 1, x + w - izq + 13, h - 2, medio, pies, bloque * 1.15F, pies - y - 16);
			int n = this.objeto(b).getCount();
			if (n > 1) {
				p.contorno("gruesa_18", "×" + n, x + w - 26, y + h - 14, 1.6F, 0xFFFFFFFF);
			}
			for (int k = 1; k < this.salen.size(); k++) { // Lo que sobra, como el cubo vacío.
				ItemStack i = this.objeto(this.salen.get(k));
				this.leer(this.salen.get(k), i, x + w - 34, y + 8 + (k - 1) * 30, 26, 26);
				hueco(p, x + w - 34, y + 8 + (k - 1) * 30, 26, 0, false);
				objeto(p, i, x + w - 34, y + 8 + (k - 1) * 30, 26);
			}
		}
		enmarcar(p, x, y, w, h, luz);
		Boton senala = this.senalada(this.casillas);
		if (senala != null && senala.marcas.containsKey("otros")) {
			String t = "También sirve: " + senala.marcas.get("otros");
			p.caja(x + 1, y + h - 20, w - 2, 19, 11, 0xE0081024);
			Parrafo.enLinea(p, "fina_10", t, x + 12, y + h - 7, w - 24, VentanaPropia.BLANCO, this.ventana.lleva());
		}
	}

	private void materiales(Pintor p, float x, float y, float w, float h, int columnas) {
		VentanaPropia.hueco(p, x, y, w, h);
		long faltan = this.materiales.stream().filter(b -> !basta(b)).count();
		p.texto("gruesa_10", "Materiales", x + 11, y + 15, VentanaPropia.BLANCO);
		String t = faltan == 0 ? "Los tienes todos" : faltan == 1 ? "Te falta uno" : "Te faltan " + faltan;
		p.texto("gruesa_10", t, x + w - 11 - p.mide("gruesa_10", t), y + 15, faltan == 0 ? VentanaPropia.VERDE : FALTA);
		float an = (w - 16 - 6 * (columnas - 1)) / columnas;
		for (int k = 0; k < this.materiales.size(); k++) {
			Boton b = this.materiales.get(k);
			float bx = x + 8 + k % columnas * (an + 6), by = y + 20 + k / columnas * 20;
			this.leer(b, this.objeto(b), bx, by, an, 19);
			if (b.sobre > .02F && b.marcas.containsKey("ir")) {
				p.caja(bx, by, an, 19, 6, ARGB.color(Math.round(150 * b.sobre), VentanaPropia.CARTA2));
			}
			p.objeto(this.objeto(b), bx + 11, by + 9.5F, 16);
			String n = Math.min(Integer.parseInt(b.marcas.get("tiene")), 999) + "/" + b.marcas.get("pide");
			float mide = p.mide("gruesa_10", n);
			p.texto("gruesa_10", n, bx + an - 4 - mide, by + 13, basta(b) ? VentanaPropia.VERDE : FALTA);
			Parrafo.enLinea(p, "fina_10", nombre(b), bx + 23, by + 13, an - mide - 33, basta(b) ? VentanaPropia.ACOMPANA : VentanaPropia.BLANCO, this.ventana.lleva());
		}
	}

	private static boolean basta(Boton b) {
		return Integer.parseInt(b.marcas.get("tiene")) >= Integer.parseInt(b.marcas.get("pide"));
	}

	/** Una fila de objetos pequeños que se pueden pulsar. Si no caben todos, el último hueco enseña el resto como lista. @param son los que hay en total */
	private void tira(Pintor p, List<Boton> l, int son, String que, Boton mas, float x, float y, float w) {
		VentanaPropia.hueco(p, x, y, w, TIRA);
		p.texto("gruesa_10", que, x + 11, y + 14, VentanaPropia.BLANCO);
		float lado = Mth.clamp((w - 16 - 2 * (son - 1)) / son, 19, 24), paso = lado + 2;
		int caben = (int) ((w - 16 + 2) / paso), cuantos = son <= caben ? Math.min(son, l.size()) : Math.min(caben - 1, l.size());
		for (int k = 0; k < cuantos; k++) {
			Boton b = l.get(k);
			float cx = x + 8 + k * paso, cy = y + 19 + (24 - lado) / 2, e = this.destaca(b);
			this.leer(b, this.objeto(b), cx, cy, lado, lado);
			p.caja(cx, cy, lado, lado, 5, ARGB.srgbLerp(Math.max(e, .7F * b.sobre), VentanaPropia.HUNDIDA, VentanaPropia.OTRO));
			if (e > .5F || b.sobre > .3F) {
				p.borde(cx, cy, lado, lado, 5, 1, ARGB.color(Math.round(255 * Math.max(e, b.sobre)), 0xFFFFFF));
			}
			p.objeto(this.objeto(b), cx + lado / 2, cy + lado / 2, Math.round(lado * .78F));
		}
		if (son > cuantos) {
			float cx = x + 8 + cuantos * paso, cy = y + 19 + (24 - lado) / 2, mide = Math.max(lado, w - 16 - cuantos * paso);
			mas.visible = true;
			this.ventana.colocar(mas, cx, cy, mide, lado);
			p.caja(cx, cy, mide, lado, 5, ARGB.srgbLerp(mas.sobre, VentanaPropia.CARTA, VentanaPropia.OTRO));
			p.centrado("gruesa_10", "+" + (son - cuantos), cx + mide / 2, cy + lado / 2 + 3.4F, mide - 2, VentanaPropia.BLANCO);
		}
	}
}
