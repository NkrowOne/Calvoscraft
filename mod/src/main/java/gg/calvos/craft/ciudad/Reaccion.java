package gg.calvos.craft.ciudad;

import gg.calvos.craft.red.AdemanPayload;
import java.util.List;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.network.protocol.game.ClientboundEntityPositionSyncPacket;
import net.minecraft.network.protocol.game.ClientboundSwingAnimationPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.PositionPath;
import net.minecraft.world.item.component.SwingAnimation;

/**
 * El gesto que está haciendo un vecino ({@link Ademan}). Con el modpack basta con decir cuál empieza. Sin él se hace con lo que tiene cualquier Minecraft: mover las manos, agacharse y dar saltos.
 * En Bedrock es una animación de su paquete.
 */
final class Reaccion {
	/** El primer número de «gesto» en Bedrock; los de antes son los de Ivy. El mismo que en herramientas/generar_bedrock.py. */
	private static final int EN_BEDROCK = 16;
	private static final double LEJOS = 48;
	private static final Pattern ALEGRE = Pattern.compile("¡(olé|bravo|enhorabuena|felicidades|genial|vamos|por fin|gracias|toma|viva|venga)|da gusto|gracias", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
	private static final Pattern TACO = Pattern.compile("joder|hostia|coño|cojon|mierda|cabr[oó]n|puñet|leches", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
	private static final List<String> ALEGRES = List.of("celebra", "salta", "aplaude"), TACOS = List.of("recalca", "enfado", "palma");

	private Ademan hace;
	private int desde, veces;
	private float antes;

	/** El gesto con el que dice esa frase, según lo que lleve y cómo sea quien la dice. */
	static String segun(Charla.Repertorio quien, String frase, RandomSource azar) {
		if (ALEGRE.matcher(frase).find()) {
			return Charla.una(ALEGRES, azar);
		}
		if (TACO.matcher(frase).find()) {
			return Charla.una(TACOS, azar);
		}
		if (frase.endsWith("?")) {
			return "encoge";
		}
		return frase.startsWith("No ") || frase.startsWith("Ni ") ? "niega" : Charla.una(quien.habla, azar);
	}

	boolean ocupada() {
		return this.hace != null;
	}

	boolean hace(String cual) {
		return this.hace == Ademan.de(Ademan.cual(cual));
	}

	/** Empieza ese gesto, aunque esté a medias de otro. @param sencillo el que ve quien juega sin nuestros gráficos, que puede ser el mismo @return los tics que dura */
	int empezar(ServerLevel nivel, String cual, Adorno.Muneco muneco, Adorno.Muneco sencillo, FigurasBedrock.Persona deBedrock, int t) {
		this.acabar(muneco, sencillo, null);
		int n = Ademan.cual(cual);
		this.hace = Ademan.de(n);
		this.desde = t;
		this.antes = -1;
		this.veces++;
		for (ServerPlayer j : cerca(nivel, muneco)) {
			Adorno.Muneco ve = Adorno.conGraficos(j) ? muneco : Adorno.sencillo(j) ? sencillo : null;
			if (ve != null && conModpack(j)) {
				ServerPlayNetworking.send(j, new AdemanPayload(ve.getId(), n));
			}
		}
		if (deBedrock != null) {
			deBedrock.con("gesto", EN_BEDROCK + 2 * n + this.veces % 2);
		}
		SimpleParticleType suelta = switch (cual) {
			case "enfado" -> ParticleTypes.ANGRY_VILLAGER;
			case "beso" -> ParticleTypes.HEART;
			case "baila", "menea", "palmas", "jota", "vuelta" -> ParticleTypes.NOTE;
			case "sacude", "tapa" -> ParticleTypes.SPLASH;
			case "suspira" -> ParticleTypes.POOF;
			default -> null;
		};
		if (suelta == ParticleTypes.SPLASH) {
			nivel.sendParticles(suelta, muneco.getX(), muneco.getY() + 1.7, muneco.getZ(), 12, 0.3, 0.3, 0.3, 0.1);
		} else if (suelta == ParticleTypes.POOF) {
			double a = Math.toRadians(muneco.getYRot());
			nivel.sendParticles(suelta, muneco.getX() - Math.sin(a) * 0.5, muneco.getY() + 1.5, muneco.getZ() + Math.cos(a) * 0.5, 2, 0.05, 0.05, 0.05, 0.01);
		} else if (suelta != null) {
			nivel.sendParticles(suelta, muneco.getX(), muneco.getY() + 2.1, muneco.getZ(), cual.equals("beso") ? 1 : 3, 0.35, 0.15, 0.35, suelta == ParticleTypes.NOTE ? 1 : 0);
		}
		return Math.round(this.hace.dura() * 20);
	}

	private static boolean conModpack(ServerPlayer j) {
		return ServerPlayNetworking.canSend(j, AdemanPayload.TYPE);
	}

	private static List<ServerPlayer> cerca(ServerLevel nivel, Adorno.Muneco m) {
		return nivel.players().stream().filter(j -> j.distanceToSqr(m) < LEJOS * LEJOS).toList();
	}

	/** Cada dos tics. */
	void tick(ServerLevel nivel, Adorno.Muneco muneco, Adorno.Muneco sencillo, FigurasBedrock.Persona deBedrock, int t) {
		if (this.hace == null) {
			return;
		}
		float ahora = (t - this.desde) / 20F;
		if (ahora >= this.hace.dura()) {
			this.acabar(muneco, sencillo, deBedrock);
			return;
		}
		Pose pose = this.hace.agachado(ahora) ? Pose.CROUCHING : Pose.STANDING;
		float sube = this.hace.sube(ahora), subia = Math.max(0, this.hace.sube(this.antes));
		List<ServerPlayer> sin = cerca(nivel, muneco).stream().filter(j -> !Adorno.esBedrock(j) && !conModpack(j)).toList();
		for (Adorno.Muneco m : muneco == sencillo ? new Adorno.Muneco[] {muneco} : new Adorno.Muneco[] {muneco, sencillo}) {
			if (m == null) {
				continue;
			}
			m.setPose(pose);
			for (ServerPlayer j : sin) {
				if (muneco != sencillo && Adorno.conGraficos(j) != (m == muneco)) {
					continue;
				}
				for (float[] g : this.hace.golpes()) {
					if (g[0] > this.antes && g[0] <= ahora) {
						j.connection.send(new ClientboundSwingAnimationPacket(m, g[1] == 0 ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND, SwingAnimation.DEFAULT));
					}
				}
				if (sube != subia) {
					subir(j, m, sube);
				}
			}
		}
		this.antes = ahora;
	}

	/** Solo lo ve ese jugador: en el servidor no se mueve del suelo. */
	private static void subir(ServerPlayer j, Adorno.Muneco m, float cuanto) {
		j.connection.send(new ClientboundEntityPositionSyncPacket(m.getId(), PositionPath.of(m.position().add(0, cuanto, 0)), m.getYRot(), m.getXRot(), cuanto == 0));
	}

	private void acabar(Adorno.Muneco muneco, Adorno.Muneco sencillo, FigurasBedrock.Persona deBedrock) {
		if (this.hace == null) {
			return;
		}
		boolean alto = this.antes >= 0 && this.hace.sube(this.antes) > 0;
		this.hace = null;
		for (Adorno.Muneco m : new Adorno.Muneco[] {muneco, sencillo}) {
			if (m != null) {
				m.setPose(Pose.STANDING);
				if (alto) {
					cerca((ServerLevel) m.level(), m).stream().filter(j -> !Adorno.esBedrock(j) && !conModpack(j) && Adorno.conGraficos(j) == (m == muneco)).forEach(j -> subir(j, m, 0));
				}
			}
		}
		if (deBedrock != null) {
			deBedrock.con("gesto", 0);
		}
	}
}
