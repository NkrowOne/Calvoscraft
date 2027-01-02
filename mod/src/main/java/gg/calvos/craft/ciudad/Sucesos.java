package gg.calvos.craft.ciudad;

import gg.calvos.craft.ciudad.Vecinos.Vecino;
import gg.calvos.craft.juego.Curioseo;
import gg.calvos.craft.juego.Formularios;
import gg.calvos.craft.juego.Pompas;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Lo que hacen los vecinos con lo que ven: lo que le pasa a un jugador ({@link Suceso}), un arma que les apunta y la lluvia. Lo que dicen, en {@link Comentario}.
 * Antes van la música ({@link Oido}) y las conversaciones: quien está en ello no se distrae.
 */
public final class Sucesos {
	/** Desde dónde impone un arma en la mano y desde dónde, una que ya está apuntando. */
	private static final double DE_CERCA = 6, DE_LEJOS = 18;
	/** En tics: lo que se tiene que sostener la mirada, lo que aguanta con las manos en alto antes de hartarse y lo que tarda en volver a asustarse. */
	private static final int SOSTIENE = 20, AGUANTA = 9 * 20, SE_REPONE = 90 * 20;
	private static final List<String> ASUSTADO = List.of("manos", "cubre", "susto", "manos", "tirita"), HARTO = List.of("enfado", "niega", "palma"), ALIVIO = List.of("suspira", "suspira", "palma", "suspira", "encoge"), ENTENDIDO = List.of("asiente", "pulgar", "aplaude");
	private static final List<String> MOJADO = List.of("sacude", "susto", "tapa", "sacude"), HARTO_DE_AGUA = List.of("enfado", "sacude", "niega", "palma"), HA_SIDO = List.of("disimula", "susto", "disimula", "encoge", "risa"), POLLAZO = List.of("risa", "palma", "sacude", "susto"), TARTAZO = List.of("sacude", "palma", "enfado", "risa");
	private static final List<String> QUEJA = List.of("niega", "pena", "palma"), PROTEGE = List.of("cubre", "manos", "tapa"), AVISO = List.of("enfado", "recalca", "niega");
	/** En tics, lo que tarda en olvidar los golpes y lo que pasa entre dos empujones; el golpe en el que llega, y los bloques que echa hacia atrás. */
	private static final int SE_LE_PASA = 20 * 20, OTRO_EMPUJON = 10 * 20, AVISA = 4;
	private static final double EMPUJON = 4;
	private static final int OTRA_BROMA = 20 * 20;
	private static final double SE_APARTA = 7.5, CORRE = 1.9;
	/** Con la lluvia: al notarla, corriendo, a cubierto y cuando escampa. */
	private static final List<String> NOTA = List.of("mira", "palma", "tapa", "niega", "mira"), ESPERA = List.of("tirita", "mira", "encoge", "suspira", "sacude", "asiente"), ESCAMPA = List.of("mira", "suspira", "celebra", "sacude");
	/** Lo cerca que puede estar el siguiente sitio a cubierto, en puntos de la ruta. */
	private static final int OTRO_TRECHO = 20;

	private static final Map<UUID, Map<Suceso, Integer>> ULTIMO = new HashMap<>();
	private static final Map<UUID, Mira> MIRAS = new HashMap<>();
	/** Hasta cuándo no se puede empujar otra vez a cada uno. */
	private static final Map<UUID, Integer> EMPUJADOS = new HashMap<>();

	/** A quién apunta un jugador. */
	private static final class Mira {
		final Vecino a;
		final int desde;
		int ultima;
		boolean nota, harto;

		Mira(Vecino a, int t) {
			this.a = a;
			this.desde = t;
		}
	}

	private Sucesos() {
	}

	static void limpiar() {
		ULTIMO.clear();
		MIRAS.clear();
		EMPUJADOS.clear();
	}

	static void olvidar(UUID id) {
		ULTIMO.remove(id);
		MIRAS.remove(id);
		EMPUJADOS.remove(id);
	}

	// --- Lo que le pasa a un jugador ---------------------------------------------------------------------------------

	public static void pasa(ServerPlayer j, Suceso s) {
		pasa(j, s, j.getEyePosition());
	}

	/** @param donde a lo que miran */
	public static void pasa(ServerPlayer j, Suceso s, Vec3 donde) {
		pasa(j, s, donde, null);
	}

	private static void pasa(ServerPlayer j, Suceso s, Vec3 donde, Vecino salvo) {
		ServerLevel nivel = j.level();
		int t = nivel.getServer().getTickCount();
		Map<Suceso, Integer> suyos = ULTIMO.computeIfAbsent(j.getUUID(), k -> new EnumMap<>(Suceso.class));
		if (j.isSpectator() || j.isInvisible() || t - suyos.getOrDefault(s, -s.descanso) < s.descanso) {
			return;
		}
		List<Vecino> ven = new ArrayList<>(Vecinos.VECINOS.stream().filter(v -> v != salvo && atento(v, nivel, t) && v.libre <= t && lejos(v, j, donde) < s.radio && (seVen(nivel, j, j.getEyePosition(), v) || seVen(nivel, j, donde.add(0, 0.6, 0), v))).toList());
		if (ven.isEmpty()) {
			return;
		}
		suyos.put(s, t);
		ven.sort(Comparator.comparingDouble(v -> lejos(v, j, donde)));
		RandomSource azar = nivel.getRandom();
		List<String> usados = new ArrayList<>();
		List<Vecino> van = new ArrayList<>();
		for (Vecino v : ven.subList(0, Math.min(s.cuantos, ven.size()))) {
			// Siempre hay alguno que va a lo suyo.
			if (!usados.isEmpty() && azar.nextInt(6) == 0) {
				continue;
			}
			String gesto = reparte(v, s, usados, azar);
			usados.add(gesto);
			v.libre = t + s.respiro + azar.nextInt(60);
			v.pendiente = gesto;
			v.dice = null;
			van.add(v);
			v.cuando = t + s.tarda + 2 + azar.nextInt(14);
			v.foco = donde;
			v.aparta = gesto.equals("nariz") ? v.cuando + 90 : 0;
		}
		// Habla uno: el más cercano de los que tenga delante.
		Vecino habla = van.stream().filter(v -> Comentario.aLaVista(j, v)).findFirst().orElse(van.getFirst());
		habla.dice = Comentario.Momento.valueOf(s.name());
		habla.aQuien = j;
	}

	/** Uno que no haya hecho nadie y que no sea el último suyo. Los que salen dos veces en la lista tocan más. */
	private static String reparte(Vecino v, Suceso s, List<String> usados, RandomSource azar) {
		List<String> de = v.voz.musica.equals("baila") ? s.alegres : s.serios;
		List<String> nuevos = de.stream().filter(g -> !g.equals(v.gesto) && !usados.contains(g)).toList();
		if (nuevos.isEmpty()) {
			nuevos = de.stream().filter(g -> !g.equals(v.gesto)).toList();
		}
		return Charla.una(nuevos, azar);
	}

	private static boolean atento(Vecino v, ServerLevel nivel, int t) {
		return v.muneco != null && v.muneco.level() == nivel && v.oye == null && v.habla <= t && v.pendiente == null;
	}

	private static double lejos(Vecino v, ServerPlayer j, Vec3 donde) {
		return Math.sqrt(Math.min(j.distanceToSqr(v.x, v.y, v.z), donde.distanceToSqr(v.x, v.y, v.z)));
	}

	private static boolean seVen(ServerLevel nivel, ServerPlayer j, Vec3 desde, Vecino v) {
		return despejado(nivel, j, desde, new Vec3(v.x, v.y + 1.6, v.z));
	}

	static boolean despejado(ServerLevel nivel, ServerPlayer j, Vec3 desde, Vec3 hasta) {
		return nivel.clip(new ClipContext(desde, hasta, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, j)).getType() == HitResult.Type.MISS;
	}

	/** Cada dos tics, lo que pasa a mitad de un gesto: el dedo llega a la pompa o las manos, a quien le pegaba. */
	static void aMitad(ServerLevel nivel, Vecino v, int t) {
		if (v.pincha > 0 && t >= v.pincha) {
			v.pincha = 0;
			Pompas.pinchar(nivel, new Vec3(v.x, v.y + 2, v.z), 3);
		}
		if (v.empuja > 0 && t >= v.empuja) {
			v.empuja = 0;
			empujar(nivel, v);
		}
	}

	/** Cada dos tics, lo que tenga a medias. @return si está en ello y no debe andar */
	static boolean seguir(ServerLevel nivel, Vecino v, int t) {
		if (v.foco == null) {
			return false;
		}
		if (v.pendiente != null && t >= v.cuando) {
			v.mirarA(v.foco.x, v.foco.z);
			v.aplicar();
			v.gesto = v.pendiente;
			v.pendiente = null;
			v.hacer(nivel, v.gesto);
			v.atento = v.quieto;
			if (v.dice != null && !v.aQuien.isRemoved()) {
				Comentario.de(v.aQuien, v, v.dice, t);
			}
			v.dice = null;
			v.pincha = v.gesto.equals("pincha") ? t + 14 : 0;
		}
		if (v.pendiente == null && v.puesto == null && v.aparta > t && t > v.cuando + 8 && Vecinos.seguir(v, v.foco, SE_APARTA, true)) {
			return true;
		}
		if (v.pendiente == null && v.atento <= t) {
			v.foco = null;
			return false;
		}
		v.mirarA(v.foco.x, v.foco.z);
		v.aplicar();
		return true;
	}

	/** Un gesto ahora mismo, mirando allí. */
	private static void ya(ServerLevel nivel, Vecino v, Vec3 foco, List<String> cuales) {
		v.pendiente = null;
		v.dice = null;
		v.aparta = 0;
		v.foco = foco;
		v.mirarA(foco.x, foco.z);
		v.aplicar();
		Vecinos.dedicar(nivel, v, cuales);
		v.atento = v.quieto;
	}

	// --- Bromas: agua y tartas ------------------------------------------------------------------------------------------

	/** El primer vecino que hay entre esos dos puntos, o null. */
	private static Vecino entre(ServerLevel nivel, Vec3 a, Vec3 b) {
		Vecino el = null;
		double menor = Double.MAX_VALUE;
		for (Vecino v : Vecinos.VECINOS) {
			if (v.muneco == null || v.muneco.level() != nivel) {
				continue;
			}
			AABB caja = new AABB(v.x - 0.45, v.y, v.z - 0.45, v.x + 0.45, v.y + 2, v.z + 0.45);
			double d = caja.contains(a) ? 0 : caja.clip(a, b).map(a::distanceToSqr).orElse(Double.MAX_VALUE);
			if (d < menor) {
				menor = d;
				el = v;
			}
		}
		return el;
	}

	/** Le cae el chorro de una pistola de agua. */
	public static void mojar(ServerPlayer j, Vec3 a, Vec3 b) {
		broma(j, entre(j.level(), a, b), MOJADO, Comentario.Momento.MOJADO);
	}

	/** Le cae una tarta. @return dónde tiene la cara, o null si no le da a nadie */
	public static Vec3 tartazo(ServerPlayer j, Vec3 a, Vec3 b) {
		Vecino v = entre(j.level(), a, b);
		if (v == null) {
			return null;
		}
		broma(j, v, TARTAZO, Comentario.Momento.TARTAZO);
		return new Vec3(v.x, v.y + 1.62, v.z);
	}

	private static void broma(ServerPlayer j, Vecino v, List<String> cuales, Comentario.Momento que) {
		int t = j.level().getServer().getTickCount();
		if (v == null || v.habla > t || t - v.broma < 30) {
			return;
		}
		boolean otra = t - v.broma < OTRA_BROMA;
		v.broma = t;
		ya(j.level(), v, j.getEyePosition(), otra ? HARTO_DE_AGUA : cuales);
		Comentario.de(j, v, otra ? Comentario.Momento.HARTO_BROMA : que, t);
		v.libre = Math.max(v.libre, t + 100);
		pasa(j, Suceso.BURLA, new Vec3(v.x, v.y + 1.6, v.z), v);
	}

	/** Suena un cojín pedorro. Si lo ha pisado un vecino que paseaba, pone cara de no haber sido él. */
	public static void pedo(ServerPlayer j, Vec3 donde) {
		Vecino el = Vecinos.VECINOS.stream().filter(v -> v.muneco != null && v.muneco.level() == j.level() && donde.distanceToSqr(v.x, v.y, v.z) < 0.9 * 0.9).findFirst().orElse(null);
		if (el != null) {
			double a = Math.toRadians(el.giro);
			ya(j.level(), el, new Vec3(el.x - Math.sin(a) * 4, el.y, el.z + Math.cos(a) * 4), HA_SIDO);
			int t = j.level().getServer().getTickCount();
			el.libre = t + 100;
			Comentario.de(j, el, Comentario.Momento.PISA_PEDO, t);
		}
		pasa(j, Suceso.PEDO, donde, el);
	}

	// --- Golpes ------------------------------------------------------------------------------------------------------------

	/** Le han dado un golpe: primero se asusta. Si siguen, quien tiene mal genio avisa y acaba dando un empujón; los demás se protegen y se apartan. */
	static void golpe(ServerPlayer j, Vecino v, int t) {
		v.golpes = t - v.golpe < SE_LE_PASA && j.getUUID().equals(v.pega) ? v.golpes + 1 : 1;
		v.golpe = t;
		v.pega = j.getUUID();
		ServerLevel nivel = j.level();
		if (v.golpes < AVISA && Curioseo.deBroma(j)) {
			ya(nivel, v, j.getEyePosition(), POLLAZO);
		} else if (v.golpes == 1) {
			ya(nivel, v, j.getEyePosition(), List.of("susto"));
		} else if (!v.voz.genio) {
			ya(nivel, v, j.getEyePosition(), v.golpes == 2 ? QUEJA : PROTEGE);
			v.aparta = v.golpes > 2 ? t + 90 : 0;
			v.cuando = t;
		} else if (v.golpes < AVISA) {
			ya(nivel, v, j.getEyePosition(), AVISO);
		} else if (t < v.descansa || t < EMPUJADOS.getOrDefault(j.getUUID(), 0)) {
			ya(nivel, v, j.getEyePosition(), AVISO);
		} else {
			ya(nivel, v, j.getEyePosition(), List.of("empuja"));
			v.empuja = t + 6;
			v.descansa = t + OTRO_EMPUJON;
			EMPUJADOS.put(j.getUUID(), t + OTRO_EMPUJON);
			v.golpes = 1;
			Comentario.de(j, v, Comentario.Momento.EMPUJON, t);
			return;
		}
		Comentario.de(j, v, v.golpes < AVISA && Curioseo.deBroma(j) ? Comentario.Momento.POLLO : v.golpes == 1 ? Comentario.Momento.GOLPE : Comentario.Momento.GOLPES, t);
	}

	/** El empujón, cuando estira los brazos: solo a quien le pega, sin daño y hasta donde haya suelo. */
	private static void empujar(ServerLevel nivel, Vecino v) {
		if (!(nivel.getPlayerByUUID(v.pega) instanceof ServerPlayer j) || j.isPassenger() || j.isSpectator() || j.getAbilities().flying || j.distanceToSqr(v.x, v.y, v.z) > 5 * 5) {
			return;
		}
		Vec3 va = new Vec3(j.getX() - v.x, 0, j.getZ() - v.z);
		va = va.lengthSqr() < 0.01 ? Vec3.directionFromRotation(0, v.giro) : va.normalize();
		double lejos = 0;
		while (lejos < EMPUJON && cabe(nivel, j, va.scale(lejos + 0.5))) {
			lejos += 0.5;
		}
		// Un poco menos de lo que hay libre: si queda poco sitio, solo lo zarandea.
		double fuerza = Math.max(0, lejos - 0.5) / EMPUJON;
		j.setDeltaMovement(va.scale(0.78 * fuerza).add(0, fuerza > 0 ? 0.28 : 0, 0));
		j.syncVelocity = true;
		nivel.playSound(null, j.getX(), j.getY(), j.getZ(), SoundEvents.PLAYER_ATTACK_KNOCKBACK, SoundSource.NEUTRAL, 0.8F, 0.9F);
		nivel.sendParticles(ParticleTypes.POOF, j.getX() - va.x * 0.4, j.getY() + 1.1, j.getZ() - va.z * 0.4, 6, 0.15, 0.2, 0.15, 0.03);
	}

	/** Si el jugador cabe ahí, hay suelo debajo y no es agua ni lava. */
	private static boolean cabe(ServerLevel nivel, ServerPlayer j, Vec3 mas) {
		AABB caja = j.getBoundingBox().move(mas);
		BlockPos pies = BlockPos.containing(j.position().add(mas)), abajo = pies.below();
		return nivel.noCollision(j, caja.contract(0, 0.01, 0).move(0, 0.01, 0)) && !nivel.noCollision(j, caja.move(0, -1.1, 0)) && nivel.getFluidState(pies).isEmpty() && nivel.getFluidState(abajo).isEmpty();
	}

	// --- Un arma -----------------------------------------------------------------------------------------------------------

	/**
	 * Cada diez tics. Levanta las manos o se agacha, se harta si no se la quitan de encima y respira cuando la baja. A quien vende armas no le asusta una: le da el visto bueno.
	 *
	 * @param arma si lleva una en la mano @param apunta si la tiene tensa: se nota antes y desde más lejos
	 */
	public static void apuntar(ServerPlayer j, boolean arma, boolean apunta) {
		ServerLevel nivel = j.level();
		int t = nivel.getServer().getTickCount();
		Mira m = MIRAS.get(j.getUUID());
		Vecino a = null;
		if (arma && !Formularios.ocupado(j)) {
			Vec3 ojos = j.getEyePosition();
			a = entre(nivel, ojos, ojos.add(j.getLookAngle().scale(apunta ? DE_LEJOS : DE_CERCA)));
			a = a != null && seVen(nivel, j, ojos, a) ? a : null;
		}
		if (m != null && a != m.a && (a != null || t - m.ultima >= 15)) {
			MIRAS.remove(j.getUUID());
			if (m.nota && atento(m.a, nivel, t)) {
				ya(nivel, m.a, j.getEyePosition(), ALIVIO);
				Comentario.de(j, m.a, Comentario.Momento.ARMA_ALIVIO, t);
			}
			m = null;
		}
		if (a == null) {
			return;
		}
		if (m == null) {
			m = new Mira(a, t);
			MIRAS.put(j.getUUID(), m);
		}
		m.ultima = t;
		if (!atento(a, nivel, t) || !m.nota && (t < a.valor || !apunta && t - m.desde < SOSTIENE)) {
			return;
		}
		boolean entiende = a.voz.puesto != null && (a.voz.puesto.equals("armeria") || a.voz.puesto.equals("arsenal") || a.voz.puesto.equals("taller"));
		if (!m.nota) {
			a.valor = t + SE_REPONE;
			ya(nivel, a, j.getEyePosition(), entiende ? ENTENDIDO : ASUSTADO);
			m.nota = !entiende;
			Comentario.de(j, a, entiende ? Comentario.Momento.ARMA_GUSTA : Comentario.Momento.ARMA, t);
			return;
		}
		if (!a.reaccion.ocupada() && !m.harto) {
			m.harto = t - m.desde > AGUANTA;
			ya(nivel, a, j.getEyePosition(), m.harto ? HARTO : ASUSTADO);
			if (m.harto) {
				Comentario.de(j, a, Comentario.Momento.ARMA_HARTO, t);
			}
		}
	}

	// --- La lluvia ---------------------------------------------------------------------------------------------------------

	/** Quien pasea y se moja corre hasta el siguiente sitio a cubierto, espera un rato y sigue a la carrera hasta otro. @return si está en ello y no debe andar */
	static boolean llover(ServerLevel nivel, Vecino v, int t) {
		RandomSource azar = nivel.getRandom();
		if (!nivel.isRaining()) {
			if (v.lluvia) {
				v.lluvia = false;
				v.refugio = -1;
				v.pendiente = Charla.una(ESCAMPA, azar);
				v.cuando = t + azar.nextInt(50);
				v.foco = new Vec3(v.x - Math.sin(Math.toRadians(v.giro)) * 4, v.y, v.z + Math.cos(Math.toRadians(v.giro)) * 4);
			}
			return false;
		}
		if (!v.lluvia) {
			if (!moja(nivel, v.x, v.y, v.z)) {
				return false;
			}
			v.lluvia = true;
			v.escampa = 0;
			v.refugio = buscar(nivel, v, 1);
			Vecinos.dedicar(nivel, v, NOTA);
			Comentario.alDeAlLado(nivel, v, Comentario.Momento.LLUVIA, t);
			return true;
		}
		if (v.escampa > t) {
			if (t > v.quieto && azar.nextInt(70) == 0) {
				Vecinos.dedicar(nivel, v, ESPERA);
			}
			return true;
		}
		if (v.escampa > 0) {
			v.escampa = 0;
			v.refugio = buscar(nivel, v, OTRO_TRECHO);
		}
		if (!v.reaccion.ocupada() && moja(nivel, v.x, v.y, v.z) && azar.nextInt(12) == 0) {
			v.hacer(nivel, "tapa");
		} else if (v.reaccion.ocupada() && !v.reaccion.hace("tapa")) {
			return true; // Primero termina de mirar al cielo.
		}
		int n = v.ruta.length, hacia = v.voz.sentido;
		if (v.refugio >= 0) {
			double falta = ((v.refugio - v.en) % n + n) % n;
			hacia = falta <= n / 2.0 ? 1 : -1;
			if (Math.min(falta, n - falta) <= Vecinos.PASO * CORRE) {
				v.en = v.refugio;
				v.colocar();
				v.aplicar();
				v.escampa = t + 300 + azar.nextInt(500);
				v.hacer(nivel, azar.nextInt(3) == 0 ? "suspira" : "sacude");
				return true;
			}
		}
		v.en = (v.en + Vecinos.PASO * CORRE * hacia + n) % n;
		v.colocar();
		v.giro += hacia == v.voz.sentido ? 0 : 180;
		v.aplicar();
		return true;
	}

	private static boolean moja(ServerLevel nivel, double x, double y, double z) {
		return nivel.isRainingAt(BlockPos.containing(x, y + 1.5, z));
	}

	/** El punto a cubierto más cercano de su ruta, sin contar los primeros; -1 si no hay ninguno. */
	private static int buscar(ServerLevel nivel, Vecino v, int desde) {
		int n = v.ruta.length, aqui = (int) v.en;
		for (int k = desde; k <= n / 2; k++) {
			for (int lado : new int[] {v.voz.sentido, -v.voz.sentido}) {
				if (!cubierto(nivel, v, aqui + lado * k)) {
					continue;
				}
				// Un poco más adentro, para no quedarse en el borde.
				int mas = 1 + nivel.getRandom().nextInt(3);
				while (mas > 0 && !cubierto(nivel, v, aqui + lado * (k + mas))) {
					mas--;
				}
				return Math.floorMod(aqui + lado * (k + mas), n);
			}
		}
		return desde > 1 && cubierto(nivel, v, aqui) ? aqui : -1;
	}

	private static boolean cubierto(ServerLevel nivel, Vecino v, int punto) {
		double[] p = v.ruta[Math.floorMod(punto, v.ruta.length)];
		return nivel.isLoaded(BlockPos.containing(p[0], p[1], p[2])) && !moja(nivel, p[0], p[1], p[2]);
	}
}
