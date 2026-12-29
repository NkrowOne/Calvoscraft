package gg.calvos.craft.ciudad;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.juego.Combate;
import gg.calvos.craft.juego.Sesion;
import gg.calvos.craft.juego.Texto;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

/** Paseo en las cabinas de la noria, sincronizado al milímetro con los bloques en movimiento de {@link Vida}. */
public final class Noria {
	public static final String ETIQUETA = "calvoscraft_noria";
	private static final int CABINAS = 8;
	private static final double PASO = Math.toRadians(10);
	/** Altura del asiento bajo el soporte de la cabina: deja la vista justo en mitad del cristal panorámico. */
	private static final double BAJAR_ASIENTO = 2.05;
	private static final double CERCA = 20.0;

	private record Rueda(double x, double y, double z, double r, double suelo) {
	}

	private record Viaje(ServerPlayer jugador, Rueda rueda, int cabina, Entity asiento) {
	}

	private static final List<Rueda> RUEDAS = new ArrayList<>();
	private static final Map<UUID, Viaje> VIAJES = new LinkedHashMap<>();

	private Noria() {
	}

	static void limpiar() {
		RUEDAS.clear();
	}

	static void registrarRueda(double x, double y, double z, double r, double suelo) {
		RUEDAS.add(new Rueda(x, y, z, r, suelo));
	}

	private static Rueda ruedaPara(ServerPlayer j) {
		if (RUEDAS.isEmpty()) {
			return null;
		}
		if (j.level().dimension() != Level.OVERWORLD || RUEDAS.size() == 1) {
			return RUEDAS.getFirst();
		}
		Rueda mejor = RUEDAS.getFirst();
		double menor = Double.POSITIVE_INFINITY;
		for (Rueda r : RUEDAS) {
			double dx = j.getX() - r.x;
			double dz = j.getZ() - r.z;
			double d = dx * dx + dz * dz;
			if (d < menor) {
				menor = d;
				mejor = r;
			}
		}
		return mejor;
	}

	private static boolean ocupada(Rueda rueda, int cabina) {
		for (Viaje v : VIAJES.values()) {
			if (v.rueda == rueda && v.cabina == cabina) {
				return true;
			}
		}
		return false;
	}

	/** Interpolación lineal entre ciclos, idéntica a la que aplica el cliente a los BlockDisplay de cada cabina. */
	private static double[] asientoPos(Rueda rueda, int cabina, int t) {
		int k = t / Vida.CICLO;
		double frac = (t % Vida.CICLO) / (double) Vida.CICLO;
		double f = cabina * Math.TAU / CABINAS;
		double a0 = PASO * k + f;
		double a1 = PASO * (k + 1) + f;
		double dx = rueda.r * (Math.cos(a0) * (1.0 - frac) + Math.cos(a1) * frac);
		double dy = rueda.r * (Math.sin(a0) * (1.0 - frac) + Math.sin(a1) * frac);
		return new double[] {rueda.x + dx, rueda.y + dy - BAJAR_ASIENTO, rueda.z};
	}

	public static void subir(ServerPlayer j) {
		if (!Sesion.iniciada(j)) {
			return;
		}
		if (VIAJES.containsKey(j.getUUID())) {
			j.sendSystemMessage(Texto.de("&b&lLa Noria &8· &fPulsa &eShift &fpara bajar"), true);
			return;
		}
		if (Combate.enCombate(j)) {
			j.sendSystemMessage(Texto.de("&cNo puedes subir a la noria en combate"), true);
			return;
		}
		Rueda rueda = ruedaPara(j);
		if (rueda == null) {
			return;
		}
		ServerLevel overworld = CalvosCraft.servidor().overworld();
		int t = overworld.getServer().getTickCount();
		int cabina = -1;
		double menorY = Double.POSITIVE_INFINITY;
		double[] destino = null;
		for (int i = 0; i < CABINAS; i++) {
			if (ocupada(rueda, i)) {
				continue;
			}
			double[] p = asientoPos(rueda, i, t);
			if (p[1] < menorY) {
				menorY = p[1];
				cabina = i;
				destino = p;
			}
		}
		if (cabina < 0) {
			j.sendSystemMessage(Texto.de("&eTodas las cabinas están ocupadas · Espera un momento"), true);
			return;
		}
		if (j.isPassenger()) {
			j.stopRiding();
		}
		j.teleportTo(overworld, destino[0], destino[1], destino[2], Set.of(), -115F, -4F, true);
		j.resetFallDistance();
		Entity asiento = Vida.deNbt(overworld, "{id:\"minecraft:armor_stand\",Invisible:1b,NoGravity:1b,Invulnerable:1b,Silent:1b,Marker:1b,Small:1b}");
		asiento.setPos(destino[0], destino[1], destino[2]);
		Vida.pasajera(overworld, asiento);
		if (!j.startRiding(asiento, true, false)) {
			asiento.discard();
			return;
		}
		VIAJES.put(j.getUUID(), new Viaje(j, rueda, cabina, asiento));
		j.sendSystemMessage(Texto.de("&b&lLa Noria &8· &fPulsa &eShift &fpara bajar"), true);
		overworld.playSound(null, destino[0], destino[1], destino[2], SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.BLOCKS, 0.8F, 1.2F);
	}

	public static void ir(ServerPlayer j) {
		if (!Sesion.iniciada(j)) {
			return;
		}
		if (VIAJES.containsKey(j.getUUID())) {
			bajar(j);
			return;
		}
		Rueda rueda = ruedaPara(j);
		if (rueda == null) {
			return;
		}
		double dx = j.getX() - rueda.x;
		double dz = j.getZ() - rueda.z;
		if (j.level().dimension() == Level.OVERWORLD && dx * dx + dz * dz < CERCA * CERCA) {
			subir(j);
			return;
		}
		if (Combate.enCombate(j)) {
			j.sendSystemMessage(Texto.de("&cNo puedes ir a la noria en combate"), true);
			return;
		}
		ServerLevel overworld = CalvosCraft.servidor().overworld();
		j.teleportTo(overworld, rueda.x, rueda.suelo, rueda.z - 4.8, Set.of(), 0F, -22F, true);
		j.resetFallDistance();
		j.sendSystemMessage(Texto.de("&b&lLa Noria &8· &fClic derecho o &e/noria &fpara subir"), true);
	}

	public static void bajar(ServerPlayer j) {
		Viaje v = VIAJES.remove(j.getUUID());
		if (v == null) {
			j.sendSystemMessage(Texto.de("&7No estás subido en la noria"), true);
			return;
		}
		aterrizar(v);
	}

	public static void salir(ServerPlayer j) {
		Viaje v = VIAJES.remove(j.getUUID());
		if (v != null) {
			aterrizar(v);
		}
	}

	public static void desmontarTodos(ServerLevel nivel) {
		for (Viaje v : List.copyOf(VIAJES.values())) {
			VIAJES.remove(v.jugador.getUUID());
			aterrizar(v);
		}
	}

	private static void aterrizar(Viaje v) {
		ServerPlayer j = v.jugador;
		if (j.getVehicle() == v.asiento) {
			j.stopRiding();
		}
		if (!v.asiento.isRemoved()) {
			v.asiento.discard();
		}
		j.resetFallDistance();
		if (!j.hasDisconnected() && !j.isRemoved() && j.isAlive()) {
			ServerLevel overworld = CalvosCraft.servidor().overworld();
			j.teleportTo(overworld, v.rueda.x, v.rueda.suelo, v.rueda.z - 4.2, Set.of(), 0F, -10F, true);
			j.resetFallDistance();
			j.sendSystemMessage(Texto.de("&b&lLa Noria &8· &fDe vuelta en el andén"), true);
		} else if (j.hasDisconnected()) {
			j.setPos(v.rueda.x, v.rueda.suelo, v.rueda.z - 4.2);
			j.resetFallDistance();
		}
	}

	public static void tick(ServerLevel nivel) {
		if (VIAJES.isEmpty()) {
			return;
		}
		int t = nivel.getServer().getTickCount();
		Iterator<Viaje> it = VIAJES.values().iterator();
		while (it.hasNext()) {
			Viaje v = it.next();
			ServerPlayer j = v.jugador;
			if (j.isRemoved() || j.hasDisconnected() || !j.isAlive() || !j.isPassenger() || j.getVehicle() != v.asiento || v.asiento.isRemoved()) {
				it.remove();
				aterrizar(v);
				continue;
			}
			double[] p = asientoPos(v.rueda, v.cabina, t);
			v.asiento.setPos(p[0], p[1], p[2]);
			v.asiento.needsSync = true;
			j.resetFallDistance();
		}
	}
}
