package gg.calvos.craft.cliente;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.cliente.Pildoras.Pildora;
import gg.calvos.craft.juego.Tema;
import gg.calvos.craft.juego.Timbre;
import gg.calvos.craft.musica.Mano;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;

/**
 * Lo que se ve al tocar con {@link Solista}, flotando sobre el juego y sin ventana: la voz del instrumento es una luz que sube y baja con el ratón y deja una estela;
 * las notas de la melodía, o de la canción, llegan por la derecha y se llenan de color mientras suenan ({@link Pildoras}). Mientras se toca no hay más texto que el nombre de la nota.
 * Cada nota tiene su línea, y todas están a la misma distancia. Las alturas van como en MIDI.
 */
final class Partitura {
	private static final float ANCHO = 660, NOTAS = 150, ORILLA = 110;
	/** Lo que hay debajo, en puntos de la interfaz: los objetos, la vida, la armadura y la línea de avisos. Y lo que se deja con la cámara de concierto, que los quita. */
	private static final int SUELO = 78;
	private static final float BORDE = 36;
	/** Lo que corre la estela, en unidades por segundo, lo que se recuerda y lo que tarda en irse, en milésimas. */
	private static final float CORRE = 84, CORRE_TEMA = 112;
	private static final int RECUERDA = 3600, SE_VE = 5000, SE_VA = 700, CALLADO = 800;
	private static final int PUNTOS = 480, TRAMOS = 24;

	private static final long[] CUANDO = new long[PUNTOS];
	private static final float[] DONDE = new float[PUNTOS], FUERZA = new float[PUNTOS], SACUDE = new float[PUNTOS];
	private static final int[] CUAL = new int[PUNTOS];
	/** Por dónde iba la melodía al avanzar tocando, en segundos, o NaN. */
	private static final float[] POR = new float[PUNTOS];
	/** Si en ese momento resbalaba de una nota a otra. */
	private static final boolean[] RESBALA = new boolean[PUNTOS];
	/** Cada nota de la estela acaba en redondo, y entre ella y la siguiente queda un hueco. La sacudida se ve como una onda: lo que sube y baja, en semitonos, y cuántas veces por segundo. */
	private static final float[] PUNTA = {0, .05F, .2F, .5F, 1};
	private static final float HUECO = 1.2F, ONDA = .42F, VECES = 5.2F, CADA = 2.5F;
	/** Lo que la estela acaba antes que su nota, si va con ella: así no asoma. */
	private static final float DENTRO = 5.5F;
	/** Donde se prepara la estela: {@link Pintor} se queda con una copia de lo que dibuja. */
	private static final int CABEN = 2 * PUNTOS;
	private static final float[] X = new float[CABEN], Y = new float[CABEN], HALO = new float[CABEN], CUERPO = new float[CABEN], ALMA = new float[CABEN];
	private static final int[] LUZ = new int[CABEN], COLOR = new int[CABEN], BLANCO = new int[CABEN];
	private static int ultimo = -1, cuantos;
	/** Los últimos golpes, al avanzar tocando: cuándo, a qué altura, con cuánta fuerza y por dónde iba la melodía. Lo que tarda en abrirse cada anillo, en milésimas, y hasta dónde; y el latido de la luz, que se va enseguida. */
	private static final int ANILLOS = 4, SE_ABRE = 260;
	private static final float ANCHO_ANILLO = 26;
	private static float latido;
	private static final long[] DADO = new long[ANILLOS];
	private static final float[] ALTURA = new float[ANILLOS], BRIO = new float[ANILLOS], IBA = new float[ANILLOS];
	private static int golpes;
	/** Lo que lleva tocado desde que abrió el juego, en segundos: las indicaciones se van quitando. Y, de ello, lo acompañado por la mano izquierda. */
	private static float tocado, acompanado;
	private static final Rotulo ROTULO = new Rotulo();
	private static float alfa, linea = -1, posicion, brilla, lluvia, corre = CORRE;
	private static final Luces LUCES = new Luces();
	private static long antes, terminada;
	private static int iba = -1;
	private static boolean salta;
	private static float salpicado;
	/** En una canción: cuánto se ha quitado lo que sobra de la pantalla; con la cámara de concierto, cuánto ha subido el título y ha bajado la partitura; y cuánto se ve ella, que al acabar se va. */
	private static float escena, arriba, puesto = 1;
	/** Las notas que tienen línea, de grave a aguda. */
	private static int[] filas = {60, 62};
	/** Lo que se ve de ellas, contando por líneas: la que queda en medio y entre cuáles se reparten los colores. Y lo que sube cada una. */
	private static float centro = -1, grave, aguda = 1, sube = 15;

	private Partitura() {
	}

	/** Si está a la vista: mientras tanto, el punto de mira estorba. */
	static boolean seVe() {
		return alfa > .3F;
	}

	/** Si sobran los objetos, la vida y el chat: con la cámara de concierto y al enseñar cómo ha ido. Si se toca desde los ojos, se sigue viendo todo. */
	static boolean enEscena() {
		return escena > .5F;
	}

	static void registrar() {
		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "partitura"), Partitura::dibujar);
	}

	/** Un golpe de los que avanzan la melodía: la luz da un latido y se abre un anillo, como en {@link Vaiven}. Si repite la nota, la estela se parte. */
	static void golpe(int nota, float fuerza) {
		if (cuantos > 0 && CUAL[ultimo] == nota) {
			FUERZA[ultimo] = 0;
		}
		golpes++;
		DADO[golpes % ANILLOS] = Solista.ahora();
		ALTURA[golpes % ANILLOS] = nota;
		BRIO[golpes % ANILLOS] = fuerza;
		IBA[golpes % ANILLOS] = posicion;
		latido = fuerza;
	}

	/** Otra escala u otra melodía: lo dibujado ya no vale. */
	static void cambiar() {
		cuantos = 0;
		Arrays.fill(DADO, 0);
		posicion = 0;
		terminada = 0;
		iba = -1;
		centro = -1;
	}

	/** Lo que suena ahora. @param dobla lo que se aparta de la nota, en semitonos; @param resbala si va de una a otra sin escalones; @param sacude cuánto la sacude la mano, de 0 a 1; @param fuerza 0 si no suena */
	static void anotar(long ahora, int nota, float dobla, boolean resbala, float sacude, float fuerza) {
		anotar(ahora, nota, dobla, resbala, sacude, fuerza, Float.NaN);
	}

	/** @param por al avanzar tocando, a qué altura de la melodía suena, en segundos: la estela va entonces con sus notas, a la velocidad de quien toca */
	static void anotar(long ahora, int nota, float dobla, boolean resbala, float sacude, float fuerza, float por) {
		if (cuantos > 0 && ahora - CUANDO[ultimo] < 8) {
			return;
		}
		if (cuantos > 0 && por < POR[ultimo] - .5F) {
			// Empieza otra vez.
			cuantos = 0;
		} else if (cuantos > 0 && CUAL[ultimo] == nota && por - POR[ultimo] < .004F && FUERZA[ultimo] > 0 == fuerza > 0) {
			// Mientras espera no hay nada nuevo que dibujar.
			return;
		}
		ultimo = (ultimo + 1) % PUNTOS;
		cuantos = Math.min(cuantos + 1, PUNTOS);
		CUANDO[ultimo] = ahora;
		CUAL[ultimo] = nota;
		DONDE[ultimo] = nota + dobla;
		RESBALA[ultimo] = resbala;
		SACUDE[ultimo] = sacude;
		POR[ultimo] = por;
		FUERZA[ultimo] = fuerza;
	}

	static String sinAire(String clave) {
		return clave.equals("bocina") ? "La pera se ha vaciado. Suelta el clic para que se llene." : "Te has quedado sin aire. Suelta el clic para respirar.";
	}

	/** En qué línea cae una altura: entre dos notas, a la parte del camino que lleva recorrida. */
	private static float fila(float altura) {
		return Mano.lugar(filas, altura);
	}

	private static int color(float altura) {
		return Luces.color((fila(altura) - grave) / Math.max(1, aguda - grave));
	}

	/** Lo que no está en su ficha: al principio, qué más se puede hacer; después, solo en silencio, cómo se cambia. */
	private static String indicacion(Solista.Vista v, boolean callado) {
		if (Solista.ALIENTO.cortado()) {
			return sinAire(v.timbre().clave());
		}
		if (v.completa()) {
			return callado ? "Haz clic derecho para repetirla." : "";
		}
		if (Solista.avanzando()) {
			// Mientras suena, solo la música.
			return callado && !v.empezada() && !Solista.dejado() ? "Mantén el clic derecho y mueve el ratón arriba y abajo: cada golpe es la nota siguiente." : "";
		}
		if (tocado < 4 || Solista.dejado()) {
			return "";
		}
		if (Solista.acompanado() && acompanado < 7) {
			return "La mano izquierda toca sola el acompañamiento.";
		}
		if (tocado < 11 && !v.timbre().fuelle()) {
			return "Gira la rueda del ratón para tocar más fuerte o más suave.";
		}
		boolean vara = v.timbre().vara();
		if (tocado < 20 && v.melodia() == null && v.timbre().desliza()) {
			return vara ? "Mantén el clic para deslizarte entre las notas o vuelve a pulsarlo para separarlas." : "Mantén también el clic izquierdo para deslizar la nota con el ratón.";
		}
		if (v.melodia() != null && tocado < 40) {
			return vara ? "Toca a tu ritmo. Mantén el clic para unir las notas o vuelve a pulsarlo para separarlas." : "Sigue las notas a tu ritmo: te esperan.";
		}
		return "";
	}

	private static void dibujar(GuiGraphicsExtractor g, DeltaTracker reloj) {
		long ahora = Solista.ahora();
		float dt = Math.clamp((ahora - antes) / 1000F, 0, .1F);
		antes = ahora;
		Solista.Vista v = Solista.vista();
		boolean cancion = v != null && v.tema() != null, anda = cancion && Actuacion.anda(), acaba = cancion && terminada > 0 && ahora - terminada < Repaso.SE_VE;
		escena = cancion ? acerca(escena, acaba || anda && Plano.deConcierto() ? 1 : 0, dt, 6) : 0;
		if (v == null || Minecraft.getInstance().gui.screen() != null) {
			alfa = 0;
			return;
		}
		if (v.suena()) {
			tocado += dt;
			acompanado += Solista.acompanado() ? dt : 0;
		}
		alfa = acerca(alfa, Cancionero.abierto() ? 0 : anda || acaba || v.quieta() < SE_VE ? 1 : 1 - Math.clamp((v.quieta() - SE_VE) / (float) SE_VA, 0, 1), dt, 9);
		if (alfa < .02F) {
			return;
		}
		Pintor p = new Pintor(g);
		// Al acabar una canción, la partitura se va y quedan quien toca y cómo le ha ido.
		puesto = acerca(puesto, acaba ? 0 : 1, dt, 5);
		p.alfa = alfa * puesto;
		// Con la cámara de concierto, el título va arriba y la partitura baja: en medio está quien toca.
		arriba = cancion ? acerca(arriba, Plano.deConcierto() ? 1 : 0, dt, 7) : 0;
		float w = Math.min(ANCHO, p.ancho - 16), izq = (p.ancho - w) / 2, der = izq + w, cima = p.alto - SUELO / p.unidad() * (1 - arriba) - BORDE * arriba - NOTAS;
		encuadrar(v, dt);
		boolean fuera = !Minecraft.getInstance().options.getCameraType().isFirstPerson();
		p.velo(izq - 40, cima - 40, w + 80, NOTAS + 80, ARGB.color(fuera ? 90 : 120, Luces.VELO));

		boolean llegan = v.melodia() != null || cancion;
		corre = cancion ? CORRE_TEMA : CORRE;
		float donde = izq + w * (llegan ? .3F : .62F);
		linea = linea < 0 || alfa < .1F ? donde : acerca(linea, donde, dt, 6);
		brilla = acerca(brilla, v.suena() ? .55F + .45F * v.fuerza() : 0, dt, v.suena() ? 22 : 9);
		latido = acerca(latido, 0, dt, 9);
		float cy = alto(v.altura(), cima);
		int suyo = color(v.altura());
		lineas(p, v, izq, der, cima);
		if (v.melodia() != null) {
			melodia(p, v, cima, izq, der, cy, dt, ahora);
		} else if (cancion) {
			tema(p, v, cima, izq, der, cy, ahora);
		}
		estela(p, ahora, cima, izq);
		anillos(p, ahora, cima);
		chispas(p, v, cy, suyo, dt);

		Luces.aliento(p, linea, cy, Solista.ALIENTO, suyo, ahora);

		// La voz: una luz, no un botón.
		float r = 4.2F + 2.6F * brilla + 2 * latido, late = 1 + .06F * (float) Math.sin(ahora / 90.0) * brilla;
		int halo = Math.round((26 + 62 * brilla + 34 * latido) * late), cerca = Math.round((15 + 19 * brilla + 12 * latido) * late);
		p.imagenDe("escena/brillo", linea - halo / 2F, cy - halo / 2F, halo, Luces.opaco(suyo, .3F + .5F * brilla));
		p.imagenDe("escena/brillo", linea - cerca / 2F, cy - cerca / 2F, cerca, Luces.opaco(Luces.claro(suyo, .5F), .5F + .5F * brilla));
		p.caja(linea - r, cy - r, 2 * r, 2 * r, r, Luces.opaco(Luces.claro(suyo, .35F + .6F * brilla), .85F + .15F * brilla));
		nombres(p, v, cima, cy - r - 8);
		p.alfa = alfa;
		rotulos(p, v, cancion, anda, cima, ahora, dt);
		p.fin();
	}

	/** El título, las indicaciones y cómo ha ido. */
	private static void rotulos(Pintor p, Solista.Vista v, boolean cancion, boolean anda, float cima, long ahora, float dt) {
		long hace = ahora - terminada;
		boolean callado = cancion ? !anda : !v.suena() && v.quieta() > CALLADO, fiesta = v.completa() && hace < Luces.FIESTA * 1000;
		String dice = !cancion || Solista.ALIENTO.cortado() ? indicacion(v, callado) : v.completa() && hace < Repaso.TERMINA ? "" : Actuacion.indicacion();
		float medio = p.ancho / 2F, base = (cima - 9) * (1 - arriba) + Repaso.CIELO * p.alto * arriba;
		boolean repasa = cancion && v.completa();
		if (repasa) {
			Repaso.dibuja(p, hace / 1000F);
		}
		ROTULO.dibuja(p, dice, Solista.ALIENTO.cortado(), fiesta && !cancion, medio, repasa ? Repaso.indicacion(p) : base, dt);
		if (v.completa() && !cancion) {
			LUCES.fiesta(p, medio, cima + NOTAS / 2, hace / 1000F, dt, "Has tocado la melodía completa");
		}
	}

	private static float acerca(float a, float b, float dt, float prisa) {
		return a + (b - a) * Math.min(1, dt * prisa);
	}

	private static float alto(float altura, float arriba) {
		return arriba + NOTAS / 2 - (fila(altura) - centro) * sube;
	}

	/** Enseña la parte que hace falta: en una melodía, sus notas; al tocar libre, las que quedan cerca, y sigue a la luz si se aleja. */
	private static void encuadrar(Solista.Vista v, float dt) {
		filas = v.escala();
		float lugar = fila(v.altura()), cada = 15, medio = centro < 0 ? lugar : centro;
		grave = 0;
		aguda = filas.length - 1;
		if (v.melodia() != null) {
			float baja = aguda, alta = 0;
			int[] pasos = v.melodia().pasos();
			for (int i = 0; i < pasos.length; i += 2) {
				if (pasos[i] != Timbre.SILENCIO) {
					float suya = fila(v.timbre().desde() + pasos[i]);
					baja = Math.min(baja, suya);
					alta = Math.max(alta, suya);
				}
			}
			grave = baja;
			aguda = alta;
			medio = (baja + alta) / 2;
			cada = Math.clamp(NOTAS / (alta - baja + 2.4F), 9, 18);
		} else if (v.tema() != null) {
			medio = aguda / 2;
			cada = Math.clamp(NOTAS / (aguda + 2), 9, 24);
		}
		float cabe = NOTAS / 2 / cada - 1.2F;
		medio = Math.clamp(medio, lugar - cabe, lugar + cabe);
		centro = centro < 0 ? medio : centro + (medio - centro) * Math.min(1, dt * 6);
		sube = alfa < .1F ? cada : sube + (cada - sube) * Math.min(1, dt * 6);
	}

	/** En una melodía, el de la nota que suena. Al tocar libre, también los de sus vecinas, que pasan junto a la luz. */
	private static void nombres(Pintor p, Solista.Vista v, float arriba, float encima) {
		boolean llegan = v.melodia() != null || v.tema() != null;
		float lugar = fila(v.altura());
		int esta = Math.clamp(Math.round(lugar), 0, filas.length - 1);
		for (int i = 0; i < filas.length; i++) {
			float cerca = Luces.suave(1 - Math.abs(i - lugar) / 2.7F), y = alto(filas[i], arriba);
			if (llegan ? i != esta : cerca < .05F) {
				continue;
			}
			String t = Timbre.nombre(filas[i]);
			int c = Luces.claro(color(filas[i]), .6F);
			if (llegan) {
				Luces.flota(p, "gruesa_13", t, linea - p.mide("gruesa_13", t) / 2F, encima, c, .6F + .4F * brilla);
			} else {
				Luces.flota(p, i == esta ? "gruesa_15" : "gruesa_10", t, linea + 22, y + (i == esta ? 5 : 3.5F), c, (i == esta ? .75F + .25F * brilla : .75F * cerca) * dentro(y, arriba));
			}
		}
	}

	/** Lo que se ve de algo que está a esa altura: por arriba y por abajo, la partitura también se deshace. */
	private static float dentro(float y, float arriba) {
		return Luces.suave((Math.min(y - arriba, arriba + NOTAS - y) + 12) / 26);
	}

	/** Lo que se ve de algo que está ahí: por los lados, la partitura se deshace. */
	static float orilla(float x, float izq, float der) {
		return Luces.suave(Math.min(x - izq, der - x) / ORILLA);
	}

	/** Una línea por nota, casi invisible, que se enciende cerca de la luz. */
	private static void lineas(Pintor p, Solista.Vista v, float izq, float der, float arriba) {
		float[] x = new float[TRAMOS + 1], y = new float[TRAMOS + 1], grosor = new float[TRAMOS + 1];
		int[] color = new int[TRAMOS + 1];
		float lugar = fila(v.altura());
		for (int i = 0; i < filas.length; i++) {
			int n = filas[i];
			float cerca = Luces.suave(1 - Math.abs(i - lugar) / 1.5F) * (.45F + .55F * brilla), tenue = Math.floorMod(n, 12) == 0 ? .2F : .085F, cy = p.encajar(alto(n, arriba)) + .5F, ve = dentro(cy, arriba);
			if (ve < .02F) {
				continue;
			}
			for (int k = 0; k <= TRAMOS; k++) {
				x[k] = izq + (der - izq) * k / TRAMOS;
				y[k] = cy;
				grosor[k] = 1;
				float d = (x[k] - linea) / 120, luz = cerca * (float) Math.exp(-d * d);
				color[k] = Luces.opaco(ARGB.srgbLerp(luz, Luces.CLARO, color(n)), ve * orilla(x[k], izq, der) * (tenue + .7F * luz));
			}
			p.cinta(x, y, grosor, color, TRAMOS + 1);
		}
	}

	/** Lo que ha sonado, de ahora hacia la izquierda, como la cola de un cometa: cada nota, un trozo, y solo si se resbala de una a otra van unidas. */
	private static void estela(Pintor p, long ahora, float arriba, float izq) {
		for (int k = 0; k < cuantos && donde(k, ahora) > izq; k++) {
			int i = Math.floorMod(ultimo - k, PUNTOS), z = k;
			if (FUERZA[i] <= 0) {
				continue;
			}
			while (z + 1 < cuantos && donde(z + 1, ahora) > izq && FUERZA[Math.floorMod(ultimo - z - 1, PUNTOS)] > 0 && unidas(Math.floorMod(ultimo - z, PUNTOS), Math.floorMod(ultimo - z - 1, PUNTOS))) {
				z++;
			}
			trozo(p, k, z, ahora, arriba, izq);
			k = z;
		}
	}

	/** Si entre esos dos puntos de la estela no hay hueco: son de la misma nota, o resbala de una a otra. */
	private static boolean unidas(int i, int j) {
		return CUAL[i] == CUAL[j] || RESBALA[i] || RESBALA[j];
	}

	/** Por dónde va ya lo que se apuntó hace k veces. */
	private static float donde(int k, long ahora) {
		int i = Math.floorMod(ultimo - k, PUNTOS);
		if (!Float.isNaN(POR[i])) {
			return Math.min(linea, linea + (POR[i] - posicion) * corre);
		}
		long hace = ahora - CUANDO[i];
		return hace > RECUERDA ? -Float.MAX_VALUE : linea - hace / 1000F * corre;
	}

	/** Una nota de la estela, de lo más nuevo a lo más viejo: como ha sonado, y con las puntas redondas. La que suena ahora llega hasta la luz. */
	private static void trozo(Pintor p, int nuevo, int viejo, long ahora, float arriba, float izq) {
		float fin = nuevo == 0 ? linea : donde(nuevo, ahora) - (Float.isNaN(POR[Math.floorMod(ultimo - nuevo, PUNTOS)]) ? HUECO : DENTRO), empieza = Math.min(fin - 2, donde(viejo, ahora) + HUECO), r = Math.min(4, (fin - empieza) / 2);
		int van = 0, i = Math.floorMod(ultimo - nuevo, PUNTOS), j = Math.floorMod(ultimo - viejo, PUNTOS);
		for (int c = 0; nuevo > 0 && c < PUNTA.length; c++) {
			van = punto(van, fin - PUNTA[c] * r, alto(DONDE[i], arriba), FUERZA[i], PUNTA[c], izq, color(DONDE[i]));
		}
		for (int k = nuevo; k <= viejo; k++) {
			float x = k == 0 ? linea : donde(k, ahora);
			int m = Math.floorMod(ultimo - k, PUNTOS), m2 = Math.floorMod(m - 1, PUNTOS);
			// Si va a pocas imágenes por segundo, la onda necesita puntos en medio.
			float sigue = k < viejo ? donde(k + 1, ahora) : x;
			int trozos = SACUDE[m] + (k < viejo ? SACUDE[m2] : 0) > 0 ? Math.clamp((int) Math.ceil((x - sigue) / CADA), 1, 12) : 1;
			for (int q = 0; q < trozos && van < CABEN - PUNTA.length; q++) {
				float va = (float) q / trozos, xx = x + (sigue - x) * va, s = SACUDE[m] + (SACUDE[m2] - SACUDE[m]) * va;
				if (xx > empieza + r && (nuevo == 0 || xx < fin - r)) {
					float onda = ONDA * s * (float) Math.sin(2 * Math.PI * VECES * (ahora / 1000.0 - (linea - xx) / corre));
					van = punto(van, xx, alto(DONDE[m] + onda, arriba), FUERZA[m], 1, izq, color(DONDE[m]));
				}
			}
		}
		for (int c = PUNTA.length - 1; c >= 0; c--) {
			van = punto(van, empieza + PUNTA[c] * r, alto(DONDE[j], arriba), FUERZA[j], PUNTA[c], izq, color(DONDE[j]));
		}
		p.luz(X, Y, HALO, LUZ, van);
		p.cinta(X, Y, CUERPO, COLOR, van);
		p.cinta(X, Y, ALMA, BLANCO, van);
	}

	/** Un punto de la estela. @param punta a qué parte del radio está del final: 0, en la misma punta; 1, ya en lo recto @return cuántos van */
	private static int punto(int van, float x, float y, float fuerza, float punta, float izq, int color) {
		float queda = Math.clamp(1 - (linea - x) / Math.max(1, linea - izq), 0, 1), fresca = queda * queda, redondo = (float) Math.sqrt(Math.max(.02F, 1 - (1 - punta) * (1 - punta)));
		X[van] = x;
		Y[van] = y;
		CUERPO[van] = (2.2F + 6.5F * fuerza) * (.45F + .55F * queda) * redondo;
		HALO[van] = CUERPO[van] * 2 + 16 * fresca + 5;
		ALMA[van] = CUERPO[van] * .42F * queda;
		LUZ[van] = Luces.opaco(color, .42F * queda * redondo);
		COLOR[van] = Luces.opaco(color, .15F * Luces.suave(queda * 5) + .8F * queda);
		BLANCO[van] = Luces.opaco(Luces.BLANCO, .85F * fresca);
		return van + 1;
	}

	private static void anillos(Pintor p, long ahora, float arriba) {
		for (int i = 0; i < ANILLOS; i++) {
			float hace = ahora - DADO[i], abre = hace / SE_ABRE;
			if (abre < 1) {
				float r = 2.4F + 4.8F * BRIO[i] + ANCHO_ANILLO * BRIO[i] * Luces.suave(abre), x = linea + Math.min(0, IBA[i] - posicion) * corre, y = alto(ALTURA[i], arriba);
				p.borde(x - r, y - r, 2 * r, 2 * r, r, 1.6F, Luces.opaco(Luces.claro(color(ALTURA[i]), .4F), (1 - abre) * .8F));
			}
		}
	}

	/** Las notas de la melodía, que llegan por la derecha y esperan junto a la luz. */
	private static void melodia(Pintor p, Solista.Vista v, float arriba, float izq, float der, float cy, float dt, long ahora) {
		int[] pasos = v.melodia().pasos();
		float inicio = 0;
		for (int i = 0; i < v.van(); i++) {
			inicio += pasos[2 * i + 1] * .05F;
		}
		float esta = pasos[2 * v.van() + 1] * .05F, meta = inicio + (v.completa() ? esta : v.empezada() ? Math.min(v.lleva(), esta) : 0);
		boolean avanza = Solista.avanzando();
		posicion = avanza ? Solista.marcha() : Math.abs(meta - posicion) > 6 ? meta : posicion + (meta - posicion) * Math.min(1, dt * 16);
		float t = 0;
		int sigue = avanza ? Solista.espera() : v.empezada() ? v.van() + 1 : v.van(), toca = -1;
		while (2 * sigue < pasos.length && pasos[2 * sigue] == Timbre.SILENCIO) {
			sigue++;
		}
		List<Pildora> l = new ArrayList<>();
		for (int i = 0; 2 * i < pasos.length; i++) {
			float dura = pasos[2 * i + 1] * .05F, x = linea + (t - posicion) * CORRE, w = dura * CORRE - 3;
			t += dura;
			if (x > der) {
				break;
			}
			if (pasos[2 * i] == Timbre.SILENCIO || x + w < izq) {
				continue;
			}
			int n = v.timbre().desde() + pasos[2 * i];
			toca = i == sigue && !v.completa() ? l.size() : toca;
			l.add(new Pildora(x, w, alto(n, arriba), color(n)));
		}
		float h = grosor(false);
		notas(p, l, toca, 60, h, izq, der, cy, ahora);
		if (v.empezada() || v.completa()) {
			// La que espera aún no se llena, aunque asome por detrás de la luz.
			Pildoras.tocado(p, l, h, izq - 20, avanza && toca >= 0 ? Math.min(linea, l.get(toca).x()) : linea, izq, der);
		}
	}

	/** Una nota que se desliza de una altura a otra. */
	private record Cinta(Tema tema, int i, float pos, float arriba) implements Pildoras.Curva {
		private float ms(float x) {
			return this.pos + (x - linea) / corre * 1000;
		}

		private float x(int ms) {
			return linea + (ms - this.pos) / 1000 * corre;
		}

		@Override
		public float alto(float x) {
			return Partitura.alto(Actuacion.cinta(this.i, this.ms(x)), this.arriba);
		}

		@Override
		public int color(float x) {
			return Partitura.color(Actuacion.cinta(this.i, this.ms(x)));
		}

		@Override
		public float sale() {
			return this.x(this.tema.sale(this.tema.curva(this.i, 0, this.tema.dura())));
		}

		@Override
		public float llega() {
			return this.x(this.tema.llega(this.tema.curva(this.i, 0, this.tema.dura())));
		}
	}

	/** Las notas de la canción, que no esperan: se llena lo que se ha tocado de cada una. */
	private static void tema(Pintor p, Solista.Vista v, float arriba, float izq, float der, float cy, long ahora) {
		Tema t = v.tema();
		float pos = Actuacion.pos();
		List<Pildora> l = new ArrayList<>();
		int toca = -1, desde = -1, fin = Math.round((pos + 200) / Actuacion.MARCA);
		for (int i = 0; i < t.cuantas(); i++) {
			float x = linea + (t.empieza(i) - pos) / 1000 * corre, w = Math.max(grosor(true), (t.acaba(i) - t.empieza(i)) / 1000F * corre - 2);
			if (x > der) {
				break;
			}
			if (x + w < izq || t.empieza(i) < Banda.pide(t)) {
				continue;
			}
			toca = i == Actuacion.van() && Actuacion.anda() ? l.size() : toca;
			l.add(new Pildora(x, w, alto(Actuacion.nota(i), arriba), color(Actuacion.nota(i)), t.curva(i, 0, t.dura()) < 0 ? null : new Cinta(t, i, pos, arriba)));
		}
		float h = grosor(true);
		notas(p, l, toca, 90, h, izq, der, cy, ahora);
		// Lo que ha sonado bien, a trozos.
		for (int k = Math.round((pos + (izq - linea) * 1000 / corre) / Actuacion.MARCA); k <= fin; k++) {
			boolean bien = k < fin && Actuacion.bien(k);
			if (bien && desde < 0) {
				desde = k;
			} else if (!bien && desde >= 0) {
				// Lo que suena ahora llega justo hasta la luz.
				float hasta = (k * Actuacion.MARCA - pos) / 1000 * corre;
				Pildoras.tocado(p, l, h, linea + (desde * Actuacion.MARCA - pos) / 1000 * corre, v.suena() && Math.abs(hasta) < 2 * Actuacion.MARCA * corre / 1000 ? linea : linea + hasta, izq, der);
				desde = -1;
			}
		}
	}

	/** Lo que tiene de alto una nota. */
	private static float grosor(boolean cancion) {
		return cancion ? Math.clamp(sube * .72F, 9, 15) : Math.clamp(sube, 8, 14);
	}

	/** Las que llegan. @param toca el lugar de la que toca ahora, o -1; @param lejos a qué distancia de la luz empieza a encenderse */
	private static void notas(Pintor p, List<Pildora> l, int toca, float lejos, float h, float izq, float der, float cy, long ahora) {
		float junto = toca < 0 ? 0 : Luces.suave(1 - (l.get(toca).x() - linea) / lejos);
		if (junto > 0) {
			// La que toca ahora respira, y unas motas de luz van hacia ella.
			Pildora b = l.get(toca);
			float late = junto * (.35F + .35F * (.5F + .5F * (float) Math.sin(ahora / 210.0))), x = Math.clamp(linea, b.x(), b.fin());
			Pildoras.respira(p, b, h, late, izq, der);
			guia(p, cy, b.alto(x), junto, b.color(x), ahora);
		}
		Pildoras.dibuja(p, l, toca, junto, linea, h, izq, der);
		Pildoras.hilos(p, l, h, linea, izq, der, ahora);
	}

	/** Las chispas de empezar bien una nota, a esa altura. */
	static void salpica(float altura) {
		salta = true;
		salpicado = altura;
	}

	/** De la luz a la nota que toca, si está lejos. */
	private static void guia(Pintor p, float desde, float hasta, float cuanto, int color, long ahora) {
		float lejos = Luces.suave((Math.abs(hasta - desde) / sube - .8F) / 1.2F) * cuanto;
		if (lejos < .05F) {
			return;
		}
		for (int k = 0; k < 4; k++) {
			float va = (ahora / 900F + k / 4F) % 1, ve = (float) Math.sin(Math.PI * va) * lejos, r = 1 + 1.4F * ve, y = desde + (hasta - desde) * Luces.suave(va);
			p.caja(linea - r, y - r, 2 * r, 2 * r, r, Luces.opaco(Luces.claro(color, .6F), ve));
		}
	}

	/** Al empezar una nota de la melodía saltan unas cuantas; mientras suena bien, alguna suelta. */
	private static void chispas(Pintor p, Solista.Vista v, float cy, int color, float dt) {
		if (v.melodia() != null && v.suena()) {
			int va = v.empezada() ? v.van() : iba;
			if (va != iba) {
				for (int k = 0; k < 14; k++) {
					LUCES.salta(linea, cy, 100, -CORRE * .35F, color);
				}
				iba = va;
			}
			lluvia += dt * (v.empezada() ? 18 : 0);
			for (; lluvia > 1; lluvia--) {
				LUCES.salta(linea, cy, 42, -CORRE * .35F, color);
			}
		}
		if (v.tema() != null) {
			for (int k = 0; salta && k < 14; k++) {
				LUCES.salta(linea, cy, 100, -corre * .35F, color(salpicado));
			}
			salta = false;
			lluvia += v.suena() && Actuacion.bien(Math.round(Actuacion.pos()) / Actuacion.MARCA) ? dt * 18 : 0;
			for (; lluvia > 1; lluvia--) {
				LUCES.salta(linea, cy, 42, -corre * .35F, color);
			}
		}
		if (!v.completa()) {
			terminada = 0;
		} else if (terminada == 0) {
			terminada = antes;
			iba = -1;
		}
		LUCES.dibuja(p, dt);
	}
}
