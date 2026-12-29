package gg.calvos.craft.ciudad;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.function.ObjIntConsumer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;

/**
 * La noria que ven los de Bedrock. Geyser no traduce los modelos de Java, así que a ellos se les manda una sola entidad, puesta en el eje,
 * que {@link gg.calvos.craft.red.ExtensionGeyser} cambia por la del paquete de servidor/bedrock. El giro lo anima su propio juego;
 * de aquí solo sale, una vez por ciclo, por dónde va.
 */
public final class NoriaBedrock {
	/** Siempre el mismo, para reconocerla al otro lado. */
	public static final UUID ID = UUID.nameUUIDFromBytes("calvoscraft:noria".getBytes(StandardCharsets.UTF_8));
	/** Lo pone la extensión de Geyser al arrancar; sin Geyser se queda vacío. */
	public static volatile ObjIntConsumer<UUID> avisador;
	private static volatile int fase;

	private NoriaBedrock() {
	}

	/** Por dónde va la rueda, en 256 partes de vuelta. */
	public static int fase() {
		return fase;
	}

	static void avisar(ServerLevel nivel, int nueva) {
		fase = nueva;
		ObjIntConsumer<UUID> a = avisador;
		if (a != null) {
			for (ServerPlayer j : nivel.players()) {
				if (Adorno.esBedrock(j)) {
					a.accept(j.getUUID(), nueva);
				}
			}
		}
	}

	/** Un cristal del End, que es de lo poco que Geyser traduce sin añadirle nada suyo. Los de Java no lo reciben. */
	static final class Ancla extends EndCrystal {
		Ancla(ServerLevel nivel) {
			super(EntityTypes.END_CRYSTAL, nivel);
			this.setUUID(ID);
			this.setShowBottom(false);
			this.setPermanentlyInvulnerable(true);
			this.setNoGravity(true);
		}

		@Override
		public void tick() {
		}

		/** Si alguien pudiera golpearlo, explotaría. */
		@Override
		public boolean isAttackable() {
			return false;
		}

		@Override
		public boolean broadcastToPlayer(ServerPlayer j) {
			return Adorno.esBedrock(j) && super.broadcastToPlayer(j);
		}

		@Override
		public boolean shouldBeSaved() {
			return false;
		}
	}
}
