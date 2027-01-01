package gg.calvos.craft.musica;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.stream.IntStream;

/** Un piano grabado nota a nota. Suenan todas las teclas que se quiera a la vez; cada una se apaga al soltarla, salvo que el pedal la deje sonar. */
public final class Piano implements Instrumento {
	/** Las que están grabadas: una de cada tres. */
	public static final int GRAVE = 36, AGUDA = 96, CADA = 3;
	/** A partir de qué fuerza vale la grabación fuerte, y cuánto más bajas están las suaves, en decibelios. */
	private static final float FUERTE = .68F, SUAVES = -4.8F;
	/** Hasta dónde llegan los apagadores: las más agudas se dejan sonar, como en uno de verdad. */
	private static final int SIN_APAGADOR = 90;
	/** En segundos: lo que tarda en caer el apagador si no entra otra nota, y lo que se juntan dos seguidas. En un teclado de ordenador, casi siempre se levanta un dedo antes de bajar el siguiente, y sin esto saldrían sueltas. */
	private static final float LIGA = .14F, JUNTA = .045F;
	private static final int VOCES = 56;
	/** Lo que se espera a que se abra una grabación, en trozos, antes de darla por perdida. */
	private static final int PACIENCIA = 90;
	private static final float VOLUMEN = 1.2F;
	/** Desde dónde se contienen los acordes grandes, y cuánto, para que no se rompa el sonido. */
	private static final float CONTIENE = .5F, CUANTO = .4F;

	/** De dónde salen las grabaciones. */
	public interface Notas {
		/** @return las muestras de los dos oídos, alternas; o null si todavía no se han abierto */
		short[] de(int nota, boolean fuerte);
	}

	private record Gesto(byte que, int n, float fuerza) {
	}

	/** Una cuerda que suena. */
	private static final class Cuerda {
		final short[] x;
		final int n;
		final double paso;
		final float fuerza, abre;
		double i;
		float nivel = 1, cae = 1, izq, der;
		boolean suelta;
		/** En muestras, lo que falta para que caiga el apagador de una tecla ya suelta, o -1. */
		int falta = -1;

		Cuerda(short[] x, int n, double paso, float fuerza, float abre) {
			this.x = x;
			this.n = n;
			this.paso = paso;
			this.fuerza = fuerza;
			this.abre = abre;
		}

		/** @param tarda en segundos, lo que tarda en quedarse en un tercio */
		void apagar(float tarda) {
			this.cae = Math.min(this.cae, (float) Math.exp(-1 / (tarda * HZ)));
		}

		/** @return si sigue sonando */
		boolean suma(float[] a, float[] b, int cuantas) {
			int hay = this.x.length / 2 - 3;
			for (int k = 0; k < cuantas; k++) {
				int j = (int) this.i;
				if (j >= hay) {
					return false;
				}
				float r = (float) (this.i - j), g = this.fuerza * this.nivel;
				this.izq += (this.lee(2 * j, r) * g - this.izq) * this.abre;
				this.der += (this.lee(2 * j + 1, r) * g - this.der) * this.abre;
				a[k] += this.izq;
				b[k] += this.der;
				this.i += this.paso;
				this.nivel *= this.cae;
			}
			return this.nivel > 2e-4F;
		}

		/** Entre dos muestras, con la curva que pasa por las cuatro de alrededor. */
		private float lee(int q, float r) {
			float c = this.x[q + 2];
			if (r == 0) {
				return c / 32768;
			}
			float b = this.x[q], d = this.x[q + 4], e = this.x[q + 6];
			float u = (d - b) / 2, v = (e - c) / 2, w = c - d;
			return (c + r * (u + r * (-3 * w - 2 * u - v + r * (2 * w + u + v)))) / 32768;
		}
	}

	private final Notas notas;
	private final Queue<Gesto> cola = new ConcurrentLinkedQueue<>();
	private final List<Cuerda> suenan = new ArrayList<>();
	private boolean pedal;
	private int espera;
	private float pico;
	private volatile boolean callada = true;

	public Piano(Notas notas) {
		this.notas = notas;
	}

	/** Las que están grabadas: primero, las del centro, que son las que más se tocan. */
	public static List<Integer> tomas() {
		int medio = (GRAVE + AGUDA) / 2;
		return IntStream.rangeClosed(GRAVE, AGUDA).filter(n -> (n - GRAVE) % CADA == 0).boxed().sorted(Comparator.comparingInt(n -> Math.abs(n - medio))).toList();
	}

	@Override
	public void gesto(byte que, int n, float fuerza, float dobla) {
		this.callada = false;
		this.cola.add(new Gesto(que, n, fuerza));
	}

	@Override
	public boolean callada() {
		return this.callada;
	}

	/** Lo que tarda en callar al caer el apagador: menos cuanto más aguda. */
	private static float apagador(int n) {
		return Math.clamp(.075F - (n - 60) * .0016F, .04F, .12F);
	}

	/** De fuerza a decibelios, respecto a la grabación fuerte. */
	private static float decibelios(float f) {
		return f > .85F ? (f - .85F) * 14 : -30 * (float) Math.pow(.85F - f, 1.35F);
	}

	/** @return si hay que esperar a que se abra su grabación */
	private boolean pulsar(int n, float f) {
		boolean fuerte = f >= FUERTE;
		int cual = Math.clamp(GRAVE + Math.round((n - GRAVE) / (float) CADA) * CADA, GRAVE, AGUDA);
		short[] x = this.notas.de(cual, fuerte);
		if (x == null) {
			x = this.notas.de(cual, !fuerte);
			fuerte = !fuerte;
			if (x == null) {
				return true;
			}
		}
		for (Cuerda c : this.suenan) {
			if (c.n == n) {
				c.apagar(.035F);
			}
		}
		if (this.suenan.size() >= VOCES) {
			Cuerda floja = this.suenan.getFirst();
			for (Cuerda c : this.suenan) {
				floja = c.nivel * Math.exp(-c.i / HZ) < floja.nivel * Math.exp(-floja.i / HZ) ? c : floja;
			}
			floja.apagar(.01F);
		}
		// Al tocar flojo, los macillos dan un sonido más apagado que el de la grabación.
		float abre = f > .5F ? 1 : 1 - (float) Math.exp(-2 * Math.PI * (1400 + 7000 * f + 14 * n) / HZ);
		this.suenan.add(new Cuerda(x, n, Math.pow(2, (n - cual) / 12.0), VOLUMEN * (float) Math.pow(10, (decibelios(f) - (fuerte ? 0 : SUAVES)) / 20), abre));
		return false;
	}

	private void apagar(Cuerda c) {
		if (c.n < SIN_APAGADOR) {
			c.apagar(apagador(c.n));
		}
	}

	private void hacer() {
		Gesto g;
		while ((g = this.cola.peek()) != null) {
			switch (g.que) {
				case NOTA -> {
					if (this.pulsar(g.n, g.fuerza) && ++this.espera < PACIENCIA) {
						return;
					}
					this.espera = 0;
					for (Cuerda c : this.suenan) {
						c.falta = Math.min(c.falta, Math.round(JUNTA * HZ));
					}
				}
				case SUELTA -> {
					for (Cuerda c : this.suenan) {
						if (c.n == g.n && !c.suelta) {
							c.suelta = true;
							c.falta = Math.round(LIGA * HZ);
						}
					}
				}
				case PEDAL -> {
					this.pedal = g.n > 0;
					if (!this.pedal) {
						this.suenan.stream().filter(c -> c.suelta && c.falta < 0).forEach(this::apagar);
					}
				}
				default -> {
					this.pedal = false;
					this.suenan.forEach(c -> {
						c.suelta = true;
						c.apagar(apagador(c.n));
					});
				}
			}
			this.cola.poll();
		}
	}

	@Override
	public void genera(float[] izq, float[] der, int cuantas) {
		this.hacer();
		Arrays.fill(izq, 0, cuantas, 0);
		Arrays.fill(der, 0, cuantas, 0);
		for (Cuerda c : this.suenan) {
			if (c.falta >= 0 && (c.falta -= cuantas) < 0 && !this.pedal) {
				this.apagar(c);
			}
		}
		this.suenan.removeIf(c -> !c.suma(izq, der, cuantas));
		for (int i = 0; i < cuantas; i++) {
			float x = Math.max(Math.abs(izq[i]), Math.abs(der[i]));
			this.pico += (x - this.pico) * (x > this.pico ? .012F : .00009F);
			if (this.pico > CONTIENE) {
				float g = (CONTIENE + (this.pico - CONTIENE) * CUANTO) / this.pico;
				izq[i] *= g;
				der[i] *= g;
			}
		}
		this.callada = this.suenan.isEmpty() && this.cola.isEmpty();
	}
}
