package gg.calvos.craft.cliente;

import java.util.Map;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;

/**
 * El color y el paisaje de cada tema. Todas las ventanas comparten formas, relieve y letras; lo que cambia de una a otra es esto,
 * igual que en los menús de cofre: verde en el mercado, granate en la armería, morado en el baúl.
 * Los paisajes salen de herramientas/generar_escenas.py.
 */
enum Tinte {
	AZUL(.597F, .73F, .62F, "amanecer"),
	NOCHE(.635F, .62F, .46F, "noche"),
	INDIGO(.685F, .58F, .60F, "ciudad"),
	MORADO(.755F, .56F, .58F, "tesoro"),
	ROSA(.925F, .58F, .62F, "feria"),
	ROJO(.99F, .66F, .60F, "feria"),
	BRONCE(.075F, .70F, .58F, "cumbres"),
	ORO(.105F, .76F, .56F, "tesoro"),
	VERDE(.375F, .56F, .48F, "barrio"),
	CAMPO(.36F, .56F, .46F, "amanecer"),
	ACERO(.525F, .66F, .50F, "taller"),
	/** La de Carnaval. */
	FIESTA(.72F, .52F, .58F, "feria"),
	/** La de Musicalvos. */
	MUSICA(.495F, .66F, .56F, "feria"),
	/** Más claro y amarillo que el bronce, para que el correo no parezca un horno. */
	CARTON(.108F, .50F, .62F, "barrio"),
	/** Antes de lo que no se puede deshacer. Solo avisan la cabecera y el botón que borra: el de «No» va en azul. */
	ALERTA(.99F, .66F, .66F, null);

	/** Por el nombre de la figura del título. El resto, en azul. */
	private static final Map<String, Tinte> TEMAS = Map.ofEntries(
		Map.entry("parcela", VERDE), Map.entry("entradas", VERDE), Map.entry("venta", VERDE), Map.entry("base", VERDE), Map.entry("cama", VERDE), Map.entry("mercado", VERDE), Map.entry("bienvenida", VERDE),
		Map.entry("salvaje", CAMPO), Map.entry("descubre", CAMPO), Map.entry("tumba", NOCHE), Map.entry("musica", INDIGO), Map.entry("poste", INDIGO), Map.entry("viaje", INDIGO), Map.entry("juegos", INDIGO), Map.entry("instrumentos", INDIGO), Map.entry("fiesta", INDIGO),
		Map.entry("baul", MORADO), Map.entry("coleccion", MORADO), Map.entry("titulos", MORADO), Map.entry("gorros", MORADO), Map.entry("auras", MORADO), Map.entry("estatuas", MORADO),
		Map.entry("amigos", ROSA), Map.entry("latas", ROSA), Map.entry("gestos", ROSA), Map.entry("ivy", ROSA), Map.entry("vecinos", ROSA), Map.entry("armeria", ROJO), Map.entry("taller", ACERO), Map.entry("arsenal", ACERO), Map.entry("bazar", ROSA), Map.entry("comida", BRONCE), Map.entry("sastreria", MORADO), Map.entry("busca", ROJO), Map.entry("veintiuna", ROJO), Map.entry("ruleta", ROJO), Map.entry("carrera", ROJO),
		Map.entry("clasificacion", BRONCE), Map.entry("concurso", BRONCE), Map.entry("registro", BRONCE), Map.entry("progresos", BRONCE), Map.entry("monedas", ORO), Map.entry("regalo", ORO), Map.entry("calvomatica", ORO),
		Map.entry("lola", MUSICA), Map.entry("carnaval", FIESTA), Map.entry("vito", ROJO), Map.entry("pasaporte", ROJO), Map.entry("paquetes", CARTON), Map.entry("ajustes", ACERO), Map.entry("campana", ACERO), Map.entry("recetas", ACERO), Map.entry("skin", ACERO), Map.entry("candado", ACERO), Map.entry("cuentas", ACERO), Map.entry("servidor", ACERO), Map.entry("mazo", ACERO), Map.entry("escudo", ACERO), Map.entry("actualizar", ACERO)
	);

	final String escena;
	final int cabecera, cabecera2, panel, panel2, carta, carta2, hundida, linea, barra, barra2, boton, boton2, filo, cielo, suave, apagado, acompana;
	/** Los de las ventanas con objetos (Recipiente), más claros: la parte de arriba, la de «Tu inventario», las casillas, su filo y la letra de los nombres. */
	final int cuerpo, cuerpo2, pie, pie2, casilla, contorno, rotulo;
	/** Lo que lleva texto y no objetos, como la fila de un jugador: del color de la ventana, también en los ocres, donde las casillas son de gris malva. */
	final int fila;
	/** La letra de los avisos de la cabecera: un rojo claro que se lee en todos los colores. */
	final int aviso;
	/** Lo que se tiene que distinguir esa letra del fondo para leerse bien en una pantalla pequeña: lo que piden las normas de accesibilidad. */
	private static final float LEGIBLE = 4.5F;
	/** La luz que le queda a la mitad de abajo de una casilla, donde va la cantidad (generar_recipientes.py). */
	private static final float BAJO = .875F;

	Tinte(float tono, float vivo, float claro, String escena) {
		this.escena = escena;
		// Con la misma luz, el verde, el turquesa y los ocres se ven más claros que el azul: se bajan hasta que la letra se lea igual.
		this.acompana = de(tono, .10F, .94F);
		float frente = claro;
		while (contraste(this.acompana, de(tono, vivo, frente)) < LEGIBLE) {
			frente -= .01F;
		}
		this.cabecera = de(tono, vivo, frente);
		this.cabecera2 = de(tono, vivo + .02F, claro * .72F);
		this.panel = noche(de(tono, .62F, .225F), .30F);
		this.panel2 = noche(de(tono, .66F, .15F), .40F);
		this.carta = noche(de(tono, .55F, .32F), .22F);
		this.carta2 = noche(de(tono, .56F, .43F), .15F);
		this.hundida = noche(de(tono, .62F, .18F), .30F);
		this.linea = de(tono, .50F, .42F);
		this.barra = de(tono, .42F, .92F);
		this.barra2 = de(tono, .62F, .74F);
		this.boton = de(tono, vivo - .06F, Math.max(.56F, claro));
		this.boton2 = de(tono, vivo, Math.max(.56F, claro) * .74F);
		this.filo = de(tono, .44F, .82F);
		this.cielo = de(tono, .30F, .95F);
		this.suave = de(tono, .17F, .84F);
		this.apagado = de(tono, .22F, .66F);
		this.rotulo = de(tono, .12F, .92F);
		float luz = .54F;
		while (contraste(this.rotulo, noche(de(tono, .56F, luz), .12F)) < LEGIBLE) {
			luz -= .01F;
		}
		this.cuerpo = noche(de(tono, .56F, luz), .12F);
		this.cuerpo2 = noche(de(tono, .58F, luz - .08F), .14F);
		this.pie = noche(de(tono, .58F, .40F), .18F);
		this.pie2 = noche(de(tono, .60F, .34F), .22F);
		// El número de objetos es blanco: la casilla baja de luz hasta que se lee. En los ocres es gris malva, porque la comida, la madera y el cuero son marrones y se perderían en otro marrón.
		boolean ocre = tono > .03F && tono < .14F;
		float malva = ocre ? .955F : tono, gris = ocre ? .17F : .36F, clara = .76F;
		while (contraste(0xFFFFFFFF, ARGB.scaleRGB(noche(de(malva, gris, clara), .10F), BAJO)) < LEGIBLE) {
			clara -= .01F;
		}
		this.casilla = noche(de(malva, gris, clara), .10F);
		this.contorno = de(tono, .28F, .92F);
		this.fila = ocre ? this.pie : this.casilla;
		this.aviso = rojo(this.cabecera);
	}

	/** El rojo claro más vivo que todavía se lee sobre ese color. */
	private static int rojo(int fondo) {
		float vivo = .30F;
		while (contraste(de(.0235F, vivo, 1), fondo) < LEGIBLE) {
			vivo -= .01F;
		}
		return de(.0235F, vivo, 1);
	}

	private static int de(float tono, float vivo, float claro) {
		return ARGB.opaque(Mth.hsvToRgb(tono, vivo, claro));
	}

	/** Todos tiran un poco al azul marino de la casa. */
	private static int noche(int c, float cuanto) {
		return ARGB.srgbLerp(cuanto, c, 0xFF141F40);
	}

	/** De 1, iguales, a 21, blanco sobre negro. */
	private static float contraste(int a, int b) {
		float x = luz(a) + .05F, y = luz(b) + .05F;
		return Math.max(x, y) / Math.min(x, y);
	}

	private static float luz(int c) {
		return .2126F * lineal(ARGB.red(c)) + .7152F * lineal(ARGB.green(c)) + .0722F * lineal(ARGB.blue(c));
	}

	private static float lineal(int v) {
		float x = v / 255F;
		return x <= .03928F ? x / 12.92F : (float) Math.pow((x + .055F) / 1.055F, 2.4F);
	}

	static Tinte por(String figura) {
		return figura == null ? AZUL : figura.startsWith("juego_") ? INDIGO : TEMAS.getOrDefault(figura, AZUL);
	}
}
