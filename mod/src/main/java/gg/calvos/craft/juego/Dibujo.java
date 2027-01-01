package gg.calvos.craft.juego;

import gg.calvos.craft.ciudad.Plano;
import java.util.Map;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.server.dialog.action.Action;
import net.minecraft.server.dialog.action.CommandTemplate;
import net.minecraft.server.dialog.action.CustomAll;
import net.minecraft.server.dialog.action.StaticAction;

/**
 * El dibujo pequeño de los botones. Cada menú, tienda o lugar tiene uno solo: el de su cabecera, el de «Mi perfil» y el del minimapa, también en cualquier botón
 * que lleve hasta él. Así lo pone {@link Ventanas#boton}, sin pedírselo: basta con añadir aquí la orden de un menú nuevo.
 * Los hace herramientas/generar_iconos_boton.py, que solo guarda los que nombran este archivo, {@link Descubre} y novedades.json: después de cambiarlos hay que ejecutarlo.
 */
final class Dibujo {
	/** Adónde lleva la orden, escrita entera y sin la barra. */
	private static final Map<String, String> DESTINOS = Map.ofEntries(
		Map.entry("perfil", "perfil"), Map.entry("perfil progresos", "progresos"), Map.entry("perfil coleccion", "coleccion"), Map.entry("perfil ajustes", "ajustes"), Map.entry("perfil entradas", "entradas"),
		Map.entry("perfil semana", "registro"), Map.entry("perfil viajar", "poste"), Map.entry("ayuda", "ayuda"), Map.entry("novedades", "novedades"), Map.entry("ivy", "ivy"),
		Map.entry("parcela", "parcela"), Map.entry("parcela lista", "parcela"), Map.entry("parcela libres", "parcela_mediana"), Map.entry("amigos", "amigos"), Map.entry("casa", "cama"), Map.entry("casa guardar", "bienvenida"),
		Map.entry("inmobiliaria", "venta"), Map.entry("concurso", "concurso"), Map.entry("concurso ultimo", "clasificacion"), Map.entry("baul", "baul"), Map.entry("baul ampliar", "baul"), Map.entry("mochila", "mochila"),
		Map.entry("paquetes", "paquetes"), Map.entry("paquetes enviar", "paquetes"), Map.entry("paquetes recoger", "cofre"), Map.entry("paquetes envios", "registro"), Map.entry("paquetes mision", "vecinos"),
		Map.entry("monedas", "monedas"), Map.entry("monedas ganar", "monedas"), Map.entry("monedas estatua", "estatuas"), Map.entry("monedas semana", "registro"), Map.entry("monedas semana 1", "registro"),
		Map.entry("misiones", "vecinos"), Map.entry("misiones recados", "vecinos"), Map.entry("descubrir", "descubre"), Map.entry("descubrir ciudad", "descubre"), Map.entry("descubrir mundo", "salvaje"), Map.entry("descubrir siguiente", "brujula"),
		Map.entry("descubrir parar", "brujula"), Map.entry("salvaje", "salvaje"), Map.entry("tesoro", "tesoro"), Map.entry("globo", "globo"), Map.entry("noria", "noria"), Map.entry("perfil correo", "mapa_correo"), Map.entry("ciudad", "poste"), Map.entry("tumba", "tumba"), Map.entry("ir", "viaje"),
		Map.entry("mercado", "mercado"), Map.entry("mercado pedir", "escribir"), Map.entry("armeria", "armeria"), Map.entry("arsenal", "arsenal"), Map.entry("taller", "taller"), Map.entry("sastreria", "sastreria"),
		Map.entry("bazar", "bazar"), Map.entry("instrumentos", "instrumentos"), Map.entry("comida", "comida"), Map.entry("calvomatica", "calvomatica"), Map.entry("calvomatica armas", "calvomatica"), Map.entry("calvomatica feria", "calvomatica"),
		Map.entry("casino", "ruleta"), Map.entry("fiesta", "fiesta"), Map.entry("juegos", "juegos"), Map.entry("juegos clasificacion", "clasificacion"), Map.entry("juegos eventos", "hora"), Map.entry("contrarreloj", "juego_contrarreloj"),
		Map.entry("contrarreloj tejados", "juego_contrarreloj"), Map.entry("contrarreloj rio", "juego_contrarreloj"), Map.entry("contrarreloj ver tejados", "juego_contrarreloj"), Map.entry("contrarreloj ver rio", "juego_contrarreloj"), Map.entry("contrarreloj marcas tejados", "clasificacion"), Map.entry("contrarreloj marcas rio", "clasificacion"), Map.entry("contrarreloj volver", "brujula"),
		Map.entry("contrarreloj marcas", "clasificacion"), Map.entry("clasificacion", "armeria"), Map.entry("sebusca", "busca"),
		Map.entry("base", "base"), Map.entry("musica", "musica"), Map.entry("musica mias", "musica"), Map.entry("recetas", "recetas"), Map.entry("recetas todas", "libro"), Map.entry("recetas tema ahora", "recetas"), Map.entry("gestos", "gestos"),
		Map.entry("titulo", "titulos"), Map.entry("skin", "skin"), Map.entry("vincular", "cuentas"), Map.entry("java", "cuentas"), Map.entry("discord", "discord"),
		Map.entry("admin", "servidor"), Map.entry("admin jugadores", "amigos"), Map.entry("admin parcelas", "parcela"), Map.entry("admin parcelas lista 1", "registro"), Map.entry("admin economia", "monedas"), Map.entry("admin servidor", "servidor"),
		Map.entry("admin discord", "discord"), Map.entry("admin administradores", "escudo"), Map.entry("admin guia", "libro"), Map.entry("admin registro", "registro"), Map.entry("admin estado", "registro"), Map.entry("admin musica", "musica"),
		Map.entry("admin tiempo", "hora"), Map.entry("admin aqui", "descubre"), Map.entry("juegos activar", "juegos"), Map.entry("juegos desactivar", "juegos"),
		Map.entry("perfil hoy", "ivy"), Map.entry("pasaporte", "pasaporte"), Map.entry("rango", "titulos"), Map.entry("rumor", "descubre"), Map.entry("rumor seguir", "descubre"), Map.entry("parcela pasear", "parcela"), Map.entry("parcela permisos", "candado"), Map.entry("parcela permisos dar", "buscar"), Map.entry("amigos añadir", "amigos"), Map.entry("amigos invitar", "latas"), Map.entry("amigos invitado", "latas"), Map.entry("amigos invitar recuperar", "latas"), Map.entry("amigos mapa", "brujula"), Map.entry("amigos ubicacion", "descubre"), Map.entry("juegos guardia", "juego_guardia"), Map.entry("juegos reglas guardia", "juego_guardia")
	);
	/** Las órdenes que siguen con un nombre o un número. */
	private static final Map<String, String> EMPIEZAN = Map.ofEntries(
		Map.entry("admin monedas ", "monedas"), Map.entry("admin plaza ", "poste"), Map.entry("inmobiliaria ver ", "venta"), Map.entry("inmobiliaria vender ", "venta"), Map.entry("concurso visitar ", "concurso"), Map.entry("concurso votar ", "concurso"), Map.entry("tp ", "viaje"), Map.entry("tpoffline ", "viaje"), Map.entry("parcela ver ", "viaje"), Map.entry("parcela permisos ", "candado"), Map.entry("amigos añadir ", "amigos"), Map.entry("amigos ubicacion ", "descubre"), Map.entry("juegos invitar ", "juegos"), Map.entry("contrarreloj marcas ", "clasificacion"), Map.entry("paquetes enviar ", "paquetes"), Map.entry("ir ", "viaje"), Map.entry("traer ", "viaje")
	);
	/** Lo que se repite en muchos menús, por el objeto que lo representa. */
	private static final Map<String, String> ACCIONES = Map.ofEntries(
		Map.entry("barrier", "borrar"), Map.entry("spyglass", "buscar"), Map.entry("compass", "brujula"), Map.entry("chest", "cofre"), Map.entry("writable_book", "escribir"), Map.entry("written_book", "registro"), Map.entry("clock", "hora"), Map.entry("bell", "campana"),
		Map.entry("player_head", "amigos"), Map.entry("gold_ingot", "monedas"), Map.entry("gold_nugget", "monedas"), Map.entry("comparator", "ajustes"), Map.entry("grass_block", "parcela"), Map.entry("oak_hanging_sign", "venta")
	);

	private Dibujo() {
	}

	/** @param icono el objeto que lleva el botón, por si la orden no tiene dibujo; @return el nombre del dibujo, o null si se queda con el objeto */
	static String de(String icono, Action accion) {
		String orden = switch (accion) {
			case StaticAction a when a.value() instanceof ClickEvent.RunCommand c -> c.command();
			case CommandTemplate t -> t.template().instantiate(Map.of());
			case CustomAll a when a.id().equals(Administracion.BOTON) -> a.additions().map(t -> t.getStringOr("orden", "")).orElse("");
			case CustomAll a when a.id().equals(Ventanas.IVY) -> "ivy";
			case null, default -> "";
		};
		orden = orden.startsWith("/") ? orden.substring(1) : orden;
		String d = DESTINOS.getOrDefault(orden, Fiestas.figura(orden));
		if (d != null) {
			return d;
		}
		if (orden.startsWith("parcela visitar ")) {
			String n = orden.substring(orden.lastIndexOf(' ') + 1);
			return n.matches("\\d{1,4}") && Integer.parseInt(n) <= Plano.PARCELAS.size() && Integer.parseInt(n) > 0 ? parcela(Plano.PARCELAS.get(Integer.parseInt(n) - 1).tamano()) : "parcela";
		}
		for (Map.Entry<String, String> e : EMPIEZAN.entrySet()) {
			if (orden.startsWith(e.getKey())) {
				return e.getValue();
			}
		}
		if (orden.startsWith("descubrir ")) {
			return Descubre.dibujo(orden.substring(10));
		}
		// En una receta, un gesto o un modo de juego, el objeto es lo que se enseña.
		return orden.startsWith("gamemode ") || orden.startsWith("recetas ") && !icono.equals("spyglass") || orden.startsWith("gestos ") && !icono.equals("barrier") ? null : ACCIONES.get(icono);
	}

	static String parcela(Plano.Tamano t) {
		return t == Plano.Tamano.PEQUENA ? "parcela" : t == Plano.Tamano.MEDIANA ? "parcela_mediana" : "parcela_grande";
	}
}
