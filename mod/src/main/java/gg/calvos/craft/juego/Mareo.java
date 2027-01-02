package gg.calvos.craft.juego;

import gg.calvos.craft.Bedrock;
import gg.calvos.craft.ciudad.Burbujas;
import gg.calvos.craft.ciudad.Charco;
import gg.calvos.craft.ciudad.Gestos;
import gg.calvos.craft.red.MareoPayload;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundExplodePacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.util.random.WeightedList;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec3;

/**
 * Quien bebe muchas copas seguidas se marea poco a poco: primero salen burbujas; después, no anda recto y la vista se le mueve; al final, la pantalla le da vueltas y vomita.
 * Se pasa solo en un minuto y medio como mucho, y al instante al salir del local. No hace daño ni empuja nunca hacia un hueco.
 * La pantalla da vueltas con la náusea del juego, que respeta el ajuste «Efectos de distorsión» de cada uno; con el modpack, además, la vista se inclina (cliente/Tambaleo.java), con el mismo ajuste.
 */
public final class Mareo {
	/** Con cuántas copas salen burbujas, con cuántas empieza el mareo y con cuántas llega al máximo. Más no cuentan. */
	private static final int BURBUJAS = 2, EMPIEZA = 3, MAXIMO = 6, TOPE = 7;
	/** Lo que tarda en pasarse cada copa, en tics. */
	private static final int PASA = 320;
	/** Lo que tarda en encontrarse mal quien llega al máximo, lo que pasa desde que se le avisa hasta que vomita, y las copas que se le van con ello. */
	private static final int TARDA = 50, AVISA = 40, ECHA = 3;
	/** En el suelo, el juego frena cada tic hasta esta parte de la velocidad: para ir a una constante hay que dar cada vez lo que falta. */
	private static final double FRENA = 0.546;
	private static final Vec3 LEJISIMOS = new Vec3(0, -2000, 0);

	private static final class Estado {
		private final Predicate<ServerPlayer> local;
		private double copas;
		private int burbuja;
		private float visto = -1;
		private boolean vueltas;
		/** Lo que falta para el siguiente toque hacia un lado, lo que le queda al de ahora y lo que falta para poder repetir el gesto, en tics; y hacia qué lado es. */
		private int suelta = 6, toca, gesto, lado = 1;
		/** La velocidad del toque hacia el lado y lo que quita de la marcha, en bloques por tic. */
		private double deprisa, freno;
		/** Los tics que lleva encontrándose mal; 0 si se encuentra bien. */
		private int malo;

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
		if (e.copas >= MAXIMO && e.malo == 0) {
			e.malo = 1;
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
		Charco.tick();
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
		boolean quieto = Fiesta.ocupado(j) || Formularios.ocupado(j); // Bailando en la máquina, pinchando o con un menú delante no anda.
		if (e.malo > 0) {
			revolver(j, e, quieto);
		}
		if (n > 0) {
			desviar(j, e, n, quieto || e.malo > TARDA + AVISA);
		}
	}

	/**
	 * No anda recto: es como si, además de la tecla de avanzar, algo fuera pulsando a ratos las de los lados, casi siempre una y después la otra.
	 * De vez en cuando se le va el cuerpo del todo: da un traspié hacia un lado y casi no avanza. Parado, solo se balancea si está muy mareado.
	 */
	private static void desviar(ServerPlayer j, Estado e, float n, boolean quieto) {
		Input i = j.getLastClientInput();
		double x = (i.left() ? 1 : 0) - (i.right() ? 1 : 0), z = (i.forward() ? 1 : 0) - (i.backward() ? 1 : 0);
		boolean anda = x != 0 || z != 0;
		e.gesto--;
		if (quieto || !anda && n < 0.75F || j.isPassenger() || i.shift()) {
			e.toca = 0;
			return;
		}
		double a = Math.toRadians(j.getYRot()) + Math.atan2(-x, anda ? z : 1);
		Vec3 marcha = new Vec3(-Math.sin(a), 0, Math.cos(a)), lado = new Vec3(-marcha.z, 0, marcha.x);
		if (e.toca == 0) {
			if (--e.suelta > 0) {
				return;
			}
			RandomSource r = j.getRandom();
			if (r.nextInt(6) > 0) {
				e.lado = -e.lado;
			}
			if (!firme(j, lado.scale(e.lado))) {
				e.lado = -e.lado;
			}
			// Lo que anda de verdad quien pulsa una tecla: así el toque vale lo mismo corriendo o con una copa que da velocidad.
			double paso = j.getAttributeValue(Attributes.MOVEMENT_SPEED) * 2.158, avanza = Mth.clamp(j.getKnownMovement().dot(marcha), 0, paso);
			boolean traspie = anda && r.nextFloat() < Mth.lerp(n, 0.2F, 0.4F);
			e.toca = traspie ? 11 + r.nextInt(8) : 5 + r.nextInt(7);
			e.suelta = anda ? 2 + r.nextInt(Math.round(Mth.lerp(n, 9, 4))) : 20 + r.nextInt(30);
			e.deprisa = paso * (anda ? Mth.lerp(n, 0.65, 0.95) * (0.85 + 0.3 * r.nextDouble()) : 0.35);
			e.freno = anda ? avanza * (traspie ? 0.95 : 0.3) : 0;
			if (traspie || anda && e.gesto <= 0) {
				e.gesto = 45;
				Gestos.hacer(j, "tambalea");
			}
		}
		e.toca--;
		if (!j.onGround()) {
			return;
		}
		if (!firme(j, lado.scale(e.lado))) {
			e.toca = 0;
			return;
		}
		empujar(j, lado.scale(e.lado * e.deprisa).subtract(marcha.scale(e.freno)).scale(1 - FRENA));
	}

	/** Suma eso a la velocidad que lleve, sin cortarle el paso. */
	private static void empujar(ServerPlayer j, Vec3 mas) {
		if (Bedrock.es(j)) { // Allí solo se puede fijar la velocidad entera: se calcula la que lleva.
			Vec3 lleva = j.getKnownMovement();
			j.connection.send(new ClientboundSetEntityMotionPacket(j.getId(), new Vec3(lleva.x * FRENA + mas.x, 0, lleva.z * FRENA + mas.z)));
		} else { // El empujón de una explosión, sin la explosión.
			j.connection.send(new ClientboundExplodePacket(LEJISIMOS, 0, 0, Optional.of(mas), ParticleTypes.SMOKE, SoundEvents.GENERIC_EXPLODE, WeightedList.of(), false));
		}
	}

	/** Ha llegado al máximo: se encuentra mal, avisa y vomita. Después se le pasa parte del mareo. */
	private static void revolver(ServerPlayer j, Estado e, boolean quieto) {
		if (e.malo < TARDA + AVISA) {
			if (e.cuanto() == 0) {
				e.malo = 0;
				return;
			}
			if (quieto || !j.onGround() || j.isPassenger()) { // Se aguanta: ni con una tienda delante ni sentado ni a media canción.
				return;
			}
		}
		e.malo++;
		if (e.malo == TARDA) {
			Fiesta.grande(j, "", "&eUf… No te encuentras nada bien", 34); // En el Casino, lo que se escribe encima de la barra lo tapa la carrera de cerdos.
			Charco.arcada(j, 0.75F);
		} else if (e.malo == TARDA + AVISA) {
			Gestos.hacer(j, "vomita");
		} else if (e.malo > TARDA + AVISA && Charco.echar(j, e.malo - TARDA - AVISA)) {
			e.malo = 0;
			despejar(j, ECHA);
			Fiesta.encima(j, "&aMejor fuera que dentro. &fSe te ha pasado parte del mareo");
		}
	}

	/** Si a esa distancia se puede pisar sin caer. */
	private static boolean firme(ServerPlayer j, Vec3 hacia) {
		return firme(j, hacia, 0.6) && firme(j, hacia, 1.2) && firme(j, hacia, 1.8); // Con la conexión lenta, sigue un poco más después de parar.
	}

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
		Charco.quitarTodos();
	}
}
