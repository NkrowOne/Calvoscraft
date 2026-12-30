package gg.calvos.craft.ciudad;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** El gato blanco de Ivy: la sigue, se sienta a su lado, se tumba si no hay nadie y se deja acariciar con un clic. */
final class Nube {
	private static final double PASO = 0.19;
	private static final double CERCA = 9;
	/** Lo que tarda en tumbarse si nadie se acerca. */
	private static final int SUENO = 8 * 20;
	private static final SoundEvent RONRONEO = SoundEvent.createVariableRangeEvent(Identifier.withDefaultNamespace("entity.cat.purr"));

	private static Adorno.Gato gato;
	private static Globo rotulo;
	private static double suelo;
	private static float giro;
	private static boolean camina;
	private static int saltaHasta;
	private static int visto;
	private static int caricia;

	private Nube() {
	}

	static void aparecer(ServerLevel nivel, double x, double y, double z, float haciaDonde) {
		quitar();
		suelo = y;
		giro = haciaDonde;
		camina = false;
		saltaHasta = caricia = 0;
		visto = nivel.getServer().getTickCount();
		gato = new Adorno.Gato(nivel, Vida.VECINO);
		gato.setPos(x, y, z);
		gato.mirar(giro);
		Vida.pasajera(nivel, gato);
		rotulo = Globo.nombre(nivel, "Nube", 0xFFFFFF, 0.3F, true).encima(nivel, gato);
	}

	static void quitar() {
		if (gato != null) {
			rotulo.quitar();
			gato.discard();
			gato = null;
		}
	}

	static Vec3 donde() {
		return gato != null ? gato.position() : Ivy.donde();
	}

	/** Cada dos tics. Recibe el sitio que le toca al lado de Ivy y hacia dónde mira ella. */
	static void tick(ServerLevel nivel, int t, double quiereX, double quiereZ, float miraIvy) {
		if (gato == null || gato.isRemoved()) {
			return;
		}
		double dx = quiereX - gato.getX(), dz = quiereZ - gato.getZ(), falta = Math.sqrt(dx * dx + dz * dz);
		// Un gato no se levanta por medio palmo.
		camina = falta > (camina ? 0.1 : 0.7);
		if (camina) {
			double avance = Math.min(1, PASO / falta);
			girar((float) Math.toDegrees(Math.atan2(-dx, dz)));
			gato.setPos(gato.getX() + dx * avance, suelo, gato.getZ() + dz * avance);
			visto = t;
		} else if (saltaHasta > t) {
			gato.setPos(gato.getX(), suelo + 0.45 * Math.abs(Mth.sin(t * 0.32F)), gato.getZ());
		} else if (gato.getY() != suelo) {
			gato.setPos(gato.getX(), suelo, gato.getZ());
		}
		if (!camina && t % 10 == 0) {
			ServerPlayer cerca = null;
			double menor = CERCA * CERCA;
			for (ServerPlayer j : nivel.players()) {
				double d = j.distanceToSqr(gato);
				if (d < menor && !j.isSpectator()) {
					menor = d;
					cerca = j;
				}
			}
			if (cerca != null) {
				visto = t;
			}
			float quiere = cerca == null ? miraIvy : (float) Math.toDegrees(Math.atan2(gato.getX() - cerca.getX(), cerca.getZ() - gato.getZ()));
			if (Math.abs(Mth.wrapDegrees(quiere - giro)) > 20) {
				girar(quiere);
			}
		}
		rotulo.moverDibujado(gato.getX(), gato.getY() + gato.getBbHeight(), gato.getZ());
		boolean duerme = !camina && t - visto > SUENO;
		gato.setLying(duerme);
		gato.setInSittingPose(!camina && !duerme && saltaHasta <= t);
	}

	private static void girar(float nuevo) {
		giro = nuevo;
		gato.mirar(giro);
	}

	/** Contento con su dueña: unos saltitos. */
	static void festejar(int t, int tics) {
		saltaHasta = t + tics;
		visto = t;
	}

	/** Clic sobre él. Devuelve si era él. */
	static boolean acariciar(ServerPlayer j, Entity e) {
		if (gato == null || e != gato) {
			return false;
		}
		int t = j.level().getServer().getTickCount();
		if (caricia <= t) {
			caricia = t + 30;
			visto = t;
			j.level().sendParticles(ParticleTypes.HEART, gato.getX(), suelo + 0.7, gato.getZ(), 3, 0.25, 0.15, 0.25, 0);
			Bocadillo.sonido(j, gato, RONRONEO, 0.8F, 1.1F);
		}
		return true;
	}
}
