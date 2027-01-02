package gg.calvos.craft.juego;

import gg.calvos.craft.Bedrock;
import gg.calvos.craft.juego.Premios.Aura;
import gg.calvos.craft.juego.Premios.Rareza;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.TrailParticleOption;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/**
 * Las auras: qué forma tiene cada una y cómo se mueve. Son partículas de Minecraft, así que se ven sin el modpack y en Bedrock.
 * Si cambia una, también su dibujo (herramientas/auras.py) y cómo se ve en el inventario (cliente/Escenario.java).
 */
public final class Auras {
	/** A cuántos bloques se ven y cuántas ve cada jugador a la vez, las más cercanas: en una fiesta con treinta personas, el trabajo de su equipo no crece. */
	private static final double LEJOS = 24;
	private static final int A_LA_VEZ = 8;
	private static final int[] IRIS = {0xFF4B4B, 0xFFA63D, 0xFFE94D, 0x5BE36B, 0x4DB8FF, 0xB070FF}, FIESTA = {0xFF5A6E, 0xFFC83C, 0x5AD1FF, 0x8CF06E, 0xD98CFF};
	/** El borde de una de las alas: a un lado y de alto, desde el hombro. */
	private static final double[][] ALA = {
		{.3, 1.3}, {.5, 1.62}, {.72, 1.92}, {.96, 2.14}, {1.22, 2.24}, {1.3, 2.0}, {1.2, 1.78}, {1.22, 1.56}, {1.06, 1.38}, {1.04, 1.16}, {.86, 1.04}, {.78, .84}, {.56, .86}, {.38, 1.02}
	};

	/** Lo que emite en cada tick. */
	interface Efecto {
		void emitir(Pincel p, int t);
	}

	/** Las que se compran con monedas en «Mi colección». */
	static final List<Aura> TIENDA = List.of(
		new Aura("otono", "Otoño", Rareza.MECHON, 0xFFA24D, 1000, "Hojas rojas, naranjas y amarillas giran a tu alrededor.", Auras::otono),
		new Aura("nevada", "Nevada", Rareza.MECHON, 0xDDF1FF, 1000, "Nieva solo sobre ti.", Auras::nevada),
		new Aura("primavera", "Primavera", Rareza.MECHON, 0x8CF06E, 1500, "Brotes verdes nacen donde pisas.", Auras::primavera),
		new Aura("luciernagas", "Luciérnagas", Rareza.MECHON, 0xE6F56B, 1500, "Luciérnagas que se encienden y se apagan cerca de ti.", Auras::luciernagas),
		new Aura("runas", "Runas", Rareza.MELENA, 0xC9B8FF, 2500, "Letras antiguas suben desde el suelo hasta tu cabeza.", Auras::runas),
		new Aura("portal", "Portal", Rareza.MELENA, 0xC56BFF, 2500, "La energía de un portal vuela hacia ti.", Auras::portal),
		new Aura("almas", "Fuego azul", Rareza.MELENA, 0x5FE3F0, 4000, "Dos espirales de fuego azul te recorren de los pies a la cabeza.", Auras::almas),
		new Aura("tormenta", "Tormenta", Rareza.MELENA, 0xA9BEDD, 4000, "Una nube con lluvia y chispas te sigue.", Auras::tormenta),
		new Aura("rayo", "Electricidad", Rareza.MELENA, 0x9BE8FF, 6000, "Descargas eléctricas saltan por tu cuerpo.", Auras::rayo),
		new Aura("pirotecnia", "Pirotecnia", Rareza.CALVA, 0xFF8FA3, 8000, "Fuegos artificiales de colores estallan sobre tu cabeza.", Auras::pirotecnia),
		new Aura("arcoiris", "Arcoíris", Rareza.CALVA, 0xFFD36B, 10000, "Un arcoíris se dibuja a tu espalda.", Auras::arcoiris),
		new Aura("alas", "Alas de luz", Rareza.CALVA, 0xBFE4FF, 12000, "Dos alas de luz se abren a tu espalda.", Auras::alas)
	);

	/** Las pestañas de «Mi colección», de seis en seis. */
	static final Map<String, List<Aura>> FAMILIAS = familias();

	private Auras() {
	}

	private static Map<String, List<Aura>> familias() {
		Map<String, List<Aura>> m = new LinkedHashMap<>();
		m.put("Naturaleza", claves("petalos", "otono", "nevada", "primavera", "luciernagas", "tormenta"));
		m.put("Luz y fuego", claves("fuego", "almas", "brillo", "estrellas", "rayo", "pirotecnia"));
		m.put("Fantasía", claves("musica", "amor", "runas", "portal", "arcoiris", "alas"));
		return m;
	}

	private static List<Aura> claves(String... cuales) {
		return Stream.of(cuales).map(Auras::de).toList();
	}

	/** @return null si no existe */
	static Aura de(String clave) {
		return Stream.of(Premios.AURAS, TIENDA, List.of(Rango.AURA)).flatMap(List::stream).filter(a -> a.clave().equals(clave)).findFirst().orElse(null);
	}

	/** La paga y se la pone. @return falso si no le llega o ya la tenía */
	static boolean comprar(UUID id, Aura a) {
		if (Parcelas.cuenta(id).auras.contains(a.clave()) || !Parcelas.pagar(id, a.precio(), "Auras")) {
			return false;
		}
		Parcelas.cambiar(id, c -> {
			c.auras.add(a.clave());
			c.aura = a.clave();
		});
		return true;
	}

	// --- Quién la ve ------------------------------------------------------------------------------------------

	/** @param oculta quien no debe enseñarla ahora */
	static void tick(MinecraftServer servidor, Predicate<ServerPlayer> oculta) {
		Map<ServerPlayer, Aura> llevan = new HashMap<>();
		for (ServerPlayer j : servidor.getPlayerList().getPlayers()) {
			String clave = Parcelas.cuenta(j.getUUID()).aura;
			Aura a = clave == null ? null : de(clave);
			if (a != null && !oculta.test(j)) {
				llevan.put(j, a);
			}
		}
		if (llevan.isEmpty()) {
			return;
		}
		Map<ServerPlayer, List<ServerPlayer>> ven = new HashMap<>();
		for (ServerPlayer v : servidor.getPlayerList().getPlayers()) {
			llevan.keySet().stream().filter(j -> j.level() == v.level() && j.distanceToSqr(v) < LEJOS * LEJOS)
				.sorted(Comparator.comparingDouble(j -> j.distanceToSqr(v))).limit(A_LA_VEZ).forEach(j -> ven.computeIfAbsent(j, x -> new ArrayList<>()).add(v));
		}
		// Cada uno a su ritmo: si no, las de todos latirían a la vez.
		ven.forEach((j, l) -> llevan.get(j).efecto().emitir(new Pincel(j, l), servidor.getTickCount() + (j.getUUID().hashCode() & 0x3FF)));
	}

	/** Dibuja alrededor de un jugador: a su derecha, hacia arriba desde los pies y hacia delante, en bloques. */
	static final class Pincel {
		private static final Map<UUID, Integer> TURNO = new HashMap<>();
		final ServerPlayer j;
		final RandomSource azar;
		private final List<ServerPlayer> ven;
		private final double sen, cos;

		Pincel(ServerPlayer j, List<ServerPlayer> ven) {
			this.j = j;
			this.ven = ven;
			this.azar = j.getRandom();
			double a = Math.toRadians(j.getVisualRotationYInDegrees());
			this.sen = Math.sin(a);
			this.cos = Math.cos(a);
		}

		double suelto(double mas) {
			return (this.azar.nextDouble() * 2 - 1) * mas;
		}

		Vec3 sitio(double lado, double alto, double delante) {
			return new Vec3(this.j.getX() - lado * this.cos - delante * this.sen, this.j.getY() + alto, this.j.getZ() - lado * this.sen + delante * this.cos);
		}

		void punto(ParticleOptions que, double lado, double alto, double delante) {
			this.punto(que, lado, alto, delante, 0, 0, 0);
		}

		/** Con una velocidad, en los ejes del mundo; en algunas partículas es otra cosa: el color de una nota o de dónde viene. */
		void punto(ParticleOptions que, double lado, double alto, double delante, double vx, double vy, double vz) {
			this.punto(s -> que, que == ParticleTypes.PORTAL ? 6 : 2, lado, alto, delante, vx, vy, vz);
		}

		/** Un punto de luz que no se suelta: dura lo que se pide y acompaña al jugador si anda. Con ellos se dibujan figuras. */
		void luz(int color, int dura, double lado, double alto, double delante) {
			Vec3 paso = this.j.getKnownMovement().horizontal();
			// Andando duran menos: si gira, no se queda atrás media figura.
			int ticks = paso.lengthSqr() > .002 ? Math.min(dura, 14) : dura;
			this.punto(s -> new TrailParticleOption(s.add(paso.scale(ticks)), color, ticks), 2, lado, alto, delante, 0, 0, 0);
		}

		private void punto(Function<Vec3, ParticleOptions> que, int deCada, double lado, double alto, double delante, double vx, double vy, double vz) {
			ServerLevel nivel = (ServerLevel) this.j.level();
			// En Bedrock cada una es mayor y dura más: con la mitad basta.
			boolean toca = TURNO.merge(this.j.getUUID(), 1, (a, b) -> (a + b) % 1024) % deCada == 0;
			for (ServerPlayer v : this.ven) {
				boolean bedrock = Bedrock.es(v);
				if (bedrock && !toca) {
					continue;
				}
				double d = delante;
				if (v == this.j) {
					// A quien la lleva no le pasa por delante de los ojos: un pétalo tan cerca le taparía la pantalla.
					if (alto > .9 && delante > -.15) {
						continue;
					}
					d = bedrock ? -Math.abs(delante) - 1.6 : delante;
				}
				Vec3 s = this.sitio(lado, alto, d);
				nivel.sendParticles(v, que.apply(s), false, false, s.x, s.y, s.z, 0, vx, vy, vz, 1);
			}
		}

		/** En un círculo a su alrededor, que no gira con él. */
		void vuelta(ParticleOptions que, double angulo, double radio, double alto, double vy) {
			double a = angulo - Math.toRadians(this.j.getVisualRotationYInDegrees());
			this.punto(que, radio * Math.cos(a), alto, radio * Math.sin(a), 0, vy, 0);
		}
	}

	public static void olvidar(UUID id) {
		Pincel.TURNO.remove(id);
	}

	// --- Las de la Calvomática y la del último rango -------------------------------------------------------------

	/** Notas de todos los colores que suben en espiral. */
	static void melodia(Pincel p, int t) {
		if (t % 2 == 0) {
			double a = t * .16 + (t % 4 == 0 ? 0 : Math.PI) - Math.toRadians(p.j.getVisualRotationYInDegrees());
			p.punto(ParticleTypes.NOTE, .8 * Math.cos(a), 1.35 + .55 * Math.sin(t * .05), .8 * Math.sin(a), t / 2 % 25 / 24.0, 0, 0);
		}
	}

	static void cerezo(Pincel p, int t) {
		if (t % 2 == 0) {
			p.punto(ParticleTypes.CHERRY_LEAVES, p.suelto(.9), 2.5 + p.suelto(.2), p.suelto(.9));
		}
	}

	/** Dos latidos seguidos y una pausa. */
	static void corazones(Pincel p, int t) {
		int n = t % 18;
		if (n == 0 || n == 5) {
			double alto = n == 0 ? 1.75 : 2.05, lejos = n == 0 ? .6 : .42;
			p.punto(ParticleTypes.HEART, lejos, alto, -.2);
			p.punto(ParticleTypes.HEART, -lejos, alto, -.2);
		}
	}

	/** Un círculo de fuego a los pies. */
	static void llamas(Pincel p, int t) {
		p.vuelta(t % 2 == 0 ? ParticleTypes.FLAME : ParticleTypes.SMALL_FLAME, t * .62, .8 + p.suelto(.05), .08, .02 + .025 * p.azar.nextDouble());
	}

	/** Brillos dorados por todo el cuerpo. */
	static void destellos(Pincel p, int t) {
		p.vuelta(t % 3 == 0 ? ParticleTypes.WAX_OFF : ParticleTypes.WAX_ON, p.azar.nextDouble() * Math.TAU, .5 + .15 * p.azar.nextDouble(), .2 + 1.8 * p.azar.nextDouble(), 0);
	}

	/** Dos estrellas en órbita, con su estela, en un anillo inclinado. */
	static void estrellas(Pincel p, int t) {
		if (t % 2 == 0) {
			double a = t * .13 + (t % 4 == 0 ? 0 : Math.PI);
			p.vuelta(ParticleTypes.END_ROD, a, 1.05, 1.15 + .45 * Math.sin(a), 0);
		}
	}

	// --- Las de la tienda ---------------------------------------------------------------------------------------

	private static void otono(Pincel p, int t) {
		if (t % 3 == 0) {
			ParticleOptions hoja = t % 9 == 0 ? ParticleTypes.RED_POPLAR_LEAVES : t % 9 == 3 ? ParticleTypes.ORANGE_POPLAR_LEAVES : ParticleTypes.YELLOW_POPLAR_LEAVES;
			p.vuelta(hoja, t * .21, 1.1, 1.1 + .9 * Math.abs(Math.sin(t * .04)), 0);
		}
	}

	private static void nevada(Pincel p, int t) {
		if (t % 2 == 0) {
			p.punto(ParticleTypes.SNOWFLAKE, p.suelto(.9), 2.7, p.suelto(.9), 0, -.06, 0);
		}
	}

	/** Al andar, detrás de cada pie; parado, en un círculo que brota despacio. */
	private static void primavera(Pincel p, int t) {
		if (!p.j.onGround()) {
			return;
		}
		if (p.j.getKnownMovement().horizontalDistanceSqr() > .002) {
			if (t % 2 == 0) {
				p.punto(ParticleTypes.HAPPY_VILLAGER, (t % 4 == 0 ? .18 : -.18) + p.suelto(.08), .12 + .15 * p.azar.nextDouble(), -.25);
			}
		} else if (t % 4 == 0) {
			p.vuelta(ParticleTypes.HAPPY_VILLAGER, t * .6, .35 + t % 80 / 80.0 * .6, .12, 0);
		}
	}

	private static void luciernagas(Pincel p, int t) {
		if (t % 2 == 0) {
			double a = p.azar.nextDouble() * Math.TAU, r = .6 + .7 * p.azar.nextDouble(), alto = .3 + 1.9 * p.azar.nextDouble();
			p.luz(0xE8F24A, 24, r * Math.cos(a), alto, r * Math.sin(a));
			if (t % 8 == 0) {
				p.vuelta(ParticleTypes.FIREFLY, a + 2, r, alto, 0);
			}
		}
	}

	private static void runas(Pincel p, int t) {
		for (int i = 0; i < 3; i++) {
			double a = t * .37 + Math.TAU / 3 * i;
			p.punto(ParticleTypes.ENCHANT, p.suelto(.15), 2.15, -.2 + p.suelto(.15), 1.25 * Math.cos(a), -1.6, 1.25 * Math.sin(a));
		}
	}

	private static void portal(Pincel p, int t) {
		for (int i = 0; i < 2; i++) {
			double a = p.azar.nextDouble() * Math.TAU;
			p.punto(ParticleTypes.PORTAL, p.suelto(.2), .3 + 1.5 * p.azar.nextDouble(), -.16 + p.suelto(.2), 1.3 * Math.cos(a), p.suelto(.5), 1.3 * Math.sin(a));
		}
	}

	private static void almas(Pincel p, int t) {
		if (t % 2 == 0) {
			double sube = t / 2 % 22 / 22.0;
			p.vuelta(ParticleTypes.SOUL_FIRE_FLAME, t * .2, .75, .1 + 2 * sube, 0);
			p.vuelta(ParticleTypes.SOUL_FIRE_FLAME, t * .2 + Math.PI, .75, .1 + 2 * sube, 0);
		}
	}

	private static final List<ParticleOptions> NUBE = IntStream.of(0xC3CEE0, 0x9AA8C2, 0x7785A0).mapToObj(c -> (ParticleOptions) new DustParticleOptions(c, 3.4F)).toList();

	private static void tormenta(Pincel p, int t) {
		for (int i = 0; i < 2; i++) {
			double a = p.azar.nextDouble() * Math.TAU, r = .7 * Math.sqrt(p.azar.nextDouble());
			p.punto(NUBE.get((t + i) % NUBE.size()), r * Math.cos(a), 2.7 + .22 * (1 - r) + p.suelto(.05), r * Math.sin(a) - .15);
		}
		if (t % 2 == 0) {
			p.vuelta(ParticleTypes.FALLING_WATER, p.azar.nextDouble() * Math.TAU, .65 * Math.sqrt(p.azar.nextDouble()), 2.6, 0);
		}
		if (t % 50 == 0) {
			double lado = .5 * Math.sin(t * .7);
			for (int i = 0; i < 7; i++) {
				p.luz(0xFFE36B, 7, lado + (i % 2 == 0 ? .1 : -.1), 2.5 - .2 * i, -.45);
			}
		}
	}

	/** Una descarga en zigzag entre dos puntos del cuerpo. */
	private static void rayo(Pincel p, int t) {
		if (t % 4 != 0) {
			return;
		}
		double a = p.azar.nextDouble() * Math.TAU, gira = .8 + p.azar.nextDouble(), y = .3 + 1.6 * p.azar.nextDouble(), z = .3 + 1.6 * p.azar.nextDouble();
		for (int i = 0; i < 12; i++) {
			double k = i / 11.0, b = a + gira * k, r = .55 + (i % 2) * .14;
			p.luz(i % 3 == 0 ? 0xFFFFFF : 0x7FDFFF, 8, r * Math.cos(b), Mth.lerp(k, y, z) + (i % 2) * .12, r * Math.sin(b));
		}
	}

	/** Cada dos segundos, una esfera de chispas de un color. */
	private static void pirotecnia(Pincel p, int t) {
		int n = t % 40;
		if (n > 0 && n < 9 && n % 2 == 0) {
			p.punto(ParticleTypes.FIREWORK, 0, 1.9 + .13 * n, -.35);
		}
		if (n != 10) {
			return;
		}
		int color = FIESTA[t / 40 % FIESTA.length], cuantas = 36;
		for (int i = 0; i < cuantas; i++) {
			double y = 1 - 2 * (i + .5) / cuantas, r = Math.sqrt(1 - y * y), a = i * 2.39996;
			Vec3 hasta = p.sitio(.9 * r * Math.cos(a), 3.2 + .8 * y, -.35 + .9 * r * Math.sin(a));
			p.punto(new TrailParticleOption(hasta, color, 16 + p.azar.nextInt(10)), .15 * r * Math.cos(a), 3.2, -.35);
		}
	}

	/** Lo recorre de lado a lado, todas las bandas a la vez; cuando vuelve a empezar, lo primero sigue encendido. */
	private static void arcoiris(Pincel p, int t) {
		double a = Math.PI * (t / 2 * 7 % 20 + .5) / 20;
		for (int i = t % 2; i < IRIS.length; i += 2) {
			double r = 1.3 - .11 * i;
			p.luz(IRIS[i], 40, r * Math.cos(a), .95 + r * Math.sin(a), -.45);
		}
	}

	/** Las dos a la vez: el borde, punto a punto, y tres plumas blancas desde el hombro. Se abren y se cierran despacio. */
	private static void alas(Pincel p, int t) {
		double abre = .85 + .15 * Math.sin(t * .09), u = t * 5 % 28 / 2.0, k = (t % 4 + 1) / 5.0;
		double[] a = ALA[(int) u], b = ALA[((int) u + 1) % ALA.length], punta = ALA[4 + 2 * (t / 4 % 3)], hombro = ALA[0];
		pluma(p, 0x8CCBFF, 28, abre, Mth.lerp(u % 1, a[0], b[0]), Mth.lerp(u % 1, a[1], b[1]));
		pluma(p, 0xF2FAFF, 14, abre, Mth.lerp(k, hombro[0], punta[0]), Mth.lerp(k, hombro[1], punta[1]));
	}

	private static void pluma(Pincel p, int color, int dura, double abre, double lado, double alto) {
		p.luz(color, dura, lado * abre, alto, -.3 - .25 * lado);
		p.luz(color, dura, -lado * abre, alto, -.3 - .25 * lado);
	}
}
