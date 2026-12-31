package gg.calvos.craft.juego;

import java.util.UUID;

/**
 * Todo lo que se paga entre jugadores pasa por aquí: envíos, mercado, recompensas y lo que venga después. Lo que uno entrega, descontado lo que recibe, crece con su tiempo de juego activo.
 * Además, quien paga y quien cobra deben cumplir {@link Antiguedad}. Mientras tanto, solo pueden comprar y vender artículos por {@link #DE_NUEVO} monedas al día, y parcelas al precio de la ciudad.
 */
final class Traspasos {
	static final int POR_HORA = 500;
	/** Lo que alguien nuevo puede pagar en un día por artículos y encargos de otros jugadores, y otro tanto lo que puede cobrar. */
	static final int DE_NUEVO = 150;

	private Traspasos() {
	}

	/** Lo que todavía puede entregar a otros, aparte de los límites diarios de cada cosa. */
	static int margen(UUID id) {
		Parcelas.Cuenta c = Parcelas.cuenta(id);
		return Math.max(0, Math.max(0, c.activo) * POR_HORA / 60 - c.entregadas);
	}

	/** Por qué no puede entregar esa cantidad, o null si puede. Cabe en la línea de los menús. */
	static String impide(UUID id, int n) {
		int margen = margen(id);
		return n <= margen ? null : margen == 0 ? "Ahora no puedes entregar más." : "Puedes entregar hasta ¤" + Texto.numero(margen) + ".";
	}

	/** Lo que se añade donde hay sitio: qué hacer, sin contar la regla. */
	static String explicacion() {
		return " Inténtalo de nuevo más adelante.";
	}

	/** Al vender algo que tiene un precio en la ciudad, como una parcela: a ese precio se cambia una cosa por otra de igual valor y no hay límite. Solo cuenta lo que uno sale ganando a costa del otro. */
	static String impideVenta(UUID vende, UUID compra, int precio, int valor) {
		return precio >= valor ? impide(compra, precio - valor) : impide(vende, valor - precio);
	}

	/** Lo que todavía puede pagar hoy por artículos de otros jugadores, aparte del margen. */
	static int puedePagar(UUID id) {
		return Antiguedad.cumple(id) ? Integer.MAX_VALUE : Math.max(0, DE_NUEVO - (hoy(id) ? Parcelas.cuenta(id).comprado : 0));
	}

	/** Lo que todavía puede cobrar hoy por los suyos, ya sin la comisión. */
	static int puedeCobrar(UUID id) {
		return Antiguedad.cumple(id) ? Integer.MAX_VALUE : Math.max(0, DE_NUEVO - (hoy(id) ? Parcelas.cuenta(id).cobrado : 0));
	}

	private static boolean hoy(UUID id) {
		return Parcelas.cuenta(id).diaTratos == Economia.hoy();
	}

	/** Por qué no puede pagar esa cantidad por un artículo o un encargo, o null si puede. */
	static String impidePagar(UUID id, int precio) {
		int puede = puedePagar(id);
		return precio <= puede ? impide(id, precio) : puede == 0 ? "Hoy ya no puedes gastar más aquí." : "Hoy puedes gastar aquí hasta ¤" + puede + ".";
	}

	/** Lo mismo para cobrarla, ya sin la comisión. */
	static String impideCobrar(UUID id, int cobra) {
		int puede = puedeCobrar(id);
		return cobra <= puede ? null : puede == 0 ? "Hoy ya no puedes cobrar más a otros jugadores." : "Hoy puedes cobrar hasta ¤" + puede + " a otros jugadores.";
	}

	/** Se apunta en cuanto alguien paga por un artículo o un encargo; en negativo, si se le devuelve el mismo día. */
	static void pagado(UUID id, int precio) {
		tratar(id, precio, 0);
	}

	static void cobrado(UUID id, int cobra) {
		tratar(id, 0, cobra);
	}

	private static void tratar(UUID id, int pagado, int cobrado) {
		boolean hoy = hoy(id);
		Parcelas.cambiar(id, c -> {
			c.comprado = Math.max(0, (hoy ? c.comprado : 0) + pagado);
			c.cobrado = (hoy ? c.cobrado : 0) + cobrado;
			c.diaTratos = Economia.hoy();
		});
	}

	/** Lo que sale de una cuenta hacia otra. Si se devuelve, se apunta con {@link #entra}. */
	static void sale(UUID id, int n) {
		Parcelas.cambiar(id, c -> c.entregadas += n);
	}

	/** Lo que llega de otro jugador, ya sin comisión. */
	static void entra(UUID id, int n) {
		Parcelas.cambiar(id, c -> c.entregadas -= n);
	}
}
