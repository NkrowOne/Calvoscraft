package gg.calvos.craft.juego;

import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.Modpack;
import io.github.kosmx.emotes.api.events.server.ServerEmoteEvents;
import io.github.kosmx.emotes.common.network.objects.NetData;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/**
 * Los gestos de {@link Gestos} en Bedrock: se le manda a cada uno qué animación hace quién, una sola vez, y su juego la mueve. Están en el paquete de recursos: herramientas/gestos_bedrock.py.
 * Los demás gestos de Emotecraft los sigue llevando su extensión para Geyser, si está.
 */
public final class GestosBedrock {
	/** Pone la cámara delante de quien hace el gesto, o se la devuelve. Lo pone la extensión de Geyser al arrancar. */
	public static volatile Camara camara;
	/** Desde cuántos bloques se manda, y desde cuántos se olvida que alguien lo veía. */
	private static final int CERCA = 48, LEJOS = 64;
	/** Lo que tarda en mandarse a quien llega con el baile empezado: antes de eso puede que aún no tenga delante a quien baila. */
	private static final int LLEGA = 20;
	/** Lo que se puede mover quien hace el gesto sin que termine, en bloques. */
	private static final double QUIETO = 0.25;

	public interface Camara {
		void delante(UUID jugador, boolean si);
	}

	private static final class Hecho {
		final Gestos.Gesto gesto;
		final int quien, empieza;
		final Vec3 donde;
		/** Cuándo se acercó cada uno, o -1 si ya lo está viendo. */
		final Map<UUID, Integer> ven = new HashMap<>();

		Hecho(Gestos.Gesto gesto, ServerPlayer j, int empieza) {
			this.gesto = gesto;
			this.quien = j.getId();
			this.empieza = empieza;
			this.donde = j.position();
		}
	}

	private static final Map<UUID, Hecho> HECHOS = new HashMap<>();

	private GestosBedrock() {
	}

	static void registrar() {
		ServerEmoteEvents.EMOTE_PLAY.register((animacion, tic, quien) -> CalvosCraft.servidor().execute(() -> empieza(quien, Gestos.Gesto.de(animacion.get()))));
		ServerEmoteEvents.EMOTE_STOP_BY_USER.register((animacion, quien) -> CalvosCraft.servidor().execute(() -> acaba(quien, true)));
		ServerTickEvents.END_SERVER_TICK.register(s -> {
			if (!HECHOS.isEmpty() && s.getTickCount() % 2 == 0) {
				tick(s.getTickCount());
			}
		});
	}

	private static void empieza(UUID quien, Gestos.Gesto g) {
		ServerPlayer j = CalvosCraft.servidor().getPlayerList().getPlayer(quien);
		acaba(quien, g == null || j == null);
		if (g == null || j == null || PosturaBedrock.avisador == null) {
			return;
		}
		Hecho h = new Hecho(g, j, CalvosCraft.servidor().getTickCount());
		HECHOS.put(quien, h);
		if (Bedrock.es(j) && camara != null) {
			camara.delante(quien, true);
		}
		ensena(j, h, h.empieza);
	}

	/** Uno de los nuestros (herramientas/generar_ademanes.py), que el servidor le manda hacer: en Java lo enseña el modpack. */
	public static void cuerpo(ServerPlayer j, String cual) {
		if (PosturaBedrock.avisador == null) {
			return;
		}
		for (ServerPlayer q : j.level().players()) {
			if (Bedrock.es(q) && q.distanceToSqr(j) <= CERCA * CERCA) {
				PosturaBedrock.avisador.anima(q.getUUID(), j.getId(), "animation.calvoscraft.cuerpo." + cual, .25F);
			}
		}
	}

	/** @param suelta si hay que decírselo a quienes lo ven, y no viene otro gesto detrás */
	private static void acaba(UUID quien, boolean suelta) {
		Hecho h = HECHOS.remove(quien);
		if (h == null || !suelta) {
			return;
		}
		h.ven.forEach((q, desde) -> {
			if (desde < 0) {
				PosturaBedrock.avisador.anima(q, h.quien, "animation.calvoscraft.gesto.fin", .25F);
			}
		});
		ServerPlayer j = CalvosCraft.servidor().getPlayerList().getPlayer(quien);
		if (j != null && Bedrock.es(j) && camara != null) {
			camara.delante(quien, false);
		}
	}

	private static void tick(int ahora) {
		for (Map.Entry<UUID, Hecho> e : Map.copyOf(HECHOS).entrySet()) {
			ServerPlayer j = CalvosCraft.servidor().getPlayerList().getPlayer(e.getKey());
			Hecho h = e.getValue();
			if (j == null || j.getId() != h.quien || h.gesto.dura > 0 && ahora - h.empieza >= h.gesto.dura) {
				acaba(e.getKey(), true);
			} else if (j.position().distanceToSqr(h.donde) > QUIETO * QUIETO && (Bedrock.es(j) || Modpack.de(j) == Modpack.Estado.NO)) {
				// Con el modpack lo decide Emotecraft en el ordenador de cada uno. A los demás los para el servidor.
				Gestos.parar(j);
				acaba(e.getKey(), true);
			} else {
				ensena(j, h, ahora);
			}
		}
	}

	private static void ensena(ServerPlayer j, Hecho h, int ahora) {
		for (ServerPlayer q : j.level().players()) {
			if (!Bedrock.es(q)) {
				continue;
			}
			double lejos = q.distanceToSqr(j);
			if (lejos > LEJOS * LEJOS) {
				h.ven.remove(q.getUUID());
			} else if (lejos <= CERCA * CERCA) {
				int desde = h.ven.computeIfAbsent(q.getUUID(), k -> ahora);
				// Uno corto que ya va por la mitad no se le enseña desde el principio a quien llega ahora.
				if (desde >= 0 && (ahora == h.empieza || h.gesto.dura == 0 && ahora - desde >= LLEGA)) {
					PosturaBedrock.avisador.anima(q.getUUID(), h.quien, "animation.calvoscraft.gesto." + h.gesto.clave(), .25F);
					h.ven.put(q.getUUID(), -1);
				}
			}
		}
	}

	/** Lo que Emotecraft no tiene que mandarle a quien juega en Bedrock, porque ya lo mueve su paquete. */
	public static boolean sobra(ServerPlayer j, NetData datos) {
		return PosturaBedrock.avisador != null && datos.emoteData != null && Bedrock.es(j) && Gestos.Gesto.de(datos.emoteData.get()) != null;
	}
}
