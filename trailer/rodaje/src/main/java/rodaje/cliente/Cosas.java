package rodaje.cliente;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Interaction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Criaturas y objetos que solo existen en este cliente y van exactamente por donde se les dice, imagen a imagen.
 * En un plano: "cosas": [{"tipo": "happy_ghast", "ruta": [{"t": 0, "p": [x, y, z], "r": [giro, inclinación]}, …], "lleva": {"body": "purple_harness"}, "montada": true}].
 */
final class Cosas {
	private record Cosa(Entity e, Camara ruta) {
	}

	/** No cae ni choca: va por su ruta. */
	private static final class Flecha extends Arrow {
		Flecha(Level n) {
			super(EntityTypes.ARROW, n);
		}

		@Override
		public void tick() {
			tickCount++;
		}
	}

	private static final List<Cosa> PUESTAS = new ArrayList<>();
	private static final List<Entity> JINETES = new ArrayList<>();
	private static JsonObject plano;

	private Cosas() {
	}

	static void poner(Minecraft mc, JsonObject o) {
		if (o == plano && PUESTAS.stream().noneMatch(c -> c.e.isRemoved() || c.e.level() != mc.level)) {
			return;
		}
		quitar(mc);
		plano = o;
		if (!o.has("cosas") || mc.level == null) {
			return;
		}
		int i = 0;
		for (JsonElement x : o.getAsJsonArray("cosas")) {
			JsonObject c = x.getAsJsonObject();
			String tipo = c.get("tipo").getAsString();
			Entity e = tipo.equals("arrow") ? new Flecha(mc.level) : BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace(tipo)).create(mc.level, EntitySpawnReason.COMMAND);
			e.setId(-772000 - i++);
			e.setNoGravity(true);
			e.setSilent(true);
			e.noPhysics = true;
			if (c.has("lleva") && e instanceof LivingEntity l) {
				for (var q : c.getAsJsonObject("lleva").entrySet()) {
					l.setItemSlot(EquipmentSlot.byName(q.getKey()), new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(q.getValue().getAsString()))));
				}
			}
			JsonObject r = new JsonObject();
			r.add("camara", c.getAsJsonArray("ruta"));
			Cosa n = new Cosa(e, new Camara(r));
			PUESTAS.add(n);
			colocar(n, Director.video());
			mc.level.addEntity(e);
			if (c.has("montada")) {
				Interaction j = new Interaction(EntityTypes.INTERACTION, mc.level);
				j.setId(-773000 - i);
				j.setPos(e.position());
				mc.level.addEntity(j);
				j.startRiding(e, true, false);
				JINETES.add(j);
			}
		}
	}

	private static void colocar(Cosa c, double t) {
		Camara.Vista v = c.ruta.en(t, 1);
		c.e.snapTo(v.x, v.y, v.z, v.yaw, v.pitch);
		c.e.setDeltaMovement(Vec3.ZERO);
		if (c.e instanceof LivingEntity l) {
			l.yBodyRot = l.yBodyRotO = l.yHeadRot = l.yHeadRotO = v.yaw;
		}
		c.e.setOldPosAndRot();
	}

	/** Después de los ticks y antes de dibujar. */
	static void mover(double t) {
		for (Cosa c : PUESTAS) {
			colocar(c, t);
		}
	}

	/** Un punto fijo respecto a la cosa: a su derecha, hacia arriba y hacia delante. Devuelve también su giro. */
	static double[] punto(int i, JsonArray d) {
		Entity e = PUESTAS.get(i).e;
		double a = Math.toRadians(e.getYRot()), c = d.get(0).getAsDouble(), f = d.get(2).getAsDouble();
		return new double[] {e.getX() - Math.cos(a) * c - Math.sin(a) * f, e.getY() + d.get(1).getAsDouble(), e.getZ() - Math.sin(a) * c + Math.cos(a) * f, e.getYRot()};
	}

	static void quitar(Minecraft mc) {
		for (Entity j : JINETES) {
			j.stopRiding();
			borrar(mc, j);
		}
		for (Cosa c : PUESTAS) {
			borrar(mc, c.e);
		}
		JINETES.clear();
		PUESTAS.clear();
		plano = null;
	}

	private static void borrar(Minecraft mc, Entity e) {
		if (mc.level != null && e.level() == mc.level) {
			mc.level.removeEntity(e.getId(), Entity.RemovalReason.DISCARDED);
		}
	}
}
