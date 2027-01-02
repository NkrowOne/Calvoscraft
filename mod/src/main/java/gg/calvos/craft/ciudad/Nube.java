package gg.calvos.craft.ciudad;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** El gato blanco de Ivy: la sigue, se sienta a su lado, se duerme si no hay nadie y se deja acariciar con un clic. Su figura y sus movimientos salen de herramientas/criaturas/nube.py. */
final class Nube {
	/** Lo que avanza en un tic cuando se queda atrás: al trote. */
	private static final double PRISA = 0.14;
	/** Lo que se aparta de Ivy al pasar a su lado. */
	private static final double RODEA = 0.75;
	/** Si es Ivy quien se le echa encima, se aparta hasta aquí, y lo que se aparta en un tic. */
	private static final double APARTA = 0.68, DE_LADO = 0.07;
	private static final double CERCA = 9;
	/** Lo que tarda en dormirse si nadie se acerca. */
	private static final int SUENO = 8 * 20;
	/** Los grados que gira en un tic: parada, a pasitos; andando, lo que pida la curva. */
	private static final float EN_EL_SITIO = 6.5F, EN_MARCHA = 11;
	/** Sentada sigue a la gente con la cabeza. Si se le va más allá de esos grados, se levanta y se gira. */
	private static final float CUELLO = 50;
	private static final float NOMBRE = 1.05F;
	private static final SoundEvent RONRONEO = SoundEvent.createVariableRangeEvent(Identifier.withDefaultNamespace("entity.cat.purr"));

	private static Criatura gato;
	private static Globo rotulo;
	private static double x, y, z, va;
	private static float giro;
	private static double quiereX, quiereZ, ivyX, ivyZ;
	private static float miraIvy;
	private static boolean camina, gira;
	private static int saltaHasta;
	/** Hasta cuándo dura lo que hace una sola vez. */
	private static int ocupada;
	private static int visto;
	private static int caricia;

	private Nube() {
	}

	static void aparecer(ServerLevel nivel, double x, double y, double z, float haciaDonde) {
		quitar();
		Nube.x = quiereX = x;
		Nube.y = y;
		Nube.z = quiereZ = z;
		giro = miraIvy = haciaDonde;
		camina = gira = false;
		va = 0;
		saltaHasta = caricia = ocupada = 0;
		visto = nivel.getServer().getTickCount();
		gato = new Criatura(nivel, "nube", Vida.VECINO, x, y, z, giro);
		gato.hacer("sienta", 1);
		rotulo = Globo.nombre(nivel, "Nube", 0xFFFFFF, NOMBRE, true).poner(nivel, x, y, z);
		rotulo.piezas().forEach(gato::montar);
	}

	static void quitar() {
		if (gato != null) {
			rotulo.quitar();
			gato.quitar();
			gato = null;
		}
	}

	/** Si debería estar y se la ha llevado el juego. */
	static boolean perdida() {
		return gato != null && !gato.viva();
	}

	static Vec3 donde() {
		return gato != null ? new Vec3(x, y, z) : Ivy.donde();
	}

	/** El sitio que le toca al lado de Ivy, dónde está ella y hacia dónde mira. */
	static void seguir(double quiereX, double quiereZ, double ivyX, double ivyZ, float miraIvy) {
		Nube.quiereX = quiereX;
		Nube.quiereZ = quiereZ;
		Nube.ivyX = ivyX;
		Nube.ivyZ = ivyZ;
		Nube.miraIvy = miraIvy;
	}

	/** Cada tic. */
	static void tick(ServerLevel nivel, int t) {
		if (gato == null || perdida()) {
			return;
		}
		boolean dormia = "duerme".equals(gato.haciendo());
		double dx = quiereX - x, dz = quiereZ - z, falta = Math.sqrt(dx * dx + dz * dz);
		// Un gato no se levanta por medio palmo.
		camina = falta > (camina ? 0.06 : 0.7);
		if (camina) {
			visto = t;
		} else {
			va = 0;
			atender(nivel, t);
		}
		if (dormia && (camina || t - visto <= SUENO) && saltaHasta <= t) {
			unaVez("estira", t);
		}
		if (camina && ocupada <= t) {
			// Ivy avanza a zancadas: la sigue sin tirones, más deprisa cuanto más lejos. Si la tiene en medio, la rodea.
			double u = Math.clamp(((ivyX - x) * dx + (ivyZ - z) * dz) / (falta * falta), 0, 1), ax = x + dx * u - ivyX, az = z + dz * u - ivyZ, pasa = Math.sqrt(ax * ax + az * az);
			if (u > 0 && u < 1 && pasa < RODEA && pasa > 1e-3) {
				dx = ivyX + ax / pasa * RODEA * 1.3 - x;
				dz = ivyZ + az / pasa * RODEA * 1.3 - z;
			}
			double tramo = Math.sqrt(dx * dx + dz * dz);
			float torcida = girar((float) Math.toDegrees(Math.atan2(-dx, dz)), EN_MARCHA);
			va += (Math.min(PRISA, 0.09 * falta) * Math.max(0, Mth.cos(torcida * Mth.DEG_TO_RAD)) - va) * 0.2;
			double avance = va < tramo ? va / tramo : 1;
			x += dx * avance;
			z += dz * avance;
		}
		double deIvyX = x - ivyX, deIvyZ = z - ivyZ, hueco = Math.sqrt(deIvyX * deIvyX + deIvyZ * deIvyZ);
		if (hueco < APARTA && hueco > 1e-3) {
			double cuanto = Math.min(DE_LADO, APARTA - hueco) / hueco;
			x += deIvyX * cuanto;
			z += deIvyZ * cuanto;
		}
		if (ocupada <= t) {
			gato.hacer(camina || gira ? null : saltaHasta > t ? "salta" : t - visto > SUENO ? "duerme" : "sienta", 1);
		}
		gato.llevar(x, y, z, giro);
		gato.tick();
		rotulo.moverDibujado(x, y, z);
	}

	/** Parada, se vuelve hacia quien tenga más cerca o, si no hay nadie, hacia donde mira Ivy. */
	private static void atender(ServerLevel nivel, int t) {
		ServerPlayer cerca = null;
		double menor = CERCA * CERCA;
		for (ServerPlayer j : nivel.players()) {
			double d = j.distanceToSqr(x, y, z);
			if (d < menor && !j.isSpectator()) {
				menor = d;
				cerca = j;
			}
		}
		if (cerca != null) {
			visto = t;
		}
		gato.mirar(cerca);
		float quiere = cerca == null ? miraIvy : (float) Math.toDegrees(Math.atan2(x - cerca.getX(), cerca.getZ() - z));
		float torcida = Math.abs(Mth.wrapDegrees(quiere - giro));
		gira = ocupada <= t && saltaHasta <= t && torcida > (gira ? 3 : CUELLO);
		if (gira) {
			visto = t;
			girar(quiere, EN_EL_SITIO);
		}
	}

	/** Devuelve los grados que le faltan. */
	private static float girar(float quiere, float cuanto) {
		float falta = Mth.wrapDegrees(quiere - giro), gira = Math.clamp(falta, -cuanto, cuanto);
		giro = Mth.wrapDegrees(giro + gira);
		return falta - gira;
	}

	private static void unaVez(String gesto, int t) {
		gato.gesto(gesto, 1);
		ocupada = t + Math.round(gato.esqueleto().dura(gesto) * 20);
	}

	/** Contenta con su dueña: unos brincos. */
	static void festejar(int t, int tics) {
		saltaHasta = t + tics;
		ocupada = 0;
		visto = t;
	}

	/** Clic sobre ella. Devuelve si era ella. */
	static boolean acariciar(ServerPlayer j, Entity e) {
		if (gato == null || !gato.es(e)) {
			return false;
		}
		int t = j.level().getServer().getTickCount();
		if (caricia <= t) {
			caricia = t + 30;
			visto = t;
			j.level().sendParticles(ParticleTypes.HEART, x, y + 0.7, z, 3, 0.25, 0.15, 0.25, 0);
			Bocadillo.sonido(j, gato.primera(), RONRONEO, 0.8F, 1.1F);
			// Si dormía, se despierta y se despereza.
			if (!camina && ocupada <= t && saltaHasta <= t && !"duerme".equals(gato.haciendo())) {
				unaVez("caricia", t);
			}
		}
		return true;
	}
}
