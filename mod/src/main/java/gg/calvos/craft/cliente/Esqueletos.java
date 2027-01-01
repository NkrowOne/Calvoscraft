package gg.calvos.craft.cliente;

import com.mojang.math.Transformation;
import gg.calvos.craft.ciudad.Esqueleto;
import gg.calvos.craft.red.EsqueletoPayload;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import org.joml.Matrix4f;

/**
 * Mueve en cada fotograma las criaturas con {@link Esqueleto}: el servidor solo dice qué hacen (ver ciudad/Animada).
 * La postura se calcula una vez por fotograma, al dibujar la primera de sus piezas; si ninguna cae en la pantalla, no se calcula.
 */
public final class Esqueletos {
	/** Lo que una figura recuerda de sí misma (ver DisplayMixin). */
	public interface Movida {
		void calvoscraft$pieza(Pieza p);
	}

	/** Una pieza de una criatura. */
	public static final class Pieza {
		private final Criatura de;
		private final int cual;
		private final Matrix4f matriz = new Matrix4f();
		private final Transformation forma = new Transformation(this.matriz);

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

		/** Un número distinto en cada fotograma, para que nadie dé por buena la postura anterior. */
		public static float avance() {
			return Fijas.ahora() & 0xFFFF;
		}
	}

	private static final class Criatura {
		private final Esqueleto esqueleto;
		private final Esqueleto.Viva viva;
		private final int[] ids;
		private int vez, sumas, mira = -1;
		private long fotograma = -1;
		/** Cuándo se calculó, en tics de la entidad. */
		private double hora = -1;
		private float miraY, miraX;

		private Criatura(EsqueletoPayload p) {
			this.esqueleto = Esqueleto.de(p.figura());
			this.viva = this.esqueleto.new Viva();
			this.ids = p.piezas();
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

	private Esqueletos() {}

	static void registrar() {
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
				Pieza q = new Pieza(c, i);
				PIEZAS.put(p.piezas()[i], q);
				if (mc.level != null && mc.level.getEntity(p.piezas()[i]) instanceof Display d) {
					((Movida) d).calvoscraft$pieza(q);
				}
			}
		}
		c.cambiar(p);
	}
}
