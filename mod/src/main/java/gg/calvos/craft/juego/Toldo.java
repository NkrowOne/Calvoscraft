package gg.calvos.craft.juego;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;

/** Lo que comparten los puestos de la plaza: el toldo con quien atiende, el monedero, los estantes y las etiquetas de los precios. Lo dibuja herramientas/puesto.py. */
final class Toldo {
	private static final Lamina LAMINA = new Lamina("menu_puesto.json", "puesto");
	private static final int CLARO = 0xF4F7FF, APAGADO = 0x150A10;
	/** Los precios: los normales y los que no puede pagar. */
	static final int ORO = 0xFFD66E, GRIS = 0xF2A7A7;
	/** Dónde empieza el primer estante y cuánto hay hasta el siguiente, en casillas: bajo cada uno van sus precios. */
	static final int PRIMERO = 9, PASO = 18;
	/** La fila de las pestañas en el dibujo. */
	static final double PESTANAS = 20.2, ALTO = 12.4;
	/** Hasta dónde llega la frase de la cabecera. */
	private static final int ANCHO = 128;

	private Toldo() {
	}

	/** @param clave la del puesto (ver Mostrador) */
	static MutableComponent cabecera(ServerPlayer j, String clave, String nombre, String frase) {
		int saldo = Parcelas.cuenta(j.getUUID()).monedas;
		String monedas = saldo > 9_999_999 ? saldo / 1_000_000 + " M" : Texto.numero(saldo);
		boolean cabe = saldo < 100_000;
		MutableComponent t = Component.empty()
			.append(LAMINA.pieza(LAMINA.datos.getAsJsonObject("fondo").get(clave).getAsString()))
			.append(LAMINA.pieza(LAMINA.datos.getAsJsonObject("bustos").get(clave).getAsString()))
			.append(LAMINA.escribir("puesto_nombre", 11, 42, nombre, CLARO))
			.append(LAMINA.centrar(cabe ? "puesto_monedas" : "puesto_monedas_chicas", cabe ? 9 : 7, 147, monedas, ORO));
		return LAMINA.ancho(frase, 7) <= ANCHO ? t.append(LAMINA.escribir("puesto_frase", 7, 42, frase, MenuMisiones.SALUDO))
			: LAMINA.ancho(frase, 6) <= ANCHO ? t.append(LAMINA.escribir("puesto_frase_larga", 6, 42, frase, MenuMisiones.SALUDO))
			: t.append(LAMINA.escribir("puesto_frase_menuda", 5, 42, frase, MenuMisiones.SALUDO));
	}

	/** Los tres. @param rotulo si la primera casilla de cada uno dice lo que hay en él */
	static void estantes(MutableComponent t, String clave, boolean rotulo) {
		for (int f = 0; f < 3; f++) {
			t.append(LAMINA.pieza(LAMINA.datos.getAsJsonObject("estantes").getAsJsonArray(clave).get(f).getAsJsonArray().get(rotulo ? 1 : 0).getAsString()));
		}
	}

	private static MutableComponent suelta(String cual, int fila, int columna, int color) {
		return LAMINA.en(LAMINA.datos.getAsJsonArray(cual).get(fila).getAsString(), 7 + 18 * columna, 18, color);
	}

	/** La etiqueta con el precio, bajo su casilla. */
	static void precio(MutableComponent t, int fila, int columna, int precio, boolean puede) {
		precio(t, fila, columna, precio, puede ? ORO : GRIS);
	}

	static void precio(MutableComponent t, int fila, int columna, int precio, int color) {
		String letra = precio > 9_999 ? "minimo" : precio > 999 ? "mini" : "chico";
		t.append(suelta("precios", fila, columna, 0xFFFFFF))
			.append(LAMINA.centrar("puesto_" + letra + fila, precio > 9_999 ? 3.6 : precio > 999 ? 4.4 : 5.2, 19 + 18 * columna, String.valueOf(precio), color));
	}

	/** No se puede comprar ahora. */
	static void agotado(MutableComponent t, int fila, int columna) {
		t.append(suelta("precios", fila, columna, 0xFFFFFF)).append(LAMINA.centrar("puesto_chico" + fila, 5.2, 19 + 18 * columna, "×", CLARO)).append(suelta("casillas", fila, columna, APAGADO));
	}

	/** En lugar del precio, si no cuesta nada. */
	static void gratis(MutableComponent t, int fila, int columna) {
		t.append(suelta("gratis", fila, columna, 0xFFFFFF));
	}

	/** Ya está entregado. */
	static void hecho(MutableComponent t, int fila, int columna) {
		t.append(suelta("hechos", fila, columna, 0xFFFFFF));
	}
}
