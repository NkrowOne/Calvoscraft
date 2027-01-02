package gg.calvos.craft.juego;

import com.mojang.math.Transformation;
import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.Vida;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Brightness;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** Las pompas de jabón del pompero: suben despacio y estallan solas. En Bedrock, que no las dibuja, son burbujas. */
public final class Pompas {
	/** Las que puede haber a la vez en todo el servidor. */
	private static final int TOPE = 60;

	private static final class Pompa {
		final ServerLevel nivel;
		final Display.ItemDisplay dibujo;
		final Vec3 va;
		int queda;

		Pompa(ServerLevel nivel, Display.ItemDisplay dibujo, Vec3 va, int queda) {
			this.nivel = nivel;
			this.dibujo = dibujo;
			this.va = va;
			this.queda = queda;
		}
	}

	private static final List<Pompa> TODAS = new ArrayList<>();

	private Pompas() {
	}

	static void soplar(ServerLevel nivel, ServerPlayer j, Vec3 p, Vec3 mira) {
		RandomSource azar = nivel.getRandom();
		for (ServerPlayer otro : nivel.players()) {
			if (Bedrock.es(otro) && otro.distanceToSqr(j) < 1024) {
				nivel.sendParticles(otro, ParticleTypes.BUBBLE_POP, false, false, p.x, p.y, p.z, 10, 0.4, 0.3, 0.4, 0.02);
			}
		}
		for (int i = 0; i < 4 && TODAS.size() < TOPE; i++) {
			Display.ItemDisplay d = new Display.ItemDisplay(EntityTypes.ITEM_DISPLAY, nivel) {
				@Override
				public boolean broadcastToPlayer(ServerPlayer quien) {
					return !Bedrock.es(quien) && super.broadcastToPlayer(quien);
				}
			};
			ItemStack pompa = new ItemStack(Items.PAPER);
			pompa.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath(CalvosCraft.ID, "arma/pompa"));
			d.setItemStack(pompa);
			d.setBrightnessOverride(new Brightness(15, 15));
			d.setBillboardConstraints(Display.BillboardConstraints.CENTER);
			float t = 0.16F + azar.nextFloat() * 0.26F;
			d.setTransformation(new Transformation(null, null, new Vector3f(t), null));
			d.setPosRotInterpolationDuration(4);
			d.setPos(p.add(azar.nextGaussian() * 0.12, azar.nextGaussian() * 0.12, azar.nextGaussian() * 0.12));
			Vida.pasajera(nivel, d);
			TODAS.add(new Pompa(nivel, d, mira.scale(0.05 + azar.nextDouble() * 0.06).add(azar.nextGaussian() * 0.012, 0.012 + azar.nextDouble() * 0.02, azar.nextGaussian() * 0.012), 50 + azar.nextInt(50)));
		}
	}

	/** Explota la que esté más cerca de ahí, a esa distancia como mucho. */
	public static void pinchar(ServerLevel nivel, Vec3 donde, double lejos) {
		TODAS.stream().filter(p -> p.nivel == nivel && p.dibujo.position().distanceTo(donde) < lejos).min(Comparator.comparingDouble(p -> p.dibujo.position().distanceToSqr(donde))).ifPresent(p -> p.queda = 1);
	}

	static void tick() {
		TODAS.removeIf(p -> {
			if (--p.queda > 0 && !p.dibujo.isRemoved()) {
				if (p.queda % 4 == 0) {
					double fuerza = Math.min(1, p.queda / 60.0);
					p.dibujo.setPos(p.dibujo.position().add(p.va.x * 4 * fuerza, p.va.y * 4, p.va.z * 4 * fuerza));
				}
				return false;
			}
			Vec3 q = p.dibujo.position();
			p.dibujo.discard();
			p.nivel.sendParticles(ParticleTypes.BUBBLE_POP, q.x, q.y, q.z, 2, 0.05, 0.05, 0.05, 0);
			p.nivel.playSound(null, q.x, q.y, q.z, SoundEvents.BUBBLE_POP, SoundSource.PLAYERS, 0.25F, 1.4F);
			return true;
		});
	}
}
