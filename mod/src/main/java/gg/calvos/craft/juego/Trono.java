package gg.calvos.craft.juego;

import gg.calvos.craft.ciudad.Vida;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** Sentarse en el Trono del rey, el mueble del botín del asalto (ver {@link Botin} y {@link Miniaturas}). Se sienta cualquiera que esté en la parcela; para moverlo, su dueño lo toca agachado. */
final class Trono {
	/** A qué altura queda el cojín, lo que mide el modelo (herramientas/generar_trono.py) y a cuánto del centro se deja a quien se levanta. */
	static final float ESCALA = 0.75F;
	private static final double COJIN = 12.5 / 16 * ESCALA, DELANTE = 1.15;

	private record Sentado(ServerPlayer jugador, Entity soporte, Direction mira) {
	}

	private static final Map<BlockPos, Sentado> SENTADOS = new HashMap<>();

	private Trono() {
	}

	static void sentar(ServerPlayer j, BlockPos p, Direction mira) {
		if (SENTADOS.containsKey(p)) {
			j.sendSystemMessage(Texto.de("&fEl trono está ocupado"), true);
			return;
		}
		if (j.isPassenger()) {
			return;
		}
		ServerLevel nivel = j.level();
		Entity soporte = Vida.deNbt(nivel, "{id:\"minecraft:armor_stand\",Invisible:1b,NoGravity:1b,Invulnerable:1b,Silent:1b,Marker:1b,Small:1b}");
		// Un poco hacia delante: la espalda queda en el respaldo.
		Vec3 cojin = Vec3.atBottomCenterOf(p).add(mira.getStepX() * 0.12, COJIN, mira.getStepZ() * 0.12);
		soporte.setPos(cojin);
		soporte.setYRot(mira.toYRot());
		soporte.setYBodyRot(mira.toYRot());
		Vida.pasajera(nivel, soporte);
		j.teleportTo(nivel, cojin.x, cojin.y, cojin.z, Set.of(), mira.toYRot(), 0, true);
		SENTADOS.put(p.immutable(), new Sentado(j, soporte, mira));
		if (!j.startRiding(soporte, true, false)) {
			levantar(p);
		}
	}

	static void tick() {
		if (SENTADOS.isEmpty()) {
			return;
		}
		for (Map.Entry<BlockPos, Sentado> e : List.copyOf(SENTADOS.entrySet())) {
			Sentado s = e.getValue();
			if (s.jugador.isRemoved() || !s.jugador.isAlive() || s.jugador.getVehicle() != s.soporte || s.soporte.isRemoved()) {
				levantar(e.getKey());
			}
		}
	}

	/** Lo deja de pie delante; si ya se ha ido a otro sitio, allí se queda. */
	static void levantar(BlockPos p) {
		Sentado s = SENTADOS.remove(p);
		if (s == null) {
			return;
		}
		ServerPlayer j = s.jugador;
		if (j.getVehicle() == s.soporte) {
			j.stopRiding();
		}
		s.soporte.discard();
		if (!j.isRemoved() && j.isAlive() && j.level() == s.soporte.level() && j.position().distanceToSqr(Vec3.atBottomCenterOf(p)) < 9) {
			Vec3 pie = Vec3.atBottomCenterOf(p).add(s.mira.getStepX() * DELANTE, 0.05, s.mira.getStepZ() * DELANTE);
			boolean cabe = j.level().noCollision(j, j.getDimensions(j.getPose()).makeBoundingBox(pie));
			Vec3 sitio = cabe ? pie : Vec3.atBottomCenterOf(p).add(0, 1.05, 0);
			j.teleportTo(j.level(), sitio.x, sitio.y, sitio.z, Set.of(), j.getYRot(), j.getXRot(), true);
		}
	}
}
