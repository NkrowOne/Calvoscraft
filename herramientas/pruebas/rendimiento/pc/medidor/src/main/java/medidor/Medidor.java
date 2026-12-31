package medidor;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ConcurrentLinkedQueue;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.irisshaders.iris.api.v0.IrisApi;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import org.lwjgl.sdl.SDLVideo;

/**
 * Recorre los sitios de medidor.txt («nombre shaders|sin x y z giro caída»), espera a que se carguen y apunta en medidor.csv los fotogramas por segundo,
 * el 1 % más lento y el uso de la gráfica. Al terminar cierra el juego.
 */
public final class Medidor implements ClientModInitializer {
	private record Sitio(String nombre, boolean shaders, String lugar) {}

	private static final int ESPERA = Integer.getInteger("medidor.espera", 8), DURA = Integer.getInteger("medidor.dura", 10);
	private static final List<Sitio> SITIOS = new ArrayList<>();
	private static final List<Long> TIEMPOS = new ArrayList<>();
	private static final ConcurrentLinkedQueue<String> GPU = new ConcurrentLinkedQueue<>();
	private static volatile boolean midiendo;
	private static long antes, desde;
	private static int paso = -1, dentro, cual = -1;

	@Override
	public void onInitializeClient() {
		try {
			for (String l : Files.readAllLines(Path.of("medidor.txt"))) {
				String[] p = l.trim().split("\\s+", 3);
				if (p.length == 3 && !l.startsWith("#")) SITIOS.add(new Sitio(p[0], p[1].equals("shaders"), p[2]));
			}
			Files.writeString(Path.of("medidor.csv"), "sitio;shaders;fps;ms;ms_1_lento;fotogramas;ventana;gpu_uso;gpu_vatios;gpu_mhz\n");
		} catch (IOException e) {
			throw new RuntimeException(e);
		}
		ClientTickEvents.END_CLIENT_TICK.register(Medidor::tick);
		Thread t = new Thread(Medidor::grafica, "medidor-gpu");
		t.setDaemon(true);
		t.start();
	}

	private static void grafica() {
		while (true) {
			try {
				Thread.sleep(700);
				if (!midiendo) continue;
				Process p = new ProcessBuilder("nvidia-smi", "--query-gpu=utilization.gpu,power.draw,clocks.gr", "--format=csv,noheader,nounits").redirectErrorStream(true).start();
				String s = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim();
				if (midiendo) GPU.add(s.lines().findFirst().orElse(""));
			} catch (InterruptedException e) {
				return;
			} catch (IOException e) {
				return; // sin NVIDIA: no se apunta
			}
		}
	}

	public static void fotograma() {
		long t = System.nanoTime();
		if (midiendo) TIEMPOS.add(t - antes);
		antes = t;
	}

	private static double media(int columna) {
		return GPU.stream().map(s -> s.split(",")).filter(p -> p.length > columna).mapToDouble(p -> {
			try {
				return Double.parseDouble(p[columna].trim());
			} catch (NumberFormatException e) {
				return Double.NaN;
			}
		}).filter(d -> !Double.isNaN(d)).average().orElse(-1);
	}

	private static void tick(Minecraft mc) {
		if (paso == -1 && mc.getWindow() != null && System.getProperty("medidor.x") != null) {
			SDLVideo.SDL_SetWindowPosition(mc.getWindow().handle(), Integer.getInteger("medidor.x"), Integer.getInteger("medidor.y", 40));
		}
		if (paso == -1) paso = 0;
		if (mc.player == null || mc.getConnection() == null) return;
		dentro++;
		if (dentro == 60) mc.getConnection().sendCommand("login " + System.getProperty("medidor.clave", ""));
		if (dentro == 120) {
			for (String c : new String[] {"gamemode spectator", "time set 6000", "gamerule advance_time false", "weather clear"}) mc.getConnection().sendCommand(c);
		}
		if (dentro < 160) return;
		if (mc.gui.screen() != null) mc.gui.setScreen(null);
		long ahora = System.nanoTime();
		if (cual < 0 || !midiendo && desde == 0) {
			if (++cual >= SITIOS.size()) {
				mc.stop();
				return;
			}
			Sitio s = SITIOS.get(cual);
			if (IrisApi.getInstance().getConfig().areShadersEnabled() != s.shaders) IrisApi.getInstance().getConfig().setShadersEnabledAndApply(s.shaders);
			mc.getConnection().sendCommand("execute in minecraft:overworld run tp @s " + s.lugar);
			desde = System.nanoTime();
		} else if (!midiendo && ahora - desde > (ESPERA + (cual == 0 ? 12 : 0)) * 1_000_000_000L) {
			TIEMPOS.clear();
			GPU.clear();
			desde = antes = ahora;
			midiendo = true;
		} else if (midiendo && ahora - desde > DURA * 1_000_000_000L) {
			midiendo = false;
			Sitio s = SITIOS.get(cual);
			long[] t = TIEMPOS.stream().mapToLong(Long::longValue).sorted().toArray();
			double ms = Arrays.stream(t).average().orElse(0) / 1e6;
			int n = Math.max(1, t.length / 100);
			double lento = Arrays.stream(t, t.length - n, t.length).average().orElse(0) / 1e6;
			String fila = String.format(Locale.ROOT, "%s;%s;%.1f;%.2f;%.2f;%d;%dx%d;%.0f;%.0f;%.0f%n", s.nombre, s.shaders ? "si" : "no", 1000 / ms, ms, lento, t.length,
					mc.getWindow().getWidth(), mc.getWindow().getHeight(), media(0), media(1), media(2));
			try {
				Files.writeString(Path.of("medidor.csv"), fila, StandardOpenOption.APPEND);
			} catch (IOException e) {
				throw new RuntimeException(e);
			}
			Screenshot.grab(mc.gameDirectory, s.nombre + (s.shaders ? "_con" : "_sin") + ".png", mc.gameRenderer.mainRenderTarget(), 1, m -> {});
			desde = 0;
		}
	}
}
