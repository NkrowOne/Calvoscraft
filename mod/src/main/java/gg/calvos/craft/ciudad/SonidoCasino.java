package gg.calvos.craft.ciudad;

import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.PaqueteRecursos;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.Holder;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.protocol.game.ClientboundStopSoundPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * La música de fondo de la sala y la fanfarria de los premios grandes (herramientas/generar_sonidos_casino.py). Los sonidos de cada juego los pone el suyo.
 * Los temas están cifrados, porque el repositorio es público (herramientas/sonidos_aparte.py). Si faltan, la sala se queda sin música.
 * El ambiente va en «Ambiente», en los ajustes de sonido de Minecraft: cada jugador lo sube, lo baja o lo quita. Solo lo oye quien tiene los sonidos del servidor.
 */
public final class SonidoCasino {
	/** Lo que dura cada tema hasta que entra el siguiente, en tics. El final de uno se funde con el principio del otro. */
	private static final int[] DURA = {1980, 1870, 1980, 1880, 1980, 1970};
	/** De fondo: por debajo del efecto más flojo de las máquinas y unos 10 dB por debajo de la sala más tranquila de la Sala de Fiestas. */
	private static final float AMBIENTE = 0.12F;
	/** La sala por dentro, con sus dos plantas. */
	private static final int OESTE = -40, ESTE = 40, NORTE = 388, SUR = 412, SUELO = 74, TECHO = 98;
	/** Desde el centro de la rotonda: hasta dónde no hay música y dónde suena entera. El arco de cada ala queda en medio, a 15. */
	private static final int CALLADA = 9, ENTERA = 21;
	/** Hasta dónde llega el sonido en los archivos del juego: la «attenuation_distance» de sounds.json. */
	private static final int ALCANCE = 100;
	/** Para Bedrock, dónde suena en cada ala: a tantos bloques del centro. Con las distancias de sound_definitions.json (14 y 21) sube y baja en el mismo sitio que en Java. */
	private static final double FOCO_X = 30, FOCO_Y = 80, FOCO_Z = 400, FOCO_LEJOS = 22;
	/** Bedrock no pone un sonido que nace fuera de su alcance: hay que esperar a que el jugador esté dentro, aunque aún casi no se oiga. */
	private static final double FOCO_EMPIEZA = 20;
	/** Lo que se deja el tema que acaba, para que se funda con el que empieza. */
	private static final int FINAL = 100;
	private static final int LEJOS = 40;

	/** Lo que lleva oído cada uno. Se conserva al salir de la sala: cuando vuelve, no empieza otra vez por el mismo tema. */
	private static final class Oyente {
		private final List<Integer> quedan = new ArrayList<>();
		private int tema = -1, hasta;
		/** En Java, lo que está oyendo. */
		private Altavoz altavoz;
		/** En Bedrock, dónde suena lo que está oyendo. */
		private Vec3 foco;

		/** Los oye todos, cada vez en un orden, antes de repetir ninguno; y nunca el mismo dos veces seguidas. */
		private Holder<SoundEvent> siguiente(int ahora) {
			if (this.quedan.isEmpty()) {
				this.quedan.addAll(TEMAS);
				Collections.shuffle(this.quedan);
				if (this.quedan.getLast() == this.tema) {
					Collections.swap(this.quedan, 0, this.quedan.size() - 1);
				}
			}
			this.tema = this.quedan.removeLast();
			this.hasta = ahora + DURA[this.tema];
			return Holder.direct(SoundEvent.createFixedRangeEvent(clave("ambiente_" + this.tema), ALCANCE));
		}
	}

	/** Los temas que están en el juego. */
	private static final List<Integer> TEMAS = IntStream.range(0, DURA.length).filter(SonidoCasino::esta).boxed().toList();
	private static final Map<UUID, Oyente> OYEN = new HashMap<>();

	private SonidoCasino() {
	}

	private static Identifier clave(String cual) {
		return Identifier.fromNamespaceAndPath(CalvosCraft.ID, "sala." + cual);
	}

	private static boolean esta(int tema) {
		return FabricLoader.getInstance().getModContainer(CalvosCraft.ID).orElseThrow().findPath("assets/calvoscraft/sounds/sala/ambiente_" + tema + ".ogg").isPresent();
	}

	private static boolean dentro(ServerPlayer j) {
		return j.level().dimension() == Level.OVERWORLD && j.getX() > OESTE && j.getX() < ESTE && j.getZ() > NORTE && j.getZ() < SUR && j.getY() > SUELO && j.getY() < TECHO;
	}

	/** En la rotonda no hay música: sube poco a poco al entrar en cualquiera de las dos alas y baja igual al salir, también si se sale a la calle. */
	public static void tick(MinecraftServer s) {
		int ahora = s.getTickCount();
		if (ahora % 2 != 0 || TEMAS.isEmpty()) {
			return;
		}
		OYEN.keySet().removeIf(id -> s.getPlayerList().getPlayer(id) == null);
		for (ServerPlayer j : s.getPlayerList().getPlayers()) {
			boolean dentro = dentro(j);
			Oyente o = OYEN.get(j.getUUID());
			if (o == null) {
				if (!dentro || !PaqueteRecursos.tiene(j) && !Bedrock.es(j)) {
					continue;
				}
				OYEN.put(j.getUUID(), o = new Oyente());
			}
			if (Bedrock.es(j)) {
				enBedrock(j, o, dentro, ahora);
			} else {
				enJava(j, o, dentro, ahora);
			}
			if (dentro && ahora % 40 == 0) {
				MusicaFiesta.sinLaDelJuego(j);
			}
		}
	}

	private static void enJava(ServerPlayer j, Oyente o, boolean dentro, int ahora) {
		float volumen = dentro ? Altavoz.subida(Math.abs(j.getX()), CALLADA, ENTERA) : 0;
		boolean oye = o.altavoz != null && o.altavoz.suena();
		if (oye) {
			o.altavoz.volumen(volumen);
			if (!dentro && o.altavoz.volumen() == 0) {
				o.altavoz.acabar(0);
				o.altavoz = null;
				return;
			}
		}
		if (volumen > 0 && (!oye || ahora >= o.hasta)) {
			float principio = 0;
			if (oye) {
				principio = o.altavoz.volumen();
				o.altavoz.acabar(FINAL);
			}
			o.altavoz = Altavoz.poner(j, SoundSource.AMBIENT, List.of(new Altavoz.Voz(o.siguiente(ahora), ALCANCE, AMBIENTE, principio))).getFirst();
		}
	}

	/** Cada ala tiene su foco y el juego lo oye más flojo cuanto más lejos está. */
	private static void enBedrock(ServerPlayer j, Oyente o, boolean dentro, int ahora) {
		if (o.foco != null && (j.level().dimension() != Level.OVERWORLD || j.getEyePosition().distanceToSqr(o.foco) > FOCO_LEJOS * FOCO_LEJOS)) {
			o.foco = null;
			j.connection.send(new ClientboundStopSoundPacket(clave("ambiente_" + o.tema), SoundSource.AMBIENT));
		}
		if (dentro && (o.foco == null || ahora >= o.hasta)) {
			Vec3 foco = new Vec3(Math.copySign(FOCO_X, j.getX()), FOCO_Y, FOCO_Z);
			if (j.getEyePosition().distanceToSqr(foco) < FOCO_EMPIEZA * FOCO_EMPIEZA) {
				o.foco = foco;
				j.connection.send(new ClientboundSoundPacket(o.siguiente(ahora), SoundSource.AMBIENT, foco.x, foco.y, foco.z, AMBIENTE, 1, 0));
			}
		}
	}

	/** La fanfarria de un premio grande. La oye entera quien gana; los demás, más baja y según lo lejos que estén. */
	static void premio(Vec3 donde, UUID quien, boolean mayor) {
		SoundEvent propio = SoundEvent.createFixedRangeEvent(clave(mayor ? "premio_mayor" : "gran_premio"), mayor ? LEJOS : LEJOS / 2);
		for (ServerPlayer j : CalvosCraft.servidor().overworld().players()) {
			boolean suyo = j.getUUID().equals(quien);
			if (!suyo && j.position().distanceToSqr(donde) > LEJOS * LEJOS) {
				continue;
			}
			SoundEvent s = PaqueteRecursos.tiene(j) || Bedrock.es(j) ? propio : SoundEvents.UI_TOAST_CHALLENGE_COMPLETE;
			j.connection.send(new ClientboundSoundPacket(Holder.direct(s), SoundSource.BLOCKS, donde.x, donde.y, donde.z, suyo ? 0.9F : 0.45F, 1, 0));
		}
	}
}
