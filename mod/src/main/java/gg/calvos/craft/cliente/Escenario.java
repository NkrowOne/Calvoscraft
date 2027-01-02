package gg.calvos.craft.cliente;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.red.VestidorPayload;
import java.util.List;
import java.util.Locale;
import java.util.stream.IntStream;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.effect.MobEffectInstance;

/**
 * El escenario del inventario: el personaje delante de la ciudad y, a su alrededor, el aura que lleva y los efectos que tiene, en movimiento como en el mundo.
 * La mitad de cada partícula pasa por detrás de él y la otra, por delante. Dónde está cada una sale solo de la hora: no hay nada que guardar ni que mover en cada fotograma.
 */
final class Escenario {
	/** Su rectángulo, con las cuatro casillas de la armadura a la izquierda y otras cuatro a la derecha, en puntos de la interfaz y desde donde empieza la ventana. */
	static final float X = 7.5F, Y = 7.5F, ANCHO = 86, ALTO = 71, MEDIO = X + ANCHO / 2;
	/** La altura de la cabeza y la de los pies. */
	private static final float CABEZA = 20, PIES = 68, SUELO = 62;

	/** Lo que mide un bloque junto al personaje. */
	private static final float BLOQUE = 25;
	private static final float TAU = 2 * (float) Math.PI;
	private static final int[] IRIS = {0xFFFF4B4B, 0xFFFFA63D, 0xFFFFE94D, 0xFF5BE36B, 0xFF4DB8FF, 0xFFB070FF}, FIESTA = {0xFFFF5A6E, 0xFFFFC83C, 0xFF5AD1FF, 0xFF8CF06E, 0xFFD98CFF};
	private static final float[] ALA_X = {.3F, .5F, .72F, .96F, 1.22F, 1.3F, 1.2F, 1.22F, 1.06F, 1.04F, .86F, .78F, .56F, .38F, .62F, .8F, 1}, ALA_Y = {1.3F, 1.62F, 1.92F, 2.14F, 2.24F, 2, 1.78F, 1.56F, 1.38F, 1.16F, 1.04F, .84F, .86F, 1.02F, 1.3F, 1.56F, 1.84F};

	/** Cómo se mueve cada aura. Son las partículas que emite en el mundo (juego/Auras.java): si cambian allí, cambian aquí. */
	enum Aura {
		MUSICA(7, 2400, 0xFF8CF05A, "note") {
			@Override
			void poner(Suelta s) {
				s.vuelta(s.cual * .9F + 1.5F * s.vida, .85F, 1.1F + .9F * s.vida);
				s.pintar(0, 7.5F * Math.min(1, s.vida * 7), .22F * Mth.sin(s.vida * 7 + s.b * 6), 0xFF000000 | Mth.hsvToRgb(s.a, .6F, 1), s.entraYSale(.1F, .35F));
			}
		},
		PETALOS(18, 4600, 0xFFFFB7DB, "cherry_0", "cherry_1", "cherry_2", "cherry_3", "cherry_4", "cherry_5", "cherry_6", "cherry_7", "cherry_8", "cherry_9", "cherry_10", "cherry_11") {
			@Override
			void poner(Suelta s) {
				s.x = MEDIO + (s.a - .5F) * 62 + 5 * Mth.sin(s.vida * 6.5F + s.b * 6);
				s.y = CABEZA - 12 + 62 * s.vida;
				s.delante = s.c > .5F;
				s.pintar(s.cual % 12, 3 + 1.4F * s.b, s.b * 6 + s.vida * (s.c - .5F) * 9, 0xFFFFFFFF, s.entraYSale(.12F, .18F));
			}
		},
		AMOR(4, 1300, 0xFFFF6B7A, "heart") {
			@Override
			void poner(Suelta s) {
				// Los cuatro nacen a la vez que su pareja: dos latidos seguidos y una pausa.
				float late = (s.reloj % 1300) / 1300F - (s.cual < 2 ? 0 : .19F);
				if (late >= 0) {
					s.en((s.cual % 2 == 0 ? 1 : -1) * (s.cual < 2 ? .72F : .5F), (s.cual < 2 ? 1.55F : 1.95F) + .25F * late, .1F);
					s.pintar(0, 9 + 4 * Math.max(0, .15F - Math.abs(late - .15F)) / .15F, 0, 0xFFFFFFFF, Math.min(1, Math.min(late / .06F, (.8F - late) / .25F)));
				}
			}
		},
		FUEGO(24, 900, 0xFFFF9A3C, "flame") {
			@Override
			void poner(Suelta s) {
				s.vuelta(s.cual * TAU / 24, .8F, .1F + .35F * s.vida * s.b);
				s.pintar(0, 6.5F * (1 - .75F * s.vida * s.vida), 0, 0xFFFFFFFF, s.entraYSale(.08F, .12F));
			}
		},
		BRILLO(14, 1300, 0xFFFFD95A, "glow") {
			@Override
			void poner(Suelta s) {
				s.vuelta(s.a * TAU, .5F + .35F * s.b, .15F + 1.9F * s.c);
				s.pintar(0, 8.5F * Mth.sin((float) Math.PI * s.vida), .5F * (s.a - .5F) + s.vida, s.cual % 3 == 0 ? 0xFFFFF6D8 : 0xFFFFC23C, 1);
			}
		},
		ESTRELLAS(24, 2400, 0xFFE6ECFF, "glitter_7", "glitter_6", "glitter_5", "glitter_4", "glitter_3", "glitter_2", "glitter_1", "glitter_0") {
			@Override
			void poner(Suelta s) {
				int n = s.cual / 2;
				float a = s.reloj / 2400F * TAU + s.cual % 2 * (float) Math.PI - n * .2F;
				s.vuelta(a, 1.05F, 1.15F + .45F * Mth.sin(a));
				s.pintar(Math.min(7, n * 2 / 3), 7.5F - .45F * n, 0, 0xFFFFFFFF, 1 - n / 13F);
			}
		},
		OTONO(16, 3200, 0xFFFFA24D, "red_poplar_1", "orange_poplar_1", "yellow_poplar_1", "red_poplar_2", "orange_poplar_2", "yellow_poplar_2", "red_poplar_3", "orange_poplar_3", "yellow_poplar_3") {
			@Override
			void poner(Suelta s) {
				s.vuelta(s.cual * .8F + 3.2F * s.vida, 1 + .2F * s.b, 2.1F * (1 - s.vida));
				s.pintar(s.cual % 9, 5 + 1.5F * s.b, s.b * 6 + s.vida * 5, 0xFFFFFFFF, s.entraYSale(.12F, .18F));
			}
		},
		NEVADA(26, 2600, 0xFFDDF1FF, "generic_7", "generic_5", "generic_3") {
			@Override
			void poner(Suelta s) {
				s.en((s.a - .5F) * 2.1F + .05F * Mth.sin(s.vida * 7 + s.b * 6), 2.5F * (1 - s.vida), s.c - .5F);
				s.pintar(s.cual % 3, 4, 0, 0xFFFFFFFF, s.entraYSale(.1F, .15F));
			}
		},
		PRIMAVERA(18, 1500, 0xFF8CF06E, "glint") {
			@Override
			void poner(Suelta s) {
				s.vuelta(s.a * TAU, .3F + .7F * s.b, .05F + .25F * s.vida * s.c);
				s.pintar(0, 6 * Mth.sin((float) Math.PI * s.vida), 0, 0xFFFFFFFF, 1);
			}
		},
		LUCIERNAGAS(10, 4200, 0xFFE6F56B, "firefly") {
			@Override
			void poner(Suelta s) {
				s.vuelta(s.a * TAU + .6F * Mth.sin(s.vida * 5), .7F + .5F * s.b, .4F + 1.6F * s.c + .15F * Mth.sin(s.vida * 9));
				s.pintar(0, 4.5F, 0, 0xFFFFFFFF, Math.max(0, Mth.sin(s.vida * 3 * TAU)) * s.entraYSale(.1F, .1F));
			}
		},
		RUNAS(20, 1500, 0xFFC9B8FF, "sga_a", "sga_c", "sga_e", "sga_g", "sga_k", "sga_m", "sga_r", "sga_s", "sga_t", "sga_w") {
			@Override
			void poner(Suelta s) {
				s.vuelta(s.a * TAU, 1.15F * (1 - .8F * s.vida * s.vida), .3F + 1.9F * s.vida);
				s.pintar(s.cual % 10, 4.5F, 0, 0xFFD9C8FF, s.entraYSale(.15F, .15F));
			}
		},
		PORTAL(26, 1600, 0xFFC56BFF, "generic_0", "generic_2", "generic_4", "generic_6") {
			@Override
			void poner(Suelta s) {
				s.vuelta(s.a * TAU, 1.3F * (1 - s.vida * s.vida) + .25F, .2F + 1.8F * s.b);
				s.pintar(s.cual % 4, 2 + 3.5F * s.vida, 0, ARGB.srgbLerp(s.c, 0xFF8B33DE, 0xFFE07BFF), s.entraYSale(.15F, .1F));
			}
		},
		ALMAS(28, 2200, 0xFF5FE3F0, "soul_fire_flame") {
			@Override
			void poner(Suelta s) {
				float sube = (s.cual / 2 / 14F + s.reloj % 2200 / 2200F) % 1;
				s.vuelta(sube * 8 + s.cual % 2 * (float) Math.PI, .78F, .1F + 2 * sube);
				s.pintar(0, 6, 0, 0xFFFFFFFF, Math.min(1, 6 * Math.min(sube, 1 - sube)));
			}
		},
		TORMENTA(28, 1100, 0xFFA9BEDD, "generic_7", "drip_fall", "glow") {
			@Override
			void poner(Suelta s) {
				if (s.cual < 14) {
					s.vuelta(s.cual * 2.4F, .6F * Mth.sqrt(s.cual / 14F), 2.25F);
					s.pintar(0, 12, 0, s.cual % 2 == 0 ? 0xFFB4C0D4 : 0xFF7C89A3, .95F);
				} else if (s.cual < 24) {
					s.en((s.a - .5F) * 1.3F, 2.1F - 2 * s.vida, s.b - .5F);
					s.pintar(1, 5, 0, 0xFF5AA8FF, s.entraYSale(.05F, .1F));
				} else if (s.reloj % 2600 < 180) {
					s.en(.5F + .1F * (s.cual % 2), 2.05F - .2F * (s.cual - 24), .2F);
					s.pintar(2, 7, 0, 0xFFD8F2FF, 1);
				}
			}
		},
		RAYO(24, 350, 0xFF9BE8FF, "glow") {
			@Override
			void poner(Suelta s) {
				// Cada seis, una descarga: comparten los números de la primera.
				long vez = s.reloj / 350 + s.cual / 6 * 7L;
				float a = azar(s.cual / 6, vez, 4) * TAU, y = .3F + 1.5F * azar(s.cual / 6, vez, 5), z = .3F + 1.5F * azar(s.cual / 6, vez, 6), k = s.cual % 6 / 5F;
				s.vuelta(a + 1.5F * k, .55F + s.cual % 2 * .16F, Mth.lerp(k, y, z));
				s.pintar(0, 6, 0, 0xFFC8F2FF, (s.reloj + s.cual / 6 * 90) % 350 < 170 ? 1 : 0);
			}
		},
		PIROTECNIA(24, 2000, 0xFFFF8FA3, "generic_6", "generic_4", "generic_2") {
			@Override
			void poner(Suelta s) {
				long vez = s.reloj / 2000;
				float vida = s.reloj % 2000 / 2000F, sale = 1 - (1 - vida) * (1 - vida), r = (s.cual % 2 == 0 ? .75F : .5F) * sale, a = s.cual * TAU / 24;
				s.en((azar(0, vez, 7) - .5F) * 1.1F + r * Mth.cos(a), 1.85F + r * Mth.sin(a) - .15F * vida * vida, -.1F);
				s.pintar((int) (vida * 2.99F), 4, 0, FIESTA[(int) (vez % FIESTA.length)], Math.min(1, 2.2F * (1 - vida)));
			}
		},
		ARCOIRIS(132, 1400, 0xFFFFD36B, "generic_7") {
			@Override
			void poner(Suelta s) {
				float a = (float) Math.PI * (s.cual / 6 + .5F) / 22, r = 1.2F - .1F * (s.cual % 6);
				s.en(r * Mth.cos(a), .85F + r * Mth.sin(a), -.3F);
				s.pintar(0, 4.6F, 0, IRIS[s.cual % 6], .78F + .22F * Mth.sin(s.reloj / 260F - s.cual / 6 * .5F));
			}
		},
		ALAS(34, 1600, 0xFFBFE4FF, "generic_7") {
			@Override
			void poner(Suelta s) {
				int n = s.cual / 2;
				float abre = .94F + .06F * Mth.sin(s.reloj / 560F);
				s.en((s.cual % 2 == 0 ? 1 : -1) * ALA_X[n] * abre, ALA_Y[n] - .1F, -.3F);
				s.pintar(0, 5.5F, 0, n < 14 ? 0xFF8CCBFF : 0xFFF2FAFF, .8F + .2F * Mth.sin(s.reloj / 300F + n));
			}
		};

		private final int cuantas, dura;
		final int color;
		private final Identifier[] dibujos;
		/** El de su casilla y el de la lista (herramientas/auras.py). */
		final Identifier icono;

		Aura(int cuantas, int dura, int color, String... dibujos) {
			this.cuantas = cuantas;
			this.dura = dura;
			this.color = color;
			this.dibujos = particulas(dibujos);
			this.icono = Identifier.fromNamespaceAndPath(CalvosCraft.ID, "textures/gui/aura/" + this.name().toLowerCase(Locale.ROOT) + ".png");
		}

		abstract void poner(Suelta s);

		/** @return null si es una que esta versión del modpack no conoce */
		static Aura de(String clave) {
			for (Aura a : values()) {
				if (a.name().equalsIgnoreCase(clave)) {
					return a;
				}
			}
			return null;
		}
	}

	private static final Identifier[] EFECTO = particulas(IntStream.rangeClosed(0, 7).mapToObj(i -> "effect_" + (7 - i)).toArray(String[]::new));

	private Escenario() {
	}

	private static Identifier[] particulas(String... cuales) {
		Identifier[] l = new Identifier[cuales.length];
		for (int i = 0; i < l.length; i++) {
			l[i] = Identifier.withDefaultNamespace("textures/particle/" + cuales[i] + ".png");
		}
		return l;
	}

	/** Una partícula en este momento: cuánto ha vivido, de 0 a 1, y tres números al azar que cambian cada vez que nace de nuevo. */
	private static final class Suelta {
		private final Pintor p;
		private final float x0, y0;
		private final boolean deDelante;
		private Identifier[] dibujos;
		int cual;
		/** La hora, para lo que se mueve todo a la vez. */
		long reloj;
		float vida, a, b, c, x, y;
		boolean delante;

		Suelta(Pintor p, float x0, float y0, boolean deDelante) {
			this.p = p;
			this.x0 = x0;
			this.y0 = y0;
			this.deDelante = deDelante;
		}

		void nacer(Identifier[] dibujos, int cual, int cuantas, int dura, long ahora) {
			long t = ahora + (long) cual * dura / cuantas, vuelta = t / dura;
			this.dibujos = dibujos;
			this.cual = cual;
			this.reloj = ahora;
			this.vida = (t % dura) / (float) dura;
			this.a = azar(cual, vuelta, 1);
			this.b = azar(cual, vuelta, 2);
			this.c = azar(cual, vuelta, 3);
		}

		/** Alrededor del personaje, a esa distancia: lo que queda al otro lado pasa por detrás. */
		void girando(float lejos, float altura) {
			float giro = 2 * (float) Math.PI * this.a + .9F * this.vida, fondo = Mth.sin(giro);
			this.x = MEDIO + lejos * Mth.cos(giro);
			this.y = altura + 2.5F * fondo;
			this.delante = fondo > 0;
		}

		/** En bloques, como en el mundo: a la derecha, hacia arriba desde los pies y hacia quien mira. */
		void en(float lado, float alto, float cerca) {
			this.x = MEDIO + BLOQUE * lado;
			this.y = PIES - BLOQUE * alto + 5 * cerca;
			this.delante = cerca > 0;
		}

		void vuelta(float angulo, float radio, float alto) {
			this.en(radio * Mth.cos(angulo), alto, radio * Mth.sin(angulo));
		}

		float entraYSale(float entra, float sale) {
			return Math.min(1, Math.min(this.vida / entra, (1 - this.vida) / sale));
		}

		/** @param lado en puntos */
		void pintar(int dibujo, float lado, float giro, int color, float opaca) {
			if (this.delante == this.deDelante && lado > .2F && opaca > 0) {
				this.p.particula(this.dibujos[dibujo], 2 * (this.x0 + this.x), 2 * (this.y0 + this.y), 2 * lado * (this.delante ? 1 : .86F), giro, ARGB.color(Math.round(255 * opaca * (this.delante ? 1 : .8F)), color));
			}
		}
	}

	private static float azar(int cual, long vuelta, int n) {
		int h = Mth.murmurHash3Mixer((int) (cual * 73856093L ^ vuelta * 19349663L ^ n * 83492791L));
		return (h & 0xFFFF) / 65536F;
	}

	private static void sueltas(Pintor p, float x0, float y0, Aura aura, boolean delante) {
		long ahora = Util.getMillis();
		Suelta s = new Suelta(p, x0, y0, delante);
		if (aura != null) {
			for (int i = 0; i < aura.cuantas; i++) {
				s.nacer(aura.dibujos, i, aura.cuantas, aura.dura, ahora);
				aura.poner(s);
			}
		}
		// Los remolinos de las pociones: los mismos colores que se ven en el mundo, subiendo desde los pies.
		List<MobEffectInstance> l = Minecraft.getInstance().player.getActiveEffects().stream().filter(MobEffectInstance::isVisible).sorted().toList();
		int cuantas = Math.min(12, 5 * l.size());
		for (int i = 0; i < cuantas; i++) {
			MobEffectInstance e = l.get(i % l.size());
			s.nacer(EFECTO, i, cuantas, 1500, ahora + 400);
			s.girando(7 + 8 * s.b, PIES - 2 - 34 * s.c - 13 * s.vida);
			s.pintar((int) (s.vida * 7.99F), 5.5F, 0, e.getEffect().value().getColor(), (e.isAmbient() ? .45F : .9F) * s.entraYSale(.1F, .25F));
		}
	}

	/** El fondo y lo que pasa por detrás del personaje. */
	static void detras(Recipiente r, Aura aura) {
		Tinte t = r.tinte;
		Pintor p = r.p;
		float x = r.u(X, true), y = r.u(Y, false), w = 2 * ANCHO, h = 2 * ALTO;
		int alto = ARGB.srgbLerp(.12F, t.cabecera, 0xFFFFFFFF), bajo = ARGB.srgbLerp(.45F, t.cabecera2, t.pie2);
		r.caja(X, Y, ANCHO, ALTO, 3.2F, alto, bajo, false);
		p.recortar(x + 1, y + 1, w - 2, h - 2);
		// La ciudad, al fondo: se ve lo justo para que no compita con el personaje. Delante, el suelo.
		float suelo = 2 * (SUELO - Y);
		p.alfa = .62F;
		p.imagenDe("escena/ciudad", x - 556, y + suelo - 71, 780, 72, 0xFFFFFFFF);
		p.alfa = 1;
		p.caja(x, y + suelo, w, h - suelo, 0, ARGB.srgbLerp(.35F, t.pie, t.cabecera2), t.pie2, false);
		p.caja(x, y + suelo, w, 1, 0, ARGB.color(110, t.contorno));
		int luz = aura == null ? t.cielo : ARGB.srgbLerp(.25F, aura.color, t.cielo);
		float pulso = aura == null ? 0 : .5F + .5F * Mth.sin(Util.getMillis() / 900F);
		p.imagenDe("escena/brillo", r.u(MEDIO - 42, true), r.u(CABEZA - 27, false), 168, 156, ARGB.color(aura == null ? 120 : Math.round(140 + 40 * pulso), luz));
		// El suelo, con su luz y la sombra de los pies.
		p.imagenDe("escena/brillo", r.u(MEDIO - 30, true), r.u(PIES - 7.5F, false), 120, 30, ARGB.color(aura == null ? 90 : Math.round(150 + 50 * pulso), luz));
		p.imagenDe("escena/brillo", r.u(MEDIO - 17, true), r.u(PIES - 4, false), 68, 17, 0xB8000000);
		sueltas(p, r.x0, r.y0, aura, false);
		p.sinRecortar();
		r.borde(X, Y, ANCHO, ALTO, 3.2F, .5F, ARGB.color(130, t.contorno));
	}

	/** Lo que pasa por delante y, a sus pies, el título. */
	static void delante(Pintor p, float x0, float y0, Aura aura, VestidorPayload.Pieza titulo) {
		p.recortar(2 * (x0 + X) + 1, 2 * (y0 + Y) + 1, 2 * ANCHO - 2, 2 * ALTO - 2);
		sueltas(p, x0, y0, aura, true);
		p.sinRecortar();
		if (titulo != null) {
			p.contorno("gruesa_13", p.recortar("gruesa_13", titulo.nombre(), 98), 2 * (x0 + MEDIO), 2 * (y0 + Y + ALTO) - 7, 1.25F, 0xFF000000 | titulo.color());
		}
	}
}
