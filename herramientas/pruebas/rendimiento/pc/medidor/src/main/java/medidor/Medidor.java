package medidor;

import java.io.IOException;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import jdk.jfr.Recording;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.irisshaders.iris.api.v0.IrisApi;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import org.lwjgl.sdl.SDLVideo;

/**
 * Recorre los sitios de medidor.txt («nombre shaders|sin dimensión x y z giro caída [modo]»), espera a que se carguen y apunta en medidor.csv cuánto tarda cada fotograma.
 * Modos: quieto, gira (la cámara da vueltas), vuela:N (avanza N bloques por segundo sobre terreno nuevo), orden:/lo_que_sea (abre un menú), viaje (salta 3.000 bloques y mide la llegada), llega:dimensión,x,y,z,giro,caída (lo mismo, a un sitio fijo).
 */
public final class Medidor implements ClientModInitializer {
	private record Sitio(String nombre, boolean shaders, String dim, double x, double y, double z, float giro, float caida, String modo) {}

	private static final int ESPERA = Integer.getInteger("medidor.espera", 8), DURA = Integer.getInteger("medidor.dura", 10);
	private static final boolean JFR = Boolean.getBoolean("medidor.jfr"), FOTOS = !Boolean.getBoolean("medidor.sinfotos");
	private static final com.sun.management.ThreadMXBean HILOS = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
	private static final com.sun.management.OperatingSystemMXBean SO = (com.sun.management.OperatingSystemMXBean) ManagementFactory.getOperatingSystemMXBean();
	private static final List<Sitio> SITIOS = new ArrayList<>();
	private static long[] tiempos = new long[1 << 20], cpus = new long[1 << 20];
	private static int cuantos;
	private static boolean midiendo;
	private static long antes, antesCpu, desde, memoria, basura, procesador;
	private static int paso = -1, dentro, cual = -1;
	private static Recording jfr;

	@Override
	public void onInitializeClient() {
		try {
			for (String l : Files.readAllLines(Path.of("medidor.txt"))) {
				String[] p = l.trim().split("\\s+", 9);
				if (p.length >= 8 && !l.startsWith("#")) {
					SITIOS.add(new Sitio(p[0], p[1].equals("shaders"), p[2], Double.parseDouble(p[3]), Double.parseDouble(p[4]), Double.parseDouble(p[5]), Float.parseFloat(p[6]), Float.parseFloat(p[7]), p.length > 8 ? p[8] : "quieto"));
				}
			}
			Files.writeString(Path.of("medidor.csv"), "sitio;shaders;fps;ms;p50;p99;p999;max;tirones;cpu_ms;kb_fotograma;gc_ms;nucleos;fotogramas\n");
		} catch (IOException e) {
			throw new RuntimeException(e);
		}
		ClientTickEvents.END_CLIENT_TICK.register(Medidor::tick);
	}

	/** Al empezar cada fotograma, en el hilo de dibujo. */
	public static void fotograma() {
		long t = System.nanoTime();
		if (midiendo) {
			if (jfr != null) {
				double ms = (t - antes) / 1e6;
				if (este != null) {
					este.end();
					if (normal > 0 && ms > Math.max(normal * 2.5, normal + 2)) este.commit();
				}
				normal = normal == 0 ? ms : normal + (Math.min(ms, normal * 2) - normal) * 0.02;
				este = new Lento();
				este.begin();
			}
			long c = HILOS.getCurrentThreadCpuTime();
			if (cuantos < tiempos.length) {
				tiempos[cuantos] = t - antes;
				cpus[cuantos++] = c - antesCpu;
			}
			antesCpu = c;
			Sitio s = SITIOS.get(cual);
			Minecraft mc = Minecraft.getInstance();
			if (mc.player != null && s.modo.equals("gira")) {
				float g = s.giro + (t - desde) / 1e9F * 60;
				mc.player.setYRot(g);
				mc.player.yRotO = g;
				mc.player.setYHeadRot(g);
			}
		}
		antes = t;
	}

	private static long basura() {
		return ManagementFactory.getGarbageCollectorMXBeans().stream().filter(b -> !b.getName().contains("Concurrent")).mapToLong(GarbageCollectorMXBean::getCollectionTime).sum();
	}

	private static void orden(Minecraft mc, String o) {
		mc.getConnection().sendCommand(o);
	}

	private static void ir(Minecraft mc, Sitio s) {
		orden(mc, String.format(Locale.ROOT, "execute in %s run tp @s %.2f %.2f %.2f %.1f %.1f", s.dim.contains(":") ? s.dim : "minecraft:" + s.dim, s.x, s.y, s.z, s.giro, s.caida));
	}

	private static void tick(Minecraft mc) {
		if (paso == -1 && mc.getWindow() != null && System.getProperty("medidor.x") != null) {
			SDLVideo.SDL_SetWindowPosition(mc.getWindow().handle(), Integer.getInteger("medidor.x"), Integer.getInteger("medidor.y", 40));
		}
		if (paso == -1) paso = 0;
		if (mc.player == null || mc.getConnection() == null) return;
		dentro++;
		String clave = System.getProperty("medidor.clave", "");
		if (dentro == 60) orden(mc, "register " + clave + " " + clave);
		if (dentro == 80) orden(mc, "login " + clave);
		if (dentro == 120) {
			for (String c : new String[] {"gamemode spectator", "time set 6000", "gamerule advance_time false", "weather clear"}) orden(mc, c);
		}
		if (dentro < 160) return;
		Sitio s = cual >= 0 && cual < SITIOS.size() ? SITIOS.get(cual) : null;
		boolean menu = s != null && s.modo.startsWith("orden:");
		if (mc.gui.screen() != null && !menu) mc.gui.setScreen(null);
		long ahora = System.nanoTime();
		if (cual < 0 || !midiendo && desde == 0) {
			if (++cual >= SITIOS.size()) {
				mc.stop();
				return;
			}
			s = SITIOS.get(cual);
			if (IrisApi.getInstance().getConfig().areShadersEnabled() != s.shaders) IrisApi.getInstance().getConfig().setShadersEnabledAndApply(s.shaders);
			orden(mc, s.modo.startsWith("orden:") ? "gamemode adventure" : "gamemode spectator");
			ir(mc, s);
			desde = System.nanoTime();
		} else if (!midiendo && ahora - desde > (ESPERA + (cual == 0 ? 6 : 0)) * 1_000_000_000L) {
			if (menu && mc.gui.screen() == null) {
				orden(mc, s.modo.substring(6));
				desde += 2_000_000_000L; // a que se abra
				if (ahora - desde > 0) desde = ahora - (ESPERA - 2) * 1_000_000_000L;
				menuPedido++;
				if (menuPedido < 4) return;
			}
			menuPedido = 0;
			if (JFR) {
				jfr = new Recording();
				jfr.enable("jdk.ExecutionSample").withPeriod(Duration.ofMillis(5));
				jfr.enable("jdk.NativeMethodSample").withPeriod(Duration.ofMillis(10));
				jfr.enable("jdk.ObjectAllocationSample").with("throttle", "400/s").withStackTrace();
				jfr.enable("jdk.GarbageCollection");
				jfr.enable("medidor.Lento").withThreshold(Duration.ZERO);
				este = null;
				normal = 0;
				jfr.enable("jdk.JavaMonitorEnter").withThreshold(Duration.ofMillis(1)).withStackTrace();
				jfr.enable("jdk.ThreadPark").withThreshold(Duration.ofMillis(3)).withStackTrace();
				jfr.start();
			}
			cuantos = 0;
			memoria = HILOS.getCurrentThreadAllocatedBytes();
			basura = basura();
			procesador = SO.getProcessCpuTime();
			antesCpu = HILOS.getCurrentThreadCpuTime();
			desde = antes = System.nanoTime();
			midiendo = true;
			if (s.modo.startsWith("llega:")) { String[] p = s.modo.substring(6).split(","); orden(mc, String.format("execute in minecraft:%s run tp @s %s %s %s %s %s", p[0], p[1], p[2], p[3], p[4], p[5])); }
			if (s.modo.equals("viaje")) orden(mc, "execute in minecraft:overworld run tp @s ~3000 ~ ~");
		} else if (midiendo && ahora - desde > DURA * 1_000_000_000L) {
			midiendo = false;
			double dura = (ahora - desde) / 1e9;
			long kb = (HILOS.getCurrentThreadAllocatedBytes() - memoria) / 1024, gc = basura() - basura;
			double nucleos = (SO.getProcessCpuTime() - procesador) / 1e9 / dura;
			if (jfr != null) {
				try {
					jfr.stop();
					jfr.dump(Path.of("jfr-" + s.nombre + (s.shaders ? "_con" : "_sin") + ".jfr"));
					jfr.close();
				} catch (IOException e) {
					throw new RuntimeException(e);
				}
				jfr = null;
			}
			java.util.Map<String, Integer> tipos = new java.util.TreeMap<>();
			for (net.minecraft.world.entity.Entity e : mc.level.entitiesForRendering()) tipos.merge(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getPath(), 1, Integer::sum);
			System.out.println("CUENTA " + s.nombre + " " + tipos + " | " + mc.levelExtractor.entityStatistics());
			int n = cuantos;
			long[] t = Arrays.copyOf(tiempos, n);
			Arrays.sort(t);
			double p50 = t[n / 2] / 1e6, ms = Arrays.stream(t).sum() / 1e6 / n, cpu = Arrays.stream(cpus, 0, n).sum() / 1e6 / n;
			long tirones = Arrays.stream(t).filter(v -> v / 1e6 > Math.max(p50 * 2.5, p50 + 4)).count();
			String fila = String.format(Locale.ROOT, "%s;%s;%.1f;%.2f;%.2f;%.2f;%.2f;%.1f;%d;%.2f;%d;%d;%.1f;%d%n", s.nombre, s.shaders ? "si" : "no", 1000 / ms, ms, p50, t[(int) (n * 0.99)] / 1e6, t[Math.min(n - 1, (int) (n * 0.999))] / 1e6, t[n - 1] / 1e6,
				tirones, cpu, kb / n, gc, nucleos, n);
			try {
				Files.writeString(Path.of("medidor.csv"), fila, StandardOpenOption.APPEND);
			} catch (IOException e) {
				throw new RuntimeException(e);
			}
			if (FOTOS) Screenshot.grab(mc.gameDirectory, s.nombre + (s.shaders ? "_con" : "_sin") + ".png", mc.gameRenderer.mainRenderTarget(), 1, m -> {});
			desde = 0;
			if (mc.gui.screen() != null) mc.gui.setScreen(null);
		} else if (midiendo && s.modo.startsWith("vuela:")) {
			double v = Double.parseDouble(s.modo.substring(6)) / 20, a = Math.toRadians(s.giro);
			mc.player.setDeltaMovement(-Math.sin(a) * v, 0, Math.cos(a) * v);
		}
	}

	private static int menuPedido;

	/** Un fotograma lento, para saber después qué se estaba haciendo en ese momento. */
	@jdk.jfr.Name("medidor.Lento")
	@jdk.jfr.StackTrace(false)
	private static final class Lento extends jdk.jfr.Event {}

	private static Lento este;
	private static double normal;
}
