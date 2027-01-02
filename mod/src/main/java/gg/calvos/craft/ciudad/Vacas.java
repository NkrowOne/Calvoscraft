package gg.calvos.craft.ciudad;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.cow.AbstractCow;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Las vacas que oyen un instrumento ({@link Oido}) se acercan, se reparten delante de quien toca sin chocar y se quedan quietas mirándolo.
 * Cada una reserva su sitio. La que está en un corral se queda junto a la valla, y ninguna sale de la parcela o de la base en la que está.
 */
public final class Vacas {
	/** Desde dónde lo oyen, en bloques, a lo ancho y a lo alto, y cuántas acuden a la vez. Otras tantas miran desde donde están. */
	private static final double OYEN = 16, ALTO = 4;
	private static final int CABEN = 12;
	/** La primera fila, lo que hay hasta la segunda y de una vaca a la de al lado, de centro a centro. */
	private static final double FILA = 3.4, OTRA_FILA = 2.6, LADO = 1.8;
	/** Lo que separa a dos que se paran donde pueden. */
	private static final double HUECO = 1.9;
	/** Medio arco, en grados: por detrás de quien toca queda la salida. */
	private static final double ARCO = 115;
	/** Lo que puede alejarse quien toca antes de que se coloquen otra vez, y los tics que pasan entre una vez y otra. */
	private static final double SE_MUEVE = 2.5;
	private static final int OTRA_VEZ = 50;
	/** Caminos que se buscan en cada tic, entre todas. */
	private static final int CAMINOS = 2;
	private static final int INTENTOS = 5;
	private static final double PASO = 1.15;

	private static final Map<UUID, Corro> CORROS = new HashMap<>();
	private static int buscados;

	private Vacas() {
	}

	/** Alrededor de un músico. */
	private static final class Corro {
		final ServerPlayer quien;
		Vec3 centro;
		/** La de la última vez que se colocaron: al cambiar, buscan otro sitio. */
		int vez, cuando;
		List<Vec3> sitios;
		final Map<AbstractCow, Vec3> cogidos = new HashMap<>();

		Corro(ServerPlayer quien, int t) {
			this.quien = quien;
			this.colocar(t);
		}

		void colocar(int t) {
			this.centro = this.quien.position();
			this.cuando = t;
			this.vez++;
			this.sitios = new ArrayList<>();
			double mira = Math.toRadians(this.quien.getYRot() + 90);
			for (int fila = 0; fila < 2; fila++) {
				double r = FILA + fila * OTRA_FILA, paso = 2 * Math.asin(LADO / 2 / r);
				// La segunda mira por los huecos de la primera.
				for (double a = fila == 0 ? 0 : Math.asin(LADO / 2 / FILA); a <= Math.toRadians(ARCO); a += paso) {
					for (double lado : a == 0 ? new double[] {0} : new double[] {a, -a}) {
						this.sitios.add(this.centro.add(r * Math.cos(mira + lado), 0, r * Math.sin(mira + lado)));
					}
				}
			}
			this.cogidos.clear();
		}

		boolean libre(AbstractCow yo, Vec3 p, double hueco) {
			return p.distanceToSqr(this.quien.getX(), p.y, this.quien.getZ()) > 4
				&& this.cogidos.entrySet().stream().allMatch(c -> c.getKey() == yo || c.getValue().subtract(p).horizontalDistanceSqr() >= hueco * hueco);
		}
	}

	/** Una vez por tic, en todos los mundos. */
	public static void tick(MinecraftServer s) {
		buscados = 0;
		int t = s.getTickCount();
		if (t % 10 != 0) {
			return;
		}
		Oido.tick(t);
		CORROS.values().removeIf(c -> c.quien.isRemoved() || !c.quien.isAlive() || Oido.de(c.quien) == null);
		for (Corro c : CORROS.values()) {
			c.cogidos.keySet().removeIf(v -> v.isRemoved() || !v.isAlive());
			if (t - c.cuando >= OTRA_VEZ && c.quien.onGround() && c.quien.position().distanceToSqr(c.centro) > SE_MUEVE * SE_MUEVE) {
				c.colocar(t);
			}
		}
	}

	static void limpiar() {
		CORROS.clear();
	}

	public static final class Mirar extends Goal {
		private final AbstractCow yo;
		private Corro corro;
		private Vec3 sitio;
		private int vez, atascada, intentos, prueba, seVa;

		public Mirar(AbstractCow yo) {
			this.yo = yo;
			this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
		}

		@Override
		public boolean canUse() {
			if (!Oido.suenan() || this.yo.tickCount < this.prueba || this.yo.isLeashed() || this.yo.isPassenger() || this.yo.isVehicle() || this.yo.isInLove() || this.yo.isInWater()) {
				return false;
			}
			this.prueba = this.yo.tickCount + 10 + this.yo.getRandom().nextInt(20); // Que no salgan todas a la vez.
			Oido o = Oido.cerca((ServerLevel) this.yo.level(), this.yo.getX(), this.yo.getY(), this.yo.getZ(), OYEN);
			if (o == null || o.quien.isSpectator() || Math.abs(o.quien.getY() - this.yo.getY()) > ALTO) {
				return false;
			}
			this.corro = CORROS.computeIfAbsent(o.quien.getUUID(), id -> new Corro(o.quien, o.quien.level().getServer().getTickCount()));
			if (this.corro.cogidos.size() < CABEN) {
				return this.buscar();
			}
			if (this.corro.cogidos.size() >= 2 * CABEN || !this.corro.libre(this.yo, this.yo.position(), HUECO)) {
				return false;
			}
			this.quedarse();
			return true;
		}

		@Override
		public boolean canContinueToUse() {
			if (this.yo.isLeashed() || this.yo.isPassenger() || this.yo.isVehicle() || this.yo.isInLove()) {
				return false;
			}
			if (CORROS.get(this.corro.quien.getUUID()) != this.corro || this.corro.quien.level() != this.yo.level() || this.corro.quien.distanceToSqr(this.yo) > (OYEN + 6) * (OYEN + 6)) {
				// Se ha acabado: cada una se marcha cuando le parece.
				this.seVa = this.seVa == 0 ? this.yo.tickCount + 20 + this.yo.getRandom().nextInt(60) : this.seVa;
				return this.yo.tickCount < this.seVa;
			}
			this.seVa = 0;
			return true;
		}

		@Override
		public void stop() {
			this.intentos = 0;
			this.corro.cogidos.remove(this.yo);
			this.yo.getNavigation().stop();
			this.seVa = 0;
			this.prueba = this.yo.tickCount + 60;
		}

		@Override
		public boolean requiresUpdateEveryTick() {
			return true;
		}

		@Override
		public void tick() {
			ServerPlayer j = this.corro.quien;
			boolean toca = this.seVa == 0;
			boolean otro = this.vez != this.corro.vez;
			// La que se ha quedado a medias, porque otra le cortaba el paso, lo intenta unas cuantas veces.
			boolean aMedias = this.intentos < INTENTOS && this.yo.getNavigation().isDone() && this.sitio.subtract(this.yo.position()).horizontalDistance() > 1;
			if (toca && (otro || aMedias) && this.yo.tickCount >= this.prueba) {
				this.prueba = this.yo.tickCount + 10 + this.yo.getRandom().nextInt(15);
				this.intentos = otro ? 0 : this.intentos + 1;
				if (!this.buscar()) {
					this.yo.getNavigation().stop();
				}
			}
			double falta = this.sitio.subtract(this.yo.position()).horizontalDistance();
			if (!this.yo.getNavigation().isDone()) {
				this.atascada = 0;
				this.yo.getLookControl().setLookAt(j, 10, this.yo.getMaxHeadXRot());
				return;
			}
			if (toca && falta > 0.25 && falta < 1.6 && this.atascada++ < 40) {
				this.yo.getMoveControl().setWantedPosition(this.sitio.x, this.sitio.y, this.sitio.z, 0.8); // Del centro del bloque a su sitio.
				return;
			}
			// Quieta, de frente a quien toca.
			float hacia = (float) Math.toDegrees(Math.atan2(j.getZ() - this.yo.getZ(), j.getX() - this.yo.getX())) - 90;
			this.yo.setYRot(Mth.approachDegrees(this.yo.getYRot(), hacia, 8));
			this.yo.setYBodyRot(this.yo.getYRot());
			this.yo.getLookControl().setLookAt(j, 10, this.yo.getMaxHeadXRot());
		}

		private void quedarse() {
			this.vez = this.corro.vez;
			this.sitio = this.yo.position();
			this.corro.cogidos.put(this.yo, this.sitio);
			this.yo.getNavigation().stop();
		}

		/** Reserva un sitio y echa a andar hacia él. Si no llega, se queda en lo más cerca que puede. */
		private boolean buscar() {
			if (buscados >= CAMINOS) {
				return false;
			}
			Vec3 aqui = this.yo.position();
			ServerPlayer j = this.corro.quien;
			Vec3 a = this.corro.sitios.stream().filter(p -> this.corro.libre(this.yo, p, LADO * 0.95)).min(Comparator.comparingDouble(p -> this.cuesta(aqui, p))).orElse(null);
			if (a == null) {
				return false;
			}
			buscados++;
			this.vez = this.corro.vez;
			this.atascada = 0;
			BlockPos suelo = suelo(this.yo.level(), a);
			Path camino = this.yo.getNavigation().createPath(suelo, 0);
			if (camino == null) {
				return false;
			}
			int n = 0;
			while (n < camino.getNodeCount() && Plano.mismaZona(this.yo.level(), this.yo.blockPosition(), camino.getNodePos(n))) {
				n++;
			}
			boolean llega = n == camino.getNodeCount() && camino.canReach() && this.yo.level().noCollision(this.yo, this.caja(a, suelo.getY()));
			if (llega) {
				this.sitio = new Vec3(a.x, suelo.getY(), a.z);
			} else {
				this.sitio = aqui;
				while (--n >= 0) {
					Vec3 p = Vec3.atBottomCenterOf(camino.getNodePos(n));
					if (this.corro.libre(this.yo, p, HUECO)) {
						this.sitio = p;
						break;
					}
				}
				n = Math.max(0, n + 1);
				if (n == 0 && !this.corro.libre(this.yo, aqui, HUECO)) {
					return false;
				}
				camino.truncateNodes(n);
			}
			this.corro.cogidos.put(this.yo, this.sitio);
			if (camino.getNodeCount() > 0) {
				this.yo.getNavigation().moveTo(camino, PASO);
			}
			return true;
		}

		private AABB caja(Vec3 p, double y) {
			double m = this.yo.getBbWidth() / 2;
			return new AABB(p.x - m, y + 0.1, p.z - m, p.x + m, y + this.yo.getBbHeight(), p.z + m);
		}

		/** Lo que anda, más un rodeo si tendría que pasar por encima de quien toca. Antes la primera fila. */
		private double cuesta(Vec3 de, Vec3 a) {
			Vec3 c = this.corro.centro, v = a.subtract(de);
			double k = Math.clamp(c.subtract(de).dot(v) / Math.max(0.01, v.lengthSqr()), 0, 1);
			double cerca = de.add(v.scale(k)).subtract(c).horizontalDistance();
			return v.horizontalDistance() + (cerca < 2 ? 12 : 0) + (a.subtract(c).horizontalDistance() > FILA + 1 ? 5 : 0);
		}

		/** El suelo de ese sitio, a dos bloques de altura como mucho. */
		private static BlockPos suelo(Level nivel, Vec3 p) {
			BlockPos b = BlockPos.containing(p.x, p.y + 0.5, p.z);
			return IntStream.of(0, -1, 1, -2, 2).mapToObj(b::above).filter(q -> nivel.getBlockState(q).getCollisionShape(nivel, q).isEmpty() && !nivel.getBlockState(q.below()).getCollisionShape(nivel, q.below()).isEmpty()).findFirst().orElse(b);
		}
	}
}
