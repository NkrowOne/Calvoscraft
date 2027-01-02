package gg.calvos.craft.cliente;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.cliente.Muestra.Trazo;
import gg.calvos.craft.cliente.Pildoras.Pildora;
import gg.calvos.craft.cliente.Solista.Modo;
import gg.calvos.craft.juego.Repertorio.Ficha;
import gg.calvos.craft.juego.Repertorio.Grupo;
import gg.calvos.craft.juego.Repertorio.Ritmo;
import gg.calvos.craft.juego.Tema;
import gg.calvos.craft.juego.Timbre;
import java.util.List;
import java.util.Locale;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;

/**
 * Lo que se puede tocar con el instrumento que se lleva, en una lista sin ventana. A la izquierda, los títulos; a la derecha, la elegida, que pasa por la misma luz con la que se toca: así se ve cómo es
 * antes de empezar. La tecla de cambiar de canción la abre con la siguiente ya elegida y, si está abierta, pasa a otra; la rueda va y viene, y el clic derecho la toca. Es la misma para todos.
 */
final class Cancionero {
	/** De quién es la lista: del instrumento que se lleva en la mano ({@link Solista}) o de uno de teclas, que se toca en su ventana ({@link TecladoMusical}). */
	interface Fuente {
		Timbre timbre();

		/** Lo que se puede tocar ahora: la misma lista mientras no cambie. */
		List<Modo> modos();

		/** La que está puesta, desde cero. */
		int cual();

		void pone(int cual);

		/** Si al pararse en una ya queda puesta: con una en la mano, la canción no empieza hasta que se hace clic. */
		boolean alPasar();

		/** Si ahora se puede ver: nada la tapa y no está sonando ninguna. */
		boolean deja();

		/** Todas las maneras de tocar eso, y cuál está puesta. */
		List<String> maneras(Modo m);

		String estaManera(Modo m);
	}

	/** Lo que separa un título de otro y de un grupo, los títulos de la luz, lo que mide la canción y cada cuánto va una de sus cinco líneas. */
	private static final int PASO = 27, GRUPO = 26, LADO = 30, LARGO = 340, ENTRE = 9, TRAMOS = 24;
	/** Lo que ocupan los títulos, para el ratón. */
	private static final int ANCHO = 330;
	/** Hasta dónde llega la lista, hacia arriba y hacia abajo, y a qué parte de la pantalla va la elegida. */
	private static final float ALCANZA = 132, SITIO = .4F;
	/** En milésimas: lo que se queda sin tocar nada, lo que espera una elegida por si se pasa de largo, lo que tarda en llegar su primera nota y lo que descansa al acabar. */
	private static final int SE_QUEDA = 12_000, ASIENTA = 160, LLEGA = 700, DESCANSA = 900;
	/** Lo que avanza en una milésima. */
	private static final float CORRE = .078F;
	/** En milésimas: lo que se para la luz en cada nota al tocar libre, lo que se enciende con la más corta y cuánto antes sale hacia la siguiente. */
	private static final int PARA = 420, SE_NOTA = 90, SALE = 320;
	private static final float GROSOR = 8;
	private static final int[] DIFICULTAD = {0xFF68E3AC, 0xFFFFD863, 0xFFFF9A75};
	private static final String[] CUANTA = {"Fácil", "Media", "Difícil"};

	private static boolean abierto;
	private static Fuente fuente = Solista.LISTA;
	private static Timbre timbre;
	private static List<Modo> lista = List.of();
	/** De cuántas maneras se toca la elegida, y cuál está puesta. */
	private static List<String> maneras = List.of();
	private static String manera;
	/** La altura de cada uno en la lista, por dónde va la lista, y lo que se ha girado la rueda sin llegar a otro. */
	private static float[] sitios = {};
	private static float va, rueda;
	/** Dónde acaban los títulos y a qué altura está la elegida. */
	private static float suX, suY;
	private static int cual;
	private static Muestra muestra;
	private static float alfa, luz, brilla;
	private static int toca;
	/** Cuándo se ha tocado algo por última vez y cuándo se ha elegido la de ahora. */
	private static long gesto, elegida, antes;
	private static final Luces MOTAS = new Luces();

	private Cancionero() {
	}

	static void registrar() {
		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "cancionero"), Cancionero::dibujar);
	}

	static boolean abierto() {
		return abierto;
	}

	/** Si está abierta la de ese. */
	static boolean abierto(Fuente de) {
		return abierto && fuente == de;
	}

	/** La que está a la altura de la luz. */
	static Modo elegida() {
		return lista.get(cual);
	}

	/** «3 de 11», también mientras pasa de una a otra. */
	static String cuantas() {
		return cual + 1 + " de " + lista.size();
	}

	/** La tecla: lo abre con la siguiente ya elegida o, si está abierto, pasa a otra. Detrás de la última va la primera. */
	static void otra(Fuente de) {
		if (!abierto(de)) {
			fuente = de;
			abierto = true;
			lista = List.of();
			cual = de.cual();
		}
		rehacer();
		elegir((cual + 1) % lista.size());
	}

	/** La rueda. @return si es para la lista */
	static boolean gira(double y) {
		if (!abierto) {
			return false;
		}
		rueda = Math.signum(y) == Math.signum(rueda) ? rueda + (float) y : (float) y;
		int pasa = (int) rueda, otra = Math.clamp(cual - pasa, 0, lista.size() - 1);
		rueda -= pasa;
		gesto = Solista.ahora();
		if (otra != cual) {
			elegir(otra);
		}
		return true;
	}

	/** El clic: se toca la elegida. @return si estaba abierto */
	static boolean toca() {
		if (!abierto) {
			return false;
		}
		asienta();
		abierto = false;
		return true;
	}

	/** El clic sobre un título: se toca ese. @return si había uno */
	static boolean toca(float x, float y) {
		int otra = encima(x, y);
		if (otra < 0) {
			return false;
		}
		if (otra != cual) {
			elegir(otra);
		}
		return toca();
	}

	/** El título que hay en ese punto, o -1. */
	static int encima(float x, float y) {
		for (int i = 0; abierto && i < sitios.length; i++) {
			if (Math.abs(y - suY - sitios[i] + va) < PASO / 2F && Math.abs(sitios[i] - va) < .8F * ALCANZA && x < suX && x > suX - ANCHO) {
				return i;
			}
		}
		return -1;
	}

	static void cierra() {
		abierto = false;
	}

	/** La elegida ya es la que se toca, aunque acabe de pasar a ella. */
	static void asienta() {
		if (abierto && lista == fuente.modos()) {
			fuente.pone(cual);
		}
	}

	/** En cada tic: lo que se ha elegido pasa a ser lo que se toca cuando se deja de dar vueltas. */
	static void mira() {
		if (!abierto) {
			return;
		}
		long ahora = Solista.ahora();
		if (lista != fuente.modos() || !fuente.deja()) {
			abierto = false;
			return;
		}
		if (ahora - gesto > ASIENTA) {
			Tema suya = lista.get(cual).tema();
			if (fuente.alPasar()) {
				asienta();
			} else if (suya != null) {
				// Aún no es la que se toca, pero con su sonido ya abierto empieza en cuanto se hace clic.
				TemaAbierto.de(suya);
			}
		}
		abierto = ahora - gesto < SE_QUEDA;
	}

	/** Si la elegida se toca de varias maneras. */
	static boolean conManeras() {
		return abierto && maneras.size() > 1;
	}

	/** La elegida, tocada de otra manera. */
	static void cambia() {
		if (lista != fuente.modos()) {
			cual = fuente.cual();
			rehacer();
		}
		elegir(cual);
	}

	private static void rehacer() {
		if (lista == fuente.modos()) {
			return;
		}
		timbre = fuente.timbre();
		lista = fuente.modos();
		sitios = new float[lista.size()];
		for (int i = 1; i < sitios.length; i++) {
			sitios[i] = sitios[i - 1] + PASO + (empieza(i) ? GRUPO : 0);
		}
		va = sitios[cual];
	}

	private static void elegir(int otra) {
		cual = otra;
		gesto = elegida = Solista.ahora();
		muestra = Muestra.de(timbre, lista.get(otra));
		maneras = fuente.maneras(lista.get(otra));
		manera = fuente.estaManera(lista.get(otra));
		toca = -1;
		luz = muestra.trazos().isEmpty() ? .5F : muestra.trazos().getFirst().alto();
		Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.7F, .1F));
	}

	/** Si es la primera de su grupo. */
	private static boolean empieza(int i) {
		return i == 0 || lista.get(i).ficha().grupo() != lista.get(i - 1).ficha().grupo();
	}

	private static String grupo(Grupo g) {
		return switch (g) {
			case LIBRE -> "Tocar libre";
			case JUNTOS -> "Para tocar juntos";
			case CANCIONES -> "Canciones";
			case CLASICAS -> "Clásicas";
			case RITMOS -> "Ritmos";
		};
	}

	/** Al tocar libre, con qué notas: el grupo ya dice lo demás. */
	private static String titulo(Ficha f) {
		return f.grupo() == Grupo.LIBRE && !f.autor().isEmpty() ? f.autor() : f.titulo();
	}

	private static void dibujar(GuiGraphicsExtractor g, DeltaTracker reloj) {
		if (Minecraft.getInstance().gui.screen() == null) {
			Pintor p = new Pintor(g);
			pinta(p, SITIO * p.alto, p.alto - 104, "Gira la rueda para elegir y haz clic derecho para tocar.");
			p.fin();
		}
	}

	/** @param sitio a qué altura va la elegida; @param pie dónde se dice cómo se elige @return cuánto se ve */
	static float pinta(Pintor p, float sitio, float pie, String dice) {
		long ahora = Solista.ahora();
		float dt = Math.clamp((ahora - antes) / 1000F, 0, .1F), suya = p.alfa;
		antes = ahora;
		alfa += ((abierto ? 1 : 0) - alfa) * Math.min(1, dt * (abierto ? 13 : 17));
		if (alfa < .02F || lista.isEmpty()) {
			return 0;
		}
		p.alfa = suya * alfa;
		float medio = Math.round(p.ancho * .47F), y = p.encajar(sitio), largo = Math.min(LARGO, p.ancho - medio - 24);
		p.velo(medio - 420, y - ALCANZA - 66, 430 + largo + 110, 2 * ALCANZA + 132, Luces.opaco(Luces.VELO, .74F));
		va += (sitios[cual] - va) * Math.min(1, dt * 15);
		suX = medio - LADO + 8;
		suY = y;
		titulos(p, medio - LADO, y);
		cancion(p, medio, y, largo, dt, ahora);
		datos(p, medio + 16, y + 2 * ENTRE + 34);
		Luces.centrado(p, "fina_14", dice, p.ancho / 2F, pie, Luces.BLANCO, .9F);
		p.alfa = suya;
		return alfa;
	}

	/** Los títulos, con la elegida a la altura de la luz; los demás se pierden hacia arriba y hacia abajo. @param der donde acaban todos */
	private static void titulos(Pintor p, float der, float y) {
		for (int i = 0; i < sitios.length; i++) {
			float lejos = sitios[i] - va, ve = Luces.suave((ALCANZA - Math.abs(lejos)) / (.8F * ALCANZA)), cerca = Luces.suave(1 - Math.abs(lejos) / PASO);
			String t = grupo(lista.get(i).ficha().grupo());
			// Si ya lo dice su título, sobra.
			if (empieza(i) && !t.equals(titulo(lista.get(i).ficha()))) {
				float alto = lejos - 17 - 7 * cerca, suyo = Luces.suave((ALCANZA - Math.abs(alto)) / (.6F * ALCANZA));
				Luces.flota(p, "fina_14", t, der - p.mide("fina_14", t), y + alto, Luces.color(.62F), .85F * suyo);
			}
			if (ve < .03F) {
				continue;
			}
			t = titulo(lista.get(i).ficha());
			if (cerca < .97F) {
				String corto = p.recortar("gruesa_15", t, der - 16);
				Luces.flota(p, "gruesa_15", corto, der - p.mide("gruesa_15", corto), y + lejos + 5, Luces.CLARO, .82F * ve * (1 - cerca));
			}
			if (cerca > .03F) {
				String letra = p.mide("gruesa_26", t) < der - 16 ? "gruesa_26" : "gruesa_21";
				t = p.recortar(letra, t, der - 16);
				p.girar(der, y + lejos + 5 + 3.5F * cerca, .62F + .38F * cerca, 0);
				Luces.flota(p, letra, t, -p.mide(letra, t), 0, Luces.BLANCO, cerca);
				p.soltar();
			}
		}
	}

	/** La elegida: sus notas llegan por la derecha hasta la luz, al paso al que hay que tocarlas. Al tocar libre están quietas, y la luz va de una en otra. */
	private static void cancion(Pintor p, float x, float y, float largo, float dt, long ahora) {
		float[] lx = new float[TRAMOS + 1], ly = new float[TRAMOS + 1], grosor = new float[TRAMOS + 1];
		int[] color = new int[TRAMOS + 1];
		for (int l = -2; l <= 2; l++) {
			for (int k = 0; k <= TRAMOS; k++) {
				lx[k] = x + largo * k / TRAMOS;
				ly[k] = p.encajar(y + l * ENTRE) + .5F;
				grosor[k] = 1;
				color[k] = Luces.opaco(Luces.CLARO, .2F * orilla(lx[k], x, largo));
			}
			p.cinta(lx, ly, grosor, color, TRAMOS + 1);
		}
		float sale = Luces.suave((ahora - elegida) / 220F), entra = 26 * (1 - sale);
		List<Trazo> l = muestra.trazos();
		float objetivo = luz;
		int suena = -1;
		if (muestra.dura() == 0) {
			int n = l.size();
			float cada = Math.min(44, (largo - 90) / Math.max(1, n - 1));
			suena = n == 0 ? -1 : (int) ((ahora - elegida) / PARA % n);
			for (int i = 0; i < n; i++) {
				Trazo t = l.get(i);
				float cx = x + 46 + cada * i + entra, cy = alto(y, t.alto()), f = i == suena ? (float) Math.exp(-((ahora - elegida) % PARA) / 190F) : 0;
				nota(p, new Pildora(cx - 11, 22, cy, t.color()), f, sale);
				Luces.centrado(p, "gruesa_13", t.dice(), cx, cy - 9, Luces.claro(t.color(), .55F), sale * (.8F + .2F * f));
			}
			objetivo = n == 0 ? .5F : l.get(suena).alto();
		} else {
			float vuelta = muestra.dura() - l.getFirst().cuando() + LLEGA + DESCANSA, t = l.getFirst().cuando() - LLEGA + (ahora - elegida) % vuelta;
			boolean viene = false;
			for (int i = 0; i < l.size(); i++) {
				Trazo n = l.get(i);
				float ini = x + (n.cuando() - t) * CORRE, ancho = Math.max(GROSOR, (n.hasta() - n.cuando()) * CORRE - 1.5F), fin = ini + ancho;
				if (ini > x + largo) {
					break;
				}
				if (n.cuando() <= t && t < Math.max(n.hasta(), n.cuando() + SE_NOTA)) {
					suena = i;
					objetivo = n.alto() + (n.acaba() - n.alto()) * Luces.suave((t - n.sale()) / Math.max(1, n.llega() - n.sale()));
				} else if (!viene && n.cuando() > t) {
					// La luz sale hacia la que viene con tiempo de llegar.
					viene = true;
					objetivo = suena < 0 && n.cuando() - t < SALE ? n.alto() : objetivo;
				}
				if (fin > x + 1) {
					float cy = alto(y, n.alto()), otro = alto(y, n.acaba());
					Pildora b = new Pildora(ini + entra, ancho, cy, n.color(), n.alto() == n.acaba() ? null : new Repaso.Cuesta(x + entra + (n.sale() - t) * CORRE, x + entra + (n.llega() - t) * CORRE, cy, otro, n.color(), n.fin()));
					float desde = Math.max(x, b.x()), ve = sale * orilla(desde, x, largo);
					Pildoras.pinta(p, b, desde - .7F, b.fin() + .7F, GROSOR + 1.4F, .5F, .4F * ve);
					Pildoras.pinta(p, b, desde, b.fin(), GROSOR, suena == i ? .3F : 0, (suena == i ? .95F : .62F) * ve);
				}
			}
		}
		if (suena >= 0 && suena != toca && sale > .5F) {
			for (int k = 0; k < 3; k++) {
				MOTAS.salta(x + (muestra.dura() == 0 ? 46 + Math.min(44, (largo - 90) / Math.max(1, l.size() - 1)) * suena : 0), alto(y, l.get(suena).alto()), 46, -12, l.get(suena).color());
			}
		}
		toca = suena;
		luz += (objetivo - luz) * Math.min(1, dt * 20);
		brilla += ((suena >= 0 ? 1 : 0) - brilla) * Math.min(1, dt * (suena >= 0 ? 26 : 8));
		MOTAS.dibuja(p, dt);
		bola(p, x, alto(y, luz), Luces.color(luz));
	}

	/** Una de las quietas. @param f lo encendida que está */
	private static void nota(Pintor p, Pildora b, float f, float ve) {
		if (f > .05F) {
			p.imagenDe("escena/brillo", b.x() - 14, b.y() - 22, Math.round(b.w() + 28), 44, Luces.opaco(b.color(), .8F * f * ve));
		}
		Pildoras.pinta(p, b, b.x() - .7F, b.fin() + .7F, GROSOR + 1.4F, .5F, .4F * ve);
		Pildoras.pinta(p, b, b.x(), b.fin(), GROSOR, .5F * f, (.62F + .36F * f) * ve);
	}

	private static float alto(float y, float alto) {
		return y + (.5F - alto) * 4 * ENTRE;
	}

	/** Se deshace por la derecha. */
	private static float orilla(float donde, float x, float largo) {
		return Luces.suave((x + largo - donde) / 90);
	}

	/** La misma luz con la que se toca. */
	private static void bola(Pintor p, float x, float y, int color) {
		float r = 4.4F + 2 * brilla;
		int halo = Math.round(34 + 46 * brilla), cerca = Math.round(18 + 16 * brilla);
		p.imagenDe("escena/brillo", x - halo / 2F, y - halo / 2F, halo, Luces.opaco(color, .4F + .4F * brilla));
		p.imagenDe("escena/brillo", x - cerca / 2F, y - cerca / 2F, cerca, Luces.opaco(Luces.claro(color, .5F), .6F + .4F * brilla));
		p.caja(x - r, y - r, 2 * r, 2 * r, r, Luces.opaco(Luces.claro(color, .4F + .5F * brilla), .95F));
	}

	/** Debajo de la canción: su estilo, quién lleva el tiempo, lo difícil que es y, si se puede tocar de varias maneras, cuál es la de ahora. */
	private static void datos(Pintor p, float x, float base) {
		Modo m = lista.get(cual);
		Ficha f = m.ficha();
		Ritmo r = Solista.ritmo(m);
		float suyo = x;
		if (f.grupo() != Grupo.LIBRE && !f.autor().isEmpty()) {
			Luces.flota(p, "fina_14", f.autor(), suyo, base, Luces.BLANCO, .95F);
			suyo += p.mide("fina_14", f.autor()) + 12;
		}
		if (r != null) {
			Luces.etiqueta(p, r, suyo, base, 1);
			suyo += Luces.etiqueta(p, r) + 13;
		}
		if (muestra.dificultad() > 0) {
			for (int i = 0; i < 3; i++) {
				boolean llena = i < muestra.dificultad();
				p.caja(suyo + 10 * i, base - 8.6F, 7, 7, 3.5F, Luces.opaco(llena ? DIFICULTAD[muestra.dificultad() - 1] : Luces.CLARO, llena ? .95F : .2F));
			}
			Luces.flota(p, "fina_14", CUANTA[muestra.dificultad() - 1], suyo + 37, base, Luces.CLARO, .9F);
		}
		if (maneras.size() > 1) {
			String tecla = Salida.nombre(Minecraft.getInstance().options.keyDrop);
			float ancho = Salida.mide(p, tecla);
			Salida.tecla(p, tecla, x + ancho, base + 28, 1);
			suyo = x + ancho + 11;
			for (String s : maneras) {
				boolean esta = s.equals(manera);
				String t = s.substring(0, 1).toUpperCase(Locale.ROOT) + s.substring(1);
				Luces.flota(p, "gruesa_13", t, suyo, base + 28, esta ? Luces.ORO : Luces.CLARO, esta ? 1 : .6F);
				suyo += p.mide("gruesa_13", t) + 14;
			}
		}
	}
}
