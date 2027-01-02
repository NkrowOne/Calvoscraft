package gg.calvos.craft.cliente;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.EnCubos;
import gg.calvos.craft.mixin.ModelPartAccessor;
import gg.calvos.craft.red.CubosPayload;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.MovingBlockRenderState;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.gizmos.DrawableGizmoPrimitives;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.QuadParticleRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.UvMapping;
import net.minecraft.client.resources.model.geometry.ItemQuads;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/**
 * Los teletransportes: el personaje se deshace en cubitos, que suben en espiral, y al llegar bajan y lo recomponen.
 * Se toma tal como se dibuja, con su postura, su ropa, su armadura y lo que lleve encima, y se parte: cada cubo conserva sus puntos del dibujo.
 * El servidor solo dice quién y cuándo (ciudad/EnCubos). Quien juega sin el modpack o en Bedrock ve una versión más sencilla.
 */
public final class Cubos {
	/** En el mismo orden que en EnCubos. */
	private enum Fase {
		ESPERA, SALE, LLEGA, CANCELA
	}

	/** Lo que tarda en deshacerse de la cabeza a los pies, y lo que vuela cada cubo al salir y al llegar, en tics. */
	private static final float FRENTE = 11, VUELA = 13, CAE = 11, AZAR = 0.7F;
	/** Se pela en espiral: cuánto más alto hay que estar para salir a la vez que lo que queda al otro lado, en bloques. */
	private static final float PASO = 0.2F, ALTO = 2;
	/** Lo que gira cada cubo mientras vuela, y lo que se adelanta una vuelta de la cinta a la siguiente por cada tic, en radianes. */
	private static final float GIRA = 6, ENROSCA = 0.3F;
	/** El lado de un cubo, en puntos del dibujo. */
	private static final float LADO = 2;
	private static final int PACIENCIA = 60, DE_ESPERA = 18;
	/** Hasta aquí, sigue en el mismo sitio. En bloques, al cuadrado. */
	private static final double CERCA = 4;
	private static final float SE_VA = 10, VUELVE = 7;
	/** Si se ha deshecho y el viaje no llega a hacerse, los tics que tarda en volver. */
	private static final float SIN_VIAJE = 20;
	/** A uno mismo, en primera persona, la cinta le pasa por un lado, mire hacia donde mire: por delante le taparía la vista. En radianes, desde lo que mira, al salir y al llegar. */
	private static final float AL_SALIR = 0.45F, AL_LLEGAR = -0.1F;

	private static final List<Efecto> PUESTOS = new ArrayList<>();
	private static final Map<ModelPart.Cube, List<Celda>> PARTIDAS = new IdentityHashMap<>();
	private static CameraRenderState camara = new CameraRenderState();
	private static int reloj;

	private Cubos() {
	}

	static void registrar() {
		PayloadTypeRegistry.clientboundPlay().register(CubosPayload.TYPE, CubosPayload.STREAM_CODEC);
		ClientPlayNetworking.registerGlobalReceiver(CubosPayload.TYPE, (c, contexto) -> recibir(c));
		LevelRenderEvents.COLLECT_SUBMITS.register(Cubos::dibujar);
		ClientTickEvents.END_LEVEL_TICK.register(nivel -> {
			reloj++;
			if (!PUESTOS.isEmpty()) {
				PUESTOS.removeIf(e -> e.nivel != nivel || e.termina());
			}
		});
		CalvosCraftCliente.alSalir(() -> {
			PUESTOS.clear();
			PARTIDAS.clear();
		});
	}

	/** Partir el modelo y cargar lo demás costaba 30 ms en el primer teletransporte, justo al empezar a verse. Se hace al entrar, con la pantalla de carga delante (ver AdelantoVentanas). */
	static void ensayar(Player yo) {
		try {
			Toma t = Toma.de(yo, 1);
			if (t != null) {
				t.ensayar();
			}
		} catch (RuntimeException e) {
			CalvosCraft.LOG.debug("No se han podido preparar los cubos del teletransporte", e);
		}
	}

	private static void recibir(CubosPayload c) {
		Level nivel = Minecraft.getInstance().level;
		Fase f = Fase.values()[Mth.clamp(c.fase(), 0, 3)];
		if (nivel == null) {
			return;
		}
		for (Efecto e : PUESTOS) {
			if (e.quien == c.quien()) {
				e.otra(f);
			}
		}
		if (f != Fase.CANCELA) {
			PUESTOS.add(new Efecto(nivel, c.quien(), f, new Vec3(c.x(), c.y(), c.z()), c.tics()));
		}
	}

	/** Si en su lugar se ven los cubos (ver EntityRenderDispatcherMixin). */
	public static boolean tapa(Player j) {
		for (int i = 0; i < PUESTOS.size(); i++) {
			if (PUESTOS.get(i).tapa(j)) {
				return true;
			}
		}
		return false;
	}

	private static float ahora() {
		return reloj + Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
	}

	private static void dibujar(LevelRenderContext c) {
		camara = c.levelState().cameraRenderState;
		for (int i = 0; i < PUESTOS.size(); i++) {
			PUESTOS.get(i).dibujar(c.poseStack(), c.submitNodeCollector());
		}
	}

	// --- Uno que viaja -----------------------------------------------------------------------------------------------

	private static final class Efecto {
		private final Level nivel;
		private final int quien, dura;
		private final Vec3 p;
		private Fase fase;
		private Toma toma;
		/** Cuándo empezó y, si se corta, cuándo. */
		private float desde, corte = -1;
		private boolean empezado, viaja;
		private int espera;
		/** Cuánto se gira la cinta. */
		private float rumbo;

		Efecto(Level nivel, int quien, Fase fase, Vec3 p, int dura) {
			this.nivel = nivel;
			this.quien = quien;
			this.fase = fase;
			this.p = p;
			this.dura = dura;
			if (fase != Fase.LLEGA) {
				// Ahora mismo: en la imagen siguiente puede que ya no esté.
				Entity e = nivel.getEntity(quien);
				if (e instanceof Player) {
					this.toma = Toma.de(e, 1);
				}
				this.empezar();
			}
		}

		private void empezar() {
			this.empezado = true;
			this.desde = ahora();
			Player yo = Minecraft.getInstance().player;
			if (this.dentro()) {
				this.rumbo = yo.getYRot() * Mth.DEG_TO_RAD + Mth.HALF_PI + (this.fase == Fase.LLEGA ? AL_LLEGAR : AL_SALIR);
			}
			if (this.fase == Fase.LLEGA || this.fase == Fase.SALE && this.toma != null) {
				this.nivel.playLocalSound(this.p.x, this.p.y + 1, this.p.z, EnCubos.sonido(this.fase == Fase.LLEGA), SoundSource.PLAYERS, EnCubos.FUERZA, 1, false);
			}
		}

		/** Si es uno mismo, en primera persona. */
		private boolean dentro() {
			Player yo = Minecraft.getInstance().player;
			return yo != null && yo.getId() == this.quien && camara.isFirstPerson;
		}

		/** Le pasa otra cosa al mismo jugador. */
		void otra(Fase f) {
			this.viaja |= f == Fase.LLEGA;
			if (this.corte < 0 && (this.fase == Fase.ESPERA || this.fase == Fase.SALE && f == Fase.CANCELA)) {
				this.corte = ahora() - this.desde;
				if (f == Fase.CANCELA && this.fase == Fase.ESPERA) {
					this.fase = Fase.CANCELA;
				}
			}
		}

		boolean termina() {
			float t = ahora() - this.desde;
			return switch (this.fase) {
				case ESPERA -> this.toma == null || (this.corte < 0 ? t > this.dura + 40 : t > this.corte + SE_VA);
				case CANCELA -> t > this.corte + VUELVE;
				case SALE -> {
					if (this.toma == null || this.corte >= 0) {
						yield this.toma == null || t > this.corte * 2;
					}
					if (t <= FRENTE + AZAR + VUELA) {
						yield false;
					}
					Entity e = this.nivel.getEntity(this.quien);
					if (this.viaja || e == null || e.position().distanceToSqr(this.p) >= CERCA) {
						yield true;
					}
					if (t > FRENTE + VUELA + SIN_VIAJE) {
						this.fase = Fase.LLEGA;
						this.empezar();
					}
					yield false;
				}
				case LLEGA -> {
					if (!this.empezado) {
						if (this.esta()) {
							this.empezar();
						}
						yield ++this.espera > PACIENCIA;
					}
					yield t > FRENTE + AZAR + CAE;
				}
			};
		}

		/** Si ya se puede ver llegar: está en su sitio y, si es uno mismo, tiene el terreno delante. */
		private boolean esta() {
			Minecraft mc = Minecraft.getInstance();
			Entity e = this.nivel.getEntity(this.quien);
			return e != null && e.position().distanceToSqr(this.p) < 9 && (e != mc.player || !(mc.gui.screen() instanceof LevelLoadingScreen) && mc.levelRenderer.isSectionCompiledAndVisible(BlockPos.containing(this.p), 0));
		}

		boolean tapa(Player j) {
			return j.getId() == this.quien && (this.fase == Fase.LLEGA || this.fase == Fase.SALE && this.toma != null && (this.corte >= 0 || j.position().distanceToSqr(this.p) < CERCA));
		}

		void dibujar(PoseStack pila, SubmitNodeCollector destino) {
			if (!this.empezado) {
				return;
			}
			Minecraft mc = Minecraft.getInstance();
			float t = ahora() - this.desde, parcial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
			// Quien sale se queda donde estaba; los demás, y quien vuelve porque se ha movido, van con su cuerpo.
			boolean quieto = this.fase == Fase.SALE && this.corte < 0;
			Entity e = quieto ? null : this.nivel.getEntity(this.quien);
			if (!quieto && (e == null || mc.player != null && e != mc.player && e.isInvisibleTo(mc.player))) {
				return;
			}
			Toma que = !quieto && this.fase != Fase.ESPERA && this.fase != Fase.CANCELA ? Toma.de(e, parcial) : this.toma;
			if (que == null) {
				return;
			}
			Vec3 pie = e == null ? this.p : e.getPosition(parcial), ojo = camara.pos;
			Vector3f lejos = new Vector3f((float) (ojo.x - pie.x), (float) (ojo.y - pie.y), (float) (ojo.z - pie.z));
			pila.pushPose();
			pila.translate(pie.x - ojo.x, pie.y - ojo.y, pie.z - ojo.z);
			if (this.fase == Fase.ESPERA || this.fase == Fase.CANCELA) {
				que.rondar(pila, destino, t, this.dura, this.corte, this.fase == Fase.CANCELA);
			} else {
				que.volar(pila, destino, this.corte >= 0 && t > this.corte ? this.corte * 2 - t : t, this.fase == Fase.LLEGA, lejos, this.dentro(), this.rumbo);
			}
			pila.popPose();
		}
	}

	// --- El personaje, a trozos --------------------------------------------------------------------------------------

	/**
	 * Un cubo de una caja del modelo.
	 *
	 * @param alto   a qué altura del cuerpo está, en bloques, y @param vuelta en qué punto alrededor, de 0 a 1
	 * @param puntos seis caras de cuatro puntos: dónde, desde su centro, y su sitio en el dibujo
	 * @param caras  hacia dónde mira cada una
	 */
	private record Celda(Vector3f centro, float alto, float vuelta, int semilla, float[] puntos, Vector3f[] caras) {
	}

	private record Caja(List<Celda> celdas, Matrix4f sitio) {
	}

	private record Modelo(RenderType tipo, int luz, int encima, int color, UvMapping dibujo, List<Caja> cajas) {
	}

	/** Lo que no es un modelo: un objeto en la mano, un gorro. Vuela entero. */
	private record Suelta(Matrix4f sitio, Vector3f centro, int semilla, BiConsumer<SubmitNodeCollector, PoseStack> poner) {
	}

	private static List<Celda> partir(ModelPart.Cube c, float ox, float oy, float oz) {
		return PARTIDAS.computeIfAbsent(c, k -> {
			float[] de = {c.minX, c.minY, c.minZ}, a = {c.maxX, c.maxY, c.maxZ}, desde = {99, 99, 99}, hasta = {-99, -99, -99}, del = {ox, oy, oz};
			ModelPart.Polygon[] caras = new ModelPart.Polygon[6];
			for (ModelPart.Polygon g : c.polygons) {
				Vector3fc n = g.normal();
				for (int e = 0; e < 3; e++) {
					if (Math.abs(n.get(e)) > 0.9F) {
						caras[e * 2 + (n.get(e) > 0 ? 1 : 0)] = g;
					}
				}
				for (ModelPart.Vertex v : g.vertices()) {
					float[] q = {v.x(), v.y(), v.z()};
					for (int e = 0; e < 3; e++) {
						desde[e] = Math.min(desde[e], q[e]);
						hasta[e] = Math.max(hasta[e], q[e]);
					}
				}
			}
			int[] n = new int[3], i = new int[3];
			for (int e = 0; e < 3; e++) {
				n[e] = Math.max(1, Math.round((a[e] - de[e]) / LADO));
			}
			List<Celda> todas = new ArrayList<>();
			for (i[0] = 0; i[0] < n[0]; i[0]++) {
				for (i[1] = 0; i[1] < n[1]; i[1]++) {
					for (i[2] = 0; i[2] < n[2]; i[2]++) {
						Celda nueva = celda(caras, i, n, de, a, desde, hasta, del);
						if (nueva != null) {
							todas.add(nueva);
						}
					}
				}
			}
			return todas;
		});
	}

	/** @return null si queda por dentro y no se ve */
	private static Celda celda(ModelPart.Polygon[] caras, int[] i, int[] n, float[] de, float[] a, float[] desde, float[] hasta, float[] del) {
		float[] m = new float[3], r = new float[3], liso = new float[3];
		ModelPart.Polygon suya = null;
		int cual = -1;
		for (int e = 0; e < 3; e++) {
			float paso = (hasta[e] - desde[e]) / n[e];
			m[e] = desde[e] + (i[e] + 0.5F) * paso;
			r[e] = paso / 2;
			// Sin lo que se ensancha la ropa de encima: así el cubo de la chaqueta va con el del cuerpo.
			liso[e] = del[e] + de[e] + (i[e] + 0.5F) * (a[e] - de[e]) / n[e];
			for (int lado = 0; lado < 2; lado++) {
				if (i[e] == (lado == 0 ? 0 : n[e] - 1) && caras[e * 2 + lado] != null && (suya == null || e == 2)) {
					suya = caras[e * 2 + lado];
					cual = e * 2 + lado;
				}
			}
		}
		if (suya == null) {
			return null;
		}
		float[] puntos = new float[6 * 4 * 5];
		Vector3f[] normales = new Vector3f[6];
		for (int cara = 0; cara < 6; cara++) {
			int e = cara / 2, lado = cara % 2;
			boolean fuera = i[e] == (lado == 0 ? 0 : n[e] - 1) && caras[cara] != null;
			ModelPart.Polygon g = fuera ? caras[cara] : suya;
			Vector3f normal = new Vector3f().setComponent(e, lado == 0 ? -1 : 1);
			normales[cara] = normal;
			for (int v = 0; v < 4; v++) {
				float[] q = esquina(m, r, e, lado, v), d = fuera ? q : esquina(m, r, cual / 2, cual % 2, v);
				int o = (cara * 4 + v) * 5;
				puntos[o] = (q[0] - m[0]) / 16;
				puntos[o + 1] = (q[1] - m[1]) / 16;
				puntos[o + 2] = (q[2] - m[2]) / 16;
				ModelPart.Vertex[] w = g.vertices();
				float s = lleva(d, w[0], w[1]), t = lleva(d, w[0], w[3]);
				puntos[o + 3] = w[0].u() + s * (w[1].u() - w[0].u()) + t * (w[3].u() - w[0].u());
				puntos[o + 4] = w[0].v() + s * (w[1].v() - w[0].v()) + t * (w[3].v() - w[0].v());
			}
		}
		int semilla = Mth.murmurHash3Mixer(Math.round(liso[0] * 2) * 73856093 ^ Math.round(liso[1] * 2) * 19349663 ^ Math.round(liso[2] * 2) * 83492791);
		return new Celda(new Vector3f(m[0] / 16, m[1] / 16, m[2] / 16), (24 - liso[1]) / 16, (float) (Math.atan2(liso[2], liso[0]) / (2 * Math.PI)) + 0.5F, semilla, puntos, normales);
	}

	/** Las cuatro de una cara, en el orden en que las dibuja el juego. */
	private static float[] esquina(float[] m, float[] r, int e, int lado, int v) {
		int b = (e + 1) % 3, c = (e + 2) % 3;
		int k = lado == 1 ? v : 3 - v;
		float[] q = new float[3];
		q[e] = m[e] + (lado == 0 ? -r[e] : r[e]);
		q[b] = m[b] + (k == 1 || k == 2 ? r[b] : -r[b]);
		q[c] = m[c] + (k >= 2 ? r[c] : -r[c]);
		return q;
	}

	private static float lleva(float[] q, ModelPart.Vertex de, ModelPart.Vertex a) {
		float x = a.x() - de.x(), y = a.y() - de.y(), z = a.z() - de.z(), l = x * x + y * y + z * z;
		return l == 0 ? 0 : ((q[0] - de.x()) * x + (q[1] - de.y()) * y + (q[2] - de.z()) * z) / l;
	}

	private static float azar(int semilla, int n) {
		return (Mth.murmurHash3Mixer(semilla + n * 0x9E3779B9) >>> 8) / (float) (1 << 24);
	}

	private static float suave(float de, float a, float x) {
		float k = Mth.clamp((x - de) / (a - de), 0, 1);
		return k * k * (3 - 2 * k);
	}

	/** Cuándo le toca, en tics: al salir, primero la cabeza; al llegar, primero los pies. */
	private static float turno(boolean llega, float alto, float vuelta, int semilla) {
		float f = Mth.clamp((alto + PASO * vuelta) / (ALTO + PASO), 0, 1);
		return FRENTE * (llega ? f : 1 - f) + AZAR * azar(semilla, 0);
	}

	/** Recoge lo que el juego dibujaría para un jugador. */
	private static final class Toma implements SubmitNodeCollector {
		private final List<Modelo> modelos = new ArrayList<>();
		private final List<Suelta> sueltas = new ArrayList<>();
		private EntityRenderState estado;

		static Toma de(Entity e, float parcial) {
			var dibujantes = Minecraft.getInstance().getEntityRenderDispatcher();
			EntityRenderState s = dibujantes.extractEntity(e, parcial);
			EntityRenderer<?, ? super EntityRenderState> r = dibujantes.getRenderer(s);
			Toma t = new Toma();
			t.estado = s;
			PoseStack pila = new PoseStack();
			pila.translate(r.getRenderOffset(s));
			r.submit(s, pila, t, camara);
			return t.modelos.isEmpty() && t.sueltas.isEmpty() ? null : t;
		}

		/** Las mismas cuentas que al dibujarlo, sin dibujar nada. */
		void ensayar() {
			Vuelo w = new Vuelo();
			Vector3f ojo = new Vector3f(0, 2, 4);
			for (Modelo m : this.modelos) {
				for (Caja caja : m.cajas) {
					for (Celda c : caja.celdas) {
						w.rondar(caja.sitio, c, 30, 60, -1, false);
						w.poner(caja.sitio, c.centro, c.alto, c.vuelta, c.semilla, FRENTE, false, ojo, false);
						w.poner(caja.sitio, c.centro, c.alto, c.vuelta, c.semilla, FRENTE, true, ojo, false);
					}
				}
			}
			// Y lo que se lleva en la mano o en la cabeza, por si al entrar no llevaba nada.
			PoseStack pila = new PoseStack();
			this.submitItem(pila, ItemDisplayContext.HEAD, 0, 0, 0, null, null, null);
			this.submitCustomGeometry(pila, null, null);
		}

		/** @param t tics desde que empezó @param dentro si es uno mismo, en primera persona */
		void volar(PoseStack pila, SubmitNodeCollector destino, float t, boolean llega, Vector3f ojo, boolean dentro, float rumbo) {
			for (Modelo m : this.modelos) {
				destino.submitCustomGeometry(pila, m.tipo, (base, v) -> {
					Vuelo w = new Vuelo();
					w.rumbo = rumbo;
					for (Caja caja : m.cajas) {
						for (Celda c : caja.celdas) {
							if (w.poner(caja.sitio, c.centro, c.alto, c.vuelta, c.semilla, t, llega, ojo, dentro)) {
								w.pintar(base, v, m, c);
							}
						}
					}
				});
			}
			float entero = llega ? suave(CAE, FRENTE + CAE, t) : 1 - suave(0, FRENTE, t);
			if (entero > 0 && !dentro && !this.estado.shadowPieces.isEmpty()) {
				destino.submitShadow(pila, this.estado.shadowRadius * entero, this.estado.shadowPieces);
			}
			Vuelo w = new Vuelo();
			w.rumbo = rumbo;
			for (Suelta s : this.sueltas) {
				if (w.poner(s.sitio, s.centro, s.sitio.transformPosition(s.centro, new Vector3f()).y, 0.5F, s.semilla, t, llega, ojo, dentro)) {
					pila.pushPose();
					pila.mulPose(w.m);
					pila.translate(-s.centro.x, -s.centro.y, -s.centro.z);
					s.poner.accept(destino, pila);
					pila.popPose();
				}
			}
		}

		/** Mientras espera se le van soltando algunos, que giran alrededor de las piernas. */
		void rondar(PoseStack pila, SubmitNodeCollector destino, float t, int dura, float corte, boolean vuelve) {
			if (this.modelos.isEmpty()) {
				return;
			}
			Modelo m = this.modelos.getFirst();
			destino.submitCustomGeometry(pila, m.tipo, (base, v) -> {
				Vuelo w = new Vuelo();
				for (Caja caja : m.cajas) {
					for (Celda c : caja.celdas) {
						if (Math.floorMod(c.semilla, 210) < DE_ESPERA && w.rondar(caja.sitio, c, t, dura, corte, vuelve)) {
							w.pintar(base, v, m, c);
						}
					}
				}
			});
		}

		private void guardar(PoseStack p, BiConsumer<SubmitNodeCollector, PoseStack> poner) {
			this.sueltas.add(new Suelta(new Matrix4f(p.last().pose()), new Vector3f(0.5F), this.sueltas.size() * 7919 + 13, poner));
		}

		private static void recorrer(ModelPart parte, PoseStack p, float x, float y, float z, List<Caja> cajas) {
			if (!parte.visible) {
				return;
			}
			ModelPartAccessor a = (ModelPartAccessor) (Object) parte;
			p.pushPose();
			parte.translateAndRotate(p);
			float ox = x + parte.getInitialPose().x(), oy = y + parte.getInitialPose().y(), oz = z + parte.getInitialPose().z();
			if (!parte.skipDraw) {
				for (ModelPart.Cube c : a.calvoscraft$cajas()) {
					cajas.add(new Caja(partir(c, ox, oy, oz), new Matrix4f(p.last().pose())));
				}
			}
			for (ModelPart hija : a.calvoscraft$partes().values()) {
				recorrer(hija, p, ox, oy, oz, cajas);
			}
			p.popPose();
		}

		@Override
		public <S> void submitModel(Model<? super S> modelo, S estado, PoseStack p, RenderType tipo, int luz, int encima, int color, UvMapping dibujo, int contorno) {
			modelo.setupAnim(estado);
			List<Caja> cajas = new ArrayList<>();
			recorrer(modelo.root(), p, 0, 0, 0, cajas);
			this.modelos.add(new Modelo(tipo, luz, encima, color, dibujo, cajas));
		}

		@Override
		public void submitItem(PoseStack p, ItemDisplayContext donde, int luz, int encima, int contorno, int[] tintes, ItemQuads caras, ItemStackRenderState.FoilType brillo) {
			this.guardar(p, (d, q) -> d.submitItem(q, donde, luz, encima, contorno, tintes, caras, brillo));
		}

		@Override
		public void submitCustomGeometry(PoseStack p, RenderType tipo, CustomGeometryRenderer que) {
			this.guardar(p, (d, q) -> d.submitCustomGeometry(q, tipo, que));
		}

		@Override
		public void submitBlockModel(PoseStack p, RenderType tipo, List<BlockStateModelPart> partes, int[] tintes, int luz, int encima, int contorno) {
			this.guardar(p, (d, q) -> d.submitBlockModel(q, tipo, partes, tintes, luz, encima, contorno));
		}

		@Override
		public OrderedSubmitNodeCollector order(int n) {
			return this;
		}

		// Lo demás no es el personaje.

		@Override
		public void submitShadow(PoseStack p, float radio, List<EntityRenderState.ShadowPiece> partes) {
		}

		@Override
		public void submitNameTag(PoseStack p, Vec3 donde, int y, Component nombre, boolean seVe, int luz, CameraRenderState c) {
		}

		@Override
		public void submitText(PoseStack p, float x, float y, FormattedCharSequence texto, boolean sombra, Font.DisplayMode modo, int luz, int color, int fondo, int contorno) {
		}

		@Override
		public void submitTextBackground(PoseStack p, float x, float y, float ancho, float alto, int color, Font.DisplayMode modo, int luz) {
		}

		@Override
		public void submitFlame(PoseStack p, EntityRenderState s, Quaternionf giro) {
		}

		@Override
		public void submitLeash(PoseStack p, EntityRenderState.LeashState s) {
		}

		@Override
		public <S> void submitCrumblingOverlay(Model<? super S> modelo, S estado, PoseStack p, RenderType tipo, int luz, int encima, int color, ModelFeatureRenderer.CrumblingOverlay rotura) {
		}

		@Override
		public void submitMovingBlock(PoseStack p, MovingBlockRenderState s, int contorno) {
		}

		@Override
		public void submitBreakingBlockModel(PoseStack p, List<BlockStateModelPart> partes, int rotura, boolean fuera) {
		}

		@Override
		public void submitShapeOutline(PoseStack p, VoxelShape forma, RenderType tipo, int color, float grosor, boolean fuera) {
		}

		@Override
		public void submitQuadParticleGroup(QuadParticleRenderState s) {
		}

		@Override
		public void submitGizmoPrimitives(DrawableGizmoPrimitives.Group g, CameraRenderState c, boolean siempre) {
		}
	}

	/** Dónde está un cubo en este momento. Se reutiliza de uno a otro. */
	private static final class Vuelo {
		/** Del centro del cubo a los pies del jugador. */
		private final Matrix4f m = new Matrix4f();
		private final Vector3f c = new Vector3f(), eje = new Vector3f(), q = new Vector3f();
		private final Matrix4f todo = new Matrix4f();
		private final Matrix3f gira = new Matrix3f();
		private final Quaternionf rueda = new Quaternionf();
		/** Cuánto brilla, de 0 a 1, y cuánta luz propia tiene. */
		private float blanco, luz;
		private float rumbo;

		/** @return si se ve */
		boolean poner(Matrix4f sitio, Vector3f centro, float alto, float vuelta, int semilla, float t, boolean llega, Vector3f ojo, boolean dentro) {
			float toca = turno(llega, alto, vuelta, semilla), u;
			if (llega) {
				u = 1 - (t - toca) / CAE;
				this.blanco = 0.75F * Math.max(0, 1 - Math.abs(t - toca - CAE) / 2.5F);
			} else {
				u = (t - toca) / VUELA;
				this.blanco = 0.75F * Math.max(0, 1 - Math.abs(t - toca) / 2);
			}
			if (u >= 1) {
				return false;
			}
			sitio.transformPosition(centro, this.c);
			u = Math.max(0, u);
			float talla = 1 - suave(0.5F, 1, u);
			if (u > 0) {
				int sentido = llega ? -1 : 1;
				float r = Mth.sqrt(this.c.x * this.c.x + this.c.z * this.c.z), a = r < 0.03F ? azar(semilla, 2) * Mth.TWO_PI : (float) Mth.atan2(this.c.z, this.c.x);
				// Todos siguen la misma cinta, que sube girando: los que salen a la vez van juntos.
				float cinta = this.rumbo + 0.9F * (azar(semilla, 1) - 0.5F) - ENROSCA * toca, d = Mth.positiveModulo(cinta - a + Mth.PI, Mth.TWO_PI) - Mth.PI;
				a += d * suave(0, 0.4F, u) + sentido * GIRA * u;
				float lejos = Mth.lerp(Mth.sin(Mth.HALF_PI * Math.min(1, u * 1.8F)), r, 0.6F + 0.12F * azar(semilla, 3)) * (1 - 0.6F * u * u);
				this.c.set(lejos * Mth.cos(a), this.c.y + (1.2F + 0.2F * azar(semilla, 4)) * (float) Math.pow(u, 1.6), lejos * Mth.sin(a));
				this.rodar(semilla, -sentido * GIRA * u, u * (2 + 3 * azar(semilla, 5)));
			} else {
				this.rueda.identity();
			}
			if (dentro) {
				talla *= suave(0.05F, 0.4F, u);
			}
			talla *= suave(0.3F, 0.85F, this.c.distance(ojo));
			this.luz = suave(0, 0.3F, u);
			return this.montar(sitio, talla);
		}

		boolean rondar(Matrix4f sitio, Celda c, float t, int dura, float corte, boolean vuelve) {
			int s = c.semilla;
			float edad = t - azar(s, 6) * dura * 0.85F;
			if (edad <= 0 || corte >= 0 && corte - azar(s, 6) * dura * 0.85F <= 0) {
				return false;
			}
			sitio.transformPosition(c.centro, this.c);
			float fuera = suave(0, 16, edad), talla = 0.6F * suave(0, 5, edad), sube = 0, prisa = 0;
			if (corte >= 0 && vuelve) {
				float k = suave(0, VUELVE, t - corte);
				fuera *= 1 - k;
				talla *= 1 - suave(0.7F, 1, k);
			} else if (corte >= 0) {
				float k = Mth.clamp((t - corte) / SE_VA, 0, 1);
				sube = 1.5F * k * k;
				prisa = 3 * k * k;
				talla *= 1 - suave(0.5F, 1, k);
			}
			float r = Mth.sqrt(this.c.x * this.c.x + this.c.z * this.c.z), a = (float) Mth.atan2(this.c.z, this.c.x) + edad * (0.07F + 0.03F * azar(s, 7)) * fuera + prisa;
			float lejos = Mth.lerp(fuera, r, 0.5F + 0.2F * azar(s, 3)), y = Mth.lerp(fuera, this.c.y, 0.12F + 0.8F * azar(s, 4) + 0.05F * Mth.sin(edad * 0.12F + s)) + sube;
			this.c.set(lejos * Mth.cos(a), y, lejos * Mth.sin(a));
			this.rodar(s, -a, edad * 0.06F);
			this.blanco = 0.6F * Math.max(0, 1 - edad / 8);
			this.luz = 0.5F * fuera;
			return this.montar(sitio, talla);
		}

		private void rodar(int semilla, float giro, float vueltas) {
			float z = azar(semilla, 8) * 2 - 1, h = Mth.sqrt(1 - z * z), b = azar(semilla, 9) * Mth.TWO_PI;
			this.eje.set(h * Mth.cos(b), z, h * Mth.sin(b));
			this.rueda.rotationY(giro).rotateAxis(vueltas, this.eje);
		}

		private boolean montar(Matrix4f sitio, float talla) {
			if (talla <= 0.01F) {
				return false;
			}
			this.m.translationRotateScale(this.c, this.rueda, talla);
			// La postura de esa parte del cuerpo, sin lo que se mueve.
			this.todo.set(sitio).setTranslation(0, 0, 0);
			this.m.mul(this.todo);
			return true;
		}

		void pintar(PoseStack.Pose base, VertexConsumer v, Modelo m, Celda c) {
			base.pose().mul(this.m, this.todo);
			this.todo.normal(this.gira);
			int brillo = OverlayTexture.u(this.blanco) | m.encima & 0xFFFF0000;
			int b = LightCoordsUtil.block(m.luz), luz = LightCoordsUtil.pack(Math.round(Mth.lerp(this.luz, b, 15)), LightCoordsUtil.sky(m.luz));
			for (int cara = 0, o = 0; cara < 6; cara++) {
				this.gira.transform(c.caras[cara], this.eje).normalize();
				for (int k = 0; k < 4; k++, o += 5) {
					this.todo.transformPosition(c.puntos[o], c.puntos[o + 1], c.puntos[o + 2], this.q);
					float x = c.puntos[o + 3], y = c.puntos[o + 4];
					v.addVertex(this.q.x, this.q.y, this.q.z, m.color, m.dibujo == null ? x : m.dibujo.getU(x), m.dibujo == null ? y : m.dibujo.getV(y), brillo, luz, this.eje.x, this.eje.y, this.eje.z);
				}
			}
		}
	}
}
