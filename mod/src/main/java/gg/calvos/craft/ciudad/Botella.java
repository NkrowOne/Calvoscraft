package gg.calvos.craft.ciudad;

import gg.calvos.craft.Bedrock;
import java.util.List;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/** Una botella en su cubitera sobre una mesa de la sala VIP, con dos bengalas que se van apagando. Lo que pasa al pedirla y al brindar está en juego/Reservado.java. */
public final class Botella {
	/** De dónde a dónde llega el dibujo desde su centro, y su escala (calvoscraft/fiesta.json, «cubitera»). */
	private static final float MEDIO = 0.42F, ESCALA = 0.2819F;
	/** Lo que arden las bengalas, en tics, y a cuánto se ven. */
	private static final int ARDEN = 900, CERCA = 32;

	private final ServerLevel nivel;
	private final Vec3 p;
	private final Entity java, bedrock;
	private int t;

	public Botella(ServerLevel nivel, Vec3 p) {
		this.nivel = nivel;
		this.p = p;
		Adorno.Figura f = new Adorno.Figura(nivel, "fiesta/cubitera", j -> !Bedrock.es(j));
		f.setTransformation(Adorno.forma(0, MEDIO, 0, new Quaternionf(), ESCALA));
		f.setViewRange(0.4F);
		f.setPos(p);
		this.java = f;
		this.bedrock = new FigurasBedrock.Ancla(nivel, "obra", j -> true).con("cual", FigurasBedrock.obra("fiesta/cubitera"));
		this.bedrock.setPos(p.x, p.y + MEDIO, p.z);
		for (Entity e : List.of(this.java, this.bedrock)) {
			Vida.pasajera(nivel, e);
		}
	}

	public void tick() {
		if (this.t++ >= ARDEN || this.t % 2 != 0) {
			return;
		}
		// Cada una suelta una chispa cada dos tics, hacia arriba; al final, la mitad.
		RandomSource r = this.nivel.getRandom();
		int lado = this.t % 4 == 0 ? 1 : -1;
		if (this.t > ARDEN * 2 / 3 && r.nextBoolean()) {
			return;
		}
		double x = this.p.x + 0.1 * lado, y = this.p.y + 0.86, z = this.p.z;
		double a = r.nextDouble() * Math.PI * 2, abre = 0.2 + 0.5 * r.nextDouble();
		for (ServerPlayer j : this.nivel.players()) {
			if (j.distanceToSqr(this.p) < CERCA * CERCA) {
				this.nivel.sendParticles(j, ParticleTypes.ELECTRIC_SPARK, false, false, x, y, z, 1, 0.01, 0.02, 0.01, 0.12);
				this.nivel.sendParticles(j, ParticleTypes.FIREWORK, false, false, x, y, z, 0, Math.cos(a) * abre, 1, Math.sin(a) * abre, 0.07);
			}
		}
	}

	public void quitar() {
		this.java.discard();
		this.bedrock.discard();
	}
}
