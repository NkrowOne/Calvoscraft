package gg.calvos.craft.red;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.juego.AvisosBedrock;
import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.IntFunction;
import org.geysermc.geyser.api.GeyserApi;
import org.geysermc.geyser.registry.Registries;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.session.cache.EntityCache;
import org.geysermc.geyser.shaded.org.cloudburstmc.protocol.bedrock.packet.InteractPacket;
import org.geysermc.geyser.shaded.org.cloudburstmc.protocol.bedrock.packet.TextPacket;
import org.geysermc.geyser.translator.protocol.PacketTranslator;
import org.geysermc.geyser.translator.protocol.java.JavaUpdateAdvancementsTranslator;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.ClientboundUpdateAdvancementsPacket;

/** Manda por Geyser las tarjetas de {@link AvisosBedrock} y le avisa cuando alguien se agacha y abre el inventario. */
record AvisosGeyser(GeyserApi geyser) implements AvisosBedrock.Avisador {
	/** Lo que tarda el juego en leer el último dato del indicador de ataque, en milisegundos: si llega otro a la vez, se pierde uno de los dos. */
	private static final long AIRE = 150;
	/** Las barras de jefe que tiene cada uno: Geyser no las cuenta. */
	private static final Field BARRAS = barras();

	private static final Map<UUID, String> DICHO = new java.util.concurrent.ConcurrentHashMap<>();

	static void preparar(GeyserApi geyser) {
		AvisosBedrock.avisador = new AvisosGeyser(geyser);
		AvisosBedrock.inventario = id -> {
			if (geyser.connectionByUuid(id) instanceof GeyserSession s) {
				s.ensureInEventLoop(() -> {
					InteractPacket p = new InteractPacket();
					p.setAction(InteractPacket.Action.OPEN_INVENTORY);
					@SuppressWarnings("unchecked")
					PacketTranslator<InteractPacket> t = (PacketTranslator<InteractPacket>) Registries.BEDROCK_PACKET_TRANSLATORS.get(InteractPacket.class);
					t.translate(s, p);
				});
			}
		};
		@SuppressWarnings("unchecked")
		PacketTranslator<InteractPacket> antes = (PacketTranslator<InteractPacket>) Registries.BEDROCK_PACKET_TRANSLATORS.get(InteractPacket.class);
		if (!(antes instanceof Gesto)) {
			Registries.BEDROCK_PACKET_TRANSLATORS.register(InteractPacket.class, new Gesto(antes));
			Registries.JAVA_PACKET_TRANSLATORS.register(ClientboundUpdateAdvancementsPacket.class, new Logros());
		}
	}

	private static Field barras() {
		try {
			Field f = EntityCache.class.getDeclaredField("bossBars");
			f.setAccessible(true);
			return f;
		} catch (ReflectiveOperationException e) {
			CalvosCraft.LOG.warn("Esta versión de Geyser guarda de otra manera las barras de jefe: las tarjetas no se apartan de ellas", e);
			return null;
		}
	}

	private static int cuantas(GeyserSession s) {
		try {
			return BARRAS == null ? 0 : ((Map<?, ?>) BARRAS.get(s.getEntityCache())).size();
		} catch (IllegalAccessException e) {
			return 0;
		}
	}

	@Override
	public void manda(UUID jugador, IntFunction<String> texto) {
		if (this.geyser.connectionByUuid(jugador) instanceof GeyserSession s) {
			s.ensureInEventLoop(() -> {
				if (s.isNeedAttackCooldownClear() || System.currentTimeMillis() - s.getLastHitTime() < AIRE) {
					return; // Está atacando: se repite dentro de un segundo.
				}
				TextPacket t = new TextPacket();
				t.setType(TextPacket.Type.TIP);
				t.setNeedsTranslation(false);
				t.setSourceName("");
				t.setXuid("");
				t.setPlatformChatId("");
				t.setMessage(texto.apply(cuantas(s)));
				String letra = t.getMessage().toString().substring(0, Math.min(12, t.getMessage().toString().length()));
				if (!letra.equals(DICHO.put(jugador, letra))) {
					CalvosCraft.LOG.info("PRUEBA aviso de {}: «{}», con {} barras", jugador, letra, cuantas(s));
				}
				s.sendUpstreamPacket(t);
			});
		}
	}

	/** Bedrock pide el inventario y espera a que se lo abran: si no se contesta, no pasa nada. Es lo que hace el propio Geyser con otra ventana abierta. */
	private static final class Gesto extends PacketTranslator<InteractPacket> {
		private final PacketTranslator<InteractPacket> original;

		private Gesto(PacketTranslator<InteractPacket> original) {
			this.original = original;
		}

		@Override
		public void translate(GeyserSession s, InteractPacket p) {
			// Montado, el inventario puede ser el del animal o el de la barca; y agacharse es bajarse.
			if (p.getAction() == InteractPacket.Action.OPEN_INVENTORY && s.isSneaking() && s.getInventoryHolder() == null && s.getPlayerEntity().getVehicle() == null) {
				AvisosBedrock.gesto(s.javaUuid(), () -> s.ensureInEventLoop(() -> this.original.translate(s, p)));
			} else {
				this.original.translate(s, p);
			}
		}
	}

	/** Los progresos que salen en una tarjeta no salen además en el aviso de Geyser. */
	private static final class Logros extends JavaUpdateAdvancementsTranslator {
		@Override
		public void sendAdvancementToasts(GeyserSession s, ClientboundUpdateAdvancementsPacket p) {
			Map<String, Map<String, Long>> sinTarjeta = new HashMap<>(p.getProgress());
			sinTarjeta.keySet().removeIf(logro -> AvisosBedrock.conTarjeta(s.javaUuid(), logro));
			super.sendAdvancementToasts(s, sinTarjeta.size() == p.getProgress().size() ? p : p.withProgress(sinTarjeta));
		}
	}
}
