import java.io.BufferedWriter;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.nio.file.Path;
import jdk.jfr.consumer.RecordedFrame;
import jdk.jfr.consumer.RecordingFile;

/** java Pilas.java GRABACION.jfr [HILO] > pilas.txt: una línea por muestra, de dentro afuera. Después, reparto.py. */
public final class Pilas {
	public static void main(String[] a) throws IOException {
		String hilo = a.length > 1 ? a[1] : "Server thread";
		try (var grabacion = new RecordingFile(Path.of(a[0])); var s = new PrintWriter(new BufferedWriter(new OutputStreamWriter(System.out)))) {
			while (grabacion.hasMoreEvents()) {
				var e = grabacion.readEvent();
				if (!e.getEventType().getName().equals("jdk.ExecutionSample") || e.getStackTrace() == null) {
					continue;
				}
				var quien = e.getThread("sampledThread");
				if (quien == null || quien.getJavaName() == null || !quien.getJavaName().contains(hilo)) {
					continue;
				}
				StringBuilder linea = new StringBuilder();
				for (RecordedFrame f : e.getStackTrace().getFrames()) {
					linea.append(f.getMethod().getType().getName()).append('.').append(f.getMethod().getName()).append(';');
				}
				s.println(linea);
			}
		}
	}
}
