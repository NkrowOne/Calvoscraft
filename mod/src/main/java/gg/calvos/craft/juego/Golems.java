package gg.calvos.craft.juego;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.Plano;
import java.util.UUID;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Util;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Leashable;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;

/** Los gólems de cobre de una base ordenan solo los cofres de esa base, y los de fuera no tocan los suyos. */
public final class Golems {
	/** El dueño de la base a la que pertenece, o el UUID nulo si es de fuera. */
	private static final AttachmentType<UUID> HOGAR = AttachmentRegistry.createPersistent(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "golem_base"), UUIDUtil.STRING_CODEC);

	private Golems() {
	}

	static void registrar() {
		ServerEntityEvents.ENTITY_LOAD.register((e, nivel) -> {
			if (e instanceof CopperGolem && !e.hasAttached(HOGAR)) {
				Bases.Base b = Bases.en(e);
				e.setAttached(HOGAR, b == null || Bases.comun(nivel, e.blockPosition()) ? Util.NIL_UUID : b.dueno);
			}
		});
	}

	/** Los que ya estaban en el sitio al protegerlo. */
	static void adoptar(ServerLevel nivel, Bases.Base b) {
		AABB zona = new AABB(b.minX(), nivel.getMinY(), b.minZ(), b.minX() + 48, nivel.getMaxY() + 1, b.minZ() + 48);
		nivel.getEntitiesOfClass(CopperGolem.class, zona).forEach(g -> g.setAttached(HOGAR, b.dueno));
	}

	public static boolean puede(Entity g, BlockPos cofre) {
		int zona = Bases.zona(g.level(), g.getBlockX(), g.getBlockZ());
		if (zona != Bases.zona(g.level(), cofre.getX(), cofre.getZ())) {
			return false;
		}
		UUID hogar = g.getAttachedOrElse(HOGAR, Util.NIL_UUID);
		Bases.Base b = Bases.en(g);
		if (b == null) {
			return Plano.enCiudad(g.getBlockX(), g.getBlockZ()) || Bases.de(hogar).bases.isEmpty();
		}
		if (!b.dueno.equals(hogar) && g instanceof Leashable l && l.getLeashHolder() instanceof Player j && Bases.permite(b, j)) {
			g.setAttached(HOGAR, b.dueno); // Llevado con una rienda por alguien de la base.
			return true;
		}
		return b.dueno.equals(hogar);
	}
}
