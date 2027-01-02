package gg.calvos.craft.cliente;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.cliente.Pildoras.Pildora;
import gg.calvos.craft.cliente.Puntuacion.Cuenta;
import gg.calvos.craft.cliente.Puntuacion.Juicio;
import gg.calvos.craft.juego.Elogio;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;

/**
 * Cómo ha ido una canción, al acabarla: entera, en pequeño, con las mismas notas de cristal con las que se ha tocado. Una luz la recorre, enciende las acertadas y deja apagadas las falladas,
 * y los puntos suben con ella. Es igual para todos los instrumentos: cada uno apunta aquí sus notas según pasan.
 */
final class Repaso {
	/**
	 * @param cuando y hasta, en milésimas de la canción; @param alto de 0, abajo, a 1, arriba, donde empieza, y acaba, donde termina; @param sale y llega, entre cuándo y cuándo se desliza
	 * @param cuenta cómo iba todo con ella
	 */
	private record Nota(float cuando, float hasta, float alto, float acaba, float sale, float llega, int color, int fin, Juicio como, Cuenta cuenta) {
		private float dura() {
			return this.hasta - this.cuando;
		}
	}

	/** Lo que se dibuja: una nota o, en una canción larga, varias seguidas, que se ven como la más larga de ellas. @param bien cuánto se ha acertado, de 0 a 1 */
	private record Perla(float cuando, float hasta, float alto, float acaba, float sale, float llega, int color, int fin, float bien, Cuenta cuenta) {
	}

	/** Por dónde va, en pequeño, una que se desliza. */
	record Cuesta(float x, float fin, float y, float otra, int color, int suyo) implements Pildoras.Curva {
		private float va(float donde) {
			return Luces.suave((donde - this.x) / Math.max(1, this.fin - this.x));
		}

		@Override
		public float alto(float donde) {
			return this.y + (this.otra - this.y) * this.va(donde);
		}

		@Override
		public int color(float donde) {
			return ARGB.srgbLerp(this.va(donde), this.color, this.suyo);
		}

		@Override
		public float sale() {
			return this.x;
		}

		@Override
		public float llega() {
			return this.fin;
		}
	}

	/** Lo que mide la canción en la pantalla y cada cuánto va una de las cinco líneas. */
	private static final int ANCHO = 560, ENTRE = 14, ENTRE_DATOS = 132, TRAMOS = 30;
	/** El grosor de las notas, según las que haya, y el largo de la más corta. Desde qué parte de lo que vale una clavada se enciende, y desde cuál brilla del todo. */
	private static final float FINA = 5, GORDA = 8.6F, CORTA = 2, ENCIENDE = .3F, BRILLA = .7F;
	/** Cuántas caben sin amontonarse, y el silencio que separa dos, en milésimas. */
	private static final int CABEN = 66, SILENCIO = 600;
	/** En segundos: lo que espera la luz, lo que tarda en llegar al final, lo que dura el destello de una nota y lo que tarda en salir el elogio. */
	private static final float ESPERA = .45F, RECORRE = 2.3F, DESTELLO = .17F, SALE = .28F;
	/** Lo que ocupa por encima y por debajo de su centro. */
	static final int ARRIBA = 112, ABAJO = 92;
	/** Lo que queda debajo de su centro, según dónde vaya, y de la indicación de cómo repetirla. Con la cámara de concierto, las indicaciones van arriba: a qué parte de la pantalla. */
	private static final int SUELO = 216, A_SUS_PIES = 106, INDICA = 104;
	static final float CIELO = .115F;
	/** Lo que se queda, y desde cuándo se puede leer otra cosa debajo, en milésimas. */
	static final int SE_VE = 9000, TERMINA = 3300;
	/** Lo que tarda en apagarse si se deja de tocar o se repite la canción con ella delante, en milésimas. */
	private static final int SE_VA = 160;
	private static final int COLA = 26;

	private static final List<Nota> NOTAS = new ArrayList<>();
	private static final List<Perla> PERLAS = new ArrayList<>();
	private static final Luces MOTAS = new Luces();
	/** Cuándo se ha encendido cada una, o menos de cero. */
	private static float[] encendida = {};
	/** Lo que hay desde que empieza cada una hasta la siguiente, en milésimas. */
	private static float[] hueco = {};
	/** La altura de la más grave y lo que va de ella a la más aguda: la canción ocupa las cinco líneas. */
	private static float grave, recorrido = 1, grosor = GORDA;
	private static float llevaba = Float.MAX_VALUE, luz, vistos;
	/** Cómo ha ido la canción entera. */
	private static Cuenta total = Cuenta.NADA;
	/** Lo último que se ha visto de ella: hasta cuándo, dónde, por dónde iba y cuánto se veía. */
	private static long visto;
	private static float centro, iba, seVeia;
	/** Si se ha dibujado en este fotograma y si la lleva una ventana, la del piano. */
	private static boolean delante, enVentana;
	/** De 0, encima de la barra de objetos, a 1, a los pies de quien toca. */
	private static float pies;
	private static final float[] COLA_X = new float[COLA], COLA_Y = new float[COLA];
	private static int cola;
	private static boolean fiesta;
	/** Lo que han acertado entre todos, o -1 si no tocaba con nadie. */
	private static int juntos;

	private Repaso() {
	}

	static void registrar() {
		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "repaso"), Repaso::alFinal);
	}

	static void empezar() {
		NOTAS.clear();
		llevaba = Float.MAX_VALUE;
	}

	/** Una nota que acaba de pasar, después de contarla en {@link Puntuacion}. @param alto de 0, abajo, a 1, arriba */
	static void apunta(float cuando, float dura, float alto, int color, Juicio como) {
		apunta(cuando, dura, alto, alto, cuando, cuando + dura, color, color, como);
	}

	/** Una que se desliza de una altura a otra entre esos dos momentos. */
	static void apunta(float cuando, float dura, float alto, float acaba, float sale, float llega, int color, int fin, Juicio como) {
		NOTAS.add(new Nota(cuando, cuando + dura, Math.clamp(alto, 0, 1), Math.clamp(acaba, 0, 1), sale, llega, color, fin, como, Puntuacion.cuenta()));
	}

	private static void prepara() {
		NOTAS.sort(Comparator.comparingDouble(Nota::cuando));
		enfilar();
		encendida = new float[PERLAS.size()];
		hueco = new float[PERLAS.size()];
		Arrays.fill(encendida, -1);
		float abajo = 1, arriba = 0, siguiente = Float.MAX_VALUE;
		for (int i = PERLAS.size() - 1; i >= 0; i--) {
			Perla n = PERLAS.get(i);
			abajo = Math.min(abajo, Math.min(n.alto, n.acaba));
			arriba = Math.max(arriba, Math.max(n.alto, n.acaba));
			hueco[i] = siguiente - n.cuando < 1 ? i + 1 < hueco.length ? hueco[i + 1] : 0 : siguiente - n.cuando;
			siguiente = n.cuando;
		}
		recorrido = Math.max(.5F, arriba - abajo);
		grave = (arriba + abajo - recorrido) / 2;
		grosor = Math.clamp(.9F * ANCHO / Math.max(1, PERLAS.size()), FINA, GORDA);
		luz = PERLAS.isEmpty() ? .5F : PERLAS.getFirst().alto;
		vistos = cola = 0;
		fiesta = false;
		List<Banda.Uno> banda = Banda.musicos();
		juntos = banda.isEmpty() ? -1 : (int) Math.round(banda.stream().mapToInt(u -> u.tanto).average().orElse(0));
	}

	/** De las notas, lo que se dibuja. Si se juntan, siempre en número impar: así, en la percusión, que va de un lado a otro, se siguen viendo los dos. */
	private static void enfilar() {
		PERLAS.clear();
		int juntas = Math.ceilDiv(NOTAS.size(), CABEN) | 1;
		for (int i = 0; i < NOTAS.size();) {
			Nota primera = NOTAS.get(i), larga = primera, n = primera;
			float hasta = primera.hasta, bien = 0;
			int van = 0;
			do {
				larga = n.dura() > larga.dura() + 1 ? n : larga;
				hasta = Math.max(hasta, n.hasta);
				bien += n.como.vale;
				van++;
				n = i + van < NOTAS.size() ? NOTAS.get(i + van) : null;
			} while (n != null && van < juntas && n.cuando - hasta < SILENCIO);
			i += van;
			PERLAS.add(new Perla(primera.cuando, hasta, larga.alto, larga.acaba, larga.sale, larga.llega, larga.color, larga.fin, bien / van / Juicio.CLAVADA.vale, NOTAS.get(i - 1).cuenta));
		}
	}

	/** Encima de la barra de objetos o, con la cámara de concierto, a los pies de quien toca: así no lo tapa. @param lleva los segundos que hace que acabó */
	static void dibuja(Pintor p, float lleva) {
		float delante = Plano.deConcierto() ? 1 : 0;
		pies = lleva < llevaba ? delante : pies + (delante - pies) * Math.clamp((lleva - llevaba) * 7, 0, 1);
		enVentana = false;
		enseña(p, p.alto - SUELO * (1 - pies) - A_SUS_PIES * pies, lleva, 1);
	}

	/** En la ventana del piano, que después llama a {@link #apaga}. @param cy el centro de la canción; @param lleva los segundos que hace que acabó; @param alfa lo que se ve el conjunto */
	static void dibuja(Pintor p, float cy, float lleva, float alfa) {
		enVentana = true;
		enseña(p, cy, lleva, alfa);
	}

	/** La línea de la indicación de después: debajo o, con la cámara de concierto, arriba. */
	static float indicacion(Pintor p) {
		return (p.alto - INDICA) * (1 - pies) + CIELO * p.alto * pies;
	}

	/** Si la indicación que va debajo ya tiene una sombra detrás: la de la puntuación, que se dibuja antes y es ancha y suave para que no parezca una mancha en un suelo claro. */
	static boolean sombrea() {
		return delante && pies < .5F;
	}

	private static void enseña(Pintor p, float cy, float lleva, float alfa) {
		if (lleva < llevaba) {
			prepara();
			llevaba = lleva;
		}
		float dt = Math.clamp(lleva - llevaba, 0, .1F);
		llevaba = iba = lleva;
		total = Puntuacion.cuenta();
		centro = cy;
		seVeia = p.alfa * alfa;
		delante = true;
		pinta(p, cy, lleva, dt, alfa);
	}

	/** Si se está apagando: el título de la canción, que va en el mismo sitio, espera a que acabe. */
	static boolean seVa() {
		return !delante && seVeia > .02F && Solista.ahora() - visto < SE_VA;
	}

	private static void alFinal(GuiGraphicsExtractor g, DeltaTracker reloj) {
		// Una ventana se dibuja después que la interfaz: la del piano la apaga ella y, si se cierra, sigue aquí.
		if ((delante || seVa()) && (!enVentana || Minecraft.getInstance().gui.screen() == null)) {
			Pintor p = new Pintor(g);
			apaga(p);
			p.fin();
		}
	}

	/** Después de dibujarla o no. Si ha dejado de verse de golpe, porque se deja de tocar o se repite la canción, se apaga entera y a la vez, como salió. */
	static void apaga(Pintor p) {
		if (delante) {
			delante = false;
			visto = Solista.ahora();
		} else if (seVa()) {
			float suya = p.alfa;
			p.alfa = seVeia * Luces.suave(1 - (Solista.ahora() - visto) / (float) SE_VA);
			pinta(p, centro, iba, 0, 1);
			p.alfa = suya;
		}
	}

	private static void pinta(Pintor p, float cy, float lleva, float dt, float alfa) {
		float ve = Luces.suave(lleva / .4F) * alfa;
		float medio = p.ancho / 2F, w = Math.min(ANCHO, p.ancho - 120), izq = medio - w / 2, der = izq + w;
		float pasa = Math.clamp((lleva - ESPERA) / RECORRE, 0, 1), va = pasa + (Luces.suave(pasa) - pasa) * .6F, x = izq + w * va;
		p.velo(izq - 220, cy - ARRIBA - 90, w + 440, ARRIBA + ABAJO + 210, Luces.opaco(Luces.VELO, .52F * ve));
		lineas(p, izq, der, cy, x, pasa, ve);
		Cuenta cuenta = notas(p, izq, w, cy, va, lleva, ve);
		if (pasa > 0) {
			bola(p, x, cy, va, pasa, lleva, dt, ve);
		}
		float suya = p.alfa;
		p.alfa = suya * ve;
		MOTAS.dibuja(p, dt);
		p.alfa = suya;
		textos(p, medio, cy, pasa < 1 ? cuenta : total, lleva, dt, ve);
	}

	/** Cinco líneas casi invisibles, que se aclaran por donde pasa la luz. */
	private static void lineas(Pintor p, float izq, float der, float cy, float luz, float pasa, float ve) {
		float[] x = new float[TRAMOS + 1], y = new float[TRAMOS + 1], grosor = new float[TRAMOS + 1];
		int[] color = new int[TRAMOS + 1];
		float brilla = .3F * Luces.suave(pasa / .08F) * (1 - Luces.suave((pasa - .9F) / .1F));
		for (int l = -2; l <= 2; l++) {
			for (int k = 0; k <= TRAMOS; k++) {
				x[k] = izq - 30 + (der - izq + 60) * k / TRAMOS;
				y[k] = p.encajar(cy + l * ENTRE) + .5F;
				grosor[k] = 1;
				float d = (x[k] - luz) / 70;
				color[k] = Luces.opaco(Luces.CLARO, ve * Partitura.orilla(x[k], izq - 30, der + 30) * (.13F + brilla * (float) Math.exp(-d * d)));
			}
			p.cinta(x, y, grosor, color, TRAMOS + 1);
		}
	}

	private static float alto(float cy, float alto) {
		return cy + (.5F - (alto - grave) / recorrido) * 4 * ENTRE;
	}

	private static float desde() {
		return PERLAS.getFirst().cuando;
	}

	private static float dura() {
		return Math.max(1, (float) PERLAS.stream().mapToDouble(Perla::hasta).max().orElse(1) - desde());
	}

	/** @param va por dónde va la luz, de 0 a 1 @return cómo iba todo en ese momento */
	private static Cuenta notas(Pintor p, float izq, float w, float cy, float va, float lleva, float ve) {
		Cuenta cuenta = Cuenta.NADA;
		if (PERLAS.isEmpty()) {
			return cuenta;
		}
		float desde = desde(), dura = dura();
		for (int i = 0; i < PERLAS.size(); i++) {
			Perla n = PERLAS.get(i);
			// La corta crece hasta ser redonda, si le cabe antes de la siguiente.
			float x = izq + w * (n.cuando - desde) / dura, cabe = Math.max(CORTA, Math.min(grosor, w * hueco[i] / dura - 1)), largo = Math.max(cabe, w * (n.hasta - n.cuando) / dura - 1.2F), fin = x + largo, y = alto(cy, n.alto);
			float gordo = Math.min(grosor, 1.05F * largo + .6F);
			boolean bien = n.bien > ENCIENDE;
			float brilla = Math.clamp((n.bien - ENCIENDE) / (BRILLA - ENCIENDE), 0, 1);
			if (va > 0 && izq + w * va >= x) {
				cuenta = n.cuenta.pasadas() > cuenta.pasadas() ? n.cuenta : cuenta;
				if (encendida[i] < 0) {
					encendida[i] = lleva;
					if (bien) {
						MOTAS.salta(x, y, 20 + 26 * brilla, -16, n.color);
					}
				}
			}
			Pildora b = new Pildora(x, fin - x, y, n.color, n.alto == n.acaba ? null : new Cuesta(izq + w * (n.sale - desde) / dura, izq + w * (n.llega - desde) / dura, y, alto(cy, n.acaba), n.color, n.fin));
			if (encendida[i] < 0) {
				Pildoras.pinta(p, b, x - .6F, fin + .6F, gordo + 1.2F, .5F, .2F * ve);
				Pildoras.pinta(p, b, x, fin, gordo, 0, .24F * ve);
			} else if (bien) {
				float f = (float) Math.exp(-(lleva - encendida[i]) / DESTELLO);
				if (f > .03F) {
					float lado = (fin - x) + 34;
					p.imagenDe("escena/brillo", (x + fin - lado) / 2, y - 17, Math.round(lado), 34, Luces.opaco(n.color, .9F * f * ve));
				}
				Pildoras.respira(p, b, gordo, (.06F + .2F * brilla) * ve, izq - 200, izq + w + 200);
				Pildoras.pinta(p, b, x - .8F * f, fin + .8F * f, gordo * (1 + .55F * f), .12F * brilla + .6F * f, (.55F + .42F * brilla) * ve);
			} else {
				Pildoras.pinta(p, new Pildora(x, fin - x, y, Luces.CLARO), x, fin, 1.8F, 0, .42F * ve);
			}
		}
		return cuenta;
	}

	/** La altura de la canción en ese momento: entre dos notas, de camino de una a otra. @param va de 0 a 1 */
	private static float altura(float va) {
		float t = desde() + dura() * va;
		Perla antes = PERLAS.getFirst();
		for (Perla n : PERLAS) {
			if (n.cuando > t) {
				float k = Luces.suave((t - antes.hasta) / Math.max(1, n.cuando - antes.hasta));
				return t < antes.hasta ? antes.alto + (antes.acaba - antes.alto) * Luces.suave((t - antes.sale) / Math.max(1, antes.llega - antes.sale)) : antes.acaba + (n.alto - antes.acaba) * k;
			}
			antes = n;
		}
		return antes.acaba;
	}

	/** La luz que la recorre, la misma con la que se toca, con su cola. */
	private static void bola(Pintor p, float x, float cy, float va, float pasa, float lleva, float dt, float ve) {
		if (PERLAS.isEmpty()) {
			return;
		}
		float queda = Luces.suave(pasa / .05F) * (1 - Luces.suave((lleva - ESPERA - RECORRE) / .35F)) * ve;
		luz += (altura(va) - luz) * Math.min(1, dt * 26);
		float y = alto(cy, luz);
		if (pasa < 1) {
			cola = Math.min(cola + 1, COLA);
			System.arraycopy(COLA_X, 0, COLA_X, 1, COLA - 1);
			System.arraycopy(COLA_Y, 0, COLA_Y, 1, COLA - 1);
			COLA_X[0] = x;
			COLA_Y[0] = y;
		}
		if (queda < .02F) {
			return;
		}
		int suyo = Luces.color(luz);
		float[] ancho = new float[cola];
		int[] tinte = new int[cola];
		for (int k = 0; k < cola; k++) {
			float lejos = 1 - (COLA_X[0] - COLA_X[k]) / 90;
			ancho[k] = 15 * Math.max(.1F, lejos);
			tinte[k] = Luces.opaco(suyo, .5F * queda * Math.max(0, lejos));
		}
		p.luz(COLA_X, COLA_Y, ancho, tinte, cola);
		p.imagenDe("escena/brillo", x - 32, y - 32, 64, Luces.opaco(suyo, .8F * queda));
		p.imagenDe("escena/brillo", x - 15, y - 15, 30, Luces.opaco(Luces.claro(suyo, .5F), queda));
		p.caja(x - 4.6F, y - 4.6F, 9.2F, 9.2F, 4.6F, Luces.opaco(Luces.claro(suyo, .9F), queda));
	}

	private static void textos(Pintor p, float medio, float cy, Cuenta c, float lleva, float dt, float ve) {
		Elogio elogio = Elogio.de(total.acierta());
		vistos = Math.abs(c.puntos() - vistos) < 1 ? c.puntos() : vistos + (c.puntos() - vistos) * Math.min(1, dt * 13);
		// El sitio es el de los puntos del final: si no, bailarían al subir.
		String cuantos = Puntuacion.conMiles(Math.round(vistos)), dice = "puntos";
		float suyo = p.mide("gruesa_38", Puntuacion.conMiles(Math.round(total.puntos()))), izq = medio - (suyo + 9 + p.mide("gruesa_15", dice)) / 2, base = cy - 2 * ENTRE - 24;
		Luces.flota(p, "gruesa_38", cuantos, izq + suyo - p.mide("gruesa_38", cuantos), base, Luces.BLANCO, ve);
		Luces.flota(p, "gruesa_15", dice, izq + suyo + 9, base, Luces.CLARO, .85F * ve);

		float sale = Luces.suave((lleva - ESPERA - RECORRE - .05F) / SALE);
		if (sale > .01F) {
			if (!fiesta) {
				fiesta = true;
				for (int i = 0; i < 9 * elogio.ordinal(); i++) {
					MOTAS.salta(medio + (ThreadLocalRandom.current().nextFloat() - .5F) * 190, base - 46, 120, 0, Luces.color(ThreadLocalRandom.current().nextFloat()));
				}
			}
			p.girar(medio, base - 44, .8F + .2F * sale + .07F * (float) Math.sin(Math.PI * sale), 0);
			Luces.centrado(p, "gruesa_21", elogio.dice, 0, 0, elogio.celebra() ? Luces.ORO : Luces.BLANCO, sale * ve);
			p.soltar();
		}

		List<String> que = new ArrayList<>(List.of("Aciertos", "Mejor racha", "Clavadas")), cuanto = new ArrayList<>(List.of(c.acierta() + " %", String.valueOf(c.mejor()), String.valueOf(c.clavadas())));
		if (juntos >= 0) {
			que.add("Juntos");
			cuanto.add(juntos + " %");
		}
		for (int i = 0; i < que.size(); i++) {
			float x = medio + (i - (que.size() - 1) / 2F) * ENTRE_DATOS;
			Luces.centrado(p, "gruesa_21", cuanto.get(i), x, cy + 2 * ENTRE + 42, Luces.BLANCO, .97F * ve);
			Luces.centrado(p, "fina_14", que.get(i), x, cy + 2 * ENTRE + 60, Luces.claro(Luces.CLARO, .4F), .95F * ve);
		}
	}
}
