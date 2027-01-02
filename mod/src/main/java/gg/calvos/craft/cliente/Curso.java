package gg.calvos.craft.cliente;

import gg.calvos.craft.juego.Tema;
import gg.calvos.craft.juego.Timbre;
import gg.calvos.craft.musica.Cancion;

/**
 * Una canción que se está tocando, desde que empieza: sigue a lo que se oye y, cada poco, cuenta a los demás por dónde va.
 * Una nota que se toca ahora se oye un poco después, así que el momento que se enseña va esa pizca por delante: si se toca cuando llega la nota, suena con la base.
 */
final class Curso {
	/** En milésimas: lo que se puede separar de lo que se oye antes de saltar, y lo más que puede tardar en oírse una nota. */
	private static final int LEJOS = 150, TARDA = 110;

	private final Timbre timbre;
	private final Tema tema;
	private final Apuntes apuntes;
	private float pos, tarda = 40;
	private long contada = Solista.ahora();

	Curso(Timbre timbre, Tema tema, Apuntes apuntes) {
		this.timbre = timbre;
		this.tema = tema;
		this.apuntes = apuntes;
		// Entre varios, empieza por donde van los demás.
		int desde = Banda.empieza(tema);
		this.pos = desde;
		Orquesta.yo(timbre).tema(tema.numero(), desde, Banda.coro(tema));
		apuntes.tema(tema.numero(), desde);
	}

	/** @param dt segundos desde la última vez @return en qué momento de la canción sonará lo que se toque ahora, en milésimas */
	float avanza(float dt) {
		Orquesta.Musico musico = Orquesta.yo(this.timbre);
		float oye = musico.oye();
		this.pos += dt * 1000;
		if (oye >= 0) {
			this.pos += Math.abs(oye - this.pos) > LEJOS ? oye - this.pos : (oye - this.pos) * Math.min(1, dt * 5);
			this.tarda += (Math.clamp(musico.prepara() - oye, 0, TARDA) - this.tarda) * Math.min(1, dt * 2);
		}
		long ahora = Solista.ahora();
		if (ahora - this.contada > Orquesta.CUENTA && !Cancion.acabada(TemaAbierto.de(this.tema), this.pos)) {
			this.contada = ahora;
			int va = musico.prepara();
			if (oye < 0) {
				// No hay sonido: al volver, seguirá por donde se ve.
				va = Math.round(this.pos);
				musico.tema(this.tema.numero(), va, Banda.coro(this.tema));
			} else if (Banda.mio() == this.tema && Banda.momento() >= 0) {
				// Solo la mueve si se ha separado de los demás.
				musico.tema(this.tema.numero(), Banda.momento(), Banda.coro(this.tema));
			}
			this.apuntes.tema(this.tema.numero(), Math.max(0, va));
		}
		return this.pos + this.tarda;
	}

	/** Por dónde va lo que se está oyendo, en milésimas. */
	float oye() {
		return this.pos;
	}

	/** La base se va apagando. Si los demás siguen tocándola, la suya se corta: a ellos se les oye desde fuera. */
	void deja() {
		if (Banda.cambia()) {
			return;
		}
		if (Banda.mio() == this.tema && Banda.deja()) {
			Orquesta.yo(this.timbre).corta();
		} else {
			Orquesta.yo(this.timbre).tema(Tema.NINGUNO, 0);
		}
		this.apuntes.tema(Tema.NINGUNO, 0);
	}
}
