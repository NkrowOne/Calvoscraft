package rodaje.cliente;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.lang.reflect.Method;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.SimpleAnimatedParticle;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

/** Fuegos artificiales del cliente: los del servidor no llegan a una cámara lejana y se quedan pequeños. */
final class Fuegos {
	private Fuegos() {
	}

	/** {"t", "p": [x,y,z], "c": [colores], "forma": bola|anillo|estrella, "v": velocidad, "g": grosor, "n": chispas, "vida": ticks}. El radio ronda 11 × v bloques. */
	static void lanzar(Minecraft mc, JsonObject o) throws ReflectiveOperationException {
		JsonArray p = o.getAsJsonArray("p"), c = o.getAsJsonArray("c");
		double x = p.get(0).getAsDouble(), y = p.get(1).getAsDouble(), z = p.get(2).getAsDouble();
		double v = num(o, "v", 1.6), g = num(o, "g", 9);
		int n = (int) num(o, "n", 260), vida = (int) num(o, "vida", 40);
		String forma = o.has("forma") ? o.get("forma").getAsString() : "bola";
		Random azar = new Random(Double.doubleToLongBits(x * 31 + z * 7 + o.get("t").getAsDouble()));
		double giro = azar.nextDouble() * Math.PI, inclina = 0.35 + 0.4 * azar.nextDouble();
		for (int i = 0; i < n; i++) {
			double dx, dy, dz, a = i * 2.399963;
			if (forma.equals("anillo")) {
				a = i * 2 * Math.PI / n;
				double u = Math.cos(a), w = Math.sin(a);
				dx = u * Math.cos(giro) - w * Math.sin(giro) * inclina;
				dz = u * Math.sin(giro) + w * Math.cos(giro) * inclina;
				dy = w * Math.sqrt(1 - inclina * inclina);
			} else {
				dy = 1 - 2 * (i + 0.5) / n;
				double r = Math.sqrt(1 - dy * dy);
				dx = Math.cos(a) * r;
				dz = Math.sin(a) * r;
			}
			double k = v * (1 + 0.07 * azar.nextGaussian()) * (forma.equals("estrella") && i % 3 == 0 ? 0.45 : 1);
			Particle q = mc.particleEngine.createParticle(ParticleTypes.FIREWORK, x, y, z, dx * k, dy * k, dz * k);
			if (q instanceof SimpleAnimatedParticle s) {
				s.setColor(c.get(forma.equals("estrella") && i % 3 == 0 ? c.size() - 1 : i % c.size()).getAsInt());
				s.scale((float) (g * (0.75 + 0.5 * azar.nextDouble())));
				s.setLifetime(vida + azar.nextInt(Math.max(2, vida / 3)));
				poner(s, "setTrail", !o.has("estela") || o.get("estela").getAsBoolean());
				poner(s, "setTwinkle", azar.nextInt(3) == 0);
			}
		}
		mc.particleEngine.createParticle(net.minecraft.core.particles.ColorParticleOption.create(ParticleTypes.FLASH, 0xFF000000 | c.get(0).getAsInt()), x, y, z, 0, 0, 0);
		mc.level.playLocalSound(x, y, z, SoundEvents.FIREWORK_ROCKET_LARGE_BLAST_FAR, SoundSource.AMBIENT, 20, 0.95f + azar.nextFloat() * 0.1f, true);
	}

	private static double num(JsonObject o, String k, double d) {
		return o.has(k) ? o.get(k).getAsDouble() : d;
	}

	private static void poner(Object s, String metodo, boolean v) throws ReflectiveOperationException {
		Method m = s.getClass().getMethod(metodo, boolean.class);
		m.setAccessible(true);
		m.invoke(s, v);
	}
}
