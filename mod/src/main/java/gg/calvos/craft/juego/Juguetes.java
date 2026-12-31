package gg.calvos.craft.juego;

import gg.calvos.craft.CalvosCraft;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.Vec3;

/** Lo que hacen los juguetes y las rarezas del bazar. Ninguno daña ni da ventaja en un combate. Los más antiguos están en {@link Feria}. */
final class Juguetes {
	private static final List<String> RESPUESTAS = List.of(
		"Sí, pero no como tú te crees.", "Ni de coña.", "Pregúntame después de la siesta.", "Veo monedas. En el bolsillo de otro.", "Parece que sí. A mí también me sorprende.",
		"Lo veo negro. Ah, no, que estaba apagada.", "Sí, joder, sí.", "Hoy no. Mañana tampoco.", "Pregúntaselo a Ivy, que yo cobro por palabra.", "Con paciencia y un pico de diamante, sí.",
		"Veo un creeper. Detrás de ti.", "Eso ya lo sabes, cabrón."
	);
	private static final List<String> GENIO = List.of(
		"¿Tres deseos? Eso era antes de la inflación.", "Deseo concedido: sigues con la misma cara.", "Mil años aquí dentro y me sacas para esto, joder.", "Frota con más cariño, que luego me despierto de mala leche.",
		"¿Diamantes? Pica, como los demás.", "Concedido. Llega mañana, o pasado, o nunca.", "¡Me has pillado en pijama, coño!", "El amor no lo concedo, que luego vienen las reclamaciones.",
		"Pide otra cosa: eso es ilegal en la ciudad.", "Un deseo más y te cobro el alquiler de la lámpara."
	);
	private static final int OYEN = 12, NIEVE = 120, COHETES = 3;
	private static final int[] BRILLOS = {0xFFD23F, 0x6EC4FF, 0xFF5478};

	/** Un cohete de la traca, que estalla cuando le toca. */
	private record Cohete(ServerLevel nivel, Vec3 sale, Vec3 estalla, int cuando, int color) {
	}

	private static final int SUBE = 14;
	private static final List<Cohete> COHETES_EN_VUELO = new ArrayList<>();
	/** Hasta cuándo nieva alrededor de cada uno, y la última frase que ha salido, para no repetirla. */
	private static final Map<UUID, Integer> NIEVA = new HashMap<>();
	private static final Map<UUID, String> ULTIMA = new HashMap<>();

	private Juguetes() {
	}

	static void salir(UUID id) {
		NIEVA.remove(id);
		ULTIMA.remove(id);
	}

	private static int ahora() {
		return CalvosCraft.servidor().getTickCount();
	}

	static void usar(ServerLevel nivel, ServerPlayer j, String cual) {
		Vec3 ojos = j.getEyePosition(), mira = j.getLookAngle(), delante = ojos.add(mira.scale(1.1)).add(0, -0.25, 0);
		switch (cual) {
			case "pollo_goma" -> {
				Feria.sonar(j, SoundEvents.PARROT_IMITATE_GHAST, 0.5F, 1.9F);
				Feria.sonar(j, SoundEvents.ITEM_FRAME_REMOVE_ITEM, 0.6F, 1.8F);
			}
			case "dado" -> {
				int n = 1 + nivel.getRandom().nextInt(6);
				Feria.sonar(j, SoundEvents.BONE_BLOCK_HIT, 0.9F, 1.3F);
				Feria.sonar(j, n == 6 ? SoundEvents.EXPERIENCE_ORB_PICKUP : SoundEvents.BONE_BLOCK_PLACE, 0.6F, 1);
				decir(nivel, j, "&e" + j.getScoreboardName() + " &fha sacado un &e&l" + n);
			}
			case "bengala" -> {
				Feria.sonar(j, SoundEvents.FIRECHARGE_USE, 0.35F, 1.7F);
				nivel.sendParticles(ParticleTypes.FIREWORK, delante.x, delante.y + 0.3, delante.z, 22, 0.05, 0.05, 0.05, 0.12);
			}
			case "traca" -> lanzar(nivel, j, ojos, mira);
			case "bola_cristal" -> {
				Feria.sonar(j, SoundEvents.AMETHYST_BLOCK_CHIME, 0.9F, 0.8F);
				nivel.sendParticles(ParticleTypes.ENCHANT, delante.x, delante.y + 0.4, delante.z, 24, 0.25, 0.25, 0.25, 0.4);
				decir(nivel, j, "&dBola de cristal: &f" + otra(j, RESPUESTAS));
			}
			case "bola_nieve" -> {
				Feria.sonar(j, SoundEvents.AMETHYST_BLOCK_CHIME, 0.8F, 1.6F);
				Feria.sonar(j, SoundEvents.SNOW_PLACE, 0.8F, 1.2F);
				NIEVA.put(j.getUUID(), ahora() + NIEVE);
			}
			case "paraguas" -> Feria.sonar(j, SoundEvents.ARMOR_EQUIP_ELYTRA.value(), 0.7F, 1.5F);
			case "lampara" -> {
				Feria.sonar(j, SoundEvents.ILLUSIONER_CAST_SPELL, 0.5F, 1.3F);
				for (int k = 0; k < 14; k++) {
					// Una espiral de humo azul que se abre al subir.
					double a = k * 0.8, r = 0.05 + k * 0.03;
					nivel.sendParticles(new DustParticleOptions(k % 3 == 0 ? 0xBFE9FF : 0x4AA3E8, 1.2F), delante.x + Math.cos(a) * r, delante.y + k * 0.09, delante.z + Math.sin(a) * r, 2, 0.04, 0.04, 0.04, 0);
				}
				decir(nivel, j, "&bGenio: &f" + otra(j, GENIO));
			}
			default -> {
			}
		}
	}

	/** Lo leen él y quien está cerca, sobre la barra de objetos. */
	private static void decir(ServerLevel nivel, ServerPlayer j, String frase) {
		for (ServerPlayer q : nivel.players()) {
			if (q.distanceToSqr(j) <= OYEN * OYEN && (q == j || !Juegos.juega(q))) {
				q.sendSystemMessage(Texto.de(frase), true);
			}
		}
	}

	private static String otra(ServerPlayer j, List<String> frases) {
		String antes = ULTIMA.get(j.getUUID()), f;
		do {
			f = frases.get(j.getRandom().nextInt(frases.size()));
		} while (f.equals(antes));
		ULTIMA.put(j.getUUID(), f);
		return f;
	}

	// --- La traca ------------------------------------------------------------------------------------------------------

	/** Suben hacia donde mira, sin salir de la habitación en la que esté. Son solo luces y ruido: ni dañan ni queman. */
	private static void lanzar(ServerLevel nivel, ServerPlayer j, Vec3 ojos, Vec3 mira) {
		Vec3 suelo = j.position().add(new Vec3(mira.x, 0, mira.z).normalize().scale(1.5)).add(0, 0.6, 0);
		for (int k = 0; k < COHETES; k++) {
			Vec3 lado = Vec3.directionFromRotation(0, j.getYRot() + 90).scale((k - 1) * 3);
			Vec3 fin = nivel.clip(new ClipContext(suelo, suelo.add(lado).add(new Vec3(mira.x, 0, mira.z).normalize().scale(3)).add(0, 11 + k % 2 * 2, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, j)).getLocation();
			COHETES_EN_VUELO.add(new Cohete(nivel, suelo, suelo.lerp(fin, 0.93), ahora() + SUBE + k * 9, BRILLOS[k % BRILLOS.length]));
		}
	}

	private static void volar(int ahora) {
		COHETES_EN_VUELO.removeIf(c -> {
			int falta = c.cuando - ahora;
			if (falta > SUBE) {
				return false;
			}
			if (falta == SUBE) {
				c.nivel.playSound(null, c.sale.x, c.sale.y, c.sale.z, SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.PLAYERS, 1.2F, 1);
			}
			Vec3 p = c.sale.lerp(c.estalla, 1 - falta / (double) SUBE);
			if (falta > 0) {
				c.nivel.sendParticles(ParticleTypes.FIREWORK, p.x, p.y, p.z, 2, 0.02, 0.02, 0.02, 0.01);
				return false;
			}
			c.nivel.playSound(null, p.x, p.y, p.z, SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, SoundSource.PLAYERS, 2, 1);
			c.nivel.playSound(null, p.x, p.y, p.z, SoundEvents.FIREWORK_ROCKET_TWINKLE, SoundSource.PLAYERS, 1.5F, 1);
			c.nivel.sendParticles(ParticleTypes.FIREWORK, p.x, p.y, p.z, 50, 0.1, 0.1, 0.1, 0.22);
			c.nivel.sendParticles(new DustParticleOptions(c.color, 2), p.x, p.y, p.z, 60, 1.1, 1.1, 1.1, 0);
			return true;
		});
	}

	// --- Mientras se llevan en la mano -----------------------------------------------------------------------------------

	static void tick(MinecraftServer s) {
		int ahora = s.getTickCount();
		if (!COHETES_EN_VUELO.isEmpty()) {
			volar(ahora);
		}
		if (ahora % 4 != 0) {
			return;
		}
		NIEVA.entrySet().removeIf(x -> {
			ServerPlayer j = s.getPlayerList().getPlayer(x.getKey());
			if (j == null || x.getValue() < ahora) {
				return true;
			}
			j.level().sendParticles(ParticleTypes.SNOWFLAKE, j.getX(), j.getY() + 3.2, j.getZ(), 14, 2.4, 0.4, 2.4, 0.01);
			return false;
		});
		for (ServerPlayer j : s.getPlayerList().getPlayers()) {
			if (j.isSpectator() || Juegos.juega(j)) {
				continue;
			}
			for (InteractionHand mano : InteractionHand.values()) {
				switch (Feria.enMano(j, mano)) {
					case "bengala" -> {
						// Junto a la mano que la sostiene.
						double lado = mano == InteractionHand.MAIN_HAND ? 0.45 : -0.45;
						Vec3 p = j.getEyePosition().add(Vec3.directionFromRotation(0, j.getYRot()).scale(0.7)).add(Vec3.directionFromRotation(0, j.getYRot() + 90).scale(lado)).add(0, 0.05, 0);
						j.level().sendParticles(ParticleTypes.FIREWORK, p.x, p.y, p.z, 3, 0.02, 0.02, 0.02, 0.05);
					}
					case "paraguas" -> {
						if (!j.onGround() && !j.isFallFlying() && !Combate.enCombate(j)) {
							j.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 10, 0, true, false, false));
						}
					}
					default -> {
					}
				}
			}
		}
	}
}
