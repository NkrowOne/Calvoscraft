package gg.calvos.craft.juego;

import com.mojang.math.Transformation;
import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.PaqueteRecursos;
import gg.calvos.craft.ciudad.FigurasBedrock;
import gg.calvos.craft.ciudad.Vida;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Vector3f;

/** El piano que se despliega delante de quien lo toca, con su banqueta, y se recoge cuando se levanta. El modelo sale de herramientas/generar_armas.py. */
final class PianoDeCola {
	/** Cuánto hay que cambiar el modelo, que va a 22 puntos por metro, y dónde quedan en él el centro de la banqueta y el suelo. */
	private static final float TALLA = 16 / 22F, BANQUETA = 18.6F, SUELO = -20;
	/** A qué altura se sienta; y en metros desde la banqueta, dónde empieza y acaba el piano, y cuánto ocupa a cada lado. */
	private static final double ASIENTO = .5, DELANTE = .4, FONDO = 1.9, LADO = .7;
	private static final int ABRE = 7, RECOGE = 5;
	/** Si delante no cabe, hacia dónde se prueba. */
	private static final float[] GIROS = {0, 30, -30, 60, -60, 90, -90, 135, -135, 180};

	private static final class Mueble extends Display.ItemDisplay {
		Mueble(ServerLevel nivel) {
			super(EntityTypes.ITEM_DISPLAY, nivel);
			ItemStack i = new ItemStack(Items.PAPER);
			i.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath(CalvosCraft.ID, "arma/piano"));
			this.setItemStack(i);
		}

		void talla(float cuanto, int tics) {
			float s = TALLA * cuanto;
			this.setTransformationInterpolationDuration(tics);
			this.setTransformationInterpolationDelay(0);
			this.setTransformation(new Transformation(new Vector3f(s * BANQUETA / 16, -s * SUELO / 16, 0), null, new Vector3f(s), null));
		}

		/** Sin los modelos del servidor sería un papel. */
		@Override
		public boolean broadcastToPlayer(ServerPlayer j) {
			return PaqueteRecursos.tiene(j) && !Bedrock.es(j) && super.broadcastToPlayer(j);
		}

		@Override
		public boolean shouldBeSaved() {
			return false;
		}
	}

	/** El asiento, invisible. Es un soporte de armadura para que el cuerpo quede siempre de frente al teclado aunque se mire a los lados. */
	private static final class Banqueta extends ArmorStand {
		Banqueta(ServerLevel nivel) {
			super(EntityTypes.ARMOR_STAND, nivel);
			this.entityData.set(DATA_CLIENT_FLAGS, (byte) CLIENT_FLAG_MARKER);
			this.setInvisible(true);
			this.setNoGravity(true);
			this.setSilent(true);
		}

		@Override
		public boolean shouldBeSaved() {
			return false;
		}
	}

	/** @param figura el mismo piano, para los de Bedrock */
	private record Puesto(Mueble piano, FigurasBedrock.Ancla figura, Banqueta asiento, Vec3 sitio) {
	}

	private record Recogido(Mueble piano, int cuando) {
	}

	private static final Map<UUID, Puesto> ABIERTOS = new HashMap<>();
	private static final List<Recogido> RECOGIDOS = new ArrayList<>();

	private PianoDeCola() {
	}

	private static Vec3 hacia(float giro) {
		return Vec3.directionFromRotation(0, giro);
	}

	private static boolean libre(ServerLevel nivel, Vec3 p) {
		BlockPos b = BlockPos.containing(p);
		VoxelShape s = nivel.getBlockState(b).getCollisionShape(nivel, b);
		// Una alfombra no estorba.
		return s.isEmpty() || b.getY() + s.max(Direction.Axis.Y) <= p.y;
	}

	private static boolean cabe(ServerLevel nivel, Vec3 sitio, float giro) {
		Vec3 de = hacia(giro), lado = hacia(giro + 90);
		for (double f = DELANTE; f <= FONDO; f += .3) {
			for (double l = -LADO; l <= LADO + .01; l += LADO / 2) {
				Vec3 p = sitio.add(de.scale(f)).add(lado.scale(l));
				if (!libre(nivel, p.add(0, .15, 0)) || !libre(nivel, p.add(0, .85, 0)) || !libre(nivel, p.add(0, 1.4, 0)) || libre(nivel, p.add(0, -.2, 0))) {
					return false;
				}
			}
		}
		return true;
	}

	/** Lo despliega y sienta al jugador. Si no hay sitio, toca de pie, sin piano. */
	static void abrir(ServerPlayer j) {
		if (ABIERTOS.containsKey(j.getUUID()) || j.isPassenger() || !j.onGround() || j.isInWater()) {
			return;
		}
		ServerLevel nivel = j.level();
		Vec3 sitio = j.position();
		float giro = Float.NaN;
		for (float g : GIROS) {
			if (Float.isNaN(giro) && cabe(nivel, sitio, j.getYRot() + g)) {
				giro = j.getYRot() + g;
			}
		}
		if (Float.isNaN(giro)) {
			j.sendSystemMessage(Texto.de("&7Aquí no cabe el piano. Puedes tocar de pie o buscar un sitio más amplio."), true);
			return;
		}
		Mueble piano = new Mueble(nivel);
		piano.setPos(sitio);
		// El modelo mira hacia un lado: el teclado queda frente a quien toca.
		piano.setYRot(giro + 90);
		piano.talla(.05F, 0);
		Banqueta asiento = new Banqueta(nivel);
		asiento.setPos(sitio.add(0, ASIENTO, 0));
		asiento.setYRot(giro);
		asiento.setYBodyRot(giro);
		// Con la cámara fuera (F5), un poco más lejos: así cabe el piano entero.
		asiento.getAttribute(Attributes.CAMERA_DISTANCE).setBaseValue(5);
		// Sin corazones encima de la comida, como Vida.ASIENTO.
		asiento.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1);
		Vida.pasajera(nivel, piano);
		Vida.pasajera(nivel, asiento);
		j.teleportTo(nivel, sitio.x, sitio.y, sitio.z, Set.of(), giro, 7, true);
		if (!j.startRiding(asiento, true, false)) {
			piano.discard();
			asiento.discard();
			return;
		}
		FigurasBedrock.Ancla figura = new FigurasBedrock.Ancla(nivel, "obra").con("cual", FigurasBedrock.obra("arma/piano")).con("giro", Mth.wrapDegrees(giro + 90)).poner(sitio.x, sitio.y, sitio.z);
		ABIERTOS.put(j.getUUID(), new Puesto(piano, figura, asiento, sitio));
		// Así deja de verse en la mano: ver «ficha» en generar_armas.py.
		j.startUsingItem(Feria.manoCon(j, "piano"));
		// Tapa el aviso del juego de cómo bajarse: al cerrar el teclado se levanta solo.
		j.sendSystemMessage(Texto.de(""), true);
		nivel.playSound(null, sitio.x, sitio.y + 1, sitio.z, SoundEvents.BARREL_OPEN, SoundSource.PLAYERS, .7F, .8F);
		Vec3 medio = sitio.add(hacia(giro).scale(1.1));
		nivel.sendParticles(ParticleTypes.POOF, medio.x, medio.y + .5, medio.z, 14, .5, .3, .5, .02);
	}

	/** Si se ha levantado sin cerrar el teclado, o algo se ha llevado la banqueta. */
	static boolean levantado(ServerPlayer j) {
		Puesto p = ABIERTOS.get(j.getUUID());
		return p != null && (j.getVehicle() != p.asiento || p.asiento.isRemoved());
	}

	static void recoger(ServerPlayer j) {
		Puesto p = ABIERTOS.remove(j.getUUID());
		if (p == null) {
			return;
		}
		boolean sentado = j.getVehicle() == p.asiento;
		if (sentado) {
			j.stopRiding();
		}
		p.asiento.discard();
		p.figura.discard();
		if (sentado && j.isAlive() && !j.isRemoved()) {
			if (j.hasDisconnected()) {
				j.setPos(p.sitio);
			} else {
				j.teleportTo(p.piano.level() instanceof ServerLevel n ? n : j.level(), p.sitio.x, p.sitio.y, p.sitio.z, Set.of(), j.getYRot(), j.getXRot(), true);
			}
			j.resetFallDistance();
		}
		p.piano.talla(.03F, RECOGE);
		p.piano.level().playSound(null, p.sitio.x, p.sitio.y + 1, p.sitio.z, SoundEvents.BARREL_CLOSE, SoundSource.PLAYERS, .6F, .9F);
		RECOGIDOS.add(new Recogido(p.piano, CalvosCraft.servidor().getTickCount() + RECOGE + 1));
	}

	static void tick() {
		int ahora = CalvosCraft.servidor().getTickCount();
		RECOGIDOS.removeIf(r -> {
			if (ahora >= r.cuando) {
				r.piano.discard();
			}
			return ahora >= r.cuando;
		});
		for (Puesto p : ABIERTOS.values()) {
			// Un tic después de aparecer, para que se vea crecer.
			if (p.piano.tickCount == 2) {
				p.piano.talla(1, ABRE);
			}
		}
	}
}
