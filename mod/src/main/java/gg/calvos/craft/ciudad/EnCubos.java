package gg.calvos.craft.ciudad;

import com.mojang.math.Transformation;
import gg.calvos.craft.Terreno;
import gg.calvos.craft.juego.Visible;
import gg.calvos.craft.red.CubosPayload;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Brightness;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/**
 * La animación de los teletransportes: un aro fino de luz a los pies de quien espera, que lo recorre hacia arriba al salir y hacia abajo al llegar.
 * Es una figura (herramientas/generar_aro_viaje.py) y no partículas, para que no se confunda con un aura. En Bedrock la mueve su propio paquete (aro_viaje() en generar_bedrock.py).
 * De quien no está a la vista (un administrador en modo invisible, una poción) solo lo ve y lo oye él mismo.
 */
public final class EnCubos {
	/** Lo que tarda en recorrer el cuerpo: la espera lo pide con esta antelación, para que salga justo cuando llega arriba. */
	public static final int SUBE = 12;
	private static final int ENTRA = 8, CIERRA = 4, ABRE = 2, BAJA = 7, SE_VA = 7;
	/** Por encima de la cabeza, y lo que mide el velo al recorrer el cuerpo y al final de la espera. */
	private static final float ALTO = 2.05F, FILO = 0.24F, CRECIDO = 0.55F;
	/** Un poco sobre el suelo, y bajo él, donde ya no se ve. */
	private static final float SUELO = 0.02F, HUNDIDO = -0.07F;
	/** Los tics que se espera, como mucho, a que quien llega tenga el terreno en su pantalla; y lo que tarda su ordenador en dibujarlo. */
	private static final int PACIENCIA = 60, DIBUJA = 3;
	/** Si se acaba de ver salir, no se repite: hay viajes que aún buscan sitio al terminar la espera. */
	private static final int REPETIR = 40;
	/** Hasta dónde se ve, en bloques. */
	private static final int LEJOS = 96;
	private static final Brightness PLENA = new Brightness(15, 15);

	/** En este orden los conoce el paquete de Bedrock. */
	private enum Fase {
		ESPERA, SALE, LLEGA, CANCELA
	}

	private static final List<EnCubos> PUESTOS = new ArrayList<>();
	/** Cuándo se vio salir a cada uno por última vez. */
	private static final Map<UUID, Integer> SALIDAS = new HashMap<>();

	private final ServerLevel nivel;
	private final ServerPlayer de;
	private final Vec3 p;
	private final Predicate<ServerPlayer> ve;
	/** Solo para quien viaja, que al llegar todavía no tiene el terreno. */
	private final boolean suyo;
	private final int dura;
	private final boolean oculto;
	private Adorno.Figura java;
	private FigurasBedrock.Ancla bedrock;
	private Fase fase;
	/** Tics desde que empezó la fase. */
	private int t;
	/** Antes de ponerla: lo que lleva esperando al terreno y lo que falta para que esté dibujado. */
	private int paciencia, faltan;

	private EnCubos(ServerPlayer de, ServerLevel nivel, Vec3 p, Fase fase, int dura, Predicate<ServerPlayer> ve, boolean suyo) {
		this.de = de;
		this.nivel = nivel;
		this.p = p;
		this.fase = fase;
		this.dura = dura;
		this.ve = ve;
		this.suyo = suyo;
		this.oculto = oculto(de);
		PUESTOS.add(this);
		if (!suyo) {
			this.avisar(fase);
		}
	}

	private static boolean oculto(ServerPlayer j) {
		return Visible.oculto(j) || j.isInvisible();
	}

	/** A quien juega con el modpack se lo dibuja su ordenador, con la ropa de verdad (cliente/Cubos). */
	private static boolean propio(ServerPlayer j) {
		return ServerPlayNetworking.canSend(j, CubosPayload.TYPE);
	}

	private void avisar(Fase f) {
		CubosPayload c = new CubosPayload(this.de.getId(), f.ordinal(), this.dura, this.p.x, this.p.y, this.p.z);
		for (ServerPlayer j : this.nivel.players()) {
			if (j.position().distanceToSqr(this.p) < LEJOS * LEJOS && this.ve.test(j) && propio(j)) {
				ServerPlayNetworking.send(j, c);
			}
		}
	}

	private static Predicate<ServerPlayer> quienes(ServerPlayer de) {
		return oculto(de) ? j -> j == de : j -> true;
	}

	// --- Lo que se pide desde fuera --------------------------------------------------------------------

	/** @param tics lo que dura la espera */
	public static EnCubos espera(ServerPlayer j, int tics) {
		return new EnCubos(j, (ServerLevel) j.level(), j.position(), Fase.ESPERA, tics, quienes(j), false);
	}

	/** Ha terminado la espera: recorre a quien se va y se apaga sobre su cabeza. */
	public void sale() {
		if (this.fase == Fase.ESPERA) {
			this.pasar(Fase.SALE);
			SALIDAS.put(this.de.getUUID(), this.nivel.getServer().getTickCount());
		}
	}

	public void cancela() {
		if (this.fase != Fase.CANCELA) {
			this.pasar(Fase.CANCELA);
		}
	}

	/** Ya ha viajado. @param nivel de dónde @param desde el punto exacto */
	public static void viaja(ServerPlayer j, ServerLevel nivel, Vec3 desde) {
		if (j.isSpectator() || j.isPassenger()) {
			return;
		}
		int ahora = nivel.getServer().getTickCount();
		boolean aqui = nivel == j.level() && j.position().distanceToSqr(desde) < 3 * 3;
		if (!aqui && ahora - SALIDAS.getOrDefault(j.getUUID(), -REPETIR) >= REPETIR) {
			new EnCubos(j, nivel, desde, Fase.SALE, 0, oculto(j) ? q -> false : q -> q != j, false);
		}
		SALIDAS.remove(j.getUUID());
		if (!oculto(j)) {
			if (!aqui) {
				nivel.playSound(j, desde.x, desde.y, desde.z, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.5F, 0.8F);
			}
			new EnCubos(j, (ServerLevel) j.level(), j.position(), Fase.LLEGA, 0, q -> q != j, false);
		}
		if (propio(j)) {
			ServerPlayNetworking.send(j, new CubosPayload(j.getId(), Fase.LLEGA.ordinal(), 0, j.getX(), j.getY(), j.getZ()));
		} else {
			new EnCubos(j, (ServerLevel) j.level(), j.position(), Fase.LLEGA, 0, q -> q == j, true);
		}
		sonar(j, SoundEvents.AMETHYST_BLOCK_CHIME, 0.9F, 1.1F);
	}

	/** Para los que están cerca o, si nadie lo ve, solo para él. */
	public static void sonar(ServerPlayer j, SoundEvent cual, float fuerza, float tono) {
		if (oculto(j)) {
			j.connection.send(new ClientboundSoundPacket(Holder.direct(cual), SoundSource.PLAYERS, j.getX(), j.getY(), j.getZ(), fuerza, tono, 0));
		} else {
			j.level().playSound(null, j.blockPosition(), cual, SoundSource.PLAYERS, fuerza, tono);
		}
	}

	public static void tick(int ahora) {
		if (!SALIDAS.isEmpty()) {
			SALIDAS.values().removeIf(cuando -> ahora - cuando >= REPETIR);
		}
		for (int i = PUESTOS.size() - 1; i >= 0; i--) {
			if (!PUESTOS.get(i).avanza()) {
				PUESTOS.remove(i).quitar();
			}
		}
	}

	// --- La animación ------------------------------------------------------------------------------------

	private void pasar(Fase nueva) {
		this.fase = nueva;
		this.t = 0;
		this.avisar(nueva);
		if (this.bedrock != null) {
			this.bedrock.con("fase", nueva.ordinal());
		}
	}

	/** @return si le queda algo por hacer */
	private boolean avanza() {
		if (this.de.hasDisconnected() && this.suyo) {
			return false;
		}
		if (this.java == null) {
			if (!this.lista()) {
				return ++this.paciencia < PACIENCIA;
			}
			this.poner();
			return true;
		}
		if (this.java.isRemoved() || !this.oculto && this.fase == Fase.ESPERA && oculto(this.de)) {
			return false;
		}
		this.t++;
		return switch (this.fase) {
			case ESPERA -> {
				if (this.t == 1) {
					this.mover(SUELO, 1, 0.1F, 50, ENTRA);
				} else if (this.t == 1 + ENTRA) {
					// Crece hasta que sale: así se ve cuánto falta. De una sola vez, que lo dibuja el ordenador de cada uno.
					this.mover(SUELO, 1, CRECIDO, 215, Math.max(1, this.dura - SUBE - ENTRA));
				}
				yield this.t < this.dura + REPETIR;
			}
			case SALE -> {
				if (this.t == 1) {
					this.mover(ALTO - 0.15F, 0.92F, FILO, 265, SUBE - 1);
				} else if (this.t == SUBE) {
					this.mover(ALTO, 0, 0.05F, 300, CIERRA);
				}
				yield this.t < SUBE + CIERRA;
			}
			case LLEGA -> {
				if (this.t == 1) {
					this.mover(ALTO - 0.1F, 0.92F, FILO, 30, ABRE);
				} else if (this.t == 1 + ABRE) {
					this.mover(SUELO, 1, FILO, 90, BAJA);
				} else if (this.t == 1 + ABRE + BAJA) {
					this.mover(HUNDIDO, 1.3F, 0, 130, SE_VA);
				}
				yield this.t <= ABRE + BAJA + SE_VA;
			}
			case CANCELA -> {
				if (this.t == 1) {
					this.mover(HUNDIDO, 0.6F, 0, 200, CIERRA);
				}
				yield this.t <= CIERRA;
			}
		};
	}

	/** Si se puede poner: el terreno está cargado y, en el caso de quien llega, ya lo tiene en su pantalla. */
	private boolean lista() {
		ChunkPos c = ChunkPos.containing(BlockPos.containing(this.p));
		if (!Terreno.hay(this.nivel, this.p.x, this.p.z, 0) || this.suyo && (!this.de.getChunkTrackingView().contains(c) || this.de.connection.chunkSender.isPending(c.pack()))) {
			this.faltan = this.suyo ? DIBUJA : 0;
			return false;
		}
		return --this.faltan < 0;
	}

	private void poner() {
		boolean sale = this.fase == Fase.SALE; // Sin espera: ya está abierto.
		this.t = 0;
		this.java = new Adorno.Figura(this.nivel, "viaje/aro", j -> Adorno.conGraficos(j) && !propio(j) && this.ve.test(j));
		this.java.setBrightnessOverride(PLENA);
		this.java.setViewRange(0.75F);
		this.java.setPos(this.p);
		this.mover(this.fase == Fase.LLEGA ? ALTO : SUELO, sale ? 1 : 0, sale ? FILO : 0, sale ? 215 : 0, 0);
		Vida.pasajera(this.nivel, this.java);
		this.bedrock = new FigurasBedrock.Ancla(this.nivel, "aro", this.ve).con("fase", this.fase.ordinal()).poner(this.p.x, this.p.y, this.p.z);
	}

	private void quitar() {
		if (this.java != null) {
			this.java.discard();
			this.bedrock.discard();
		}
	}

	private void mover(float y, float ancho, float alto, float grados, int tics) {
		Transformation f = Adorno.forma(0, y, 0, new Quaternionf().rotationY((float) Math.toRadians(-grados)), ancho, alto, ancho);
		this.java.mover(f, tics);
	}
}
