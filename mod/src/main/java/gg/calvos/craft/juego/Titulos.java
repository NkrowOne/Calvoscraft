package gg.calvos.craft.juego;

import net.minecraft.network.chat.MutableComponent;

/** La figura que acompaña al nombre de cada menú. Las dibuja herramientas/generar_iconos_titulo.py. */
final class Titulos {
	private static final Lamina LAMINA = new Lamina("titulos.json", "titulos");
	/** Dónde empiezan el nombre y la frase en los cofres que llevan figura. */
	static final int TEXTO = 37;

	private Titulos() {
	}

	/** Para la cabecera de un cofre dibujado. */
	static MutableComponent figura(String cual) {
		return LAMINA.pieza(LAMINA.datos.get(cual).getAsString());
	}

	/** El de la cabecera del menú que lleva esa figura. Los que no salen aquí van en el azul de la casa. */
	static int color(String cual) {
		return switch (cual) {
			case "vecinos" -> 0xB8602F;
			case "progresos" -> 0x2E8A66;
			case "busca" -> 0xA8383C;
			case "monedas" -> 0xA87418;
			case "base" -> 0x1C8688;
			case "estatuas" -> 0x5E7288;
			case "baul", "coleccion", "titulos", "gorros", "auras", "entradas" -> 0x7A4BB4;
			default -> MenuMisiones.AZUL;
		};
	}

	/** La de una ventana según su título, o null si no tiene: por ejemplo, la ficha de un jugador. */
	static String de(String titulo) {
		String t = titulo.strip();
		return switch (t) {
			case "La Calvomática", "¿Cómo funciona?", "Premios" -> "calvomatica";
			case "¿Qué quieres hacer?" -> "ayuda";
			case "Novedades" -> "novedades";
			case Descubre.TITULO -> "descubre";
			case "Juegos del Calvo", MenuJuegos.EVENTOS -> "juegos";
			case MenuConcurso.TITULO, MenuConcurso.ULTIMO -> "concurso";
			case "Música", "Mis canciones", "Subir una canción", "Eliminar una canción", "Canciones de los jugadores" -> "musica";
			case "Gestos" -> "gestos";
			case "Mi base", "Base 1", "Base 2", "Base 3", "Torreta", "Mis torretas", "¿Retirar el Centinela?", "Piratear" -> "base";
			case "Clasificación", MenuJuegos.CLASIFICACION -> "clasificacion";
			case "Amigos", "Jugadores" -> "amigos";
			case "Ir con alguien" -> "viaje";
			case Baul.AMPLIAR -> "baul";
			case "Mis parcelas", "Parcelas", "Parcelas con dueño" -> "parcela";
			case "Poner a la venta", "Cambiar el precio" -> "venta";
			case "Cómo conseguir monedas", "Monedas", MenuMonedas.TITULO -> "monedas";
			case "Pregunta a Ivy", "Ivy · 1 de 3", "Ivy · 2 de 3", "Ivy · 3 de 3" -> "ivy";
			case "Skin" -> "skin";
			case "Cambiar la contraseña" -> "candado";
			case "¡Te damos la bienvenida!" -> "bienvenida";
			case "Unir con Bedrock", "Unir con Java", "Cuentas unidas", "¿Seguro que quieres separar las cuentas?" -> "cuentas";
			case "Administración", "Administradores", "Mi modo" -> "escudo";
			case Ventanas.VERSION_NUEVA, Ventanas.SIN_MODPACK -> "actualizar";
			case "Servidor", "Estado del servidor", "Hora y tiempo", "¿Cerrar el servidor?" -> "servidor";
			case "Destrozos", "Jugadores bloqueados" -> "mazo";
			case "Registro de administración" -> "registro";
			case "Guía de administración" -> "libro";
			default -> t.startsWith("Mi perfil") ? "perfil" : t.startsWith("Parcela ") || t.startsWith("Elegir parcela ") || t.startsWith("¿Seguro que quieres dejar la parcela ") || t.startsWith("¿Liberar la parcela ") ? "parcela"
				: t.startsWith("¿Seguro que quieres restaurar la parcela ") || t.equals("Última confirmación") ? "parcela"
				: t.startsWith("Vender la parcela ") ? "venta"
				: t.startsWith("¿Unir con ") ? "cuentas"
				: t.equals("¿Seguro que quieres eliminarla?") || t.equals("¿Seguro que quieres borrar la grabación?") ? "musica"
				: t.equals("¿Seguro que quieres retirar tu obra?") ? "concurso"
				: t.startsWith("¿Seguro que quieres quitar a ") ? "amigos"
				: t.startsWith("Base de ") || t.equals("¿Seguro que quieres retirar el Centinela?") ? "base"
				: t.startsWith("Monedas de ") || t.startsWith("¿Regalar ") ? "monedas"
				: t.startsWith("Contraseña de ") || t.startsWith("¿Cambiar la contraseña") ? "candado"
				: t.startsWith("Sanciones a ") || t.equals("¿Seguro?") || t.startsWith("¿Seguro que quieres bloquear a ") || t.startsWith("¿Dejar entrar a ") ? "mazo"
				: t.startsWith("¿Nombrar a ") || t.startsWith("¿Retirar a ") ? "escudo" : null;
		};
	}
}
