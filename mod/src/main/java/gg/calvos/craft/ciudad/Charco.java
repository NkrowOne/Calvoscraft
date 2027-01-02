package gg.calvos.craft.ciudad;

import gg.calvos.craft.Bedrock;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/**
 * Quien ha bebido demasiado vomita (juego/Mareo.java), como en unos dibujos animados: un chorro de migas con los colores de las copas y un charco que encoge y desaparece solo.
 * Los tiempos son los del gesto «vomita» de herramientas/generar_ademanes.py; el charco, de herramientas/generar_fiesta.py.
 */
public final class Charco {
	/** Desde que empieza el gesto, en tics: las arcadas, el chorro, cuándo se forma el charco y cuándo se yergue. */
	private static final int ARCADA = 7, EMPIEZA = 16, CAE = 22, ACABA = 40, ENTERO = 66;
	/** Lo que tarda en extenderse, lo que se queda y lo que tarda en encoger. */
	private static final int CRECE = 16, SE_VE = 220, ENCOGE = 40;
	/** Los que puede haber a la vez en toda la ciudad. */
	private static final int TOPE = 12;
	private static final float ESCALA = Boceto.json("fiesta.json").getAsJsonObject("charco").get("e").getAsFloat();
	private static final DyeColor[] COLORES = {DyeColor.LIME, DyeColor.ORANGE, DyeColor.LIGHT_BLUE, DyeColor.PINK, DyeColor.LIME, DyeColor.YELLOW};
	private static final List<Charco> TODOS = new ArrayList<>();
	private static int turno;

	private final Adorno.Figura java;
	private final FigurasBedrock.Ancla bedrock;
	private final Quaternionf giro;
	private int van;

	private Charco(ServerLevel nivel, Vec3 p, float giro) {
		this.giro = new Quaternionf().rotateY((float) Math.toRadians(-giro));
		this.java = new Adorno.Figura(nivel, "fiesta/charco", j -> !Bedrock.es(j));
		this.java.setViewRange(0.4F);
		this.java.mover(Adorno.forma(0, 0, 0, this.giro, ESCALA * 0.15F), 0);
		this.java.setPos(p);
		this.bedrock = new FigurasBedrock.Ancla(nivel, "obra", j -> true).con("cual", FigurasBedrock.obra("fiesta/charco")).con("giro", giro);
		this.bedrock.setPos(p);
		Vida.pasajera(nivel, this.java);
		Vida.pasajera(nivel, this.bedrock);
	}

	/** El ruido de encontrarse mal, que también oyen los demás. */
	public static void arcada(ServerPlayer j, float tono) {
		suena(j, SoundEvents.PLAYER_BURP, 0.5F, tono);
	}

	private static void suena(ServerPlayer j, SoundEvent cual, float volumen, float tono) {
		j.level().playSound(null, j.getX(), j.getEyeY(), j.getZ(), cual, SoundSource.PLAYERS, volumen, tono);
	}

	/** @param t los tics desde que empezó el gesto @return si ya ha terminado */
	public static boolean echar(ServerPlayer j, int t) {
		RandomSource r = j.getRandom();
		if (t == ARCADA) {
			arcada(j, 0.55F);
		} else if (t == EMPIEZA) {
			suena(j, SoundEvents.LLAMA_SPIT, 0.8F, 0.6F);
		} else if (t == CAE) {
			caer(j);
		}
		if (t >= EMPIEZA && t < ACABA) {
			double a = Math.toRadians(j.getYRot());
			Vec3 hacia = new Vec3(-Math.sin(a), 0, Math.cos(a));
			for (int k = 0; k < 6; k++) {
				double va = 0.08 + 0.07 * r.nextDouble(), lado = (r.nextDouble() - 0.5) * 0.05, alto = (r.nextDouble() - 0.5) * 0.1;
				ItemParticleOption miga = new ItemParticleOption(ParticleTypes.ITEM, Items.CONCRETE.pick(COLORES[r.nextInt(COLORES.length)]));
				for (ServerPlayer ve : j.level().players()) {
					// A quien vomita le sale de más abajo y de más lejos: pegadas a los ojos, las migas le taparían la pantalla.
					double lejos = ve == j ? 0.8 : 0.5, baja = ve == j ? 0.75 : 0.35;
					if (Bedrock.es(ve)) { // Allí las migas no llevan velocidad: se reparten por el arco del chorro.
						double q = r.nextDouble();
						lejos += 0.7 * q;
						baja += 1.1 * q * q;
					}
					// Sin cantidad, los tres números siguientes son la velocidad de una sola. El juego solo la manda a quien está cerca.
					j.level().sendParticles(ve, miga, false, false, j.getX() + hacia.x * lejos, j.getEyeY() - baja + alto, j.getZ() + hacia.z * lejos, 0, hacia.x * va - hacia.z * lado, 0.02, hacia.z * va + hacia.x * lado, 1);
				}
			}
			if (t % 5 == 0) {
				suena(j, SoundEvents.SLIME_BLOCK_FALL, 0.7F, 0.8F + 0.3F * r.nextFloat());
			}
		}
		return t >= ENTERO;
	}

	/** El charco, en el suelo que tenga delante. Si delante hay una pared, agua o un hueco hondo, no se forma. */
	private static void caer(ServerPlayer j) {
		ServerLevel nivel = j.level();
		double a = Math.toRadians(j.getYRot());
		Vec3 boca = j.getEyePosition(), delante = boca.add(-Math.sin(a) * 1.15, 0, Math.cos(a) * 1.15);
		if (TODOS.size() >= TOPE || nivel.clip(new ClipContext(boca, delante, ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, j)).getType() != HitResult.Type.MISS) {
			return;
		}
		BlockHitResult suelo = nivel.clip(new ClipContext(delante, delante.add(0, -3, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, j));
		if (suelo.getType() == HitResult.Type.MISS || !nivel.getFluidState(suelo.getBlockPos()).isEmpty() || !nivel.getFluidState(BlockPos.containing(suelo.getLocation())).isEmpty()) {
			return;
		}
		// Por encima de la lámina de la pista de baile, que está a 0,02, y cada uno a su altura: dos a la misma parpadean.
		turno = (turno + 1) % TOPE;
		TODOS.add(new Charco(nivel, suelo.getLocation().add(0, 0.035 + 0.004 * turno, 0), j.getRandom().nextInt(360)));
	}

	/** @return si ya se ha quitado */
	private boolean pasar() {
		this.van++;
		if (this.van == 2) {
			this.java.mover(Adorno.forma(0, 0, 0, this.giro, ESCALA), CRECE);
		} else if (this.van == SE_VE) {
			this.java.mover(Adorno.forma(0, 0, 0, this.giro, ESCALA * 0.02F), ENCOGE);
		} else if (this.van >= SE_VE + ENCOGE) {
			this.quitar();
		}
		return this.java.isRemoved();
	}

	private void quitar() {
		this.java.discard();
		this.bedrock.discard();
	}

	public static void tick() {
		TODOS.removeIf(Charco::pasar);
	}

	public static void quitarTodos() {
		TODOS.forEach(Charco::quitar);
		TODOS.clear();
	}
}
