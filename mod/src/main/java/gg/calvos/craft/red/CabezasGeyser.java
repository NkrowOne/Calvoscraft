package gg.calvos.craft.red;

import gg.calvos.craft.ciudad.TumbaBedrock;
import java.lang.reflect.Field;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.world.phys.Vec3;
import org.cloudburstmc.math.vector.Vector3f;
import org.cloudburstmc.math.vector.Vector3i;
import org.geysermc.geyser.api.GeyserApi;
import org.geysermc.geyser.entity.VanillaEntities;
import org.geysermc.geyser.entity.spawn.EntitySpawnContext;
import org.geysermc.geyser.entity.type.player.SkullPlayerEntity;
import org.geysermc.geyser.level.block.Blocks;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.session.cache.SkullCache;
import org.geysermc.geyser.shaded.org.cloudburstmc.protocol.bedrock.data.entity.EntityDataTypes;
import org.slf4j.LoggerFactory;

/** Las cabezas de las tumbas. Geyser solo sabe ponerlas en el centro de un bloque y a su tamaño: aquí van más pequeñas y donde haga falta. */
final class CabezasGeyser implements TumbaBedrock.Cabezas {
	/** Lo que mide la de un bloque, por lo que encoge en la tumba. */
	private static final float TAMANO = 1.08F * 0.56F;
	private static final String STEVE = "http://textures.minecraft.net/texture/31f477eb1a7beee631c2ca64d06f8f68fa93a3386d04452ab27f43acdf1b60cb";

	private final GeyserApi geyser;
	private final Map<UUID, Map<UUID, Cabeza>> puestas = new ConcurrentHashMap<>();

	CabezasGeyser(GeyserApi geyser) {
		this.geyser = geyser;
	}

	private static final class Cabeza extends SkullPlayerEntity {
		Cabeza(GeyserSession sesion) {
			super(EntitySpawnContext.DUMMY_CONTEXT.apply(sesion, UUID.randomUUID(), VanillaEntities.PLAYER));
		}

		@Override
		protected void initializeMetadata() {
			super.initializeMetadata();
			this.metadata.put(EntityDataTypes.SCALE, TAMANO);
		}
	}

	private static void poner(SkullCache.Skull c, String campo, Object valor) throws ReflectiveOperationException {
		Field f = SkullCache.Skull.class.getDeclaredField(campo);
		f.setAccessible(true);
		f.set(c, valor);
	}

	@Override
	public void poner(UUID jugador, UUID cual, Vec3 pie, float rumbo, UUID dueno, String piel) {
		if (!(this.geyser.connectionByUuid(jugador) instanceof GeyserSession s)) {
			return;
		}
		s.ensureInEventLoop(() -> {
			try {
				SkullCache.Skull datos = new SkullCache.Skull(Vector3i.from(pie.x, pie.y, pie.z));
				poner(datos, "uuid", dueno);
				poner(datos, "skinUrl", piel == null ? STEVE : piel);
				poner(datos, "blockState", Blocks.PLAYER_HEAD.defaultBlockState());
				Cabeza c = new Cabeza(s);
				c.spawnEntity();
				c.updateSkull(datos);
				c.moveAbsoluteRaw(Vector3f.from(pie.x, pie.y, pie.z), rumbo, 0, rumbo, true, true);
				Cabeza antes = this.puestas.computeIfAbsent(jugador, j -> new ConcurrentHashMap<>()).put(cual, c);
				if (antes != null) {
					antes.despawnEntity();
				}
			} catch (ReflectiveOperationException | RuntimeException e) {
				LoggerFactory.getLogger("CalvosCraft").warn("No se puede poner la cabeza de una tumba en Bedrock", e);
			}
		});
	}

	@Override
	public void quitar(UUID jugador, UUID cual) {
		if (!(this.geyser.connectionByUuid(jugador) instanceof GeyserSession s)) {
			this.puestas.remove(jugador);
			return;
		}
		// Se busca dentro, detrás de las que esperan turno: si no, una que se pone y se quita seguida se queda flotando.
		s.ensureInEventLoop(() -> {
			Cabeza c = this.puestas.getOrDefault(jugador, Map.of()).get(cual);
			if (c != null) {
				this.puestas.get(jugador).remove(cual);
				c.despawnEntity();
			}
		});
	}
}
