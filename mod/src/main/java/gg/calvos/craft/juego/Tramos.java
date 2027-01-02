package gg.calvos.craft.juego;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.Holder;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.protocol.game.ClientboundStopSoundPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;

/**
 * La música de una canción, para quien la oye desde Bedrock. Su juego solo sabe empezar un sonido por el principio: cada pista va cortada en trozos (herramientas/trocear_temas.py), y cada uno se manda
 * cuando le toca. Quien llega a mitad de uno empieza a oírla en el siguiente.
 */
final class Tramos {
	/** Cuándo empieza cada trozo de cada pista, en milésimas desde el principio de la canción. */
	private static final Map<String, int[]> PISTAS = leer();
	/** El nombre de las que llevan también la melodía: para rasguear o para la percusión. */
	private static final String TODO = "_todo";
	/** En milésimas: lo que se puede adelantar un trozo, que es medio tic, lo tarde que puede salir y lo que se puede apartar de la canción lo que suena antes de ponerse a su hora. */
	private static final int ANTES = 25, TARDE = 150, SE_APARTA = 90;
	/** En bloques: desde dónde se oye y desde dónde se deja de oír. */
	private static final double CERCA = 28, LEJOS = 40;
	/** El volumen con el que se manda. En Bedrock no suena más fuerte a partir de uno, pero cada uno son dieciséis bloques hasta los que se oye. */
	private static final float SE_OYE = 2;

	private final String pista;
	private final int[] cuando;
	/** Quién lo está oyendo, y qué trozo. */
	private final Map<UUID, Identifier> oyen = new HashMap<>();
	/** El siguiente por mandar, y si el último sigue sonando. */
	private int va;
	private boolean suena;
	/** Cuándo habría empezado la canción para quien la oye, en milésimas de este reloj. */
	private long desde;

	private Tramos(String pista) {
		this.pista = pista;
		this.cuando = PISTAS.get(pista);
	}

	private static Map<String, int[]> leer() {
		Map<String, int[]> m = new HashMap<>();
		try (InputStreamReader in = new InputStreamReader(Objects.requireNonNull(Tramos.class.getResourceAsStream("/calvoscraft/trozos.json")), StandardCharsets.UTF_8)) {
			JsonObject o = JsonParser.parseReader(in).getAsJsonObject();
			// Sin su clave, la construcción no lleva las canciones cifradas, y el paquete de Bedrock, tampoco.
			o.entrySet().stream().filter(e -> incluida(e.getKey())).forEach(e -> m.put(e.getKey(), e.getValue().getAsJsonArray().asList().stream().mapToInt(JsonElement::getAsInt).toArray()));
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		return m;
	}

	private static boolean incluida(String pista) {
		return FabricLoader.getInstance().getModContainer(CalvosCraft.ID).orElseThrow().findPath("assets/calvoscraft/temas/" + pista.replace(TODO, "") + ".ogg").isPresent();
	}

	/** La pista que suena debajo de esa canción: la base o, si la melodía la pone la grabación, todo junto. Algunas canciones solo tienen una, con todo dentro. @return null si no tiene */
	private static String pista(Tema t) {
		String todo = t.clave() + TODO;
		boolean sola = t.parte() != Tema.Parte.GOLPES && t.parte() != Tema.Parte.ACORDES || !PISTAS.containsKey(todo);
		return !sola ? todo : PISTAS.containsKey(t.clave()) ? t.clave() : null;
	}

	/** Si esa canción se puede oír en Bedrock. */
	static boolean hay(Tema t) {
		return pista(t) != null;
	}

	/** @return null si no se puede oír en Bedrock */
	static Tramos de(Tema t) {
		String p = pista(t);
		return p == null ? null : new Tramos(p);
	}

	/** Una de las pistas de una que se toca entre varios. @return null si no está */
	static Tramos de(Conjunta c, String pista) {
		String p = c.clave + "_" + pista;
		return PISTAS.containsKey(p) ? new Tramos(p) : null;
	}

	/** Si la melodía ya va dentro: entonces las notas de quien toca no hacen falta. */
	boolean conMelodia() {
		return this.pista.endsWith(TODO);
	}

	/**
	 * Cada tic. El primer trozo sale en el tic que le toca, unas milésimas tarde, y los demás siguen a ese: así no se nota dónde se unen.
	 * @param de de quién sale; @param ms por dónde va la canción @return por dónde va lo que suena
	 */
	int va(Entity de, int ms) {
		long ahora = System.nanoTime() / 1_000_000;
		if (this.suena && Math.abs(ahora - this.desde - ms) < SE_APARTA) {
			ms = (int) (ahora - this.desde);
		}
		if (this.va > 0 && ms < this.cuando[this.va - 1] - TARDE) {
			// Ha vuelto atrás.
			this.para();
			this.va = 0;
		}
		while (this.va < this.cuando.length && ms > this.cuando[this.va] + TARDE) {
			this.va++;
		}
		if (this.va < this.cuando.length && ms >= this.cuando[this.va] - ANTES) {
			for (ServerPlayer q : de.level().getServer().getPlayerList().getPlayers()) {
				if (Bedrock.es(q) && q.level() == de.level() && q.distanceToSqr(de) < CERCA * CERCA) {
					// Un sonido de Bedrock se queda donde empezó: el de quien toca no sale de ningún sitio, para que no se apague si echa a andar.
					Identifier cual = this.nombre(this.va, q == de || Juntos.tocan(q, de));
					q.connection.send(new ClientboundSoundPacket(Holder.direct(SoundEvent.createVariableRangeEvent(cual)), SoundSource.RECORDS, de.getX(), de.getEyeY(), de.getZ(), SE_OYE, 1, 0));
					this.oyen.put(q.getUUID(), cual);
				}
			}
			if (!this.suena || ms != ahora - this.desde) {
				ms = this.cuando[this.va];
				this.desde = ahora - ms;
			}
			this.va++;
			this.suena = true;
		}
		if (de.tickCount % 10 == 0) {
			this.oyen.entrySet().removeIf(e -> {
				ServerPlayer q = CalvosCraft.servidor().getPlayerList().getPlayer(e.getKey());
				boolean lejos = q == null || q.level() != de.level() || q.distanceToSqr(de) > LEJOS * LEJOS;
				if (lejos && q != null) {
					this.calla(q, e.getValue());
				}
				return lejos;
			});
		}
		return ms;
	}

	/** Deja de sonar para quien la oía. */
	void para() {
		this.oyen.forEach((quien, cual) -> {
			ServerPlayer q = CalvosCraft.servidor().getPlayerList().getPlayer(quien);
			if (q != null) {
				this.calla(q, cual);
			}
		});
		this.oyen.clear();
		this.suena = false;
	}

	/** Si, desde que se paró, ya ha empezado otro trozo. */
	boolean suena() {
		return this.suena;
	}

	private void calla(ServerPlayer q, Identifier cual) {
		q.connection.send(new ClientboundStopSoundPacket(cual, SoundSource.RECORDS));
	}

	/** @param mio si es para quien toca */
	private Identifier nombre(int cual, boolean mio) {
		return Identifier.fromNamespaceAndPath(CalvosCraft.ID, "trozos." + (mio ? "mio." : "") + this.pista + "_" + cual);
	}
}
