package rodaje.cliente;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Interaction;
import net.minecraft.world.level.Level;

/**
 * Personajes animados fuera del juego (herramientas del tráiler): cada muestra trae ya la posición de todos sus vértices.
 * Se dibujan como cualquier criatura, con su luz y su sombra, y solo existen en este cliente. En un plano: "mallas": [{"malla": "ARCHIVO", "p": [x, y, z], "desde": segundo}].
 */
public final class Mallas {
	private static final Map<String, Malla> YA = new HashMap<>();
	private static final List<Figura> PUESTAS = new ArrayList<>();
	private static JsonObject plano;

	private Mallas() {
	}

	private static final class Malla {
		Identifier textura;
		float[] uv;
		short[] v;
		byte[] caras;
		int quads, muestras, ritmo, cara, porFila, anchoCara;
		float ladoTextura, unidad;
		double t0;
	}

	private static final class Figura extends Interaction {
		final Malla malla;
		final double desde;
		final JsonObject o;
		final Identifier textura;
		float giro;

		Figura(Level nivel, Malla malla, double desde, JsonObject o) {
			super(EntityTypes.INTERACTION, nivel);
			this.malla = malla;
			this.desde = desde;
			this.o = o;
			giro = o.has("giro") ? o.get("giro").getAsFloat() : 0;
			textura = o.has("textura") ? textura(Minecraft.getInstance(), o.get("textura").getAsString()) : malla.textura; // La misma animación, con otra piel.
		}
	}

	/** Las figuras que van montadas en una cosa ("en": número de la cosa, "p": lugar respecto a ella) la siguen y giran con ella. */
	static void mover() {
		for (Figura f : PUESTAS) {
			if (f.o.has("en")) {
				double[] d = Cosas.punto(f.o.get("en").getAsInt(), f.o.getAsJsonArray("p"));
				f.setPos(d[0], d[1], d[2]);
				f.giro = (float) d[3];
				f.setOldPosAndRot();
			}
		}
	}

	/** Antes de cada imagen: pone las figuras del plano si faltan. */
	static void poner(Minecraft mc, JsonObject o) {
		if (o != plano || PUESTAS.stream().anyMatch(f -> f.isRemoved() || f.level() != mc.level)) {
			quitar(mc);
			plano = o;
			if (o.has("mallas") && mc.level != null) {
				int i = 0;
				for (JsonElement e : o.getAsJsonArray("mallas")) {
					JsonObject m = e.getAsJsonObject();
					JsonArray p = m.getAsJsonArray("p");
					Figura f = new Figura(mc.level, YA.computeIfAbsent(m.get("malla").getAsString(), n -> leer(mc, n)), m.has("desde") ? m.get("desde").getAsDouble() : 0, m);
					f.setId(-771000 - i++);
					f.setPos(p.get(0).getAsDouble(), p.get(1).getAsDouble(), p.get(2).getAsDouble());
					f.setOldPosAndRot();
					mc.level.addEntity(f);
					PUESTAS.add(f);
				}
			}
		}
	}

	static void quitar(Minecraft mc) {
		for (Figura f : PUESTAS) {
			if (mc.level != null && f.level() == mc.level) {
				mc.level.removeEntity(f.getId(), Entity.RemovalReason.DISCARDED);
			}
		}
		PUESTAS.clear();
		YA.clear();
		plano = null;
	}

	/** gzip con: largo de la cabecera (entero), cabecera JSON y posiciones en enteros de 16 bits, muestra a muestra. */
	private static Malla leer(Minecraft mc, String nombre) {
		Path carpeta = mc.gameDirectory.toPath().resolve("planos/mallas");
		try (InputStream b = new GZIPInputStream(Files.newInputStream(carpeta.resolve(nombre + ".malla")), 1 << 16); DataInputStream d = new DataInputStream(b)) {
			JsonObject o = JsonParser.parseString(new String(d.readNBytes(d.readInt()), StandardCharsets.UTF_8)).getAsJsonObject();
			Malla m = new Malla();
			m.t0 = o.get("t0").getAsDouble();
			m.ritmo = o.get("ritmo").getAsInt();
			m.unidad = o.get("unidad").getAsFloat();
			m.cara = o.get("cara").getAsInt();
			m.ladoTextura = o.get("lado").getAsFloat();
			JsonArray uv = o.getAsJsonArray("uv"), caras = o.getAsJsonArray("caras");
			m.uv = new float[uv.size()];
			for (int i = 0; i < m.uv.length; i++) {
				m.uv[i] = uv.get(i).getAsFloat();
			}
			m.quads = m.uv.length / 8;
			m.muestras = caras.size();
			m.caras = new byte[m.muestras];
			for (int i = 0; i < m.muestras; i++) {
				m.caras[i] = caras.get(i).getAsByte();
			}
			m.v = new short[m.muestras * m.quads * 12];
			ByteBuffer.wrap(d.readAllBytes()).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(m.v);
			m.textura = textura(mc, o.get("textura").getAsString());
			return m;
		} catch (IOException e) {
			throw new IllegalStateException("malla " + nombre, e);
		}
	}

	private static final Map<String, Identifier> DIBUJOS = new HashMap<>();

	private static Identifier textura(Minecraft mc, String t) {
		return DIBUJOS.computeIfAbsent(t, n -> {
			Identifier id = Identifier.fromNamespaceAndPath("rodaje", "mallas/" + n);
			try (InputStream i = Files.newInputStream(mc.gameDirectory.toPath().resolve("planos/mallas/" + n + ".png"))) {
				mc.getTextureManager().register(id, new DynamicTexture(() -> "rodaje " + n, NativeImage.read(i)));
			} catch (IOException e) {
				throw new IllegalStateException("textura " + n, e);
			}
			return id;
		});
	}

	static final class Estado extends EntityRenderState {
		Malla malla;
		Identifier textura;
		int muestra;
		float entre, giro;
	}

	/** Sustituye al dibujante vacío de las entidades «interaction»: las del juego siguen sin verse. */
	static final class Dibujante extends EntityRenderer<Interaction, Estado> {
		Dibujante(EntityRendererProvider.Context c) {
			super(c);
		}

		@Override
		public Estado createRenderState() {
			return new Estado();
		}

		@Override
		public boolean shouldRender(Interaction e, Frustum f, double x, double y, double z, float parcial) {
			return e instanceof Figura || super.shouldRender(e, f, x, y, z, parcial);
		}

		@Override
		public void extractRenderState(Interaction e, Estado s, float parcial) {
			super.extractRenderState(e, s, parcial);
			s.malla = null;
			if (e instanceof Figura f) {
				double i = (Director.video() - f.desde - f.malla.t0) * f.malla.ritmo;
				if (i >= 0 && i <= f.malla.muestras - 1) {
					s.malla = f.malla;
					s.giro = f.giro;
					s.textura = f.textura;
					s.muestra = Math.min((int) i, f.malla.muestras - 2);
					s.entre = (float) (i - s.muestra);
				}
			}
		}

		@Override
		public void submit(Estado s, PoseStack p, SubmitNodeCollector c, CameraRenderState camara) {
			if (s.malla != null) {
				Malla m = s.malla;
				int i = s.muestra, luz = s.lightCoords;
				float u = s.entre;
				p.pushPose();
				p.rotateDegrees(Axis.YP, -s.giro);
				c.submitCustomGeometry(p, RenderTypes.entityCutout(s.textura), (postura, salida) -> dibujar(m, i, u, luz, postura, salida));
				p.popPose();
			}
		}

		private static void dibujar(Malla m, int muestra, float u, int luz, PoseStack.Pose postura, VertexConsumer salida) {
			float[] q = new float[12];
			int a = muestra * m.quads * 12, b = a + m.quads * 12, cara = m.caras[u < 0.5F ? muestra : muestra + 1];
			for (int k = 0; k < m.quads; k++) {
				for (int j = 0; j < 12; j++) {
					q[j] = (m.v[a + k * 12 + j] * (1 - u) + m.v[b + k * 12 + j] * u) * m.unidad;
				}
				float ax = q[3] - q[0], ay = q[4] - q[1], az = q[5] - q[2], bx = q[6] - q[0], by = q[7] - q[1], bz = q[8] - q[2];
				float nx = ay * bz - az * by, ny = az * bx - ax * bz, nz = ax * by - ay * bx, largo = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
				if (largo < 1e-7F) {
					continue;
				}
				float du = k == m.cara ? cara % 8 * 8 : 0, dv = k == m.cara ? cara / 8 * 8 : 0;
				for (int j = 0; j < 4; j++) {
					salida.addVertex(postura, q[j * 3], q[j * 3 + 1], q[j * 3 + 2]).setColor(-1).setUv((m.uv[k * 8 + j * 2] + du) / m.ladoTextura, (m.uv[k * 8 + j * 2 + 1] + dv) / m.ladoTextura)
						.setOverlay(OverlayTexture.NO_OVERLAY).setLight(luz).setNormal(postura, nx / largo, ny / largo, nz / largo);
				}
			}
		}
	}
}
