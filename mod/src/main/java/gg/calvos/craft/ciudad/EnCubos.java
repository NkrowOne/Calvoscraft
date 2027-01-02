package gg.calvos.craft.ciudad;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.Terreno;
import gg.calvos.craft.juego.Ropa;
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
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;

/**
 * La animación de los teletransportes: el jugador se deshace en cubitos con los colores de su ropa, que suben en espiral, y al llegar bajan y lo recomponen.
 * Aquí se decide cuándo y quién lo ve. A quien juega con el modpack se lo dibuja su ordenador (cliente/Cubos), con la ropa de verdad; a los demás, {@link CubosSencillos}.
 * De quien no está a la vista (un administrador en modo invisible, una poción) solo lo ve y lo oye él mismo.
 */
public final class EnCubos {
	/** La espera pide la salida con esta antelación: cuando viaja, acaba de deshacerse. */
	public static final int SUBE = 12;
	/** Los tics que se espera, como mucho, a que quien llega tenga el terreno en su pantalla; y lo que tarda su ordenador en dibujarlo. */
	private static final int PACIENCIA = 60, DIBUJA = 3;
	/** Cada cuántos tics se mira si alguien ha cambiado de skin. */
	private static final int ROPA = 100;
	/** Si se acaba de ver salir, no se repite: hay viajes que aún buscan sitio al terminar la espera. */
	private static final int REPETIR = 40;
	/** Lo que tarda en verse entero el sitio al que se llega, con margen. */
	private static final int LLEGANDO = 10 * 20;
	private static int ultimo = -LLEGANDO;
	/** Hasta dónde se ve, en bloques. */
	private static final int LEJOS = 96;
	public static final float FUERZA = 0.7F;

	/** En este orden los conocen el modpack y el paquete de Bedrock. */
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
	/** Para quien juega sin el modpack, si hay alguien cerca. */
	private CubosSencillos sencillos;
	private boolean puesto;
	private Fase fase;
	/** Tics desde que empezó la fase, y los que llegó a esperar. */
	private int t, espero;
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

	private boolean cerca(ServerPlayer j) {
		return j.position().distanceToSqr(this.p) < LEJOS * LEJOS && this.ve.test(j);
	}

	private void avisar(Fase f) {
		CubosPayload c = new CubosPayload(this.de.getId(), f.ordinal(), this.dura, this.p.x, this.p.y, this.p.z);
		boolean yaNo = oculto(this.de) && !this.oculto; // Se ha ocultado a mitad: los demás no deben ver nada más.
		for (ServerPlayer j : this.nivel.players()) {
			if (this.cerca(j) && propio(j) && (!yaNo || j == this.de || f == Fase.CANCELA)) {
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

	/** Termina la espera: empieza a deshacerse. */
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
		int ahora = nivel.getServer().getTickCount();
		ultimo = ahora;
		if (j.isSpectator() || j.isPassenger()) {
			return;
		}
		boolean aqui = nivel == j.level() && j.position().distanceToSqr(desde) < 3 * 3;
		if (!aqui && ahora - SALIDAS.getOrDefault(j.getUUID(), -REPETIR) >= REPETIR) {
			new EnCubos(j, nivel, desde, Fase.SALE, 0, oculto(j) ? q -> false : q -> q != j, false);
		}
		SALIDAS.remove(j.getUUID());
		if (!oculto(j)) {
			new EnCubos(j, (ServerLevel) j.level(), j.position(), Fase.LLEGA, 0, q -> q != j, false);
		}
		if (propio(j)) {
			ServerPlayNetworking.send(j, new CubosPayload(j.getId(), Fase.LLEGA.ordinal(), 0, j.getX(), j.getY(), j.getZ()));
		} else {
			new EnCubos(j, (ServerLevel) j.level(), j.position(), Fase.LLEGA, 0, q -> q == j, true);
		}
	}

	/** Si alguien acaba de viajar y quizá aún no ve todo lo que tiene alrededor. */
	public static boolean llegando() {
		return CalvosCraft.servidor().getTickCount() - ultimo < LLEGANDO;
	}

	/** Los hace herramientas/generar_sonidos_viaje.py. */
	public static SoundEvent sonido(boolean llega) {
		return SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath(CalvosCraft.ID, llega ? "viaje.llega" : "viaje.sale"));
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
		if (ahora % ROPA == 0) {
			// La skin se descarga aparte y, en Bedrock, llega un rato después de entrar: sin esto, los cubos del primer viaje salían grises.
			CalvosCraft.servidor().getPlayerList().getPlayers().forEach(Ropa::preparar);
		}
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
		this.espero = this.fase == Fase.ESPERA ? this.t : 0;
		this.fase = nueva;
		this.t = 0;
		this.avisar(nueva);
		if (this.sencillos != null) {
			this.sencillos.fase(nueva.ordinal());
		}
	}

	/** @return si le queda algo por hacer */
	private boolean avanza() {
		if (this.de.hasDisconnected() && this.suyo) {
			return false;
		}
		if (!this.puesto) {
			if (!this.lista()) {
				return ++this.paciencia < PACIENCIA;
			}
			this.poner();
			return true;
		}
		if (!this.oculto && this.fase == Fase.ESPERA && oculto(this.de)) {
			this.avisar(Fase.CANCELA);
			return false;
		}
		if (++this.t == 1 && (this.fase == Fase.SALE || this.fase == Fase.LLEGA)) {
			this.suena(this.fase == Fase.LLEGA);
		}
		CubosSencillos c = this.sencillos;
		if (c != null) {
			switch (this.fase) {
				case ESPERA -> c.espera(this.t);
				case SALE -> {
					c.recoge(this.t, this.espero, false);
					c.vuelo(this.t, false);
				}
				case LLEGA -> c.vuelo(this.t, true);
				case CANCELA -> c.recoge(this.t, this.espero, true);
			}
		}
		return this.t <= switch (this.fase) {
			case ESPERA -> this.dura + REPETIR;
			case SALE -> CubosSencillos.SALIDA;
			case LLEGA -> CubosSencillos.LLEGADA;
			case CANCELA -> CubosSencillos.CANCELACION;
		};
	}

	/** El sonido de sus cubos. Con el modpack lo pone su ordenador, al compás de lo que dibuja. */
	private void suena(boolean llega) {
		Holder<SoundEvent> cual = Holder.direct(sonido(llega));
		long semilla = this.nivel.getRandom().nextLong();
		for (ServerPlayer j : this.nivel.players()) {
			if (this.cerca(j) && !propio(j)) {
				j.connection.send(new ClientboundSoundPacket(cual, SoundSource.PLAYERS, this.p.x, this.p.y + 1, this.p.z, FUERZA, 1, semilla));
			}
		}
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
		this.puesto = true;
		this.t = 0;
		boolean enJava = false, enBedrock = false;
		for (ServerPlayer j : this.nivel.players()) {
			if (this.cerca(j)) {
				enJava |= Adorno.conGraficos(j) && !propio(j);
				enBedrock |= Adorno.esBedrock(j);
			}
		}
		if (enJava || enBedrock) {
			this.sencillos = new CubosSencillos(this.nivel, this.p, Ropa.de(this.de), this.fase.ordinal(), enJava, enBedrock, j -> !propio(j) && this.ve.test(j));
		}
	}

	private void quitar() {
		if (this.sencillos != null) {
			this.sencillos.quitar();
		}
	}
}
