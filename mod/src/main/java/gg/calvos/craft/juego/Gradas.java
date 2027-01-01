package gg.calvos.craft.juego;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import gg.calvos.craft.ciudad.Vida;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** El público de un escenario con asientos (juegos.json, «asientos»): quien mira llega sentado, se levanta al agacharse, pasea por la grada y vuelve a sentarse donde quiera. */
final class Gradas {
	/** A cuánto de donde ha tocado puede estar el asiento, al cuadrado. */
	private static final double ALCANCE = 6;

	/** @param cojin donde se apoya; @param pie donde queda al levantarse */
	private record Asiento(Vec3 cojin, Vec3 pie) {}

	private record Sentado(Asiento asiento, Entity soporte) {}

	private final Partida partida;
	private final List<Asiento> asientos = new ArrayList<>();
	private final Map<ServerPlayer, Sentado> sentados = new HashMap<>();
	/** Dónde empieza la grada, a la redonda. */
	private final double frente;

	Gradas(Partida partida) {
		this.partida = partida;
		if (partida.datos.has("asientos")) {
			for (JsonElement e : partida.datos.getAsJsonArray("asientos")) {
				JsonArray a = e.getAsJsonArray();
				this.asientos.add(new Asiento(this.punto(a, 0), this.punto(a, 3)));
			}
		}
		this.frente = this.asientos.stream().mapToDouble(a -> this.lejos(a.cojin)).min().orElse(0) - 1.3;
	}

	private Vec3 punto(JsonArray a, int i) {
		return new Vec3(this.partida.cx + a.get(i).getAsDouble(), this.partida.alto(0) + a.get(i + 1).getAsDouble(), a.get(i + 2).getAsDouble());
	}

	private double lejos(Vec3 p) {
		return Math.hypot(p.x - this.partida.cx - 0.5, p.z - 0.5);
	}

	boolean hay() {
		return !this.asientos.isEmpty();
	}

	boolean sentado(ServerPlayer j) {
		return this.sentados.containsKey(j);
	}

	/** En un asiento libre: junto a los demás, si hay alguien mirando. */
	void acomodar(ServerPlayer j) {
		this.levantar(j);
		List<Asiento> libres = this.libres();
		if (libres.isEmpty()) {
			libres = List.of(this.asientos.get(this.partida.azar.nextInt(this.asientos.size())));
		}
		Asiento vecino = this.sentados.values().stream().map(Sentado::asiento).findAny().orElse(null);
		this.sentar(j, vecino == null ? libres.get(this.partida.azar.nextInt(libres.size()))
			: libres.stream().min(Comparator.comparingDouble(a -> a.cojin.distanceToSqr(vecino.cojin))).orElseThrow());
	}

	private List<Asiento> libres() {
		return this.asientos.stream().filter(a -> this.sentados.values().stream().noneMatch(s -> s.asiento == a)).toList();
	}

	/** En el asiento libre más cercano a lo que ha tocado. @return si se ha sentado */
	boolean sentar(ServerPlayer j, Vec3 tocado) {
		if (this.sentado(j)) {
			return false;
		}
		Asiento a = this.libres().stream().filter(q -> q.cojin.distanceToSqr(tocado) < ALCANCE).min(Comparator.comparingDouble(q -> q.cojin.distanceToSqr(tocado))).orElse(null);
		if (a != null) {
			this.sentar(j, a);
		}
		return a != null;
	}

	private void sentar(ServerPlayer j, Asiento a) {
		if (j.isPassenger()) {
			j.stopRiding();
		}
		Entity soporte = Vida.deNbt(this.partida.nivel, "{id:\"minecraft:armor_stand\",Invisible:1b,NoGravity:1b,Invulnerable:1b,Silent:1b,Marker:1b,Small:1b}");
		soporte.setPos(a.cojin);
		Vida.pasajera(this.partida.nivel, soporte);
		Juegos.alCentro(j, a.cojin);
		if (j.startRiding(soporte, true, false)) {
			this.sentados.put(j, new Sentado(a, soporte));
		} else {
			soporte.discard();
			Juegos.alCentro(j, a.pie);
		}
	}

	/** Deja libre su asiento, sin moverlo. */
	void levantar(ServerPlayer j) {
		Sentado s = this.sentados.remove(j);
		if (s != null) {
			if (j.getVehicle() == s.soporte) {
				j.stopRiding();
			}
			s.soporte.discard();
		}
	}

	/** En cada tic: si se ha levantado, queda de pie al lado; si ha salido de la grada, vuelve a un asiento. */
	void cuidar(ServerPlayer j) {
		Sentado s = this.sentados.get(j);
		if (s != null) {
			if (j.getVehicle() != s.soporte || s.soporte.isRemoved()) {
				this.levantar(j);
				j.teleportTo(this.partida.nivel, s.asiento.pie.x, s.asiento.pie.y, s.asiento.pie.z, Set.of(), j.getYRot(), j.getXRot(), true);
				j.resetFallDistance();
			}
			return;
		}
		double r = this.lejos(j.position());
		if (r < this.frente || r > 40 || j.getY() < this.partida.grada + 0.4 || j.getY() > this.partida.grada + 12) {
			this.acomodar(j);
		}
	}

	/** Desde dónde sale un tomate: pasada la barandilla, para que no la golpee. */
	Vec3 mano(ServerPlayer j) {
		Vec3 ojos = j.getEyePosition(), va = j.getLookAngle();
		double falta = this.lejos(ojos) - this.frente + 1;
		double hacia = -(va.x * (ojos.x - this.partida.cx - 0.5) + va.z * (ojos.z - 0.5)) / Math.max(0.1, this.lejos(ojos));
		return hacia < 0.2 ? ojos : ojos.add(va.scale(Mth.clamp(falta / hacia, 0, 6)));
	}

	void recoger() {
		List.copyOf(this.sentados.keySet()).forEach(this::levantar);
	}
}
