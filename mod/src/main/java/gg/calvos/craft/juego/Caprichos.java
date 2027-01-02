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
	/** @param color el de sus letras, que en algunos títulos cambia a lo largo del nombre ({@link gg.calvos.craft.Matiz}), y el de su luz en «Mi colección». @param dice lo que se lee de ello, o null en los títulos que ya no se venden */
	record Capricho(String clave, String nombre, int precio, int color, String dice) {
		Capricho(String clave, String nombre, int precio, int color) {
			this(clave, nombre, precio, color, null);
		}
	}

	/** Los títulos que dejaron de venderse. Los conserva quien los compró, y nadie más los ve. */
	private static final Set<String> RETIRADOS = Set.of("billar", "frente", "champu", "leyenda");

	enum Clase {
		ENTRADA(List.of(
			new Capricho("jardin", "Jardín", 800, 0xA6E39A, "Arco blanco cubierto de enredaderas y flores."),
			new Capricho("cristal", "Cristal", 1000, 0x9BE6FF, "Arco de cristal con luz azul por dentro."),
			new Capricho("oriental", "Oriental", 1200, 0xFF9180, "Puerta roja de templo japonés."),
			new Capricho("piedra", "Piedra", 1500, 0xC3CFE8, "Puerta de castillo, con almenas y estandartes azules."),
			new Capricho("neon", "Neón", 2000, 0xF08CFF, "Arco de tubos de neón, para que se vea de noche."),
			new Capricho("dorada", "Dorada", 2500, 0xFFD66E, "Columnas de mármol con una corona de oro.")
		)),
		TITULO(List.of(
			new Capricho("bolsillo", "Bolsillo roto", 500, 0xFFD66E, "Las monedas entran. Quedarse ya es otra cosa."),
			new Capricho("brillo", "Brillo propio", 500, 0xFFF3B0, "Para quien no necesita que le apunten con un foco."),
			new Capricho("inocente", "Yo no he sido", 500, 0xC9D9FF, "El cofre ya estaba vacío cuando llegaste."),
			new Capricho("avion", "Modo avión", 500, 0x7CC8FF, "Los mensajes te llegan. Contestarlos, otro día."),
			new Capricho("inquieto", "Culo inquieto", 1500, 0x6FE3CE, "Para quien no aguanta cinco minutos en el mismo sitio."),
			new Capricho("creeper", "Carne de creeper", 1500, 0x86E07A, "Si hay uno a cien bloques, te encuentra."),
			new Capricho("santo", "Mano de santo", 1500, 0xFFD9B0, "Lo que tocas se arregla. O eso vas contando."),
			new Capricho("pico", "Pico de oro", 3000, 0xFFE88A, "Sirve para picar y para salirte con la tuya."),
			new Capricho("peligro", "Peligro público", 3000, 0xFF7F62, "Quien te conoce prefiere verte de lejos."),
			new Capricho("serie", "Fuera de serie", 6000, 0xFF9BE0, "Después de ti, rompieron el molde."),
			new Capricho("pez", "Pez gordo", 6000, 0x8CF0FF, "Entras en el Mercado y suben los precios."),
			new Capricho("viva", "Leyenda viva", 12_000, 0xFFD35C, "En la plaza se hablará de ti. Bien o mal, ya se verá."),
			new Capricho("billar", "Bola de billar", 500, 0x8FD3FF), new Capricho("frente", "Frente infinita", 500, 0xFFB27A),
			new Capricho("champu", "Sin champú", 500, 0x8CF0C0), new Capricho("leyenda", "Leyenda calva", 500, 0xE0A6FF)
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

		/** Lo paga y se lo pone. @return falso si no le llega, si ya lo tenía o si ya no se vende */
		boolean comprar(UUID id, Capricho x) {
			if (this.tiene(id, x) || retirado(x) || !Parcelas.pagar(id, x.precio, this == ENTRADA ? "Estilos de entrada" : "Títulos")) {
				return false;
			}
			Parcelas.cambiar(id, c -> this.suyos(c).add(x.clave));
			this.poner(id, x);
			return true;
		}
	}

	private Caprichos() {
	}

	static boolean retirado(Capricho x) {
		return RETIRADOS.contains(x.clave);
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
