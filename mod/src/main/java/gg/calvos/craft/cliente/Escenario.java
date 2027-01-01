package gg.calvos.craft.cliente;

import gg.calvos.craft.red.VestidorPayload;
import java.util.List;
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
	static final float X = 7.5F, Y = 7.5F, ANCHO = 87, ALTO = 71, MEDIO = X + ANCHO / 2;
	/** La altura de la cabeza y la de los pies. */
	private static final float CABEZA = 20, PIES = 68, SUELO = 62;

	/** Cómo se mueve cada aura. Son las partículas que emite en el mundo (juego/Premios.AURAS): si cambian allí, cambian aquí. */
	enum Aura {
		MUSICA(7, 2400, 0xFF8CF05A, "note") {
			@Override
			void poner(Suelta s) {
				s.girando(12 + 7 * s.b, CABEZA + 6 - 5 * s.c - 17 * s.vida);
				s.x += 2.2F * Mth.sin(s.vida * 6 + s.a * 6);
				s.pintar(0, 7.5F * Math.min(1, s.vida * 7), .22F * Mth.sin(s.vida * 7 + s.b * 6), ARGB.srgbLerp(s.c, 0xFF7BE84A, 0xFFC8FF8A), s.entraYSale(.1F, .35F));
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
		AMOR(6, 2000, 0xFFFF6B7A, "heart") {
			@Override
			void poner(Suelta s) {
				s.girando(11 + 8 * s.b, CABEZA + 8 - 8 * s.c - 12 * s.vida);
				s.pintar(0, 6.5F + 2.5F * s.vida, 0, 0xFFFFFFFF, s.entraYSale(.08F, .3F));
			}
		},
		FUEGO(16, 1050, 0xFFFF9A3C, "flame") {
			@Override
			void poner(Suelta s) {
				s.girando(9 + 7 * s.b, CABEZA + 9 - 11 * s.c - 11 * s.vida);
				s.pintar(0, 6.2F * (1 - .75F * s.vida * s.vida), 0, 0xFFFFFFFF, s.entraYSale(.08F, .12F));
			}
		},
		BRILLO(13, 1700, 0xFFFFF2C4, "glow") {
			@Override
			void poner(Suelta s) {
				s.girando(8 + 17 * s.b, CABEZA - 9 + 36 * s.c - 4 * s.vida);
				s.pintar(0, 7.5F * Mth.sin((float) Math.PI * s.vida), .5F * (s.a - .5F) + s.vida, 0xFFFFF1FF, 1);
			}
		},
		ESTRELLAS(15, 2800, 0xFFE6ECFF, "glitter_7", "glitter_6", "glitter_5", "glitter_4", "glitter_3", "glitter_2", "glitter_1", "glitter_0") {
			@Override
			void poner(Suelta s) {
				s.girando(6 + 8 * s.b + 13 * s.vida, CABEZA + 4 - 12 * s.c - 5 * s.vida);
				s.pintar((int) (s.vida * 7.99F), 6.5F, 0, ARGB.srgbLerp(s.vida, 0xFFFFFFFF, 0xFFF2DEC9), s.entraYSale(.06F, .2F));
			}
		};

		private final int cuantas, dura;
		final int color;
		private final Identifier[] dibujos;

		Aura(int cuantas, int dura, int color, String... dibujos) {
			this.cuantas = cuantas;
			this.dura = dura;
			this.color = color;
			this.dibujos = particulas(dibujos);
		}

		abstract void poner(Suelta s);

		/** El dibujo que la representa, en su casilla. */
		Identifier dibujo() {
			return this.dibujos[0];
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
			float cabe = 92, w = Math.min(cabe, p.mide("gruesa_13", titulo.nombre())) + 12, cx = 2 * (x0 + MEDIO), y = 2 * (y0 + Y + ALTO) - 18;
			p.caja(cx - w / 2, y, w, 15, 7.5F, 0xA6101B3A);
			p.borde(cx - w / 2, y, w, 15, 7.5F, 1, ARGB.color(120, titulo.color()));
			p.centrado("gruesa_13", titulo.nombre(), cx, y + 11.3F, cabe, 0xFF000000 | titulo.color());
		}
	}
}
