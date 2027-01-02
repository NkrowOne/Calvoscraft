package gg.calvos.craft.cliente;

import gg.calvos.craft.CalvosCraft;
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
	private static final float[] ALA_X = {.3F, .5F, .72F, .96F, 1.22F, 1.3F, 1.2F, 1.22F, 1.06F, 1.04F, .86F, .78F, .56F, .38F}, ALA_Y = {1.3F, 1.62F, 1.92F, 2.14F, 2.24F, 2, 1.78F, 1.56F, 1.38F, 1.16F, 1.04F, .84F, .86F, 1.02F};
	/** Para que el dibujo de un solo punto de Minecraft (generic_0), que ocupa el centro del suyo, mida uno nuestro. */
	private static final float PUNTO = 8;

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
				s.en((s.a - .5F) * 2.5F + .2F * Mth.sin(s.vida * 6.5F + s.b * 6), 2.4F - 2.45F * s.vida, 1.6F * (s.c - .5F));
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
		LUCIERNAGAS(14, 4200, 0xFFE6F56B, "generic_0") {
			@Override
			void poner(Suelta s) {
				s.vuelta(s.a * TAU + .6F * Mth.sin(s.vida * 5), .7F + .5F * s.b, .4F + 1.6F * s.c + .15F * Mth.sin(s.vida * 9));
				s.pintar(0, PUNTO * 2.5F, 0, 0xFFF4FF8A, Math.max(0, Mth.sin(s.vida * 3 * TAU)) * s.entraYSale(.1F, .1F));
			}
		},
		RUNAS(30, 1500, 0xFFC9B8FF, "sga_a", "sga_c", "sga_e", "sga_g", "sga_k", "sga_m", "sga_r", "sga_s", "sga_t", "sga_w") {
			@Override
			void poner(Suelta s) {
				s.vuelta(s.a * TAU, 1.15F * (1 - .8F * s.vida * s.vida), .3F + 1.9F * s.vida);
				s.pintar(s.cual % 10, 5.5F, 0, 0xFFD9C8FF, s.entraYSale(.15F, .15F));
			}
		},
		PORTAL(40, 1600, 0xFFC56BFF, "generic_0", "generic_2", "generic_4", "generic_6") {
			@Override
			void poner(Suelta s) {
				s.vuelta(s.a * TAU, 1.3F * (1 - s.vida * s.vida) + .25F, .2F + 1.8F * s.b);
				s.pintar(s.cual % 4, 3 + 5 * s.vida, 0, ARGB.srgbLerp(s.c, 0xFF8B33DE, 0xFFE07BFF), s.entraYSale(.15F, .1F));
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
		TORMENTA(34, 1100, 0xFFA9BEDD, "generic_7", "drip_fall", "glow") {
			@Override
			void poner(Suelta s) {
				if (s.cual < 14) {
					s.vuelta(s.cual * 2.4F, .6F * Mth.sqrt(s.cual / 14F), 2.25F);
					s.pintar(0, 12, 0, s.cual % 2 == 0 ? 0xFFB4C0D4 : 0xFF7C89A3, .95F);
				} else if (s.cual < 30) {
					s.en((s.a - .5F) * 1.3F, 2.1F - 2 * s.vida, s.b - .5F);
					s.pintar(1, 9, 0, 0xFF6AB2FF, s.entraYSale(.05F, .1F));
				} else if (s.reloj % 2600 < 180) {
					s.en(.5F + .1F * (s.cual % 2), 2.05F - .2F * (s.cual - 30), .2F);
					s.pintar(2, 7, 0, 0xFFD8F2FF, 1);
				}
			}
		},
		RAYO(40, 420, 0xFF9BE8FF, "glow", "generic_0") {
			@Override
			void poner(Suelta s) {
				// Cada diez, una descarga que salta en zigzag: comparten los números de la primera.
				int cual = s.cual / 10;
				long hora = s.reloj + cual * 105, vez = hora / 420;
				float a = azar(cual, vez, 4) * TAU, y = .3F + 1.5F * azar(cual, vez, 5), z = .3F + 1.5F * azar(cual, vez, 6), k = s.cual % 10 / 9F, queda = 1 - hora % 420 / 300F;
				s.vuelta(a + 1.7F * k, .58F + s.cual % 2 * .13F, Mth.lerp(k, y, z) + (s.cual % 2 - .5F) * .12F);
				s.pintar(s.cual % 3 == 0 ? 0 : 1, s.cual % 3 == 0 ? 6.5F : PUNTO * 1.7F, 0, 0xFFC8F2FF, Math.max(0, Math.min(1, 2 * queda)));
			}
		},
		PIROTECNIA(64, 2000, 0xFFFF8FA3, "generic_0", "glow") {
			@Override
			void poner(Suelta s) {
				int cual = s.cual / 32, n = s.cual % 32;
				long hora = s.reloj + cual * 1000, vez = hora / 2000;
				float vida = hora % 2000 / 2000F, x = (cual == 0 ? 1 : -1) * (.5F + .35F * azar(cual, vez, 7)), alto = 2.02F + .16F * azar(cual, vez, 8), z = -.45F;
				int color = FIESTA[(int) (azar(cual, vez, 3) * FIESTA.length)];
				if (vida < .22F) {
					// Sube, con su estela.
					float sube = vida / .22F - n * .05F;
					s.en(x, alto * sube, z);
					s.pintar(1, n < 5 && sube > .15F ? 5 - n * .8F : 0, 0, 0xFFFFF1C0, 1 - n * .18F);
					return;
				}
				float q = (vida - .22F) / .78F, sale = 1 - (1 - q) * (1 - q) * (1 - q), r = (n % 3 == 0 ? .27F : .52F) * sale, a = n * TAU / 32;
				s.en(x + r * Mth.cos(a), alto + r * Mth.sin(a) - .22F * q * q, z + .1F * (n % 2));
				s.pintar(n % 4 == 0 ? 1 : 0, n % 4 == 0 ? 5 : PUNTO * 1.7F, 0, n % 3 == 0 ? 0xFFFFF6DC : color, Math.min(1, 2.4F * (1 - q)));
			}
		},
		ARCOIRIS(168, 1400, 0xFFFFD36B, "generic_0") {
			@Override
			void poner(Suelta s) {
				float a = (float) Math.PI * (s.cual / 6 + .5F) / 28, r = 1.25F - .1F * (s.cual % 6);
				s.en(r * Mth.cos(a), .85F + r * Mth.sin(a), -.3F);
				s.pintar(0, PUNTO * 2.1F, 0, IRIS[s.cual % 6], .8F + .2F * Mth.sin(s.reloj / 260F - s.cual / 6 * .4F));
			}
		},
		ALAS(82, 1600, 0xFFBFE4FF, "generic_0") {
			@Override
			void poner(Suelta s) {
				// El borde, con un punto más entre cada dos, y tres plumas blancas desde el hombro.
				int n = s.cual / 2, pluma = n - 28, punta = 4 + 2 * (pluma / 5), otro = n % 2 == 0 ? n / 2 : (n / 2 + 1) % 14;
				float k = (pluma % 5 + .6F) / 5, lado = n < 28 ? (ALA_X[n / 2] + ALA_X[otro]) / 2 : Mth.lerp(k, ALA_X[0], ALA_X[punta]), alto = n < 28 ? (ALA_Y[n / 2] + ALA_Y[otro]) / 2 : Mth.lerp(k, ALA_Y[0], ALA_Y[punta]);
				lado *= .93F + .07F * Mth.sin(s.reloj / 560F);
				s.en(s.cual % 2 == 0 ? lado : -lado, alto - .1F, -.25F - .25F * lado);
				s.pintar(0, PUNTO * (n < 28 ? 2 : 1.6F), 0, n < 28 ? 0xFF8CCBFF : 0xFFF2FAFF, .82F + .18F * Mth.sin(s.reloj / 300F + n * .5F));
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

		/** Si sus partículas son de luz: en grande llevan su resplandor. */
		private boolean luce() {
			return switch (this) {
				case FUEGO, BRILLO, ESTRELLAS, PRIMAVERA, LUCIERNAGAS, RUNAS, PORTAL, ALMAS, RAYO, PIROTECNIA, ALAS -> true;
				default -> false;
			};
		}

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

	private static final Identifier SUELTO = particulas("generic_0")[0];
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
		/** Dónde están sus pies, cuánto mide cada punto y hacia dónde está vuelto, en la pantalla en la que se dibuja. */
		private final float medio, pies, k, coseno, seno;
		private final boolean deDelante;
		/** En grande, las que son de luz llevan su resplandor. */
		private boolean luce;
		private Identifier[] dibujos;
		int cual;
		/** La hora, para lo que se mueve todo a la vez. */
		long reloj;
		float vida, a, b, c, x, y;
		boolean delante;

		Suelta(Pintor p, float medio, float pies, float k, float giro, boolean deDelante) {
			this.p = p;
			this.medio = medio;
			this.pies = pies;
			this.k = k;
			this.coseno = Mth.cos(giro);
			this.seno = Mth.sin(giro);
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
			float fondo = cerca * this.coseno - lado * this.seno;
			this.x = MEDIO + BLOQUE * (lado * this.coseno + cerca * this.seno);
			this.y = PIES - BLOQUE * alto + 5 * fondo;
			this.delante = fondo > 0;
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
				if (this.luce) {
					int halo = Math.round(this.k * (this.dibujos[dibujo].equals(SUELTO) ? 9 : 2.1F * lado));
					this.p.imagenDe("escena/brillo", this.medio + this.k * (this.x - MEDIO) - halo / 2F, this.pies + this.k * (this.y - PIES) - halo / 2F, halo, ARGB.color(Math.round(62 * opaca), color));
				}
				this.p.particula(this.dibujos[dibujo], this.medio + this.k * (this.x - MEDIO), this.pies + this.k * (this.y - PIES), this.k * lado * (this.delante ? 1 : .86F), giro, ARGB.color(Math.round(255 * opaca * (this.delante ? 1 : .8F)), color));
			}
		}
	}

	private static float azar(int cual, long vuelta, int n) {
		int h = Mth.murmurHash3Mixer((int) (cual * 73856093L ^ vuelta * 19349663L ^ n * 83492791L));
		return (h & 0xFFFF) / 65536F;
	}

	private static void emitir(Suelta s, Aura aura, long ahora) {
		s.luce = aura != null && s.k > 3 && aura.luce();
		for (int i = 0; aura != null && i < aura.cuantas; i++) {
			s.nacer(aura.dibujos, i, aura.cuantas, aura.dura, ahora);
			aura.poner(s);
		}
	}

	/**
	 * La mitad de un aura, la de delante o la de detrás del personaje, en cualquier ventana.
	 * @param bloque lo que mide allí un bloque, y giro, lo que se ha vuelto el personaje, en radianes
	 */
	static void aura(Pintor p, Aura aura, float medio, float pies, float bloque, float giro, boolean delante) {
		emitir(new Suelta(p, medio, pies, bloque / BLOQUE, giro, delante), aura, Util.getMillis());
	}

	private static void sueltas(Pintor p, float x0, float y0, Aura aura, boolean delante) {
		long ahora = Util.getMillis();
		Suelta s = new Suelta(p, 2 * (x0 + MEDIO), 2 * (y0 + PIES), 2, 0, delante);
		emitir(s, aura, ahora);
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

	/** Lo que pasa por delante. */
	static void delante(Pintor p, float x0, float y0, Aura aura) {
		p.recortar(2 * (x0 + X) + 1, 2 * (y0 + Y) + 1, 2 * ANCHO - 2, 2 * ALTO - 2);
		sueltas(p, x0, y0, aura, true);
		p.sinRecortar();
	}
}
