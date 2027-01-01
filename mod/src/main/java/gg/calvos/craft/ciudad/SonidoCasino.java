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
import net.minecraft.util.Mth;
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
	/** La sala por dentro, con sus dos plantas: hasta dónde llega desde su centro. La rotonda sobresale de las alas, que empiezan a 15 bloques. */
	private static final int CENTRO_Z = 400, ALA = 15, LARGO = 40, ANCHO_ALA = 12, ANCHO_ROTONDA = 14, SUELO = 74, TECHO = 98;
	/** Lo que suena en la rotonda, de 0 a 1, y a cuánto del centro ha terminado de subir desde la puerta. */
	private static final float EN_ROTONDA = 0.5F;
	private static final int TRAS_LA_PUERTA = 6;
	/** Desde el centro hacia cada ala: dónde empieza a subir y dónde suena entera. El arco queda en medio. */
	private static final int SUBE = 9, ENTERA = 21;
	/** Hasta dónde llega el sonido en los archivos del juego: la «attenuation_distance» de sounds.json. */
	private static final int ALCANCE = 100;
	/**
	 * Para Bedrock, dónde suena: un foco en cada ala, a tantos bloques del centro, los dos con el mismo tema y a la vez. Con las distancias de sound_definitions.json (14 y 38)
	 * se oye entero en su ala y a algo más de la mitad en la rotonda, donde se suman los dos.
	 */
	private static final List<Vec3> FOCOS = List.of(new Vec3(-30, 80, CENTRO_Z), new Vec3(30, 80, CENTRO_Z));
	private static final int FOCO_LLEGA = 38;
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
		private List<Vec3> focos = List.of();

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
		double x = Math.abs(j.getX());
		return j.level().dimension() == Level.OVERWORLD && x < LARGO && Math.abs(j.getZ() - CENTRO_Z) < (x < ALA ? ANCHO_ROTONDA : ANCHO_ALA) && j.getY() > SUELO && j.getY() < TECHO;
	}

	/** Empieza a subir al cruzar la puerta de la rotonda, sigue hasta cualquiera de las dos alas y baja igual al salir. */
	private static float volumen(ServerPlayer j) {
		float rotonda = EN_ROTONDA * Altavoz.subida(Math.abs(j.getZ() - CENTRO_Z), ANCHO_ROTONDA, TRAS_LA_PUERTA);
		return Mth.lerp(Altavoz.subida(Math.abs(j.getX()), SUBE, ENTERA), rotonda, 1);
	}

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

	/** Un solo tema para toda la sala: al pasar de un ala a la otra sigue el mismo. */
	private static void enJava(ServerPlayer j, Oyente o, boolean dentro, int ahora) {
		float volumen = dentro ? volumen(j) : 0;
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

	private static List<Vec3> cerca(ServerPlayer j, List<Vec3> focos, int bloques) {
		return j.level().dimension() != Level.OVERWORLD ? List.of() : focos.stream().filter(f -> j.getEyePosition().distanceToSqr(f) < bloques * bloques).toList();
	}

	/**
	 * El juego oye cada foco más flojo cuanto más lejos está. Bedrock no pone un sonido que nace fuera de su alcance: si al empezar el tema solo llegaba el de un ala,
	 * en la otra empieza otro, pero cuando el primero ya no se oye. Así nunca hay dos temas a la vez.
	 */
	private static void enBedrock(ServerPlayer j, Oyente o, boolean dentro, int ahora) {
		boolean oye = !cerca(j, o.focos, FOCO_LLEGA + 1).isEmpty();
		if (!oye && !o.focos.isEmpty()) {
			o.focos = List.of();
			j.connection.send(new ClientboundStopSoundPacket(clave("ambiente_" + o.tema), SoundSource.AMBIENT));
		}
		if (dentro && (!oye || ahora >= o.hasta)) {
			List<Vec3> focos = cerca(j, FOCOS, FOCO_LLEGA - 1);
			// Junto a la puerta puede no llegar aún uno de los dos: se le espera, salvo que el jugador vaya ya hacia un ala.
			if (focos.size() == FOCOS.size() || !focos.isEmpty() && Math.abs(j.getX()) > SUBE / 2) {
				o.focos = focos;
				Holder<SoundEvent> tema = o.siguiente(ahora);
				focos.forEach(f -> j.connection.send(new ClientboundSoundPacket(tema, SoundSource.AMBIENT, f.x, f.y, f.z, AMBIENTE, 1, 0)));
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
