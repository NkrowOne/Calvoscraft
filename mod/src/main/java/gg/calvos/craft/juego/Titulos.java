package gg.calvos.craft.juego;

import gg.calvos.craft.ciudad.Vecinos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/** La figura que acompaña al nombre de cada menú. Las dibuja herramientas/generar_iconos_titulo.py. */
final class Titulos {
	private static final Lamina LAMINA = new Lamina("titulos.json", "titulos");
	/** Dónde empiezan el nombre y la frase en los cofres que llevan figura. */
	static final int TEXTO = 37;

	private Titulos() {
	}

	/** Para la cabecera de un cofre dibujado. Si falta su dibujo, el menú se abre sin él. */
	static MutableComponent figura(String cual) {
		// Las de las fiestas del año solo están dibujadas para las ventanas propias.
		String hay = LAMINA.datos.has(cual) || !Fiestas.esFigura(cual) ? cual : "fiesta";
		return LAMINA.datos.has(hay) ? LAMINA.pieza(LAMINA.datos.get(hay).getAsString()) : Component.empty();
	}

	/** El de la cabecera del menú que lleva esa figura: los mismos temas que cliente/Tinte.java. Los que no salen aquí van en el azul de la casa. */
	static int color(String cual) {
		return switch (cual) {
			case "vecinos", "comida" -> 0xB8602F;
			case "progresos", "clasificacion", "concurso", "registro" -> 0x94582C;
			case "busca", "armeria", "alerta" -> 0xA8383C;
			case "veintiuna", "ruleta", "carrera", "barra" -> 0x8C2B3F;
			case "monedas", "regalo" -> 0xA87418;
			case "base", "parcela", "venta", "inmobiliaria", "cama", "mercado", "bienvenida", "salvaje", "descubre", "entradas" -> 0x367A47;
			case "baul", "coleccion", "titulos", "gorros", "auras", "estatuas", "objetos", "sastreria" -> 0x7A4BB4;
			case "juegos", "musica", "poste", "viaje", "instrumentos", "fiesta", "lola", "carnaval", Contrarreloj.FIGURA -> 0x4D409A;
			case Recorrido.FIGURA -> 0x8C2B3F;
			case "amigos", "gestos", "ivy", "bazar", Invitados.FIGURA -> 0x9E426B;
			case Paqueteria.FIGURA -> 0x7A643D;
			case "tumba" -> 0x2D3975;
			case "taller", "ajustes", "campana", "skin", "candado", "cuentas", "servidor", "mazo", "escudo", "actualizar", "arsenal", Recetas.FIGURA -> 0x2B7380;
			case "discord" -> 0x4752C4;
			default -> MenuMisiones.AZUL;
		};
	}

	/** El paisaje de la cabecera de una ventana, por su nombre en herramientas/generar_escenas.py, o null si no lleva. */
	static String escena(String cual) {
		return switch (cual) {
			case "progresos", "clasificacion", "concurso", "registro" -> "cumbres";
			case "busca", "armeria", "amigos", "gestos", "ivy", "vecinos", "bazar", "comida", "instrumentos", "lola", "carnaval", "veintiuna", "ruleta", "carrera", "barra", "calvomatica", Invitados.FIGURA -> "feria";
			case "monedas", "regalo", "baul", "coleccion", "titulos", "gorros", "auras", "estatuas", "objetos", "sastreria" -> "tesoro";
			case "base", "parcela", "venta", "inmobiliaria", "cama", "mercado", "bienvenida", "entradas", "paquetes" -> "barrio";
			case "juegos", "musica", "poste", "viaje", "fiesta", Recorrido.FIGURA, Contrarreloj.FIGURA -> "ciudad";
			case "tumba" -> "noche";
			case "taller", "ajustes", "campana", "skin", "candado", "cuentas", "servidor", "mazo", "escudo", "actualizar", "arsenal", Recetas.FIGURA -> "taller";
			case "alerta" -> null;
			default -> "amanecer";
		};
	}

	/** La de un menú de Bedrock, donde también son ventanas los que en Java son un inventario: «Gorros - Calvomática». Si es el nombre de un vecino, él. */
	static String enBedrock(String titulo) {
		// En Bedrock el punto medio se escribe como un guion.
		String cual = de(titulo.replace(" - ", " · "));
		if (cual != null) {
			return cual.startsWith("juego_") ? "juegos" : cual;
		}
		return switch (titulo.replaceFirst(" [-·] .*", "")) {
			case "Mi colección" -> "coleccion";
			case "Se busca" -> "busca";
			case "Tragaperras" -> "monedas";
			case Contrarreloj.NOMBRE, "Mejores tiempos" -> "juegos";
			case "Gorros" -> "gorros";
			case "Títulos" -> "titulos";
			case "Auras" -> "auras";
			case "Entradas" -> "entradas";
			case "Estatuas", "La Gran Calva" -> "estatuas";
			case "Objetos" -> "objetos";
			case "Calvomática" -> "calvomatica";
			case "Inmobiliaria" -> "venta";
			case "Misiones" -> "vecinos";
			case "Misiones semanales" -> "vecinos";
			case "Progresos" -> "progresos";
			case "¿A qué lugar quieres ir?", "Viajar", "Viajar por la ciudad", MenuPostesCerca.TITULO -> "poste";
			case "Ivy" -> "ivy";
			case Taller.TITULO, "Vitrina del día" -> "taller";
			case "Vender un objeto" -> "mercado";
			case "Mi buzón" -> Paqueteria.FIGURA;
			case "Tu tumba" -> "tumba";
			case "La versión de Java" -> "cuentas";
			case "Mensaje del chat", "Pendiente" -> "campana";
			case "Misión", "Recados" -> "vecinos";
			// Una torreta, la tumba de otro, un vecino o, si no, el nombre de un jugador.
			default -> titulo.startsWith("Torreta ") ? "base" : titulo.startsWith("Tumba de ") ? "tumba" : Misiones.vecinos().stream().filter(v -> titulo.equals(Vecinos.nombre(v))).findFirst().orElse(titulo.matches("\\.?\\w{3,16}") ? "amigos" : "libro");
		};
	}

	/** La de una ventana según su título, o null si no tiene: por ejemplo, la ficha de un jugador. */
	static String de(String titulo) {
		String t = titulo.strip();
		return switch (t) {
			case "La Calvomática", "¿Cómo funciona?", "Premios" -> "calvomatica";
			case "¿Qué quieres hacer?" -> "ayuda";
			case Descubre.TITULO -> "descubre";
			case Recorrido.TITULO -> Recorrido.FIGURA;
			case "Lola Corchea" -> "lola";
			case Explora.TITULO, "Rumor del día" -> "salvaje";
			case "Juegos del Calvo", MenuJuegos.EVENTOS -> "juegos";
			case MenuConcurso.TITULO, MenuConcurso.ULTIMO -> "concurso";
			case "Música", "Mis canciones", "Subir una canción", "Eliminar una canción", "Canciones de los jugadores", "Abrir la página" -> "musica";
			case "Gestos" -> "gestos";
			case "Mi base", "Base 1", "Base 2", "Base 3", "Torreta", "Mis torretas", "¿Retirar el Centinela?", "Piratear" -> "base";
			case "Clasificación de combates", MenuJuegos.CLASIFICACION -> "clasificacion";
			case Rango.TITULO -> "titulos";
			case MenuAmigos.TITULO, MenuAmigos.ANADIR, "Jugadores" -> "amigos";
			case Invitados.TITULO, Invitados.QUIEN -> Invitados.FIGURA;
			case "Ir con alguien" -> "viaje";
			case Baul.AMPLIAR -> "baul";
			case Paqueteria.TITULO, Paqueteria.ENVIOS, Paqueteria.ENVIAR -> Paqueteria.FIGURA;
			case "Mis parcelas", "Parcelas", "Parcelas con dueño", Permisos.TITULO, Permisos.BUSCAR, Ambientes.TITULO, MenuPaseo.TITULO, "Exponer objetos", "Elige un soporte", "Cambiar de sitio", "En exposición", "Copia de adorno" -> "parcela";
			case "Poner en venta", "Cambiar el precio" -> "venta";
			case "Tragaperras", "El bote", "Megaloot", "La Veta", "La Caída", "El Cohete", "La Torre", "La Garra", "Cómo conseguir monedas", "Monedas", MenuEnvios.MONEDAS, MenuMonedas.TITULO -> "monedas";
			case "Veintiuna" -> "veintiuna";
			case "Ruleta", "Rueda de la suerte", Barra.TITULO -> "ruleta";
			case "Carrera de cerdos" -> "carrera";
			case Contrarreloj.NOMBRE -> Contrarreloj.FIGURA;
			case "Bazar" -> "bazar";
			case "Party Club Sahur", "Sala VIP", "Barra VIP", "Barra de La Pista", "Coctelería", "Reservado", "Cabina", "Pinchar en La Pista", "Máquina de baile" -> "fiesta";
			case Instrumentos.TITULO, Teclas.TITULO -> "instrumentos";
			case Arsenal.TITULO, Aspectos.TITULO, Taller.ARMAS, Taller.ESCUDOS -> "arsenal";
			case "Pizza Calva" -> "comida";
			case Taller.TITULO, "Grabar un nombre", Taller.VITRINA, "¿Canjear tus vales?" -> "taller";
			case Taller.FERIA -> "objetos";
			case SeCompra.TITULO, SeCompra.PEDIR, SeCompra.CUANTO -> "mercado";
			case Recados.TITULO -> "vecinos";
			case "Pregunta a Ivy", "Ivy · 1 de 3", "Ivy · 2 de 3", "Ivy · 3 de 3" -> "ivy";
			case Recetas.TITULO, RecetasBedrock.TITULO -> Recetas.FIGURA;
			case MenuMuebles.TITULO, MenuMuebles.BUSCAR -> MenuMuebles.FIGURA;
			case "Skin" -> "skin";
			case "Cambiar la contraseña" -> "candado";
			case "¡Te damos la bienvenida!" -> "bienvenida";
			case "Discord", "Vincular Discord", "Cuenta vinculada", "¿Seguro que quieres desvincular Discord?", "Conexión con Discord", "Entrar en Discord" -> "discord";
			case "Unir con Bedrock", "Unir con Java", "Cuentas unidas", "¿Seguro que quieres separar las cuentas?" -> "cuentas";
			case "Administración", "Administradores", "Mi modo" -> "escudo";
			case Ventanas.VERSION_NUEVA, Ventanas.SIN_MODPACK -> "actualizar";
			case "Servidor", "Estado del servidor", "Hora y tiempo", "¿Cerrar el servidor?" -> "servidor";
			case "Destrozos", "Jugadores bloqueados" -> "mazo";
			case "Registro de administración" -> "registro";
			case "Guía de administración" -> "libro";
			case "Mi perfil · Progreso" -> "progresos";
			case "Mi perfil · Mi casa" -> "parcela";
			case "Mi perfil · Ciudad", "Mi perfil · Tiendas y lugares" -> "poste";
			case "Mi perfil · Fuera de la ciudad" -> "salvaje";
			case MenuEnvios.CORREO, MenuEnvios.ESCRIBIR -> "mapa_correo";
			case "Mi perfil · Amigos" -> "amigos";
			case "Mi perfil · Ajustes" -> "ajustes";
			case "Mi perfil · Notificaciones" -> "campana";
			default -> Necesita.figura(t) != null ? Necesita.figura(t) : Fiestas.deTitulo(t) != null ? Fiestas.deTitulo(t) : t.startsWith("Novedades") ? "novedades" : t.startsWith("Tragaperras · ") ? "monedas" : t.startsWith("Mejores marcas · ") ? "fiesta" : t.startsWith(Contrarreloj.NOMBRE + " · ") || t.startsWith("Mejores tiempos · ") ? Contrarreloj.FIGURA : t.startsWith("Recado de ") ? "vecinos" : t.startsWith("Ambiente · ") ? "parcela" : t.startsWith("Mi perfil") ? "perfil" : t.startsWith("Parcela ") || t.startsWith("Elegir parcela ") || t.startsWith("¿Seguro que quieres dejar la parcela ") || t.startsWith("¿Liberar la parcela ") ? "parcela"
				: t.startsWith("¿Seguro que quieres restaurar la parcela ") || t.equals("Última confirmación") ? "parcela"
				: t.startsWith("Vender la parcela ") ? "venta"
				: t.startsWith("¿Unir con ") ? "cuentas"
				: t.equals("¿Seguro que quieres eliminarla?") || t.equals("¿Seguro que quieres borrar la grabación?") ? "musica"
				: t.equals("¿Seguro que quieres retirar tu obra?") ? "concurso"
				: t.startsWith("¿Seguro que quieres quitar a ") || t.startsWith("¿Quitar a ") || t.startsWith(MenuAmigos.TITULO + " · ") ? "amigos"
				: t.startsWith("¿Te ha invitado ") ? Invitados.FIGURA
				: t.startsWith("¿Seguro que quieres retirar el permiso a ") || t.startsWith("¿Retirar el permiso a ") ? "parcela"
				: t.startsWith("Paquete ") || t.startsWith("¿Seguro que quieres recuperar el paquete ") ? Paqueteria.FIGURA
				: t.startsWith("Base de ") || t.equals("¿Seguro que quieres retirar el Centinela?") ? "base"
				: t.startsWith("Monedas de ") || t.startsWith("¿Regalar ") ? "monedas"
				: t.startsWith("Contraseña de ") || t.startsWith("¿Cambiar la contraseña") ? "candado"
				: t.startsWith("Sanciones a ") || t.equals("¿Seguro?") || t.startsWith("¿Seguro que quieres bloquear a ") || t.startsWith("¿Dejar entrar a ") ? "mazo"
				: t.startsWith("¿Nombrar a ") || t.startsWith("¿Retirar a ") ? "escudo" : Taller.figura(t);
		};
	}
}
