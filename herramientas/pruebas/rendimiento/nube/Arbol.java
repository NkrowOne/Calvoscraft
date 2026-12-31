import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import jdk.jfr.consumer.RecordedEvent;
import jdk.jfr.consumer.RecordedFrame;
import jdk.jfr.consumer.RecordedThread;
import jdk.jfr.consumer.RecordingFile;

/**
 * En qué se va el tiempo del hilo de dibujo, de lo general a lo particular, a partir de una grabación del medidor (-Dmedidor.jfr=true).
 * java Arbol.java GRABACIÓN.jfr MÍNIMO_% MS_POR_FOTOGRAMA [Clase.método desde el que empezar]
 */
public class Arbol {
	private static final class Nodo {
		private int veces;
		private final Map<String, Nodo> hijos = new HashMap<>();
	}

	private static double minimo, ms;
	private static int total;

	public static void main(String[] a) throws Exception {
		minimo = Double.parseDouble(a[1]);
		ms = Double.parseDouble(a[2]);
		String raiz = a.length > 3 ? a[3] : null;
		Nodo todo = new Nodo();
		try (RecordingFile f = new RecordingFile(Path.of(a[0]))) {
			while (f.hasMoreEvents()) {
				RecordedEvent e = f.readEvent();
				String clase = e.getEventType().getName();
				if (!clase.endsWith("MethodSample") && !clase.endsWith("ExecutionSample") || e.getStackTrace() == null) {
					continue;
				}
				RecordedThread hilo = e.getThread("sampledThread");
				if (hilo != null && "Render thread".equals(hilo.getJavaName())) {
					total++;
					apuntar(todo, e.getStackTrace().getFrames(), raiz);
				}
			}
		}
		pintar(todo, raiz == null ? "todo" : raiz, 0);
	}

	private static void apuntar(Nodo n, List<RecordedFrame> pila, String raiz) {
		boolean dentro = raiz == null;
		if (dentro) {
			n.veces++;
		}
		for (int i = pila.size() - 1; i >= 0; i--) {
			String m = pila.get(i).getMethod().getType().getName() + "." + pila.get(i).getMethod().getName();
			if (!dentro) {
				if (m.endsWith(raiz)) {
					dentro = true;
					n.veces++;
				}
			} else if (!dePaso(m)) {
				n = n.hijos.computeIfAbsent(m.substring(m.lastIndexOf('.', m.lastIndexOf('.') - 1) + 1), k -> new Nodo());
				n.veces++;
			}
		}
	}

	/** Lo que ponen Mixin y las lambdas por el medio. */
	private static boolean dePaso(String m) {
		return m.matches(".*(Lambda|mixinextras|wrapMethod|wrapOperation|handler\\$|\\.lambda\\$|LambdaForm|Invokers|DirectMethodHandle|Knot|fabricmc\\.loader|client\\.main\\.Main).*");
	}

	private static void pintar(Nodo n, String nombre, int nivel) {
		double parte = 100.0 * n.veces / total;
		if (parte >= minimo) {
			System.out.printf("%s%5.1f%% %6.3f ms  %s%n", "  ".repeat(nivel), parte, parte * ms / 100, nombre);
			n.hijos.entrySet().stream().sorted((x, y) -> y.getValue().veces - x.getValue().veces).forEach(h -> pintar(h.getValue(), h.getKey(), nivel + 1));
		}
	}
}
