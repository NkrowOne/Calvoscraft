package gg.calvos.craft.juego;

import gg.calvos.craft.ciudad.Burbujas;
import gg.calvos.craft.red.MareoPayload;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec3;

/**
 * Quien bebe muchas copas seguidas se marea poco a poco: primero salen burbujas; después, los pasos se le van hacia un lado y la vista se le mueve; al final, la pantalla le da vueltas.
 * Se pasa solo en un minuto y medio como mucho, y al instante al salir del local. No hace daño ni empuja nunca hacia un hueco.
 * La pantalla da vueltas con la náusea del juego, que respeta el ajuste «Efectos de distorsión» de cada uno; con el modpack, además, la vista se inclina (cliente/Tambaleo.java), con el mismo ajuste.
 */
public final class Mareo {
	/** Con cuántas copas salen burbujas, con cuántas empieza el mareo y con cuántas llega al máximo. Más no cuentan. */
	private static final int BURBUJAS = 2, EMPIEZA = 3, MAXIMO = 6, TOPE = 7;
	/** Lo que tarda en pasarse cada copa, en tics. */
	private static final int PASA = 320;

	private static final class Estado {
		private final Predicate<ServerPlayer> local;
		private double copas;
		private int lado = 1, paso = 20, burbuja;
		private float visto = -1;
		private boolean vueltas;

		private Estado(Predicate<ServerPlayer> local) {
			this.local = local;
		}

		/** De 0 a 1. */
		private float cuanto() {
			return (float) Mth.clamp((this.copas - EMPIEZA + 1) / (MAXIMO - EMPIEZA + 1), 0, 1);
		}
	}

	private static final Map<UUID, Estado> ESTADOS = new HashMap<>();

	private Mareo() {
	}

	/** Una copa más. @param local si el jugador sigue en el sitio donde se bebe: al salir se le pasa */
	static void beber(ServerPlayer j, Predicate<ServerPlayer> local) {
		beber(j, local, 1);
	}

	/** @param copas las que cuenta: más de una, si es fuerte */
	static void beber(ServerPlayer j, Predicate<ServerPlayer> local, int copas) {
		Estado e = ESTADOS.computeIfAbsent(j.getUUID(), id -> new Estado(local));
		double antes = e.copas;
		e.copas = Math.min(TOPE, Math.ceil(e.copas) + copas); // La última no se ha pasado aún: cuenta entera.
		if (Math.ceil(antes) < EMPIEZA && e.copas >= EMPIEZA) {
			j.sendSystemMessage(Texto.aviso("&eEmpiezas a marearte. &fSi dejas de beber, se te pasará enseguida."));
		}
	}

	/** Las copas que lleva encima, contando entera la última. */
	static int lleva(ServerPlayer j) {
		Estado e = ESTADOS.get(j.getUUID());
		return e == null ? 0 : (int) Math.ceil(e.copas);
	}

	/** Si aún admite una bebida así. */
	static boolean cabe(ServerPlayer j, int copas) {
		return lleva(j) + copas <= TOPE;
	}

	/** Algo que le quita parte del mareo, o todo. */
	static void despejar(ServerPlayer j, int copas) {
		Estado e = ESTADOS.get(j.getUUID());
		if (e == null) {
			return;
		}
		if (e.copas <= copas) {
			quitar(j);
			return;
		}
		e.copas -= copas;
		if (e.vueltas && e.cuanto() <= 0.6F) {
			j.removeEffect(MobEffects.NAUSEA);
			e.vueltas = false;
		}
	}

	public static void tick(MinecraftServer s) {
		Burbujas.tick();
		for (UUID id : List.copyOf(ESTADOS.keySet())) {
			ServerPlayer j = s.getPlayerList().getPlayer(id);
			Estado e = ESTADOS.get(id);
			if (j == null) {
				ESTADOS.remove(id);
			} else if (!j.isAlive() || j.isSpectator() || !e.local.test(j)) {
				quitar(j);
			} else {
				float antes = e.cuanto();
				e.copas -= 1.0 / PASA;
				if (e.copas <= 0) {
					quitar(j);
					continue;
				}
				if (antes > 0 && e.cuanto() == 0) {
					Fiesta.encima(j, "&aSe te ha pasado el mareo");
				}
				tick(j, e, s.getTickCount());
			}
		}
	}

	private static void tick(ServerPlayer j, Estado e, int t) {
		float n = e.cuanto();
		if (e.copas >= BURBUJAS && --e.burbuja <= 0) {
			e.burbuja = Math.round(Mth.lerp(n, 26, 7));
			Burbujas.soltar(j);
		}
		if (t % 10 == 0) {
			contar(j, e, n);
			if (n > 0.6F && t % 200 == 0 || n > 0.9F && t % 100 == 0) {
				// La fuerza de la náusea sube y baja sola en unos segundos: corta, es una oleada; larga, no para.
				j.addEffect(new MobEffectInstance(MobEffects.NAUSEA, n > 0.9F ? 180 : 100, 0, false, false, false));
				e.vueltas = true;
			}
		}
		if (n > 0 && --e.paso <= 0) {
			e.paso = 12 + j.getRandom().nextInt(16);
			if (j.getRandom().nextInt(3) > 0) {
				e.lado = -e.lado;
			}
			tropezar(j, e, n);
		}
	}

	/** Un empujón hacia el lado de la marcha. Quieto, solo si está muy mareado. */
	private static void tropezar(ServerPlayer j, Estado e, float n) {
		Input i = j.getLastClientInput();
		double x = (i.left() ? 1 : 0) - (i.right() ? 1 : 0), z = (i.forward() ? 1 : 0) - (i.backward() ? 1 : 0);
		boolean anda = x != 0 || z != 0;
		if (!anda && n < 0.75F || !j.onGround() || j.isPassenger() || i.shift() || Fiesta.ocupado(j) || Formularios.ocupado(j)) { // Con un menú delante no anda: el empujón lo sacaría de su sitio.
			return;
		}
		double a = Math.toRadians(j.getYRot()) + (anda ? Math.atan2(-x, z) : j.getRandom().nextDouble() * Math.PI) + e.lado * Math.PI / 2;
		Vec3 hacia = new Vec3(-Math.sin(a), 0, Math.cos(a));
		if (!firme(j, hacia, 0.6) || !firme(j, hacia, 1.2)) {
			return;
		}
		double fuerza = (anda ? 0.1 + 0.16 * n : 0.08) * (0.7 + 0.6 * j.getRandom().nextDouble());
		Vec3 lleva = j.getKnownMovement();
		j.connection.send(new ClientboundSetEntityMotionPacket(j.getId(), new Vec3(lleva.x + hacia.x * fuerza, 0, lleva.z + hacia.z * fuerza)));
	}

	/** Si a esa distancia se puede pisar sin caer. */
	private static boolean firme(ServerPlayer j, Vec3 hacia, double lejos) {
		BlockPos pies = BlockPos.containing(j.getX() + hacia.x * lejos, j.getY() + 0.01, j.getZ() + hacia.z * lejos);
		return !j.level().getBlockState(pies.below()).getCollisionShape(j.level(), pies.below()).isEmpty() && j.level().getFluidState(pies).isEmpty() && j.level().getFluidState(pies.below()).isEmpty();
	}

	private static void contar(ServerPlayer j, Estado e, float n) {
		if (Math.abs(n - e.visto) > 0.03F || n == 0 && e.visto != 0) {
			e.visto = n;
			if (ServerPlayNetworking.canSend(j, MareoPayload.TYPE)) {
				ServerPlayNetworking.send(j, new MareoPayload(n));
			}
		}
	}

	/** Se le pasa de golpe. */
	static void quitar(ServerPlayer j) {
		Estado e = ESTADOS.remove(j.getUUID());
		if (e != null) {
			contar(j, e, 0);
			if (e.vueltas) {
				j.removeEffect(MobEffects.NAUSEA);
			}
		}
	}

	static void cerrar() {
		ESTADOS.clear();
		Burbujas.quitarTodas();
	}
}
