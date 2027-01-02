package gg.calvos.craft.cliente;

import gg.calvos.craft.juego.Tema;
import gg.calvos.craft.juego.Timbre;
import gg.calvos.craft.musica.Boca;
import gg.calvos.craft.musica.Dedo;
import gg.calvos.craft.musica.Mano;
import java.util.Arrays;

/**
 * Tocar una canción con su base ({@link Tema}). Sigue su curso sin esperar a nadie: cada nota llega a la luz cuando le toca, y suena si se mantiene el clic con la mano
 * cerca de su altura. Está pensado para quien no ha tocado nunca: la nota que toca atrae a la mano, y entrar un poco antes o un poco después también vale.
 * En las notas rápidas basta con llevar la mano por donde va la frase: suenan todas, cada una a su altura.
 * Sin soltar, se pasa de una nota a la siguiente justo a su hora, y las del camino no suenan ({@link Dedo}). Solo resbalan las que se dibujan como una cinta de una altura a otra:
 * ahí el sonido va detrás de la mano, que no se sale de la cinta, y valen el doble.
 * Con la trompeta, lo que suena va siempre donde la mano: sin soltar, de una nota a otra se pasa deslizándose, y con cada clic empieza una limpia. Las dos maneras valen lo mismo.
 * Lo que se ve, en {@link Partitura}.
 */
final class Actuacion {
	/** A cuántas filas de la nota se sigue acertando. */
	private static final float CERCA = 1.35F;
	/** En milésimas: cuánto antes se puede entrar en una nota, cuánto antes sale la mano hacia ella si viene de otra, y cuánto tarda en darse por terminada. */
	private static final int ANTES = 200, SALE = 55, DESPUES = 60;
	/** En milésimas: si una nota empieza tan poco después de la anterior, las dos son rápidas. */
	private static final int RAPIDA = 300;
	/** En milésimas: cuánto antes puede empezar la mano a deslizarse y cuánto después puede acabar, y lo que se puede adelantar o retrasar por el camino. */
	private static final int SUELTA = 130, LLEGA_TARDE = 110, HOLGURA = 110;
	/** Lo que tarda la cinta en llevar a la mano por el camino, en segundos. */
	private static final float LLEVA = .16F;
	/** Lo que puede apartarse la mano de la cinta sin que se note al oírla, en semitonos. */
	private static final float PERDONA = 1.6F;
	/** Lo que tarda la mano en ir hacia la nota que viene, en segundos, y desde cuándo la llama, en milésimas. */
	private static final float LLAMA = .3F;
	private static final int LLEGA = 450;
	/** Con la trompeta: lo que tarda el sonido en deslizarse hasta la nota que toca, en segundos, según lo larga que sea. Y lo que puede faltarle a una nota, en milésimas, para separarla de otra. */
	private static final float DESLIZA = .35F, DEPRISA = .05F, DESPACIO = .08F;
	private static final int SEPARA = 140;
	/** Qué parte de lo que se aparta la mano de la nota se ve en la luz, y lo que tarda la luz en llegar, en segundos: a una nota y, si la altura va cambiando, a lo que suena. */
	private static final float SE_VE = .2F, ALUMBRA = .03F, PEGADA = .012F;
	/**
	 * Con el clic mantenido, la nota que suena se puede bajar: desafina con la mano y, al volver, se queda otra vez en su sitio. Hace falta un gesto claro: lo que hay que bajar y en cuánto tiempo,
	 * en semitonos y en segundos, y que la mano esté ya por debajo de ella. Vuelve cuando la mano ha deshecho la mitad del camino, o a VUELVE semitonos. Mientras no baja más de BAJA sigue contando
	 * como bien, las milésimas de REGALO.
	 */
	private static final float GESTO = .6F, EN = .2F, DEBAJO = .3F, VUELVE = .45F, BAJA = 2.6F;
	/** En milésimas: lo que tiene que llevar sonando y lo que le tiene que quedar para poder bajarla. Si la siguiente es más grave y falta menos de VA, la mano ya va hacia ella. */
	private static final int ASIENTA = 160, QUEDA = 320, VA = 550, REGALO = 900;
	/** Cuánto antes de su hora se pasa a la siguiente, en milésimas: lo que tarda en oírse. */
	private static final int TECLA = 12;
	/** Qué parte de la nota tiene que sonar en su sitio para que salga clavada, bien o por los pelos. En una larga, también bastan estas milésimas para lo último. */
	private static final float CLAVADA = .85F, BIEN = .6F, PELOS = .4F;
	private static final int BASTA = 250;
	/** Lo que se gana en un segundo mientras suena bien, y por cuánto se multiplica al deslizarse. */
	private static final int GANA = 100, DESLIZADA = 2;
	/** Con cuántas milésimas de antelación se dice cómo se sigue una cinta, y cuántas hay que seguir bien para que ya no haga falta. */
	private static final int AVISA = 2600, APRENDE = 2;
	/** Tras tantas notas seguidas sin tocar nada, que ocupen al menos estas milésimas, la canción se deja. */
	private static final int SE_DEJA = 9, SE_CANSA = 4500;
	/** Lo que puede tardar en sonar una nota antes de que los demás dejen de oírla, en milésimas. */
	private static final int OYEN = 90;
	/** Cada cuánto se apunta lo que se acierta, en milésimas. */
	static final int MARCA = 20;

	private static Timbre timbre;
	private static Tema tema;
	private static Orquesta.Musico musico;
	/** Las alturas que lleva, de grave a aguda, y la de cada nota. */
	private static int[] filas = {}, notas = {};
	private static Mano mano;
	/** El que elige la nota. */
	private static Dedo dedo;
	/** Lo que se le hace a cada nota si el instrumento la hace vibrar; si no, null. */
	private static Boca boca;
	/** A cuántos semitonos de la nota se acierta. */
	private static float cerca, pos, luz;
	private static boolean anda, acabada, pedida, pulsaba, gastado, sonaba, suena, tocado, repite;
	private static boolean[] marcas = {};
	private static int van, falladas, desde, tocada, baja, deslizadas;
	/** Si la nota que suena se está bajando a propósito, cuál es, desde cuándo suena y desde cuándo baja, lo que se ha movido la mano hace un momento y lo más abajo que ha llegado. */
	private static boolean cae;
	private static int suya = -1;
	private static float suenaDesde, caeDesde, gesto, fondo;
	private static boolean resbala;
	/** La que se ha vuelto a soplar a mitad de su cinta, ya a la altura de llegada, y cuándo. */
	private static int cortada = -1;
	private static float corte;
	private static Curso curso;

	private Actuacion() {
	}

	static void elegir(Timbre t, Tema cual) {
		timbre = t;
		tema = cual;
		baja = cual.baja(t.aguda());
		filas = Arrays.stream(cual.filas()).map(n -> n - baja).toArray();
		notas = new int[cual.cuantas()];
		Arrays.setAll(notas, i -> cual.nota(i) - baja);
		cerca = CERCA * (filas[filas.length - 1] - filas[0]) / Math.max(1, filas.length - 1);
		mano = new Mano(notas[0], filas);
		dedo = new Dedo(notas[0], true, filas);
		boca = t.vibra() ? new Boca() : null;
		luz = notas[0];
		pos = 0;
		anda = acabada = pedida = suena = resbala = false;
		marcas = new boolean[cual.dura() / MARCA + 2];
		pulsaba = true;
		TemaAbierto.de(cual);
	}

	private static void empezar() {
		Arrays.fill(marcas, false);
		pos = van = falladas = 0;
		anda = gastado = true;
		acabada = pedida = repite = resbala = false;
		tocada = cortada = -1;
		musico = Orquesta.yo(timbre);
		curso = new Curso(timbre, tema, Solista.APUNTES);
		// Si se une a otros, su parte empieza más adelante.
		pos = curso.oye();
		while (van < notas.length && tema.empieza(van) < Banda.pide(tema)) {
			van++;
		}
		Puntuacion.empezar();
		Partitura.cambiar();
		Solista.presentar();
	}

	/** Empieza en cuanto se pueda, sin esperar al clic. */
	static void pedir() {
		pedida = true;
	}

	/** La deja: la base se va apagando. */
	static void callar() {
		silencio();
		pedida = false;
		if (anda) {
			anda = false;
			pos = 0;
			curso.deja();
		}
	}

	private static void silencio() {
		if (suena) {
			suena = resbala = false;
			Solista.calla(musico, timbre.cae() ? boca.cae() : 0);
		}
	}

	/** La nota que toca ahora o la que viene enseguida: entre las dos, la que tenga más cerca la mano, hasta que llega el momento de salir hacia la otra. @return -1 si no es momento de ninguna */
	private static int toca() {
		int i = van;
		while (i < notas.length && pos > tema.acaba(i) + DESPUES) {
			i++;
		}
		if (i >= notas.length || pos < tema.empieza(i) - antes(i)) {
			return -1;
		}
		boolean otra = i + 1 < notas.length && pos >= tema.empieza(i + 1) - antes(i + 1) && (pos > Math.min(tema.acaba(i), tema.empieza(i + 1) - SALE) || lejos(i + 1, true) < lejos(i, true));
		return otra ? i + 1 : i;
	}

	/** Lo que pasa desde que empieza una nota hasta que empieza la siguiente, en milésimas. */
	private static int hueco(int i) {
		return i < 0 || i + 1 >= notas.length ? Integer.MAX_VALUE : tema.empieza(i + 1) - tema.empieza(i);
	}

	/** Cuánto antes se puede entrar en esa: detrás de una rápida, menos, para que no se la coma. */
	private static int antes(int i) {
		return Math.min(ANTES, hueco(i - 1) / 5 * 2);
	}

	/** A qué altura va esa nota en ese momento. */
	static float cinta(int cual, float ms) {
		return tema.altura(cual, ms) - baja;
	}

	/** A qué altura hay que tocarla: por su cinta, salvo que se haya cortado. */
	private static float altura(int cual, float ms) {
		return cinta(cual, cual == cortada && ms >= corte ? tema.acaba(cual) : ms);
	}

	/** Quien suelta el clic y vuelve a soplar a mitad de una cinta, con la mano ya más cerca de donde acaba, no se desliza: suena la de llegada, desde su ataque. */
	private static void corta(int cual) {
		int curva = tema.curva(cual, pos, pos + 1);
		if (curva >= 0 && Math.abs(mano.donde() - cinta(cual, tema.llega(curva))) < Math.abs(mano.donde() - cinta(cual, tema.sale(curva)))) {
			cortada = cual;
			corte = pos;
		}
	}

	/** A cuántos semitonos está la mano de esa nota: si se desliza, de la parte de la cinta que pasa ahora por la luz. @param frase si es rápida, valen también las que tiene al lado */
	private static float lejos(int cual, boolean frase) {
		float una = altura(cual, pos - HOLGURA), otra = altura(cual, pos + HOLGURA), abajo = Math.min(una, otra), arriba = Math.max(una, otra);
		for (int i = cual - 1; i <= cual + 1; i += 2) {
			if (frase && hueco(Math.min(i, cual)) < RAPIDA) {
				abajo = Math.min(abajo, notas[i]);
				arriba = Math.max(arriba, notas[i]);
			}
		}
		return Math.max(0, Math.max(abajo - mano.donde(), mano.donde() - arriba));
	}

	/** Si la mano está donde toca: cerca de la nota o, en las rápidas y cuando llega su hora, por donde va la frase. Antes de su hora, la luz espera a la mano: no se va sola. */
	private static boolean acierta(int cual) {
		return lejos(cual, false) <= cerca || pos >= tema.empieza(cual) - SALE && lejos(cual, true) <= cerca;
	}

	/** Lo que se ve, igual con todos los instrumentos: sin tocar, la luz va con la mano; en una nota se queda, pero se nota hacia dónde tira; y si la altura va cambiando, sigue a lo que suena. */
	private static void alumbra(int cual, boolean bien, float dt) {
		boolean pegada = suena && (cae || resbala);
		float va = mano.donde(), nota = !suena || timbre.vara() && !bien ? va : timbre.vara() ? altura(cual, pos) : dedo.nota(), adonde = !pegada ? nota + SE_VE * Math.clamp(va - nota, -cerca, cerca) : cae ? mano.suena() : desliza(cual);
		luz += (adonde - luz) * (1 - (float) Math.exp(-dt / (pegada ? PEGADA : ALUMBRA)));
	}

	/** Lo que suena al deslizarse: si la mano sigue de cerca la cinta, lo mismo que ella; si no, lo que se aparta de más. */
	private static float desliza(int cual) {
		float cinta = altura(cual, pos), fuera = mano.donde() - cinta;
		return cinta + Math.signum(fuera) * Math.max(0, Math.abs(fuera) - PERDONA);
	}

	/** Si la nota que suena se baja a propósito o ya ha vuelto. Una que acaba de empezar se está colocando, y si la siguiente ya llega, la mano va hacia ella. @param sube lo que se mueve la mano, en semitonos */
	private static void caer(int cual, float sube, float dt) {
		gesto = gesto * (float) Math.exp(-dt / EN) + sube;
		if (!suena || !sonaba || cual < 0 || cual != suya) {
			suya = suena && sonaba ? cual : -1;
			suenaDesde = pos;
			gesto = 0;
			cae = false;
			mano.sube();
			return;
		}
		if (cae) {
			float debajo = altura(cual, pos) - mano.donde();
			fondo = Math.max(fondo, debajo);
			cae = debajo > Math.min(Math.max(fondo / 2, VUELVE), cerca);
			if (!cae) {
				mano.sube();
			}
		} else if (timbre.desliza() && gesto < -GESTO && altura(cual, pos) - mano.donde() > DEBAJO && pos - suenaDesde > ASIENTA && tema.acaba(cual) - pos > QUEDA
			&& !(cual + 1 < notas.length && notas[cual + 1] < notas[cual] && tema.empieza(cual + 1) - pos < VA) && tema.curva(cual, pos - LLEGA_TARDE, pos + QUEDA) < 0) {
			cae = true;
			caeDesde = pos;
			fondo = 0;
			mano.baja(altura(cual, pos) + gesto, altura(cual, pos), BAJA);
		}
		gesto = pos - suenaDesde > ASIENTA ? gesto : 0;
	}

	/** @param gira lo que el ratón movería la vista, en grados */
	static void mueve(float gira, float dt, boolean pulsa) {
		boolean clic = pulsa && !pulsaba;
		pulsaba = pulsa;
		mano.mueve(-gira / Solista.GRADOS, dt);
		if (boca != null) {
			boca.ve(-gira / Solista.GRADOS, mano.donde(), dt);
		}
		if (!anda) {
			pedida |= clic;
			mano.afina(dt, -1);
			mano.clava(mano.donde());
			luz = mano.donde();
			dedo.ve(luz, false, false, -1, dt);
			Solista.ALIENTO.suelta(dt);
			if (pedida && TemaAbierto.de(tema).audio() != null && !Banda.mejorJuntos(tema)) {
				empezar();
			}
			return;
		}
		gastado &= pulsa;
		tocado |= pulsa && !gastado;
		float antes = pos;
		pos = curso.avanza(dt);
		contar();
		if (!anda) {
			return;
		}
		int cual = toca(), llama = cual < 0 && van < notas.length && tema.empieza(van) - pos < LLEGA ? van : cual;
		boolean vara = timbre.vara();
		caer(cual, -gira / Solista.GRADOS, dt);
		int curva = !vara && cual >= 0 && suena && sonaba && timbre.desliza() ? tema.curva(cual, pos - LLEGA_TARDE, pos + SUELTA) : -1;
		resbala = curva >= 0;
		if (resbala) {
			mano.limita(altura(cual, tema.sale(curva)), altura(cual, tema.llega(curva)));
		}
		if (cae) {
			// La mano manda: nada la llama.
		} else if (llama >= 0 && lejos(llama, false) <= cerca) {
			mano.atrae(altura(llama, pos), dt, resbala ? LLEVA : LLAMA);
		} else {
			mano.afina(dt, -1);
		}
		boolean bien = cual >= 0 && (acierta(cual) || cae && pos - caeDesde < REGALO && altura(cual, pos) - mano.donde() < BAJA);
		if (vara) {
			dedo.ve(mano.donde(), pulsa && !gastado, suena, -1, dt);
			if (bien && !cae) {
				mano.corrige(cual, altura(cual, pos), dt, Math.clamp(DESLIZA * (tema.acaba(cual) - tema.empieza(cual)) / 1000, DEPRISA, DESPACIO));
			} else {
				mano.suelta(dt, cae ? DEPRISA : DESPACIO);
			}
		} else if (cae) {
			mano.suelta(dt, DEPRISA);
		} else if (resbala) {
			dedo.sigue(desliza(cual), dt);
		} else if (!bien) {
			dedo.ve(mano.donde(), pulsa && !gastado, suena, -1, dt);
		} else {
			// La siguiente, justo a su hora: hasta entonces sigue la que suena.
			dedo.pon(suena && pos < tema.empieza(cual) - TECLA ? dedo.nota() : Math.round(altura(cual, pos)), mano.donde(), dt);
		}
		if (bien && cual != tocada) {
			// La misma nota otra vez, sin soltar: el instrumento las separa solo.
			repite = suena && !tema.grabada() && tocada >= 0 && notas[tocada] == notas[cual];
			tocada = cual;
		}
		repite &= pulsa && bien && pos < tema.empieza(cual);
		boolean quiere = pulsa && !gastado && !(cual < 0 && sonaba || repite) && (suena || bien || dedo.llega());
		float aire = quiere ? Solista.sopla(bien, dt) : 0;
		if (!pulsa) {
			Solista.ALIENTO.suelta(dt);
		} else if (!quiere) {
			Solista.ALIENTO.espera(dt);
		}
		if (!pulsa || gastado) {
			silencio();
			sonaba = false;
		} else if (cual < 0 && sonaba || repite || quiere && aire <= 0) {
			// Ha tocado la nota hasta el final y aún no ha soltado, o se ha quedado sin aire: callada hasta la siguiente.
			silencio();
		} else if (quiere) {
			if (bien != sonaba && bien) {
				Partitura.salpica(altura());
			}
			sonaba |= bien;
			musico = Orquesta.yo(timbre);
			if (boca != null) {
				Solista.sacuda(musico, sacude());
			}
			if (vara && suena) {
				Solista.deslice(musico, mano.suena(), aire);
			} else if (vara) {
				if (bien) {
					corta(cual);
				}
				int nota = Math.round(bien ? altura(cual, pos) : mano.nota());
				mano.clava(nota);
				Solista.suene(musico, nota, 0, aire);
			} else if (resbala) {
				Solista.deslice(musico, desliza(cual), aire);
			} else if (cae) {
				Solista.deslice(musico, mano.suena(), aire);
			} else {
				Solista.suene(musico, dedo.nota(), 0, aire);
			}
			suena = true;
			if (bien) {
				for (int k = Math.round(antes) / MARCA; k <= Math.round(pos) / MARCA && k < marcas.length; k++) {
					marcas[k] = true;
				}
				Puntuacion.sumar(dt * GANA * (resbala ? DESLIZADA : 1 + sacude()));
			}
		}
		alumbra(cual, bien, dt);
		if (cual >= 0 && (suena && bien || pos > tema.empieza(cual) + OYEN && pos < tema.acaba(cual) - OYEN / 2F)) {
			// Entre varios, los demás oyen su parte mientras la toca bien.
			Banda.suena(suena && bien);
		}
	}

	/** A qué altura de la partitura va, de 0 a 1. */
	private static float fila(float altura) {
		return (altura - filas[0]) / Math.max(1, filas[filas.length - 1] - filas[0]);
	}

	/** Las que ya han pasado, acertadas o no; y el final. */
	private static void contar() {
		while (van < notas.length && pos > tema.acaba(van) + DESPUES) {
			int suenan = 0;
			for (int k = tema.empieza(van) / MARCA; k <= tema.acaba(van) / MARCA; k++) {
				suenan += marcas[k] ? MARCA : 0;
			}
			int dura = tema.acaba(van) - tema.empieza(van);
			// Separar las notas con la trompeta deja un hueco entre ellas: cuenta como si no estuviera.
			int hueco = timbre.vara() && suenan > 0 ? Math.clamp(Math.min(SEPARA, 2 * dura / 5), 0, Math.max(0, dura - suenan)) : 0;
			float parte = (suenan + hueco) / (float) Math.max(MARCA, dura);
			Puntuacion.Juicio como = parte >= CLAVADA ? Puntuacion.Juicio.CLAVADA : parte >= BIEN ? Puntuacion.Juicio.BIEN : parte >= PELOS || suenan >= BASTA ? Puntuacion.Juicio.JUSTA : Puntuacion.Juicio.FALLADA;
			Puntuacion.juzgar(como, 1);
			float alta = fila(cinta(van, tema.empieza(van))), acaba = fila(cinta(van, tema.acaba(van)));
			int curva = tema.curva(van, 0, tema.dura());
			Repaso.apunta(tema.empieza(van), dura, alta, acaba, curva < 0 ? 0 : tema.sale(curva), curva < 0 ? 0 : tema.llega(curva), Luces.color(alta), Luces.color(acaba), como);
			deslizadas += como.vale >= Puntuacion.Juicio.BIEN.vale && curva >= 0 ? 1 : 0;
			falladas = suenan > 0 || tocado ? 0 : falladas + 1;
			desde = falladas <= 1 ? tema.empieza(van) : desde;
			if (como != Puntuacion.Juicio.FALLADA) {
				Puntuacion.sumar(hueco / 1000F * GANA);
				Plano.golpe(como == Puntuacion.Juicio.CLAVADA ? .5F : .25F);
			}
			tocado = false;
			van++;
		}
		if (falladas >= SE_DEJA && pos - desde > SE_CANSA) {
			callar();
		} else if (pos >= tema.dura()) {
			silencio();
			anda = false;
			acabada = true;
		}
	}

	// ---- Para dibujarlo ----

	static Tema tema() {
		return tema;
	}

	static int[] filas() {
		return filas;
	}

	/** La altura de una de las notas. */
	static int nota(int i) {
		return notas[i];
	}

	/** La primera que no ha pasado. */
	static int van() {
		return van;
	}

	static float pos() {
		return pos;
	}

	/** La altura a la que se dibuja la luz, y la nota que suena. */
	static float altura() {
		return luz;
	}

	static int nota() {
		return timbre.vara() || cae ? Math.round(mano.suena()) : dedo.nota();
	}

	/** Cuánto la sacude la mano, de 0 a 1. */
	static float sacude() {
		return boca == null ? 0 : boca.sacude();
	}

	static boolean anda() {
		return anda;
	}

	static boolean suena() {
		return suena;
	}

	/** Si se está deslizando de una nota a otra. */
	static boolean resbala() {
		return (resbala || cae || timbre.vara()) && suena;
	}

	/** Lo que se aparta ahora de la nota que se nombra, en semitonos: solo al deslizarse. */
	static float aparta() {
		return resbala() ? altura() - nota() : 0;
	}

	/** Si viene una cinta y aún no se sabe qué hacer con ella. */
	private static boolean viene() {
		for (int i = van; i < notas.length && deslizadas < APRENDE && tema.empieza(i) < pos + AVISA; i++) {
			if (tema.curva(i, pos, pos + AVISA) >= 0) {
				return true;
			}
		}
		return false;
	}

	static boolean acabada() {
		return acabada;
	}

	static boolean bien(int marca) {
		return marca >= 0 && marca < marcas.length && marcas[marca];
	}

	static String indicacion() {
		return acabada ? "Haz clic derecho para repetirla."
			: !anda ? "Haz clic derecho para empezar la canción." + (timbre.vara() ? " Mantén el clic para unir las notas." : "")
			: Solista.ALIENTO.aguanta() ? "Suelta el clic en los descansos para respirar."
			: Puntuacion.tocadas() < 2 ? "Mantén el clic derecho cuando la nota llegue a la luz, y mueve el ratón hasta su altura."
			: viene() ? "Sigue la cinta con el ratón, sin soltar el clic." : "";
	}
}
