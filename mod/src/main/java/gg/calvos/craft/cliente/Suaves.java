package gg.calvos.craft.cliente;

import gg.calvos.craft.CalvosCraft;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/**
 * La luz de las figuras sin escalones: cada esquina mira hacia donde mira la forma, no hacia donde mira su cara.
 * Una figura redonda está hecha de caras planas que se pisan un poco. Con una luz para cada una se ven las caras, y una raya en cada arista; si las vecinas coinciden, no.
 * Lo calcula herramientas/liso.py al hacer la figura y lo guarda en assets/calvoscraft/rumbos: tres bytes por esquina, en el orden de las piezas del modelo. Aquí solo se aplica, una vez por modelo (ver Mallas.hacer).
 */
final class Suaves {
	private static final String CARPETA = "rumbos";
	private static Map<Identifier, byte[]> todos = Map.of();

	private Suaves() {}

	/** Se leen con los demás recursos, en otro hilo: cuando aparece una criatura, ya están. */
	static void registrar() {
		ResourceLoader.get(PackType.CLIENT_RESOURCES).registerReloadListener(Identifier.fromNamespaceAndPath(CalvosCraft.ID, CARPETA), new SimplePreparableReloadListener<Map<Identifier, byte[]>>() {
			@Override
			protected Map<Identifier, byte[]> prepare(ResourceManager r, ProfilerFiller medida) {
				Map<Identifier, byte[]> m = new HashMap<>();
				r.listResources(CARPETA, i -> i.getPath().endsWith(".bin")).forEach((donde, que) -> {
					try (InputStream de = que.open()) {
						String p = donde.getPath();
						m.put(Identifier.fromNamespaceAndPath(donde.getNamespace(), p.substring(CARPETA.length() + 1, p.length() - 4)), de.readAllBytes());
					} catch (IOException e) {
						CalvosCraft.LOG.warn("No se puede leer la luz de {}", donde, e);
					}
				});
				return m;
			}

			@Override
			protected void apply(Map<Identifier, byte[]> leidos, ResourceManager r, ProfilerFiller medida) {
				todos = leidos;
			}
		});
	}

	/** @return hacia dónde mira cada vértice, cuatro por cara y en tres bytes; nulo si la figura no lo trae */
	static int[] de(List<BakedQuad> caras) {
		byte[] b = todos.get(caras.getFirst().materialInfo().sprite().contents().name());
		if (b == null || b.length != caras.size() * 12) {
			return null; // No lleva, o es de otra versión del modelo.
		}
		int[] hacia = new int[caras.size() * 4];
		Vector3f lado = new Vector3f(), alto = new Vector3f();
		int mal = 0;
		for (int i = 0; i < caras.size(); i++) {
			BakedQuad q = caras.get(i);
			float u = 0, v = 0, x = 0, y = 0, z = 0;
			for (int k = 0; k < 4; k++) {
				u += UVPair.unpackU(q.packedUV(k)) / 4;
				v += UVPair.unpackV(q.packedUV(k)) / 4;
			}
			for (int k = 0; k < 4; k++) {
				// Arriba a la izquierda, arriba a la derecha y lo mismo abajo, según su dibujo.
				int p = i * 12 + 3 * ((UVPair.unpackU(q.packedUV(k)) > u ? 1 : 0) + (UVPair.unpackV(q.packedUV(k)) > v ? 2 : 0));
				hacia[i * 4 + k] = b[p] & 0xFF | (b[p + 1] & 0xFF) << 8 | (b[p + 2] & 0xFF) << 16;
				x += b[p];
				y += b[p + 1];
				z += b[p + 2];
			}
			Vector3fc a = q.position0();
			q.position1().sub(a, lado).cross(q.position2().sub(a, alto));
			if (lado.dot(q.direction().getUnitVec3f()) < 0 != lado.dot(x, y, z) < 0) {
				mal++;
			}
		}
		return mal > caras.size() / 20 ? null : hacia;
	}
}
