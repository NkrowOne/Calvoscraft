package gg.calvos.craft.juego;

import java.text.Collator;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Cómo se presenta y en qué orden sale lo que se puede tocar. Es igual en todas partes: en la pantalla, en la ventana del piano y en las teclas del móvil ({@link Teclas}). */
public final class Repertorio {
	/** En el orden en que salen: tocar libre, las que se tocan entre varios, las hechas para el servidor, las conocidas de siempre y los ritmos. */
	public enum Grupo { LIBRE, JUNTOS, CANCIONES, CLASICAS, RITMOS }

	/** Quién lleva el tiempo: quien toca, porque todo lo que suena lo toca el juego con él, o la canción, porque su base es una grabación y no espera. */
	public enum Ritmo {
		TUYO("A tu ritmo", 0xFF8FE8BD), SUYO("¡Sigue el ritmo!", 0xFFFFC27A);

		public final String nombre;
		public final int color;

		Ritmo(String nombre, int color) {
			this.nombre = nombre;
			this.color = color;
		}
	}

	/** @param autor quién la escribió o de dónde es; en las hechas para el servidor, su estilo, y al tocar libre, con qué notas */
	public record Ficha(Grupo grupo, String titulo, String autor) {
	}

	/** Por grupos y, dentro de cada uno, por título. Las maneras de tocar libre se quedan en su orden. */
	public static final Comparator<Ficha> ORDEN = Comparator.comparing(Ficha::grupo).thenComparing(f -> f.grupo == Grupo.LIBRE ? "" : f.titulo, Collator.getInstance(Locale.of("es")));

	private static final Map<String, Ficha> FICHAS = new HashMap<>();

	private Repertorio() {
	}

	static {
		apunta(Grupo.CANCIONES, "Trompetazo: House", "Portazo: Pop punk", "Mala leche: Nu metal", "Purpurina: Electropop", "Verbena: Rumba flamenca", "Madrugada: Pop urbano", "Neón: Electrónica", "Blues en mi: Blues", "Vals de la plaza: Vals",
			"Puerta Grande: Pasodoble", "Barrio Bajo: Funk", "Taberna del Puerto: Folk marinero", "Romería: Gaita y rock", "Plaza Mayor: Fiesta popular", "Medianoche: Balada de piano", "Modo Arcade: Synthwave",
			"Luces de Estadio: Rock", "Patio de Verano: Rumba pop", "Noche en la Habana: House latino", "Aurora: Techno melódico",
			"Niebla del Norte: Marcha celta", "Callejón del Sol: Rumba flamenca", "Motel de Carretera: Blues rock", "Cinta de Casete: Synth-pop de los ochenta", "Chiringuito: Rock de playa", "Salero: Danza española",
			"Garaje 77: Funk rock", "Vendimia: Baile de pueblo", "Comparsa: Samba", "Payasos a la Fuga: Polca de circo", "Puertas de Hierro: Épica de batalla");
		apunta(Grupo.CLASICAS, "Cancán: Jacques Offenbach", "Polca del puerro: Tradicional de Finlandia", "Himno de la alegría: Ludwig van Beethoven", "Himno de España: Marcha Real", "Para Elisa: Ludwig van Beethoven",
			"Canon: Johann Pachelbel", "Gymnopédie n.º 1: Erik Satie", "Tocata y fuga en re menor: Johann Sebastian Bach", "En la gruta del rey de la montaña: Edvard Grieg",
			"La primavera: Antonio Vivaldi", "El verano: Antonio Vivaldi", "El invierno: Antonio Vivaldi", "Habanera de «Carmen»: Georges Bizet", "Guillermo Tell: Gioachino Rossini",
			"Marcha Radetzky: Johann Strauss, padre", "El Danubio azul: Johann Strauss, hijo", "Bolero: Maurice Ravel", "Lágrima: Francisco Tárrega", "Adelita: Francisco Tárrega",
			"Recuerdos de la Alhambra: Francisco Tárrega", "Asturias: Isaac Albéniz", "El choclo: Ángel Villoldo", "Noche de paz: Franz Xaver Gruber", "Campana sobre campana: Villancico popular",
			"When the Saints Go Marching In: Góspel tradicional", "Swing Low, Sweet Chariot: Góspel tradicional", "Amazing Grace: Himno tradicional", "Toque de diana: Toque militar",
			"Greensleeves: Tradicional de Inglaterra", "Scotland the Brave: Tradicional de Escocia", "Asturias, patria querida: Tradicional de Asturias", "Muiñeira de Chantada: Tradicional de Galicia",
			"La cucaracha: Tradicional de México", "La bamba: Tradicional de México", "Tarantela napolitana: Tradicional de Italia");
		apunta(Grupo.RITMOS, "Redoble de circo: Espectáculo", "Árbitro de fútbol: Deporte", "Tren de vapor: Transporte", "Chachachá: Baile de Cuba", "Salsa: Baile del Caribe", "Sevillanas: Baile de Andalucía", "Batucada: Baile de Brasil");
	}

	private static void apunta(Grupo g, String... cuales) {
		for (String c : cuales) {
			String[] p = c.split(": ", 2);
			FICHAS.put(p[0], new Ficha(g, p[0], p[1]));
		}
	}

	/** La de esa canción. */
	public static Ficha de(String titulo) {
		return FICHAS.getOrDefault(titulo, new Ficha(Grupo.CANCIONES, titulo, ""));
	}

	/** La de una canción con su base, también si se toca entre varios. */
	public static Ficha de(Tema t) {
		Conjunta c = Conjunta.de(t);
		return c == null ? de(t.nombre()) : juntos(c.titulo, c.estilo);
	}

	/** La de una que se toca entre varios. */
	private static Ficha juntos(String titulo, String estilo) {
		return new Ficha(Grupo.JUNTOS, titulo, estilo);
	}

	/** La etiqueta de esa canción. @param pieza una de {@link Tema} o lo que sabe tocar {@link Concierto}; null, al tocar libre @return null si no lleva ninguna */
	public static Ritmo ritmo(Object pieza) {
		return pieza == null ? null : pieza instanceof Tema ? Ritmo.SUYO : Ritmo.TUYO;
	}

	/** La de tocar sin canción. @param con las notas o los acordes entre los que se elige */
	public static Ficha libre(String con) {
		return new Ficha(Grupo.LIBRE, "Tocar libre", con);
	}
}
