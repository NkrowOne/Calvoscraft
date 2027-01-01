package gg.calvos.craft.juego;

import gg.calvos.craft.CalvosCraft;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;

/** Lo que se compra una sola vez con monedas y solo sirve para lucirse: el estilo de la entrada de las parcelas y el título del chat. */
public final class Caprichos {
	/** @param color el de sus letras en el chat; en las entradas no se usa */
	record Capricho(String clave, String nombre, int precio, int color) {
	}

	enum Clase {
		ENTRADA(List.of(
			new Capricho("jardin", "Jardín", 800, 0), new Capricho("cristal", "Cristal", 1000, 0), new Capricho("oriental", "Oriental", 1200, 0),
			new Capricho("piedra", "Piedra", 1500, 0), new Capricho("neon", "Neón", 2000, 0), new Capricho("dorada", "Dorada", 2500, 0)
		)),
		TITULO(List.of(
			new Capricho("billar", "Bola de billar", 500, 0x8FD3FF), new Capricho("frente", "Frente infinita", 500, 0xFFB27A), new Capricho("champu", "Sin champú", 500, 0x8CF0C0),
			new Capricho("bolsillo", "Bolsillo roto", 500, 0xFFD66E), new Capricho("brillo", "Brillo propio", 500, 0xFFF3B0), new Capricho("leyenda", "Leyenda calva", 500, 0xE0A6FF)
		));

		final List<Capricho> lista;

		Clase(List<Capricho> lista) {
			this.lista = lista;
		}

		Set<String> suyos(Parcelas.Cuenta c) {
			return this == ENTRADA ? c.entradas : c.titulos;
		}

		private String clave(Parcelas.Cuenta c) {
			return this == ENTRADA ? c.entrada : c.titulo;
		}

		/** El que lleva puesto, o null. */
		Capricho puesto(UUID id) {
			String clave = this.clave(Parcelas.cuenta(id));
			if (this == TITULO && Rango.es(clave)) {
				return Rango.titulo(id);
			}
			return Stream.concat(this.lista.stream(), this == TITULO ? Stream.concat(Monumento.titulos(), Stream.of(Marcador.MAQUINA, Semana.CURRANTE, Serie.TITULO, Recorrido.DE_LA_CASA, Invitados.UNA_Y_CARNE)) : Stream.empty()).filter(x -> x.clave.equals(clave)).findFirst().orElse(null);
		}

		boolean tiene(UUID id, Capricho x) {
			return this.suyos(Parcelas.cuenta(id)).contains(x.clave);
		}

		/** @param x lo que se pone, o null para volver a lo de siempre */
		void poner(UUID id, Capricho x) {
			String clave = x == null ? null : x.clave;
			Parcelas.cambiar(id, c -> {
				if (this == ENTRADA) {
					c.entrada = clave;
				} else {
					c.titulo = clave;
				}
			});
			if (this == ENTRADA) {
				ServerLevel nivel = CalvosCraft.servidor().overworld();
				Parcelas.de(id).forEach(p -> Entradas.escribir(nivel, p, Parcelas.nombre(id)));
			}
		}

		/** Lo paga y se lo pone. @return falso si no le llega o ya lo tenía */
		boolean comprar(UUID id, Capricho x) {
			if (this.tiene(id, x) || !Parcelas.pagar(id, x.precio, this == ENTRADA ? "Estilos de entrada" : "Títulos")) {
				return false;
			}
			Parcelas.cambiar(id, c -> this.suyos(c).add(x.clave));
			this.poner(id, x);
			return true;
		}
	}

	private Caprichos() {
	}

	/** El modelo de la entrada de sus parcelas (herramientas/generar_entrada.py). */
	public static String modelo(UUID dueno) {
		Capricho x = dueno == null ? null : Clase.ENTRADA.puesto(dueno);
		return "entrada/" + (x == null ? "arco" : x.clave);
	}

	/** El que se lee también en el chat y en la lista de jugadores, o null. El de un rango solo se ve sobre la cabeza: lo llevan casi todos. */
	static Capricho escrito(UUID id) {
		Capricho x = Clase.TITULO.puesto(id);
		return x == null || Rango.es(x.clave) ? null : x;
	}

	/** Lo que va junto a su nombre en el chat, con un espacio al final, o nada. */
	public static Component titulo(UUID id) {
		Capricho x = escrito(id);
		return x == null ? Component.empty() : Component.translatableWithFallback("calvoscraft.titulo." + x.clave, "[" + x.nombre + "] ").withColor(x.color);
	}
}
