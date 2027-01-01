package gg.calvos.craft.cliente;

import gg.calvos.craft.red.MareoPayload;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;

/** Inclina la vista a un lado y a otro a quien ha bebido de más. Cuánto lo dice el servidor (juego/Mareo); el ajuste «Efectos de distorsión» lo reduce o lo quita. */
public final class Tambaleo {
	private static final float GRADOS = 5;
	private static float ahora, destino;

	private Tambaleo() {
	}

	static void registrar() {
		PayloadTypeRegistry.clientboundPlay().register(MareoPayload.TYPE, MareoPayload.STREAM_CODEC);
		ClientPlayNetworking.registerGlobalReceiver(MareoPayload.TYPE, (m, contexto) -> destino = Mth.clamp(m.cuanto(), 0, 1));
		ClientPlayConnectionEvents.DISCONNECT.register((h, mc) -> ahora = destino = 0);
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (ahora != destino) {
				ahora = Mth.approach(ahora, destino, 0.01F);
			}
		});
	}

	/** Lo que se inclina la cámara en este instante, en radianes. */
	public static float giro() {
		if (ahora <= 0) {
			return 0;
		}
		double t = Util.getMillis() / 1000.0;
		return (float) (ahora * Minecraft.getInstance().options.screenEffectScale().get() * Math.toRadians(GRADOS) * (0.75 * Math.sin(t * 1.25) + 0.45 * Math.sin(t * 0.57 + 1)));
	}
}
