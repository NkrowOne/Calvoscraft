package gg.calvos.craft.ciudad;

import gg.calvos.craft.ciudad.Vecinos.Vecino;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Con las castañuelas, y con nada más, los dos mayores de la ciudad se arrancan por jotas: don Anselmo, donde vigila sus obras, y la abuela Pura, en la puerta de su sastrería.
 * Se turnan, y el que no baila toca las palmas. Como sus sitios están lejos, a veces don Anselmo se acerca a verla: llega andando desde donde nadie lo ve, y entonces bailan los dos.
 */
final class Jota {
	private static final String EL = "anselmo", ELLA = "pura";
	static final List<String> PASOS = List.of("jota", "vuelta"), MIRA = List.of("palmas", "asiente", "aplaude");
	/** En tics, lo que dura cada turno. De cada cien veces que suenan junto a ella, las que viene él. */
	private static final int TURNO = 220, VIENE = 45;
	/** Los bloques que anda para llegar, y lo lejos de cualquier jugador que tiene que aparecer. */
	private static final int CAMINO = 30, LEJOS = 13;

	private enum Quien {
		EL, ELLA, LOS_DOS
	}

	private static final class Turno {
		Quien quien;
		int hasta;
	}

	private static final Map<UUID, Turno> TURNOS = new HashMap<>();
	/** Desde cuándo está él de visita. */
	private static int llego;

	private Jota() {
	}

	static void limpiar() {
		TURNOS.clear();
	}

	static void olvidar(UUID id) {
		TURNOS.remove(id);
	}

	static boolean sabe(Vecino v) {
		return v.voz.id.equals(EL) || v.voz.id.equals(ELLA);
	}

	/** Lo que hace ahora uno de los dos con las castañuelas. */
	static List<String> toca(ServerLevel nivel, Vecino v, int t) {
		UUID id = v.oye.quien.getUUID();
		Vecino otro = uno(v.voz.id.equals(EL) ? ELLA : EL);
		if (otro == null || otro.muneco == null || otro.oye != v.oye) {
			return nivel.getRandom().nextInt(10) == 0 ? MIRA : PASOS;
		}
		Turno q = TURNOS.computeIfAbsent(id, k -> new Turno());
		if (t >= q.hasta) {
			Quien antes = q.quien;
			while (q.quien == antes) {
				q.quien = antes == null ? Quien.LOS_DOS : Quien.values()[nivel.getRandom().nextInt(3)];
			}
			q.hasta = t + TURNO + nivel.getRandom().nextInt(60);
		}
		return q.quien == Quien.LOS_DOS || (q.quien == Quien.EL) == v.voz.id.equals(EL) ? PASOS : MIRA;
	}

	private static Vecino uno(String id) {
		return Vecinos.VECINOS.stream().filter(v -> v.voz.id.equals(id)).findFirst().orElse(null);
	}

	/** Cuando ella empieza a oír unas castañuelas: si a él no lo está viendo nadie, puede que venga. */
	static void empieza(ServerLevel nivel, Vecino ella) {
		Vecino el = uno(EL);
		if (el == null || !ella.voz.id.equals(ELLA) || ella.puesto == null || el.muneco != null || nivel.getRandom().nextInt(100) >= VIENE) {
			return;
		}
		double[][] r = camino(nivel, ella);
		if (r != null) {
			el.ruta = r;
			el.en = 0;
			el.colocar();
			llego = nivel.getServer().getTickCount();
		}
	}

	static boolean visita(Vecino v) {
		return v.ruta != v.suya;
	}

	/** Un paso más hacia el lado de ella, que está a mitad de su recorrido. @return si aún no ha llegado */
	static boolean acercarse(Vecino v) {
		double falta = v.ruta.length / 2.0 - v.en;
		if (Math.abs(falta) < 1) {
			return false;
		}
		v.en += Math.signum(falta) * Math.min(Math.abs(falta), Vecinos.PASO * 1.5);
		v.colocar();
		v.giro += falta > 0 == v.voz.sentido > 0 ? 0 : 180;
		v.aplicar();
		return true;
	}

	/** Vuelve a sus obras en cuanto deja de verlo la gente. */
	static void vuelve(Vecino v, int t) {
		if (v.ruta != v.suya && v.muneco == null && t - llego > 100) {
			v.ruta = v.suya;
			v.en = 0;
			v.colocar();
		}
	}

	/** Desde un sitio donde no lo ve nadie hasta la puerta de ella, y de vuelta; null si no lo hay. */
	private static double[][] camino(ServerLevel nivel, Vecino ella) {
		Vec3 puerta = ella.delante(3, 0);
		Vec3 lado = Vec3.directionFromRotation(0, (float) ella.puesto[3] + 90).scale(2.3);
		// A un lado, para no quedar tapado por quien toca.
		BlockPos desde = Stream.of(puerta.add(lado), puerta.subtract(lado), puerta).map(BlockPos::containing).filter(p -> pisa(nivel, p)).findFirst().orElse(null);
		if (desde == null) {
			return null;
		}
		Map<BlockPos, BlockPos> viene = new HashMap<>();
		Map<BlockPos, Integer> pasos = new HashMap<>();
		Deque<BlockPos> cola = new ArrayDeque<>();
		cola.add(desde);
		viene.put(desde, desde);
		pasos.put(desde, 0);
		while (!cola.isEmpty()) {
			BlockPos p = cola.poll();
			int n = pasos.get(p);
			if (n >= LEJOS && !visto(nivel, p)) {
				List<double[]> ida = new ArrayList<>();
				for (BlockPos q = p; !q.equals(desde); q = viene.get(q)) {
					BlockPos s = viene.get(q);
					ida.add(new double[] {q.getX() + 0.5, q.getY(), q.getZ() + 0.5});
					ida.add(new double[] {(q.getX() + s.getX()) / 2.0 + 0.5, q.getY(), (q.getZ() + s.getZ()) / 2.0 + 0.5});
				}
				List<double[]> vuelta = new ArrayList<>(ida.subList(1, ida.size() - 1));
				Collections.reverse(vuelta);
				ida.addAll(vuelta);
				return ida.toArray(double[][]::new);
			}
			if (n >= CAMINO) {
				continue;
			}
			for (Direction d : Direction.Plane.HORIZONTAL) {
				BlockPos q = p.relative(d);
				if (!viene.containsKey(q) && pisa(nivel, q)) {
					viene.put(q, p);
					pasos.put(q, n + 1);
					cola.add(q);
				}
			}
		}
		return null;
	}

	/** Si cabe de pie a esa altura: una alfombra no estorba. */
	private static boolean pisa(ServerLevel nivel, BlockPos p) {
		return nivel.isLoaded(p) && nivel.getFluidState(p).isEmpty() && alto(nivel, p) < 0.2 && alto(nivel, p.above()) <= 0 && alto(nivel, p.below()) > 0.8;
	}

	private static double alto(ServerLevel nivel, BlockPos p) {
		VoxelShape s = nivel.getBlockState(p).getCollisionShape(nivel, p);
		return s.isEmpty() ? 0 : s.max(Direction.Axis.Y);
	}

	private static boolean visto(ServerLevel nivel, BlockPos p) {
		Vec3 cara = Vec3.atBottomCenterOf(p).add(0, 1.6, 0);
		for (ServerPlayer j : nivel.players()) {
			double d = j.getEyePosition().distanceTo(cara);
			if (d < LEJOS || d < 72 && j.getLookAngle().dot(cara.subtract(j.getEyePosition()).normalize()) > 0.3 && Sucesos.despejado(nivel, j, j.getEyePosition(), cara)) {
				return true;
			}
		}
		return false;
	}
}
