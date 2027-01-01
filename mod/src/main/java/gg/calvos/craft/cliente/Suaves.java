package gg.calvos.craft.cliente;

import gg.calvos.craft.CalvosCraft;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/**
 * La luz de las figuras sin escalones: cada esquina mira hacia donde mira la forma, no hacia donde mira su cara.
 * Una figura redonda está hecha de caras planas que se pisan un poco. Con una luz para cada una se ven las caras, y una raya en cada arista; si las vecinas coinciden, no.
 * Lo calcula herramientas/liso.py al hacer la figura y lo guarda en assets/calvoscraft/rumbos: tres bytes por esquina, en el orden de las piezas del modelo. Aquí solo se lee, una vez por modelo (ver Mallas.hacer): no cuesta nada al dibujar.
 */
final class Suaves {
	private Suaves() {}

	/** @return hacia dónde mira cada vértice, cuatro por cara y en tres bytes; nulo si la figura no lo trae */
	static int[] de(List<BakedQuad> caras) {
		Identifier imagen = caras.getFirst().materialInfo().sprite().contents().name();
		Optional<Resource> esta = Minecraft.getInstance().getResourceManager().getResource(Identifier.fromNamespaceAndPath(imagen.getNamespace(), "rumbos/" + imagen.getPath() + ".bin"));
		if (esta.isEmpty()) {
			return null;
		}
		byte[] b;
		try (InputStream de = esta.get().open()) {
			b = de.readAllBytes();
		} catch (IOException e) {
			CalvosCraft.LOG.warn("No se puede leer la luz de {}", imagen, e);
			return null;
		}
		if (b.length != caras.size() * 12) {
			return null; // Es de otra versión del modelo.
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
