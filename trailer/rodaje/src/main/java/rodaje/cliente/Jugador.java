package rodaje.cliente;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

/** Maneja al jugador de esta pantalla con las teclas y el ratón del juego: lo que se ve es una partida de verdad. */
final class Jugador {
	private record Paso(double t, JsonObject o) {
	}

	private final List<Paso> pasos = new ArrayList<>();
	private int siguiente;
	private String apunta;
	private Vec3 punto;
	private double alto = 1.3, suave = 9;
	private Double yaw, pitch;
	private String pelea;
	private Double frente; // Hacia dónde hay que quedarse mirando mientras se pelea.
	private int lado, cambia, espera;
	private final Random azar;
	private double ultimo = Double.NaN;
	private double vy, vp;
	private final List<KeyMapping> tocadas = new ArrayList<>();

	Jugador(JsonObject o) {
		azar = new Random(o.has("semilla") ? o.get("semilla").getAsInt() : 7);
		if (o.has("hace")) {
			for (JsonElement e : o.getAsJsonArray("hace")) {
				pasos.add(new Paso(e.getAsJsonObject().get("t").getAsDouble(), e.getAsJsonObject()));
			}
			pasos.sort((a, b) -> Double.compare(a.t, b.t));
		}
	}

	private static KeyMapping tecla(Options o, String n) {
		return switch (n) {
			case "adelante" -> o.keyUp;
			case "atras" -> o.keyDown;
			case "izquierda" -> o.keyLeft;
			case "derecha" -> o.keyRight;
			case "saltar" -> o.keyJump;
			case "agachar" -> o.keyShift;
			case "correr" -> o.keySprint;
			case "atacar" -> o.keyAttack;
			case "usar" -> o.keyUse;
			case "inventario" -> o.keyInventory;
			default -> throw new IllegalArgumentException("Tecla " + n);
		};
	}

	private static void clic(KeyMapping k) {
		KeyMapping.click(k.getDefaultKey());
	}

	/** Al empezar cada tick del cliente. t, en segundos de juego. */
	void tick(Minecraft mc, double t) {
		tocadas.forEach(k -> k.setDown(false));
		tocadas.clear();
		while (siguiente < pasos.size() && pasos.get(siguiente).t <= t + 1e-6) {
			JsonObject o = pasos.get(siguiente++).o;
			try {
				orden(mc, o);
			} catch (RuntimeException e) {
				Director.LOG.error("No se pudo hacer {}", o, e);
			}
		}
		if (pelea != null) {
			pelear(mc);
		}
	}

	private void orden(Minecraft mc, JsonObject o) {
		Options p = mc.options;
		if (o.has("pulsa")) {
			for (String s : o.get("pulsa").getAsString().split(" ")) {
				tecla(p, s).setDown(true);
				if (s.equals("atacar") || s.equals("usar")) {
					clic(tecla(p, s));
				}
			}
		}
		if (o.has("suelta")) {
			for (String s : o.get("suelta").getAsString().split(" ")) {
				tecla(p, s).setDown(false);
			}
		}
		if (o.has("toca")) {
			for (String s : o.get("toca").getAsString().split(" ")) {
				KeyMapping k = tecla(p, s);
				k.setDown(true);
				clic(k);
				tocadas.add(k);
			}
		}
		if (o.has("vuela")) {
			mc.player.getAbilities().flying = o.get("vuela").getAsBoolean();
			mc.player.onUpdateAbilities();
		}
		if (o.has("hueco")) {
			mc.player.getInventory().setSelectedSlot(o.get("hueco").getAsInt());
		}
		if (o.has("apunta")) {
			JsonElement a = o.get("apunta");
			apunta = a.isJsonPrimitive() ? a.getAsString() : null;
			punto = a.isJsonArray() ? new Vec3(a.getAsJsonArray().get(0).getAsDouble(), a.getAsJsonArray().get(1).getAsDouble(), a.getAsJsonArray().get(2).getAsDouble()) : null;
			yaw = pitch = null;
		}
		if (o.has("alto")) {
			alto = o.get("alto").getAsDouble();
		}
		if (o.has("suave")) {
			suave = o.get("suave").getAsDouble();
		}
		if (o.has("gira")) {
			JsonArray g = o.getAsJsonArray("gira");
			yaw = g.get(0).getAsDouble();
			pitch = g.get(1).getAsDouble();
			apunta = null;
			punto = null;
		}
		if (o.has("de_golpe")) {
			JsonArray g = o.getAsJsonArray("de_golpe");
			mc.player.setYRot(g.get(0).getAsFloat());
			mc.player.setXRot(g.get(1).getAsFloat());
		}
		if (o.has("pelea")) {
			pelea = o.get("pelea").isJsonNull() || o.get("pelea").getAsString().isEmpty() ? null : o.get("pelea").getAsString();
			apunta = pelea;
			frente = o.has("frente") ? o.get("frente").getAsDouble() : null;
			punto = null;
			if (pelea == null) {
				for (KeyMapping k : new KeyMapping[] {p.keyUp, p.keyDown, p.keyLeft, p.keyRight, p.keySprint, p.keyJump}) {
					k.setDown(false);
				}
			}
		}
		if (o.has("cmd")) {
			mc.player.connection.sendCommand(o.get("cmd").getAsString());
		}
		if (o.has("boton")) {
			boton(mc, o.get("boton").getAsString());
		}
		if (o.has("casilla")) {
			mc.gameMode.handleContainerInput(mc.player.containerMenu.containerId, o.get("casilla").getAsInt(), 0, ContainerInput.PICKUP, mc.player);
		}
		if (o.has("cierra")) {
			if (mc.player.containerMenu != mc.player.inventoryMenu) {
				mc.player.closeContainer();
			} else {
				mc.gui.setScreen(null);
			}
		}
	}

	static boolean boton(Minecraft mc, String texto) {
		return pulsar(mc.gui.screen(), texto);
	}

	private static boolean pulsar(Object o, String texto) {
		if (o instanceof AbstractButton b && b.getMessage().getString().contains(texto)) {
			b.onPress(new KeyEvent(257, 0, 0));
			return true;
		}
		if (o instanceof ContainerEventHandler c) {
			for (Object h : List.copyOf(c.children())) {
				if (pulsar(h, texto)) {
					return true;
				}
			}
		}
		return false;
	}

	private void pelear(Minecraft mc) {
		Entity e = Director.entidad(pelea);
		Options p = mc.options;
		if (e == null || !e.isAlive()) {
			pelea = null;
			for (KeyMapping k : new KeyMapping[] {p.keyUp, p.keyDown, p.keyLeft, p.keyRight, p.keySprint}) {
				k.setDown(false);
			}
			return;
		}
		double d = mc.player.position().distanceTo(e.position());
		if (cambia-- <= 0) {
			lado = azar.nextInt(3) - 1;
			cambia = 8 + azar.nextInt(12);
		}
		if (frente != null) {
			double falta = Mth.wrapDegrees(Math.toDegrees(Math.atan2(mc.player.getX() - e.getX(), e.getZ() - mc.player.getZ())) - frente);
			lado = Math.abs(falta) > 14 ? (falta > 0 ? 1 : -1) : lado;
		}
		p.keyUp.setDown(d > 2.3);
		p.keyDown.setDown(d < 1.6);
		p.keySprint.setDown(d > 2.8);
		p.keyLeft.setDown(lado < 0);
		p.keyRight.setDown(lado > 0);
		boolean listo = mc.player.getAttackStrengthScale(0.5f) > 0.95 && mc.hitResult instanceof EntityHitResult h && h.getEntity() == e;
		if (mc.player.onGround() && d < 3.4 && mc.player.getAttackStrengthScale(0.5f) > 0.75 && azar.nextInt(3) == 0) {
			p.keyJump.setDown(true);
			tocadas.add(p.keyJump);
		}
		if (espera-- <= 0 && listo && (mc.player.onGround() ? azar.nextInt(4) == 0 : mc.player.getDeltaMovement().y < -0.05)) {
			clic(p.keyAttack);
			espera = 3;
		}
	}

	/** En cada fotograma: gira la vista como un ratón, con arranque y frenada. */
	void mirar(Minecraft mc, double t, float parcial) {
		double dt = Double.isNaN(ultimo) ? 0 : Math.max(0, Math.min(0.1, t - ultimo));
		ultimo = t;
		Vec3 m = punto;
		if (apunta != null) {
			Entity e = Director.entidad(apunta);
			if (e != null) {
				m = e.getPosition(parcial).add(0, alto, 0);
			}
		}
		Double ty = yaw, tp = pitch;
		if (m != null) {
			Vec3 o = mc.player.getEyePosition(parcial);
			double dx = m.x - o.x, dy = m.y - o.y, dz = m.z - o.z;
			ty = Math.toDegrees(Math.atan2(-dx, dz)) + 0.9 * Math.sin(t * 2.3) + 0.5 * Math.sin(t * 5.1);
			tp = -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz))) + 0.6 * Math.sin(t * 1.9 + 1);
		}
		if (ty == null || dt <= 0) {
			return;
		}
		int n = 4;
		for (int i = 0; i < n; i++) {
			double h = dt / n, ey = Mth.wrapDegrees(ty - mc.player.getYRot()), ep = tp - mc.player.getXRot();
			vy += (suave * suave * ey - 2 * suave * vy) * h;
			vp += (suave * suave * ep - 2 * suave * vp) * h;
			mc.player.setYRot((float) (mc.player.getYRot() + vy * h));
			mc.player.setXRot((float) Mth.clamp(mc.player.getXRot() + vp * h, -90, 90));
		}
	}

	static void soltarTodo(Minecraft mc) {
		KeyMapping.releaseAll();
	}
}
