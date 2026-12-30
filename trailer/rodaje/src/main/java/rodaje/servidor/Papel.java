package rodaje.servidor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.Vec3;

/** Lo que hace un actor en un plano: una lista de órdenes con su segundo. */
final class Papel {
	private record Paso(double t, JsonObject o) {
	}

	private final Estudio.Plano plano;
	private final List<Paso> pasos = new ArrayList<>();
	private int siguiente;
	private Vec3 destino;
	private boolean corre;
	private JsonElement mira;
	private String pelea;
	private Double frente;
	private double garra = 1;
	private double radio;
	private Vec3 casa;
	private double[][] vuelo;
	private double giro = 28;
	private int lado, cambia, descanso;
	private float adelante, costado;
	private boolean salta;
	private boolean planea;
	private final Random azar;

	Papel(Estudio.Plano plano, JsonObject o, int semilla) {
		this.plano = plano;
		azar = new Random(semilla);
		if (o.has("hace")) {
			for (JsonElement e : o.getAsJsonArray("hace")) {
				pasos.add(new Paso(e.getAsJsonObject().get("t").getAsDouble(), e.getAsJsonObject()));
			}
			pasos.sort((a, b) -> Double.compare(a.t, b.t));
		}
	}

	private static Vec3 vec(JsonElement e) {
		JsonArray a = e.getAsJsonArray();
		return new Vec3(a.get(0).getAsDouble(), a.get(1).getAsDouble(), a.get(2).getAsDouble());
	}

	boolean rodando() {
		return Estudio.rueda(plano);
	}

	private Entity quien(String nombre) {
		return plano.quien(nombre);
	}

	void mover(Actor a) {
		double t = plano.t();
		if (casa == null) {
			casa = a.position();
		}
		adelante = costado = 0;
		salta = false;
		while (siguiente < pasos.size() && pasos.get(siguiente).t <= t + 1e-6) {
			orden(a, pasos.get(siguiente++).o);
		}
		if (!a.isAlive()) {
			return;
		}
		if (vuelo != null) {
			volar(a, t);
		} else if (pelea != null && quien(pelea) instanceof LivingEntity e && e.isAlive() && e != a) {
			pelear(a, e);
		} else {
			if (radio > 0) {
				pasear(a);
			}
			if (destino != null) {
				andar(a);
			}
		}
		if (mira != null) {
			Vec3 v = objetivo();
			if (v != null) {
				girar(a, v, giro);
			}
		}
		a.xxa = costado;
		a.zza = adelante;
		a.setJumping(salta);
	}

	private Vec3 objetivo() {
		if (mira.isJsonArray()) {
			return vec(mira);
		}
		Entity e = quien(mira.getAsString());
		return e == null ? null : e.getEyePosition();
	}

	private void orden(Actor a, JsonObject o) {
		ServerLevel n = a.level();
		if (o.has("tp")) {
			JsonArray p = o.getAsJsonArray("tp");
			a.llevar(n, p.get(0).getAsDouble(), p.get(1).getAsDouble(), p.get(2).getAsDouble(), p.size() > 3 ? p.get(3).getAsFloat() : a.getYRot(), p.size() > 4 ? p.get(4).getAsFloat() : 0);
		}
		if (o.has("ir")) {
			destino = vec(o.get("ir"));
			corre = o.has("corre") && o.get("corre").getAsBoolean();
			radio = 0;
			pelea = null;
			vuelo = null;
		}
		if (o.has("giro")) {
			giro = o.get("giro").getAsDouble();
		}
		if (o.has("mira")) {
			mira = o.get("mira").isJsonNull() || o.get("mira").isJsonPrimitive() && o.get("mira").getAsString().isEmpty() ? null : o.get("mira");
		}
		if (o.has("para")) {
			destino = null;
			pelea = null;
			radio = 0;
			vuelo = null;
			a.setSprinting(false);
		}
		if (o.has("salta")) {
			salta = true;
		}
		if (o.has("agacha")) {
			boolean si = o.get("agacha").getAsBoolean();
			a.setShiftKeyDown(si);
			a.setPose(si ? Pose.CROUCHING : Pose.STANDING);
		}
		if (o.has("pasea")) {
			radio = o.get("pasea").getAsDouble();
		}
		if (o.has("pelea")) {
			pelea = o.get("pelea").getAsString();
			frente = o.has("frente") ? o.get("frente").getAsDouble() : null;
			garra = o.has("garra") ? o.get("garra").getAsDouble() : 1;
			destino = null;
			vuelo = null;
		}
		if (o.has("mano")) {
			a.setItemInHand(InteractionHand.MAIN_HAND, plano.objeto(o.get("mano").getAsString()));
		}
		if (o.has("otra")) {
			a.setItemInHand(InteractionHand.OFF_HAND, plano.objeto(o.get("otra").getAsString()));
		}
		if (o.has("gesto")) {
			a.gesto(InteractionHand.MAIN_HAND);
		}
		if (o.has("usa")) {
			a.usar("otra".equals(o.get("usa").getAsString()) ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
		}
		if (o.has("suelta")) {
			a.releaseUsingItem();
		}
		if (o.has("golpe")) {
			Entity e = quien(o.get("golpe").getAsString());
			if (e != null) {
				girar(a, e.getEyePosition(), 180);
				a.golpear(e, o.has("critico") && o.get("critico").getAsBoolean());
			}
		}
		if (o.has("impulso")) {
			a.setDeltaMovement(vec(o.get("impulso")));
		}
		if (o.has("vida")) {
			a.setHealth(o.get("vida").getAsFloat());
		}
		if (o.has("coloca")) {
			JsonArray p = o.getAsJsonArray("coloca");
			BlockPos b = new BlockPos(p.get(0).getAsInt(), p.get(1).getAsInt(), p.get(2).getAsInt());
			plano.poner(b, p.get(3).getAsString(), a);
			a.gesto(InteractionHand.MAIN_HAND);
		}
		if (o.has("rompe")) {
			JsonArray p = o.getAsJsonArray("rompe");
			n.destroyBlock(new BlockPos(p.get(0).getAsInt(), p.get(1).getAsInt(), p.get(2).getAsInt()), false, a, 512);
			a.gesto(InteractionHand.MAIN_HAND);
		}
		if (o.has("planea")) {
			planea = o.get("planea").getAsBoolean();
		}
		if (o.has("vuela")) {
			JsonArray v = o.getAsJsonArray("vuela");
			vuelo = new double[v.size()][];
			for (int i = 0; i < vuelo.length; i++) {
				JsonArray q = v.get(i).getAsJsonArray();
				vuelo[i] = new double[] {q.get(0).getAsDouble(), q.get(1).getAsDouble(), q.get(2).getAsDouble(), q.get(3).getAsDouble()};
			}
			a.getAbilities().mayfly = true;
			a.getAbilities().flying = !planea;
			a.setNoGravity(true);
		}
	}

	/** Vuelo en modo creativo por una lista de puntos [t, x, y, z]. */
	private void volar(Actor a, double t) {
		int i = 0;
		while (i < vuelo.length - 2 && t > vuelo[i + 1][0]) {
			i++;
		}
		double[] p = vuelo[i], q = vuelo[Math.min(i + 1, vuelo.length - 1)];
		double u = q[0] == p[0] ? 1 : Mth.clamp((t - p[0]) / (q[0] - p[0]), 0, 1);
		if (!planea) {
			u = u * u * (3 - 2 * u);
		} else if (!a.isFallFlying()) {
			a.startFallFlying();
		}
		Vec3 v = new Vec3(p[1] + (q[1] - p[1]) * u, p[2] + (q[2] - p[2]) * u, p[3] + (q[3] - p[3]) * u);
		Vec3 d = v.subtract(a.position());
		if (mira == null && d.horizontalDistanceSqr() > 1e-4) {
			girar(a, a.getEyePosition().add(d.x * 20, planea ? d.y * 20 : -0.2, d.z * 20), planea ? 60 : 18);
		}
		a.setDeltaMovement(Vec3.ZERO);
		a.clearFire();
		a.setPos(v);
		a.setOnGround(false);
		if (planea) { // Quien mira tiene que saber a qué velocidad va: si no, mueve las piernas como si corriera.
			for (ServerPlayer j : ((ServerLevel) a.level()).players()) {
				if (!(j instanceof Actor)) {
					j.connection.send(new ClientboundSetEntityMotionPacket(a.getId(), d));
				}
			}
		}
	}

	private void pasear(Actor a) {
		if (descanso > 0) {
			descanso--;
			return;
		}
		if (destino == null) {
			double g = azar.nextDouble() * Math.PI * 2, r = radio * Math.sqrt(azar.nextDouble());
			destino = casa.add(Math.cos(g) * r, 0, Math.sin(g) * r);
			corre = false;
		}
	}

	private void andar(Actor a) {
		double dx = destino.x - a.getX(), dz = destino.z - a.getZ();
		if (dx * dx + dz * dz < 0.12 || radio > 0 && a.horizontalCollision && azar.nextInt(6) == 0) {
			destino = null;
			descanso = 10 + azar.nextInt(50);
			a.setSprinting(false);
			return;
		}
		if (mira == null) {
			girar(a, a.getEyePosition().add(dx * 10, -0.4, dz * 10), giro * 0.6);
		}
		hacia(a, dx, dz, 1);
		a.setSprinting(corre && adelante > 0.6);
		salta |= a.horizontalCollision && a.onGround();
	}

	private void hacia(Actor a, double dx, double dz, double fuerza) {
		double l = Math.hypot(dx, dz), g = Math.toRadians(a.getYRot());
		if (l < 1e-6) {
			return;
		}
		dx /= l;
		dz /= l;
		adelante = (float) ((-Math.sin(g) * dx + Math.cos(g) * dz) * fuerza);
		costado = (float) ((Math.cos(g) * dx + Math.sin(g) * dz) * fuerza);
	}

	private void pelear(Actor a, LivingEntity e) {
		double d = Actor.distancia(a, e);
		girar(a, e.getEyePosition().add(0, -0.25, 0), 34);
		if (cambia-- <= 0) {
			lado = azar.nextInt(3) - 1;
			cambia = 7 + azar.nextInt(13);
		}
		if (frente != null) {
			double falta = Mth.wrapDegrees(Math.toDegrees(Math.atan2(a.getX() - e.getX(), e.getZ() - a.getZ())) - frente);
			lado = Math.abs(falta) > 14 ? (falta > 0 ? -1 : 1) : lado;
		}
		boolean lejos = d > 2.7;
		adelante = lejos ? 1 : d < 1.5 ? -0.5f : 0.25f;
		costado = lado * (lejos ? 0.35f : 1f);
		a.setSprinting(lejos && a.onGround());
		boolean listo = a.getAttackStrengthScale(0.5f) > 0.92;
		if (a.onGround() && azar.nextDouble() < (lejos ? 0.05 : listo ? 0.4 : 0.06)) {
			salta = true;
		}
		if (d < 2.9 && listo && a.tickCount > 1 && azar.nextDouble() < garra && (a.onGround() ? azar.nextDouble() < 0.25 : a.getDeltaMovement().y < -0.05)) {
			a.golpear(e, !a.onGround());
		}
	}

	private static void girar(Actor a, Vec3 v, double maximo) {
		Vec3 o = a.getEyePosition();
		double dx = v.x - o.x, dy = v.y - o.y, dz = v.z - o.z;
		float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz)), pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)));
		double falta = Mth.wrapDegrees(yaw - a.getYRot());
		double paso = Mth.clamp(falta * 0.45, -maximo, maximo);
		a.setYRot((float) (a.getYRot() + paso));
		a.setXRot((float) (a.getXRot() + Mth.clamp((pitch - a.getXRot()) * 0.4, -maximo, maximo)));
		a.setYHeadRot(a.getYRot());
	}
}
