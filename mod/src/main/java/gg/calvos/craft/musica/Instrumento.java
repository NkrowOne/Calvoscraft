package gg.calvos.craft.musica;

/** Un instrumento: un sonido que se calcula a medida que hace falta. Nada de este paquete depende de Minecraft. */
public interface Instrumento {
	/** Muestras por segundo. */
	int HZ = 44100;
	/** Lo que puede pasar: callar, una nota (al soplar, también cómo sigue la que suena), soltar una tecla y pisar o soltar el pedal. */
	byte CALLA = 0, NOTA = 1, SUELTA = 2, PEDAL = 3;
	/** Por dónde va la canción con la que se toca ({@link gg.calvos.craft.juego.Tema}): no llega a los instrumentos. */
	byte TEMA = 4;
	/** En el teclado electrónico ({@link Sintetizador}): cambiar de sonido, y mover la palanca, de -1 a 1 en lo que se dobla. */
	byte SONIDO = 5, PALANCA = 6;
	/** Al soplar, la nota que suena resbala, sin escalones, hasta la altura que se dice: la nota más cercana y lo que se dobla. Al llegar, sigue con NOTA. */
	byte DESLIZA = 7;
	/** En una guitarra, pulsar una cuerda o taparla: se suma su número, de 0, la más grave, a 5. */
	byte CUERDA = 8, TAPA = 16;

	/** @param n la nota, como en MIDI: 60 es el do central; con el pedal, 1 si se pisa; @param fuerza de 0 a 1; @param dobla cuánto se sube o se baja, en semitonos: al deslizarse, la nota más cercana y lo que falta */
	void gesto(byte que, int n, float fuerza, float dobla);

	/** Lo mismo, dentro de unas milésimas: así, un rasgueo no suena a golpes. */
	default void gesto(byte que, int n, float fuerza, float dobla, float tarda) {
		this.gesto(que, n, fuerza, dobla);
	}

	/** Escribe las siguientes muestras de cada oído, desde el principio de esas tablas. */
	void genera(float[] izq, float[] der, int cuantas);

	/** Si ya no suena nada, y tampoco va a sonar mientras nadie toque. */
	boolean callada();
}
