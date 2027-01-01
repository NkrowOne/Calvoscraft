package gg.calvos.craft.ciudad;

import com.mojang.math.Transformation;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Display;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Las burbujas que rodean a quien ha bebido de más. Cada una sube y crece durante un segundo y medio y revienta; el movimiento lo dibuja el cliente. En Bedrock solo se ve cómo revientan. */
public final class Burbujas {
	/** Lo que dura una, en tics, y cuántas puede haber a la vez en toda la ciudad. */
	private static final int DURA = 30, TOPE = 60;

	private static final class Una {
		private final Adorno.Figura figura;
		private final Vec3 hasta;
		private final float ancho;
		private int van;

		private Una(Adorno.Figura figura, Vec3 hasta, float ancho) {
			this.figura = figura;
			this.hasta = hasta;
			this.ancho = ancho;
		}

		/** @return si ya ha reventado */
		private boolean tick() {
			this.van++;
			if (this.van == 1) {
				this.figura.setPos(this.hasta);
				this.figura.mover(tamano(this.ancho), DURA);
			} else if (this.van >= DURA) {
				((ServerLevel) this.figura.level()).sendParticles(ParticleTypes.BUBBLE_POP, this.hasta.x, this.hasta.y, this.hasta.z, 1, 0, 0, 0, 0);
				this.figura.discard();
			}
			return this.figura.isRemoved();
		}
	}

	private static final List<Una> TODAS = new ArrayList<>();

	private Burbujas() {
	}

	/** El dibujo mide casi tres bloques (herramientas/generar_fiesta.py). */
	private static Transformation tamano(float ancho) {
		float e = ancho / 2.98F;
		return new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(e, e, e), new Quaternionf());
	}

	/** Una, alrededor de la cabeza o delante de los ojos, para que también la vea quien ha bebido. */
	public static void soltar(ServerPlayer j) {
		if (TODAS.size() >= TOPE) {
			return;
		}
		ServerLevel nivel = j.level();
		RandomSource r = j.getRandom();
		double hacia = Math.toRadians(j.getYRot()) + (r.nextDouble() - 0.5) * 1.9, lejos = 0.7 + r.nextDouble() * 0.9;
		Vec3 desde = new Vec3(j.getX() - Math.sin(hacia) * lejos, j.getEyeY() - 0.75 + r.nextDouble() * 0.35, j.getZ() + Math.cos(hacia) * lejos);
		Adorno.Figura f = new Adorno.Figura(nivel, "fiesta/burbuja", o -> !Adorno.esBedrock(o));
		f.setBillboardConstraints(Display.BillboardConstraints.CENTER);
		f.setViewRange(0.35F);
		f.setPosRotInterpolationDuration(DURA);
		f.mover(tamano(0.02F), 0);
		f.setPos(desde);
		Vida.pasajera(nivel, f);
		TODAS.add(new Una(f, desde.add((r.nextDouble() - 0.5) * 0.5, 1 + r.nextDouble() * 0.5, (r.nextDouble() - 0.5) * 0.5), Mth.lerp(r.nextFloat(), 0.07F, 0.17F)));
	}

	public static void tick() {
		TODAS.removeIf(Una::tick);
	}

	public static void quitarTodas() {
		TODAS.forEach(b -> b.figura.discard());
		TODAS.clear();
	}
}
