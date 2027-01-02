package gg.calvos.craft.juego;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** El recuento semanal de monedas para administradores: en qué se gasta, frente al reparto de referencia, y cuánto gana y gasta cada jugador. El reparto sale de herramientas/pruebas/economia.py. */
final class Cesta {
	enum Parte {
		BASICOS("Básicos", 20, List.of("Comida", "Compras en la armería", "Reparaciones del taller", "Viajes a la tumba", "Recuperaciones de", "Registro de armas")),
		OCIO("Ocio", 25, List.of("Calvomática", "Tragaperras", "Rueda de la suerte", "Casino", "Barra del Casino", "Premios de", "Bazar", "Instrumentos", "Títulos", "Auras", "Coctelería")),
		VIVIENDA("Vivienda", 25, List.of("Parcelas", "Estilos de entrada", "Ambientes de parcela", "Ampliación del baúl", "Bases protegidas", "Compras en el mercado")),
		LUJO("Lujo", 20, List.of("Armas", "Escudos", "Aspectos", "Mochilas", "Vitrina del taller", "Mejoras del taller", "Grabados del taller", "Pase VIP")),
		CIUDAD("Ciudad", 10, List.of("Obra de la ciudad", "Comisión"));

		final String nombre;
		/** Tanto por ciento del gasto que se espera. */
		final int espera;
		/** Cómo empiezan los motivos que le tocan. */
		private final List<String> motivos;

		Parte(String nombre, int espera, List<String> motivos) {
			this.nombre = nombre;
			this.espera = espera;
			this.motivos = motivos;
		}

		/** La de ese motivo, o null si es un ingreso o aún no se ha repartido. */
		static Parte de(String motivo) {
			for (Parte p : values()) {
				if (p.motivos.stream().anyMatch(motivo::startsWith)) {
					return p;
				}
			}
			return null;
		}
	}

	private Cesta() {
	}

	/**
	 * Lo que se lee con «/monedas semana». Los premios del casino y de la Calvomática se restan de lo que se juega en ellos: no son ingresos.
	 * @param saldos de menor a mayor, los de quienes han jugado esa semana; vacío si ya no se sabe
	 */
	static String resumen(String titulo, Map<String, Integer> semana, int[] saldos) {
		Map<Parte, Integer> gasto = new EnumMap<>(Parte.class);
		Map<String, Integer> sueltos = new TreeMap<>();
		int gana = 0, gasta = 0;
		for (var e : semana.entrySet()) {
			Parte p = Parte.de(e.getKey());
			if (p != null) {
				gasto.merge(p, -e.getValue(), Integer::sum);
				gasta -= e.getValue();
			} else if (e.getKey().endsWith("por administradores")) {
				continue;
			} else if (e.getValue() < 0) {
				sueltos.put(e.getKey(), -e.getValue());
				gasta -= e.getValue();
			} else {
				gana += e.getValue();
			}
		}
		// Primero el detalle: en el chat cerrado solo se ven las últimas líneas, y ahí debe quedar el resumen.
		StringBuilder s = new StringBuilder("&f" + titulo);
		semana.entrySet().stream().sorted((a, b) -> Math.abs(b.getValue()) - Math.abs(a.getValue()))
			.forEach(e -> s.append(e.getValue() > 0 ? "\n&a+" : "\n&c−").append(cifra(Math.abs(e.getValue()))).append(" &7").append(e.getKey()));
		s.append("\n&aGanadas: &f").append(cifra(gana)).append("  &cGastadas: &f").append(cifra(gasta)).append("  &eDe cada 100 ganadas se gastan: &f").append(gana == 0 ? 0 : Math.round(100F * gasta / gana));
		if (saldos.length > 0) {
			s.append("\n&fCada jugador (").append(saldos.length).append("): gana &e").append(cifra(gana / saldos.length)).append("&f, gasta &e").append(cifra(gasta / saldos.length))
				.append("&f y guarda &e").append(cifra(saldos[saldos.length / 2]));
		}
		s.append("\n&fEn qué se gastan, y lo previsto:");
		for (Parte p : Parte.values()) {
			int n = gasto.getOrDefault(p, 0);
			s.append("\n&b").append(p.nombre).append(" &f").append(gasta <= 0 ? 0 : Math.round(100F * n / gasta)).append(" % &7(").append(p.espera).append(" %) &f").append(cifra(n));
		}
		sueltos.forEach((motivo, n) -> s.append("\n&bSin repartir &f").append(cifra(n)).append(" &7").append(motivo));
		return s.toString();
	}

	private static String cifra(int n) {
		return (n < 0 ? "−" : "") + Texto.numero(Math.abs(n));
	}
}
