package gg.calvos.craft.cliente;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Transformation;
import gg.calvos.craft.ciudad.Esqueleto;
import gg.calvos.craft.cliente.Mallas.Malla;
import gg.calvos.craft.mixin.LayerRenderStateAccessor;
import gg.calvos.craft.red.EsqueletoPayload;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import java.util.Arrays;
import java.util.function.Function;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.state.ItemDisplayEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

/**
 * Mueve en cada fotograma las criaturas con {@link Esqueleto}: el servidor solo dice qué hacen (ver ciudad/Animada).
 * La postura se calcula una vez por fotograma, al dibujar la primera de sus piezas; si ninguna cae en la pantalla, no se calcula.
 * El juego las dibuja pieza a pieza solo hasta conocer sus vértices. Después encarga la primera, y con ella van todas: lo que cuesta una criatura no depende apenas de en cuántas piezas esté partida.
 */
public final class Esqueletos {
	/** Cada cuántos repasos van otra vez todas por el juego, por si ha cambiado algo que aquí no se mira, y cuántas pueden ir juntas. */
	private static final int REPASO = 240, TOPE = 64;
	/** Lo que puede tardar en verse una que acaba de llegar, en milisegundos. */
	private static final long ESPERA = 500;

	/** Lo que una figura recuerda de sí misma (ver DisplayMixin). */
	public interface Movida {
		void calvoscraft$pieza(Pieza p);

		/** @return nulo si no es de ninguna criatura */
		Pieza calvoscraft$pieza();
	}

	/** Una pieza de una criatura. */
	public static final class Pieza {
		private final Criatura de;
		private final int cual;
		private final Matrix4f matriz = new Matrix4f();
		private final Transformation forma = new Transformation(this.matriz);
		/** Lo que pone el juego entre la postura y el modelo: la media vuelta de los objetos y lo que pida el propio modelo. */
		private Matrix4f remate;
		private float natural;
		/** Sus vértices, tal como los dibujó el juego: para el jugador y para el sol. */
		private final Malla[] mallas = new Malla[2];

		private Pieza(Criatura de, int cual) {
			this.de = de;
			this.cual = cual;
		}

		/** Dónde va en este fotograma. */
		public Transformation ahora() {
			this.de.calcular();
			this.de.viva.pieza(this.cual, this.matriz);
			return this.forma;
		}

		/** Ya no es la misma: que la dibuje el juego hasta conocerla otra vez. */
		public void olvidar() {
			this.remate = null;
			Arrays.fill(this.mallas, null);
		}

		/** @return si esta vez la dibuja la primera, y el juego puede saltársela */
		boolean sobra(boolean sombras) {
			return this.cual > 0 && (this.de.decidir(sombras ? 1 : 0) >> this.cual & 1) != 0;
		}

		/** @return si es la primera y esta vez lleva a las demás */
		boolean lleva() {
			return this.cual == 0 && this.de.juntas[Sombreadores.enSombras() ? 1 : 0] != 0;
		}

		/** @return si acaba de llegar y se están preparando sus piezas: hasta tenerlas, no se ve ninguna */
		boolean llega() {
			return this.de.llega(Sombreadores.enSombras() ? 1 : 0);
		}

		/** Esta no ha dado tiempo a prepararla en este fotograma. */
		void falta() {
			this.de.faltan[Sombreadores.enSombras() ? 1 : 0] = true;
		}

		/** El juego va a encargar su dibujo. @param mira hacia dónde está puesta la cámara, o el sol */
		void encargar(ItemDisplayEntityRenderState e, LayerRenderStateAccessor capa, double x, double y, double z, Matrix4f mira) {
			if (this.remate == null) {
				PoseStack.Pose p = new PoseStack().last();
				p.pose().rotateY((float) Math.PI);
				capa.calvoscraft$colocar(p);
				this.remate = new Matrix4f(p.pose());
				this.natural = this.de.esqueleto.escala * Mallas.escala(this.remate);
			}
			if (this.cual == 0) {
				this.de.sitio[Sombreadores.enSombras() ? 1 : 0].set(mira).translate((float) x, (float) y, (float) z).rotate(new Quaternionf().rotationYXZ(-e.entityYRot * Mth.DEG_TO_RAD, e.entityXRot * Mth.DEG_TO_RAD, 0));
			}
		}

		/** La acaba de dibujar el juego: desde el fotograma siguiente puede ir con las demás. */
		void apuntar(Malla m) {
			this.mallas[Sombreadores.enSombras() ? 1 : 0] = this.remate == null ? null : m;
		}

		/** Lo que mide cuando ningún gesto la encoge ni la estira. */
		float natural() {
			return this.natural;
		}

		/** La primera, con las demás. */
		boolean dibujar(Function<RenderType, VertexConsumer> destino) {
			int pase = Sombreadores.enSombras() ? 1 : 0;
			this.de.calcular();
			for (Pieza p : this.de.piezas) {
				if ((this.de.juntas[pase] >> p.cual & 1) != 0 && p.mallas[pase] != null && p.mallas[pase].vale()) {
					this.de.viva.pieza(p.cual, p.matriz);
					if (!Mallas.mover(p.mallas[pase], this.de.sitio[pase].mul(p.matriz, this.de.cuenta).mul(p.remate), p.natural, destino)) {
						p.olvidar();
					}
				}
			}
			return true;
		}

		/** Un número distinto en cada fotograma, para que nadie dé por buena la postura anterior. */
		public static float avance() {
			return Fijas.ahora() & 0xFFFF;
		}
	}

	private static final class Criatura {
		private final Esqueleto esqueleto;
		private final Esqueleto.Viva viva;
		private final int[] ids;
		private final Pieza[] piezas;
		private int vez, sumas, mira = -1;
		private long fotograma = -1;
		/** Dónde está, y qué piezas van con la primera, una cifra binaria por pieza, desde el último repaso: para el jugador y para el sol. */
		private final Matrix4f[] sitio = {new Matrix4f(), new Matrix4f()};
		private final Matrix4f cuenta = new Matrix4f();
		private final long[] juntas = new long[2], visto = {-1, -1};
		/** Mientras se preparan sus piezas: desde cuándo, en qué fotograma se miró y si en él faltaba alguna; 0 si aún no ha llegado y -1 si ya se ve. */
		private final long[] desde = new long[2], mirado = new long[2];
		private final boolean[] faltan = new boolean[2];
		/** Cuándo se calculó, en tics de la entidad. */
		private double hora = -1;
		private float miraY, miraX;

		private Criatura(EsqueletoPayload p) {
			this.esqueleto = Esqueleto.de(p.figura());
			this.viva = this.esqueleto.new Viva();
			this.ids = p.piezas();
			this.piezas = new Pieza[this.ids.length];
			Arrays.setAll(this.piezas, i -> new Pieza(this, i));
			this.vez = p.vez() - 1;
			this.sumas = p.sumas();
		}

		private void cambiar(EsqueletoPayload p) {
			if (this.hora >= 0) {
				this.calcular(); // Si no se estaba viendo, primero llega hasta ahora.
			}
			if (p.vez() != this.vez) {
				this.vez = p.vez();
				this.viva.toca(p.gesto(), p.va(), p.ritmo());
			}
			if (p.sumas() != this.sumas) {
				this.sumas = p.sumas();
				this.viva.suma(p.suma());
			}
			this.mira = p.mira();
			System.arraycopy(p.valores(), 0, this.viva.valores, 0, Math.min(p.valores().length, this.viva.valores.length));
		}

		/** Se decide al repasar quién se ve, y vale hasta que se haya dibujado: las que se salta el juego son justo las que dibuja la primera. */
		private long decidir(int pase) {
			if (this.visto[pase] != REPASOS[pase]) {
				this.visto[pase] = REPASOS[pase];
				long j = 0;
				if (this.desde[pase] < 0 && this.piezas.length <= TOPE && (REPASOS[pase] + this.ids[0]) % REPASO != 0 && Minecraft.getInstance().level != null && Minecraft.getInstance().level.getEntity(this.ids[0]) != null) {
					for (Pieza p : this.piezas) {
						if (p.mallas[pase] == null) {
							continue;
						}
						if (p.mallas[pase].vale()) {
							j |= 1L << p.cual;
						} else {
							this.desde[pase] = 0; // Hacía mucho que no se veía, o se han cambiado los sombreadores: se prepara otra vez.
						}
					}
				}
				this.juntas[pase] = (j & 1) == 0 || this.desde[pase] == 0 ? 0 : j;
			}
			return this.juntas[pase];
		}

		private boolean llega(int pase) {
			long f = Fijas.ahora(), ahora = Mallas.ahora();
			if (this.desde[pase] >= 0 && this.mirado[pase] != f) {
				this.mirado[pase] = f;
				if (this.desde[pase] == 0) {
					this.desde[pase] = ahora;
				} else if (!this.faltan[pase] || ahora - this.desde[pase] > ESPERA) {
					this.desde[pase] = -1;
				}
				this.faltan[pase] = false;
			}
			return this.desde[pase] > 0;
		}

		private void calcular() {
			long f = Fijas.ahora();
			if (f == this.fotograma) {
				return;
			}
			this.fotograma = f;
			Minecraft mc = Minecraft.getInstance();
			Entity e = mc.level == null ? null : mc.level.getEntity(this.ids[0]);
			if (e == null) {
				return;
			}
			// El tiempo del juego, no el del reloj: así va a la vez que su sitio, aunque se cambie el ritmo de los tics.
			double ya = e.tickCount + mc.getDeltaTracker().getGameTimeDeltaPartialTick(!mc.level.tickRateManager().isEntityFrozen(e));
			float dt = this.hora < 0 ? 0 : (float) Math.max(0, ya - this.hora) / 20;
			this.hora = ya;
			this.sentir(e, mc.level.getEntity(this.mira), dt);
			this.viva.avanza(dt);
		}

		/** Hacia dónde va y a quién mira, desde lo que se ve aquí. */
		private void sentir(Entity e, Entity a, float dt) {
			double dx = (e.getX() - e.xOld) * 20, dz = (e.getZ() - e.zOld) * 20, g = Math.toRadians(e.getYRot());
			float suave = 1 - (float) Math.exp(-14 * dt);
			this.viva.frente += ((float) (-Math.sin(g) * dx + Math.cos(g) * dz) - this.viva.frente) * suave;
			this.viva.lado += ((float) (Math.cos(g) * dx + Math.sin(g) * dz) - this.viva.lado) * suave;
			this.viva.sube += ((float) (e.getY() - e.yOld) * 20 - this.viva.sube) * suave;
			this.viva.gira += (-Mth.wrapDegrees(e.getYRot() - e.yRotO) * 20 - this.viva.gira) * suave;
			float y = 0, x = 0;
			if (a != null) {
				double ax = a.getX() - e.getX(), az = a.getZ() - e.getZ();
				y = -Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(-ax, az)) - e.getYRot());
				x = (float) Math.toDegrees(Math.atan2(a.getEyeY() - e.getY() - this.esqueleto.alto * 0.8, Math.hypot(ax, az)));
			}
			float vuelve = 1 - (float) Math.exp(-7 * dt);
			this.miraY += (y - this.miraY) * vuelve;
			this.miraX += (x - this.miraX) * vuelve;
			this.viva.miraY = this.miraY;
			this.viva.miraX = this.miraX;
		}
	}

	/** Por el número de la entidad de cada pieza. */
	private static final Int2ObjectOpenHashMap<Pieza> PIEZAS = new Int2ObjectOpenHashMap<>();
	/** Cuántas veces ha repasado el juego quién se ve: para el jugador, antes de empezar el fotograma, y para el sol, ya dentro de él. */
	private static final long[] REPASOS = new long[2];

	private Esqueletos() {}

	/** El juego va a repasar quién se ve. */
	static void repasar(boolean sombras) {
		REPASOS[sombras ? 1 : 0]++;
	}

	static void registrar() {
		Esqueleto.adelantar();
		PayloadTypeRegistry.clientboundPlay().register(EsqueletoPayload.TYPE, EsqueletoPayload.STREAM_CODEC);
		ClientPlayNetworking.registerGlobalReceiver(EsqueletoPayload.TYPE, (p, contexto) -> recibir(p, contexto.client()));
		ClientEntityEvents.ENTITY_LOAD.register((e, n) -> {
			if (e instanceof Display && PIEZAS.get(e.getId()) instanceof Pieza p) {
				((Movida) e).calvoscraft$pieza(p);
			}
		});
		ClientEntityEvents.ENTITY_UNLOAD.register((e, n) -> PIEZAS.remove(e.getId()));
		ClientPlayConnectionEvents.DISCONNECT.register((conexion, mc) -> PIEZAS.clear());
	}

	private static void recibir(EsqueletoPayload p, Minecraft mc) {
		if (p.piezas().length == 0) {
			return;
		}
		Pieza una = PIEZAS.get(p.piezas()[0]);
		Criatura c = una == null ? new Criatura(p) : una.de;
		if (una == null) {
			if (p.piezas().length != c.esqueleto.piezas()) {
				return; // El modpack no es de la misma versión.
			}
			for (int i = 0; i < p.piezas().length; i++) {
				Pieza q = c.piezas[i];
				PIEZAS.put(p.piezas()[i], q);
				if (mc.level != null && mc.level.getEntity(p.piezas()[i]) instanceof Display d) {
					((Movida) d).calvoscraft$pieza(q);
				}
			}
		}
		c.cambiar(p);
	}
}
