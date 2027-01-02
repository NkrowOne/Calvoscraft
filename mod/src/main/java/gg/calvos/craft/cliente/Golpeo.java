package gg.calvos.craft.cliente;

import gg.calvos.craft.juego.Compas;
import gg.calvos.craft.juego.Cuerdas;
import gg.calvos.craft.juego.Tema;
import gg.calvos.craft.juego.Timbre;
import gg.calvos.craft.musica.Instrumento;
import gg.calvos.craft.musica.Percusion;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Map;
import java.util.Queue;

/**
 * Tocar la percusión. Con el clic derecho pulsado, el ratón es la mano. En el tambor, el triángulo y las castañuelas choca abajo y arriba, y cada choque es un golpe.
 * En las maracas, la pandereta y el cencerro choca lo de dentro, que sigue volando cuando la mano frena. Un clic sin mover el ratón es un golpe, y la mano quieta redobla.
 * El silbato suena mientras se pulsa, y hacia arriba se sopla más fuerte. En un ritmo, cada golpe es el siguiente, y la guitarra va detrás;
 * en una canción con su base ({@link Tema}), cada uno llega a su hora, y basta con dar entonces. Lo que se ve, en {@link Vaiven}.
 */
final class Golpeo {
	/**
	 * @param ancho los grados que giraría la vista con lo que hay que mover el ratón de abajo arriba
	 * @param hueco los grados que vuela lo de dentro, o 0 si es la mano la que choca; @param rebota la velocidad que conserva al chocar
	 * @param clic el golpe de un clic sin mover el ratón, y con cuanta fuerza
	 * @param redobla si lo hace con la mano quieta; @param roza si suena también al mover la mano despacio
	 */
	private record Ficha(float ancho, float hueco, float rebota, int clic, float cuanta, boolean redobla, boolean roza) {
	}

	private static final Map<String, Ficha> FICHAS = Map.of(
		"tambor", new Ficha(11, 0, 0, Percusion.ABAJO, .72F, true, false),
		"castanuelas", new Ficha(8, 0, 0, Percusion.AMBOS, .7F, true, false),
		"triangulo", new Ficha(7, 0, 0, Percusion.ABAJO, .62F, false, false),
		"maracas", new Ficha(18, .9F, .1F, Percusion.ABAJO, .6F, false, true),
		"pandereta", new Ficha(18, .6F, .15F, Percusion.AMBOS, .72F, true, true),
		"cencerro", new Ficha(18, 2.4F, .38F, Percusion.ABAJO, .7F, false, false),
		"silbato", new Ficha(14, 0, 0, Percusion.ABAJO, 0, false, false)
	);
	/** En grados por segundo: por debajo, la mano está quieta; por encima, se está moviendo, y un clic no da un golpe por sí solo. */
	private static final float QUIETA = 35, ANDA = 60;
	/** Cuánto tiene que apartarse la mano de donde ha chocado para volver a dar; y lo despacio que puede llegar sin que suene, en recorridos por segundo. */
	private static final float APARTA = .45F, LENTA = 1.4F;
	/**
	 * En grados por segundo, lo que va una mano que da fuerte: la que choca, y lo de dentro contra ella. Cada ratón corre a su manera: si alguien va siempre más deprisa,
	 * su mano pasa a ser la medida, y así también puede dar flojo. APRENDE es cuánto se acerca en cada golpe; TOPE, hasta dónde; y OLVIDA, los segundos que tarda en volver.
	 */
	private static final float FUERTE = 450, FUERTE_DENTRO = 350, APRENDE = .3F, TOPE = 4, OLVIDA = 25;
	/** Lo mismo para lo de dentro, en grados por segundo; lo que lo arrastra la mano, y el frenazo que en la pandereta es una palmada. */
	private static final float SORDO = 14, ARRASTRA = 3, PALMADA = 260;
	/** En milésimas: lo que tarda en empezar a redoblar, cada cuánto se cuenta lo que sigue sonando y lo mínimo entre dos avisos. */
	private static final int REDOBLA = 240, LATIDO = 500, MINIMO = 45;
	/** Lo que dura un tic, y qué parte de un golpe hay que esperar para que el siguiente cuente; y cuánto se puede adelantar como mucho, en milésimas. */
	private static final float TIC = 50, PRONTO = .4F, ANTES = 450;
	/** Lo que sigue sonando la guitarra si quien toca se para, en milésimas. */
	private static final int ACABA = 1500;
	/** Al acompañar, lo que se tarda en pasar de una cuerda de la guitarra a la siguiente, en milésimas. */
	private static final float ENTRE = 6;

	/** Lo que la guitarra tocará a esa hora. */
	private record Acorde(long cuando, int[] trastes) {
	}

	private static Timbre timbre;
	private static Ficha ficha;
	/** Dónde está la mano, de -1, arriba, a 1, abajo; y a cuántos grados por segundo va, hacia abajo. */
	private static float mano, rapidez;
	/** Cuántas veces más deprisa que una mano normal va la de quien toca. */
	private static float corredora = 1;
	/** Dónde está lo de dentro respecto a la mano, y a cuánto va. */
	private static float bola, vuelo;
	private static int pared;
	private static boolean lejos;
	private static boolean pulsaba, listoAbajo = true, listoArriba = true;
	private static long movio, golpeo, latio;
	/** Con cuánta fuerza van el redoble y el roce, o 0, y lo último que se ha contado de cada uno. */
	private static float redoble, roce, suRedoble, suRoce;
	private static long contoRedoble, contoRoce;
	private static boolean sopla;
	private static float soplo;

	// El ritmo que se sigue.
	private static Compas.Ritmo ritmo;
	private static int van;
	private static boolean completa;
	/** Cuándo se dio el último golpe, cuándo acaba el redoble que le toca y lo despacio que va quien toca: 1 es como está escrito. */
	private static long empezo, acaba;
	private static float tempo = 1;
	private static final Queue<Acorde> GUITARRA = new ArrayDeque<>();
	/** Cuándo calla la guitarra, si ya no se pulsa. */
	private static long posa;

	// La canción que se sigue.
	/** En milésimas: lo que puede apartarse un golpe de su hora, y hasta dónde sale clavado o bien. */
	private static final int PUEDE = 150, CLAVADO = 55, BIEN = 100;
	/** Tras tantos seguidos sin tocar nada, la canción se deja. */
	private static final int SE_DEJA = 16;

	private static Tema tema;
	private static Curso curso;
	/** Y si el clic que se mantiene es el que la ha empezado: un silbato no suena hasta el siguiente. */
	private static boolean anda, acabada, pedida, arranca;
	private static boolean[] dados = {};
	private static float pos;
	private static int perdidos;

	private Golpeo() {
	}

	/** @param r null, para tocar libre o con una canción; @param cual la canción, o null */
	static void elegir(Timbre t, Compas.Ritmo r, Tema cual) {
		timbre = t;
		ficha = FICHAS.get(t.clave());
		ritmo = r;
		tema = cual;
		anda = acabada = pedida = arranca = false;
		pos = 0;
		if (cual != null) {
			TemaAbierto.de(cual);
		}
		mano = ficha.hueco > 0 || esSilbato() ? 0 : -.6F;
		rapidez = bola = vuelo = 0;
		listoAbajo = listoArriba = true;
		pulsaba = false;
		volver();
		Vaiven.cambiar();
	}

	private static boolean esSilbato() {
		return timbre.clave().equals("silbato");
	}

	private static void volver() {
		van = 0;
		completa = false;
		tempo = 1;
		empezo = acaba = 0;
		GUITARRA.clear();
	}

	/** @param grados lo que giraría la vista hacia abajo */
	static void mueve(float grados, float dt, boolean pulsa) {
		long ahora = Solista.ahora();
		// Un ratón no avisa en cada imagen: sin repartir lo que se mueve, parecería que va a tirones.
		rapidez += (grados / Math.max(dt, .001F) - rapidez) * Math.min(1, dt / .016F);
		corredora = Math.max(1, corredora - corredora * dt / OLVIDA);
		boolean empieza = pulsa && !pulsaba;
		if (empieza) {
			movio = ahora;
			if (completa) {
				volver();
			}
		}
		if (pulsaba && !pulsa) {
			soltar(ahora);
		}
		pulsaba = pulsa;
		acompanar(ahora);
		if (tema != null) {
			arranca = pulsa && (arranca || empieza && !anda);
			sigue(dt, empieza);
		}
		if (esSilbato()) {
			silbar(grados, dt, ahora);
			return;
		}
		if (Math.abs(rapidez) > QUIETA) {
			movio = ahora;
		}
		if (empieza && !arranca && Math.abs(rapidez) < ANDA) {
			dar((byte) ficha.clic, ficha.cuanta, 0, true);
		}
		if (ficha.hueco == 0) {
			choca(grados);
		} else {
			vuela(dt);
		}
		if (pulsa) {
			redoblar(grados, ahora);
			rozar(dt, ahora);
			if (ahora - latio > 4 * LATIDO) {
				// Un triángulo puede seguir sonando mucho rato sin que nadie lo toque.
				latio = ahora;
				Solista.APUNTES.apuntar(Instrumento.PEDAL, 1, 0, 0);
			}
		}
	}

	private static float log2(float x) {
		return (float) (Math.log(x) / Math.log(2));
	}

	/** La fuerza de un golpe: con la mitad de velocidad, una quinta parte menos. @param va lo deprisa que llega; 1 es dar fuerte */
	private static float brio(float va) {
		if (pulsaba && va > corredora) {
			corredora = Math.min(TOPE, corredora + (va - corredora) * APRENDE);
		}
		return Math.clamp(.97F + .2F * log2(Math.max(va, .001F) / corredora), .08F, 1);
	}

	/** La mano choca abajo y arriba. */
	private static void choca(float grados) {
		mano = Math.clamp(mano + 2 * grados / ficha.ancho, -1, 1);
		boolean suena = Math.abs(rapidez) * 2 / ficha.ancho > LENTA;
		if (mano >= 1 && listoAbajo) {
			listoAbajo = false;
			if (suena) {
				dar((byte) Percusion.ABAJO, brio(Math.abs(rapidez) / FUERTE), 0, false);
			}
		} else if (mano <= -1 && listoArriba) {
			listoArriba = false;
			if (suena) {
				dar((byte) Percusion.ARRIBA, brio(Math.abs(rapidez) / FUERTE), 0, false);
			}
		}
		listoAbajo |= mano < 1 - APARTA;
		listoArriba |= mano > APARTA - 1;
	}

	/** Lo de dentro sigue volando cuando la mano frena, y suena al chocar. Se calcula cada milésima. */
	private static void vuela(float dt) {
		int n = Math.max(1, Math.round(dt * 1000));
		float paso = dt / n;
		mano = Math.clamp(mano + 2 * rapidez * dt / ficha.ancho, -1, 1);
		for (int i = 0; i < n; i++) {
			vuelo += (rapidez - vuelo) * ARRASTRA * paso;
			bola += (vuelo - rapidez) * paso;
			if (Math.abs(bola) < ficha.hueco) {
				lejos |= Math.abs(bola) < ficha.hueco * .5F;
				continue;
			}
			int lado = bola > 0 ? 1 : -1;
			float golpe = Math.abs(vuelo - rapidez);
			bola = lado * ficha.hueco;
			vuelo = rapidez - ficha.rebota * (vuelo - rapidez);
			// Mientras la mano lo empuja no suena: tiene que haberse separado antes.
			if ((lejos || lado != pared) && golpe > SORDO) {
				byte que = (byte) (lado > 0 ? golpe > PALMADA && ficha.clic == Percusion.AMBOS ? Percusion.AMBOS : Percusion.ABAJO : Percusion.ARRIBA);
				dar(que, brio(golpe / FUERTE_DENTRO), i * paso * 1000, false);
			}
			pared = lado;
			lejos = false;
		}
	}

	// ---- Los golpes ----

	/** Un golpe de la mano: en un ritmo, el que toca. @param tarda en milésimas; @param clic si lo ha dado al pulsar */
	private static void dar(byte que, float fuerza, float tarda, boolean clic) {
		if (!pulsaba || tema != null && !anda) {
			return;
		}
		if (anda) {
			int cual = toca();
			if (cual >= 0) {
				acierta(cual, fuerza, tarda);
				return;
			}
			if (!clic) {
				return;
			}
		}
		if (ritmo != null && !completa) {
			long ahora = Solista.ahora();
			if (aTiempo(ahora)) {
				siguiente(ahora, fuerza, tarda);
				return;
			}
			if (!clic) {
				return;
			}
		}
		soltarRedoble();
		sonar(que, fuerza, tarda);
	}

	// ---- Con una canción ----

	/** Empieza en cuanto se pueda, sin esperar al clic. */
	static void pedir() {
		pedida = true;
	}

	/** La canción corre sola: no espera a nadie. @param clic si acaba de pulsar */
	private static void sigue(float dt, boolean clic) {
		if (!anda) {
			pedida |= clic;
			if (pedida && TemaAbierto.de(tema).audio() != null && !Banda.mejorJuntos(tema)) {
				empezar();
			}
			return;
		}
		pos = curso.avanza(dt);
		for (; van < dados.length && curso.oye() > tema.empieza(van) + PUEDE; van++) {
			if (!dados[van]) {
				juzgar(van, Puntuacion.Juicio.FALLADA);
			}
		}
		if (perdidos >= SE_DEJA) {
			dejar();
		} else if (pos >= tema.dura()) {
			calla();
			anda = false;
			acabada = true;
		}
	}

	private static void empezar() {
		dados = new boolean[tema.cuantas()];
		van = perdidos = 0;
		anda = true;
		acabada = pedida = false;
		curso = new Curso(timbre, tema, Solista.APUNTES);
		pos = curso.oye();
		// Si se une a otros, su parte empieza más adelante.
		while (van < dados.length && tema.empieza(van) < Banda.entra(tema) - BIEN) {
			van++;
		}
		Puntuacion.empezar();
		Vaiven.cambiar();
		Solista.presentar();
	}

	private static void juzgar(int i, Puntuacion.Juicio como) {
		boolean bien = como != Puntuacion.Juicio.FALLADA;
		dados[i] = bien;
		perdidos = bien ? 0 : perdidos + 1;
		Puntuacion.juzgar(como, 1);
		byte que = que(i);
		for (float lado : que == Percusion.AMBOS ? new float[]{-1, 1} : new float[]{Vaiven.lado(que)}) {
			Repaso.apunta(tema.empieza(i), dura(timbre, tema, i), .5F - .36F * lado, Vaiven.color(que), como);
		}
		Banda.suena(bien);
		if (bien) {
			Plano.golpe(como == Puntuacion.Juicio.CLAVADA ? .5F : .25F);
		}
	}

	/** Qué golpe es: uno de {@link Percusion}. */
	private static byte que(int i) {
		return (byte) (tema.nota(i) & Tema.FUERTE - 1);
	}

	/** Lo que se mantiene un golpe de una canción, en milésimas: un redoble o un pitido; los demás, nada. */
	static float dura(Timbre t, Tema cual, int i) {
		return (cual.nota(i) & Tema.FUERTE - 1) == Percusion.REDOBLE || t.clave().equals("silbato") ? cual.acaba(i) - cual.empieza(i) : 0;
	}

	/** La deja: la base se va apagando. */
	private static void dejar() {
		pedida = false;
		if (anda) {
			anda = false;
			pos = 0;
			curso.deja();
		}
	}

	/** Lo que se aparta de su hora, en milésimas. Hay quien da al ver llegar el golpe y hay quien da al oír la base, que va una pizca por detrás: las dos cosas están bien. */
	private static float aparta(int i) {
		return Math.max(0, Math.max(tema.empieza(i) - pos, curso.oye() - tema.empieza(i)));
	}

	/** El golpe que se puede dar ahora: el más cercano de los que no se han dado, o -1. */
	private static int toca() {
		int cual = -1;
		float menos = PUEDE;
		for (int i = van; i < dados.length && tema.empieza(i) - pos < PUEDE; i++) {
			float lejos = aparta(i);
			// Con dos muy seguidos, cada uno tiene su mitad del hueco.
			if (!dados[i] && lejos < menos && (i == 0 || pos > tema.empieza(i) - .6F * (tema.empieza(i) - tema.empieza(i - 1)))) {
				cual = i;
				menos = lejos;
			}
		}
		return cual;
	}

	/** El que se adelanta suena a su hora; el que se retrasa, en cuanto se da. */
	private static void acierta(int cual, float fuerza, float tarda) {
		byte que = que(cual);
		float falta = tema.empieza(cual) - pos, lejos = aparta(cual), f = Math.clamp(.42F * fuerza + (tema.nota(cual) >= Tema.FUERTE ? .56F : .37F), .1F, 1);
		juzgar(cual, lejos <= CLAVADO ? Puntuacion.Juicio.CLAVADA : lejos <= BIEN ? Puntuacion.Juicio.BIEN : Puntuacion.Juicio.JUSTA);
		soltarRedoble();
		if (que == Percusion.REDOBLE) {
			acaba = Solista.ahora() + (long) (tema.acaba(cual) - pos);
			redoble = f;
		} else {
			sonar(que, f, Math.max(0, falta) + tarda);
		}
	}

	static boolean anda() {
		return anda;
	}

	/** Si acaba de llegar al final de una. */
	static boolean acabada() {
		return acabada;
	}

	/** Si ya se puede dar el siguiente del ritmo: así no se lo come un rebote, ni la mano cuando vuelve. */
	private static boolean aTiempo(long ahora) {
		if (van == 0) {
			return true;
		}
		float dura = ritmo.golpes().get(van - 1).dura() * TIC * tempo;
		return ahora - empezo >= dura - Math.min(dura * (redoble > 0 ? .25F : 1 - PRONTO), ANTES);
	}

	/** El siguiente del ritmo, y lo que la guitarra toca hasta el que viene después. */
	private static void siguiente(long ahora, float fuerza, float tarda) {
		List<Compas.Golpe> l = ritmo.golpes();
		if (van > 0) {
			float va = (ahora - empezo) / (l.get(van - 1).dura() * TIC);
			if (va < 2.2F) {
				tempo = Math.clamp(tempo + (va - tempo) * .5F, .45F, 2);
			}
		}
		Compas.Golpe g = l.get(van);
		float f = Math.clamp(.42F * fuerza + (g.fuerte() ? .56F : .37F), .1F, 1);
		soltarRedoble();
		if (g.que() == Percusion.REDOBLE) {
			acaba = ahora + (long) (g.suena() * TIC * tempo);
			redoble = f;
		} else {
			sonar(g.que(), f, tarda);
		}
		// Lo que a la guitarra le faltaba por tocar no se pierde.
		GUITARRA.forEach(a -> rasguear(a.trastes));
		GUITARRA.clear();
		if (ritmo.guitarra() != null) {
			int desde = 0, t = 0;
			for (int i = 0; i < van; i++) {
				desde += l.get(i).dura();
			}
			for (Cuerdas.Paso p : ritmo.guitarra().pasos()) {
				if (t >= desde && t < desde + g.dura()) {
					GUITARRA.add(new Acorde(ahora + (long) ((t - desde) * TIC * tempo), p.trastes()));
				}
				t += p.dura();
			}
		}
		empezo = ahora;
		van++;
		completa = van == l.size();
	}

	private static void sonar(byte que, float fuerza, float tarda) {
		golpeo = latio = Solista.ahora();
		contar(Instrumento.NOTA, que, fuerza, tarda);
		Vaiven.golpe(que, fuerza);
	}

	private static void contar(byte que, int n, float fuerza, float tarda) {
		// Siempre se pregunta: al rato de no tocar, la orquesta lo olvida.
		Orquesta.yo(timbre).gesto(que, n, fuerza, 0, tarda);
		Solista.APUNTES.apuntar(que, n, fuerza, 0, tarda);
	}

	/** La mano quieta tiembla sobre el parche: despacio hacia arriba, más fuerte. En un ritmo, solo donde lo pide. */
	private static void redoblar(float grados, long ahora) {
		boolean quieta = ahora - movio > (ritmo == null || completa ? REDOBLA : REDOBLA / 4);
		if (anda) {
			int cual = redoble == 0 ? toca() : -1;
			if (cual >= 0 && que(cual) == Percusion.REDOBLE && pos >= tema.empieza(cual) - 20) {
				acierta(cual, .6F, 0);
			}
		} else if (redoble == 0 && quieta && ficha.redobla) {
			if (ritmo == null || completa) {
				if (ahora - golpeo > REDOBLA) {
					redoble = .45F;
				}
			} else if (ritmo.golpes().get(van).que() == Percusion.REDOBLE && (van == 0 || ahora - empezo >= ritmo.golpes().get(van - 1).dura() * TIC * tempo * .9F)) {
				siguiente(ahora, .6F, 0);
			}
		}
		if (redoble == 0) {
			return;
		}
		if (anda) {
			if (ahora > acaba) {
				soltarRedoble();
				return;
			}
		} else if (ritmo != null && !completa || acaba > 0) {
			// Dura lo que está escrito, o hasta que la mano quieta da el siguiente.
			if (ahora > acaba && !quieta) {
				soltarRedoble();
				return;
			}
		} else if (!quieta) {
			soltarRedoble();
			return;
		}
		redoble = Math.clamp(redoble - grados * .035F, .15F, 1);
		if (suRedoble == 0 || ahora - contoRedoble > LATIDO || ahora - contoRedoble > MINIMO && Math.abs(redoble - suRedoble) > .04F) {
			contoRedoble = golpeo = ahora;
			suRedoble = redoble;
			contar(Instrumento.NOTA, Percusion.REDOBLE, redoble, 0);
		}
	}

	private static void soltarRedoble() {
		acaba = 0;
		if (suRedoble > 0) {
			contar(Instrumento.SUELTA, Percusion.REDOBLE, 0, 0);
		}
		redoble = suRedoble = 0;
	}

	/** Al mover la mano despacio, las semillas se arrastran. */
	private static void rozar(float dt, long ahora) {
		if (!ficha.roza) {
			return;
		}
		roce += (Math.clamp((Math.abs(rapidez) - 8) / 70, 0, 1) * .55F - roce) * Math.min(1, dt / .05F);
		if (roce > .05F ? suRoce == 0 || ahora - contoRoce > LATIDO || ahora - contoRoce > MINIMO && Math.abs(roce - suRoce) > .07F : suRoce > 0) {
			contoRoce = ahora;
			suRoce = roce > .05F ? roce : 0;
			contar(suRoce > 0 ? Instrumento.NOTA : Instrumento.SUELTA, Percusion.ROCE, suRoce, 0);
		}
	}

	/** Lo que a la guitarra le toca ahora. */
	private static void acompanar(long ahora) {
		while (!GUITARRA.isEmpty() && GUITARRA.peek().cuando <= ahora) {
			rasguear(GUITARRA.poll().trastes);
			posa = posa > 0 ? ahora + ACABA : 0;
		}
		if (pulsaba) {
			posa = 0;
		} else if (posa > 0 && ahora > posa && GUITARRA.isEmpty()) {
			callar();
		}
	}

	private static void rasguear(int[] trastes) {
		int k = 0, alta = trastes.length - 1;
		while (alta > 0 && trastes[alta] == Cuerdas.MUDA) {
			alta--;
		}
		for (int c = 0; c <= alta; c++) {
			if (trastes[c] != Cuerdas.MUDA) {
				// La más aguda lleva la melodía.
				contar((byte) (Instrumento.CUERDA + c), Cuerdas.nota(c, trastes[c]), c == alta ? .64F : .44F, ENTRE * k++);
			}
		}
	}

	// ---- El silbato ----

	private static void silbar(float grados, float dt, long ahora) {
		mano = Math.clamp(mano + 2 * grados / ficha.ancho, -1, 1);
		if (!pulsaba || arranca) {
			Solista.ALIENTO.suelta(dt);
			return;
		}
		float f = Solista.ALIENTO.sopla(.55F - .4F * mano, dt);
		soplo = f;
		if (f <= 0) {
			if (sopla) {
				sopla = false;
				suRoce = 0;
				contar(Instrumento.CALLA, 0, 0, 0);
			}
			return;
		}
		if (!sopla) {
			sopla = true;
			golpeo = 0;
			int cual = anda ? toca() : -1;
			if (cual >= 0) {
				juzgar(cual, aparta(cual) <= CLAVADO ? Puntuacion.Juicio.CLAVADA : Puntuacion.Juicio.BIEN);
			}
			if (ritmo != null) {
				siguiente(ahora, f, 0);
			} else {
				Vaiven.golpe((byte) Percusion.ABAJO, f);
			}
		}
		if (sopla && (ahora - golpeo > LATIDO || ahora - golpeo > MINIMO && Math.abs(f - suRoce) > Math.min(.03F, .2F * f))) {
			golpeo = ahora;
			suRoce = f;
			contar(Instrumento.NOTA, Percusion.ABAJO, f, 0);
		}
	}

	// ---- Parar ----

	/** Al soltar, la mano lo para. La guitarra acaba lo que le tocaba hasta el golpe siguiente. */
	private static void soltar(long ahora) {
		if (ritmo == null || ritmo.guitarra() == null || golpeo == 0) {
			calla();
			return;
		}
		sopla = false;
		acaba = 0;
		redoble = roce = suRedoble = suRoce = 0;
		posa = ahora + ACABA;
		contar(Instrumento.SUELTA, Percusion.ABAJO, 0, 0);
	}

	/** Todo se para ya. */
	static void callar() {
		if (tema != null) {
			dejar();
		}
		calla();
	}

	private static void calla() {
		pulsaba = sopla = false;
		GUITARRA.clear();
		if (golpeo == 0 && suRoce == 0) {
			return;
		}
		golpeo = acaba = posa = 0;
		redoble = roce = suRedoble = suRoce = 0;
		contar(Instrumento.CALLA, 0, 0, 0);
	}

	// ---- Para dibujarlo ----

	/**
	 * @param tope si es la mano la que choca; @param dentro dónde está lo de dentro, de -1 a 1
	 * @param van cuántos golpes del ritmo se han dado, y lleva, qué parte del último ha pasado, de 0 a 1
	 * @param tema la canción que se sigue, o null; @param pos por dónde va, en milésimas
	 * @param redobla con cuánta fuerza, o 0; @param sopla con cuánta suena el silbato, o 0
	 */
	record Vista(String clave, boolean tope, Compas.Ritmo ritmo, Tema tema, float pos, int van, float lleva, boolean completa, float mano, float rapidez, float dentro, boolean pulsa, float redobla, float sopla) {
	}

	static Vista vista() {
		float lleva = ritmo == null || van == 0 ? 1 : Math.clamp((Solista.ahora() - empezo) / (ritmo.golpes().get(van - 1).dura() * TIC * tempo), 0, 1);
		return new Vista(timbre.clave(), ficha.hueco == 0, ritmo, tema, pos, van, lleva, completa, mano, rapidez, ficha.hueco == 0 ? 0 : bola / ficha.hueco, pulsaba, redoble, sopla ? soplo : 0);
	}

	/** Si ese golpe de la canción ya se ha dado. */
	static boolean dado(int i) {
		return i < dados.length && dados[i];
	}

	/** Dónde está la mano, para moverla en la pantalla: de -1, arriba, a 1, abajo. */
	static float mano() {
		return mano;
	}
}
