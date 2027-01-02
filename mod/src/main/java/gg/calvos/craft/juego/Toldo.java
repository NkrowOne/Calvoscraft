package gg.calvos.craft.juego;

import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;

/** Lo que comparten los puestos de la plaza: el toldo con quien atiende, el monedero, los estantes y las etiquetas de los precios. Lo dibuja herramientas/puesto.py. */
final class Toldo {
	private static final Lamina LAMINA = new Lamina("menu_puesto.json", "puesto");
	private static final int CLARO = 0xF4F7FF, TINTA = 0x3A2408, CASILLA = 0x84DE9E;
	/** La luz que cae sobre lo elegido en un estante. */
	static final int FOCO = 0xFFF3D2;
	/** Donde se pone el objeto de la ficha. */
	static final int PEANA = 64;
	/** Los precios: los normales y los que no puede pagar. */
	static final int ORO = 0xFFD66E, GRIS = 0xF2A7A7, SUAVE = 0xC2CEE8;
	/** Dónde empieza el primer estante y cuánto hay hasta el siguiente, en casillas: bajo cada uno van sus precios. */
	static final int PRIMERO = 9, PASO = 18;
	/** El ancho del botón que pide el segundo clic en un estante, como en el generador. */
	static final int CONFIRMA = 90;
	/** La fila de las pestañas en el dibujo. */
	static final double PESTANAS = 20.2, ALTO = 12.4;
	/** Hasta dónde llega la frase de la cabecera. */
	private static final int ANCHO = 128;

	private Toldo() {
	}

	/** El de los botones de ese puesto que no son el principal: ver {@link Pie#claro}. */
	static int color(String clave) {
		return LAMINA.datos.getAsJsonObject("color").get(clave).getAsInt();
	}

	/** Con los huecos del inventario debajo. @param clave la del puesto (ver Mostrador) */
	static MutableComponent cabecera(ServerPlayer j, String clave, String nombre, String frase) {
		return cabecera(j, clave, nombre, frase, true);
	}

	static MutableComponent cabecera(ServerPlayer j, String clave, String nombre, String frase, boolean inventario) {
		int saldo = Parcelas.cuenta(j.getUUID()).monedas;
		String monedas = saldo > 9_999_999 ? saldo / 1_000_000 + " M" : Texto.numero(saldo);
		boolean cabe = saldo < 100_000;
		MutableComponent t = Component.empty()
			.append(LAMINA.pieza(LAMINA.datos.getAsJsonObject("fondo").get(clave).getAsString()))
			.append(inventario ? LAMINA.pieza(LAMINA.datos.getAsJsonObject("inventario").get(clave).getAsString()) : Component.empty())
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

	/** El botón que pide el segundo clic, bajo lo que se acaba de pulsar. */
	static void confirma(MutableComponent t, int fila, int columna, String texto) {
		int x = confirma(columna);
		t.append(suelta("focos", fila, columna, CASILLA)).append(LAMINA.en(LAMINA.datos.getAsJsonArray("confirma").get(fila).getAsString(), x, CONFIRMA, 0xFFFFFF))
			.append(LAMINA.centrar("puesto_otro" + fila, 5.6, x + CONFIRMA / 2.0, texto, TINTA));
	}

	/** Dónde empieza ese botón: centrado en su casilla, sin salirse del estante. */
	static int confirma(int columna) {
		return Math.clamp(16 + 18 * columna - CONFIRMA / 2, 5, 171 - CONFIRMA);
	}

	/** Si ese botón tapa la etiqueta de otra casilla de su estante: entonces no se dibuja, que asomaría a medias. */
	static boolean tapa(int columna, int otra) {
		return 7 + 18 * otra < confirma(columna) + CONFIRMA && 25 + 18 * otra > confirma(columna);
	}

	/** No se puede comprar ahora. */
	static void agotado(MutableComponent t, int fila, int columna) {
		t.append(suelta("agotados", fila, columna, 0xFFFFFF)).append(suelta("sombras", fila, columna, 0xFFFFFF));
	}

	/** La luz que cae sobre lo que enseña la ficha. */
	static void elegido(MutableComponent t, int fila, int columna) {
		t.append(suelta("focos", fila, columna, FOCO));
	}

	/** En lugar del precio, si no cuesta nada. */
	static void gratis(MutableComponent t, int fila, int columna) {
		t.append(suelta("gratis", fila, columna, 0xFFFFFF));
	}

	/** El nombre de ese objeto en español, para la ficha. */
	static String nombre(ServerPlayer j, net.minecraft.world.item.ItemStack i) {
		// La suya, sin repetirle cómo se llama: el de quien juega en Bedrock no cabe en una tarjeta.
		var quien = i.get(DataComponents.PROFILE);
		if (quien != null && j.getUUID().equals(quien.partialProfile().id())) {
			return "Tu cabeza";
		}
		String n = Formularios.sinColor(Formularios.texto(j, i.getHoverName()));
		return n.isEmpty() ? n : Character.toUpperCase(n.charAt(0)) + n.substring(1);
	}

	/** Lo elegido, debajo de los estantes: su objeto va en la casilla {@link #PEANA}. @param detalle dos líneas como mucho; @param queda a la derecha del precio, o vacío */
	static void ficha(MutableComponent t, String clave, String nombre, String detalle, String cuesta, String queda) {
		t.append(LAMINA.pieza(LAMINA.datos.getAsJsonObject("ficha").get(clave).getAsString())).append(LAMINA.escribir("puesto_cosa", 8.6, 66, LAMINA.recortar(nombre, 8.6, 100), CLARO));
		List<String> l = LAMINA.partir(detalle, 6.2, 99);
		for (int i = 0; i < Math.min(2, l.size()); i++) {
			t.append(LAMINA.escribir("puesto_cosa" + i, 6.2, 66, i == 1 && l.size() > 2 ? LAMINA.recortar(l.get(1) + "……", 6.2, 99) : l.get(i), SUAVE));
		}
		t.append(LAMINA.escribir("puesto_cuesta", 11, 66, cuesta, ORO)).append(LAMINA.escribir("puesto_queda", 6.2, 165 - LAMINA.ancho(queda, 6.2), queda, CLARO));
	}

	/** Ya está entregado. */
	static void hecho(MutableComponent t, int fila, int columna) {
		t.append(suelta("hechos", fila, columna, 0xFFFFFF));
	}
}
