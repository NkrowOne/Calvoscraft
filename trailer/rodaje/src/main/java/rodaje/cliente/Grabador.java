package rodaje.cliente;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.textures.GpuTexture;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.stream.IntStream;

/** Saca cada fotograma de la tarjeta gráfica y se lo pasa a ffmpeg. Con varias muestras por fotograma, las mezcla: así se ve el movimiento como en el cine. */
final class Grabador {
	private static final byte[] FIN = new byte[0];
	private static final int[] A_LUZ = new int[256];
	private static final byte[] A_PANTALLA = new byte[4096];

	static {
		for (int i = 0; i < 256; i++) {
			A_LUZ[i] = (int) Math.round(Math.pow(i / 255.0, 2.2) * 65535);
		}
		for (int i = 0; i < 4096; i++) {
			A_PANTALLA[i] = (byte) Math.round(Math.pow((i + 0.5) / 4096, 1 / 2.2) * 255);
		}
	}

	private final int ancho, alto, muestras;
	private final Process ffmpeg;
	private final BlockingQueue<byte[]> cola = new ArrayBlockingQueue<>(6);
	private final BlockingQueue<byte[]> libres = new ArrayBlockingQueue<>(10);
	private final Deque<GpuBuffer> tampones = new ArrayDeque<>();
	private final Thread hilo;
	private volatile IOException fallo;
	private int pedidos, llegados;

	Grabador(Path salida, int ancho, int alto, double fps, int muestras) throws IOException {
		this.ancho = ancho;
		this.alto = alto;
		this.muestras = muestras;
		Files.createDirectories(salida.toAbsolutePath().getParent());
		List<String> c = new ArrayList<>(List.of(System.getProperty("rodaje.ffmpeg", "ffmpeg"), "-hide_banner", "-loglevel", "error", "-y",
			"-f", "rawvideo", "-pix_fmt", "rgb0", "-s", ancho + "x" + alto, "-r", String.valueOf(fps), "-i", "-",
			"-vf", "vflip,scale=out_color_matrix=bt709:out_range=tv:flags=accurate_rnd+full_chroma_int"));
		c.addAll(List.of(System.getProperty("rodaje.codec", "-c:v libx264 -preset veryfast -crf 15 -pix_fmt yuv420p").split(" ")));
		c.addAll(List.of("-colorspace", "bt709", "-color_primaries", "bt709", "-color_trc", "bt709", salida.toString()));
		ffmpeg = new ProcessBuilder(c).redirectErrorStream(true).redirectOutput(new File(salida + ".log")).start();
		hilo = new Thread(this::escribir, "Rodaje: ffmpeg");
		hilo.start();
	}

	private void escribir() {
		int[] suma = muestras > 1 ? new int[ancho * alto * 3] : null;
		byte[] mezcla = muestras > 1 ? new byte[ancho * alto * 4] : null;
		int van = 0;
		try (OutputStream out = ffmpeg.getOutputStream()) {
			for (byte[] f; (f = cola.take()) != FIN;) {
				if (suma == null) {
					out.write(f);
				} else {
					byte[] g = f;
					int primera = van;
					IntStream.range(0, alto).parallel().forEach(y -> {
						int a = y * ancho * 4, b = y * ancho * 3;
						for (int x = 0; x < ancho; x++, a += 4, b += 3) {
							for (int k = 0; k < 3; k++) {
								int luz = A_LUZ[g[a + k] & 255];
								suma[b + k] = primera == 0 ? luz : suma[b + k] + luz;
							}
						}
					});
					if (++van == muestras) {
						van = 0;
						IntStream.range(0, alto).parallel().forEach(y -> {
							int a = y * ancho * 4, b = y * ancho * 3;
							for (int x = 0; x < ancho; x++, a += 4, b += 3) {
								for (int k = 0; k < 3; k++) {
									mezcla[a + k] = A_PANTALLA[Math.min(4095, suma[b + k] / muestras >> 4)];
								}
							}
						});
						out.write(mezcla);
					}
				}
				libres.offer(f);
			}
		} catch (IOException e) {
			fallo = e;
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}

	void capturar(RenderTarget r) {
		GpuTexture t = r.getColorTexture();
		int n = t.getFormat().blockSize();
		if (r.width != ancho || r.height != alto || n != 4) {
			throw new IllegalStateException("La imagen mide " + r.width + "x" + r.height + " (" + t.getFormat() + ")");
		}
		GpuBuffer b = tampones.isEmpty() ? RenderSystem.getDevice().createBuffer(() -> "Rodaje", GpuBuffer.USAGE_MAP_READ | GpuBuffer.USAGE_COPY_DST, (long) ancho * alto * 4) : tampones.poll();
		pedidos++;
		RenderSystem.getDevice().createCommandEncoder().copyTextureToBuffer(t, b, 0, () -> {
			byte[] f = libres.poll();
			if (f == null) {
				f = new byte[ancho * alto * 4];
			}
			try (GpuBufferSlice.MappedView v = b.map(true, false)) {
				ByteBuffer d = v.data();
				d.get(d.position(), f);
			}
			tampones.add(b);
			llegados++;
			try {
				while (fallo == null && !cola.offer(f, 1, java.util.concurrent.TimeUnit.SECONDS)) {
					Thread.onSpinWait();
				}
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}
		}, 0);
	}

	boolean todoLlegado() {
		return pedidos == llegados;
	}

	boolean lleno() {
		return pedidos - llegados > 3;
	}

	void cerrar() throws Exception {
		cola.put(FIN);
		hilo.join();
		int r = ffmpeg.waitFor();
		tampones.forEach(GpuBuffer::close);
		if (fallo != null) {
			throw fallo;
		}
		if (r != 0) {
			throw new IOException("ffmpeg acabó con el código " + r);
		}
	}

	void comprobar() throws IOException {
		if (fallo != null) {
			throw fallo;
		}
	}
}
