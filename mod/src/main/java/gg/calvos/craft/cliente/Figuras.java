package gg.calvos.craft.cliente;

import java.util.Arrays;
import java.util.Iterator;
import java.util.List;
import java.util.NoSuchElementException;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Interaction;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Las figuras, los letreros y los muebles de la ciudad son más de mil quinientas entidades que casi nunca cambian.
 * El juego las repasa todas en cada fotograma, y con sombreadores dos veces: si están cerca, si caen dentro de la pantalla, qué modelo llevan y qué luz les da.
 * Aquí se apartan antes las que no se van a ver, y de las demás se guarda lo averiguado hasta el tic siguiente: solo se rehace lo que cambia en cada fotograma.
 */
public final class Figuras {
	/** Lo que cada figura recuerda de sí misma (ver DisplayMixin). */
	public interface Figura {
		/** @return si está quieta y tan lejos que no se dibuja, aunque la cámara se acerque ese margen */
		boolean calvoscraft$lejos(double x, double y, double z, double margen);

		/** @return la caja que tiene que caer en la pantalla para dibujarla, o nula si eso lo decide el juego */
		AABB calvoscraft$caja();

		/** @return lo averiguado en este mismo tic, puesto al día, o nulo si hay que preguntárselo todo al juego */
		EntityRenderState calvoscraft$estado(float parcial, Camera camara, int tic);

		void calvoscraft$guardar(EntityRenderState estado, int tic);
	}

	/** Lo que puede moverse la cámara, en bloques, antes de repasar otra vez quién está cerca. */
	private static final double MARGEN = 4;
	private static int tic;

	/** Las que están a distancia de verse, en el orden del juego: quién es, su caja si se puede recortar por ella y si es un letrero. Se rehace en cada tic y cuando algo cambia. */
	private static Entity[] cerca = new Entity[256];
	private static AABB[] cajas = new AABB[256];
	private static boolean[] letreros = new boolean[256];
	/** Las que son parte de una criatura que se mueve aquí (ver Esqueletos). */
	private static Esqueletos.Pieza[] piezas = new Esqueletos.Pieza[256];
	private static int cuantas;
	private static boolean vale, tormenta;
	private static Object nivel;
	private static double x, y, z, alcance;

	private Figuras() {}

	public static void registrar() {
		ClientTickEvents.START_CLIENT_TICK.register(mc -> {
			tic++;
			vale = false;
		});
		ClientEntityEvents.ENTITY_LOAD.register((e, n) -> vale = false);
		ClientEntityEvents.ENTITY_UNLOAD.register((e, n) -> vale = false);
		ClientPlayConnectionEvents.DISCONNECT.register((conexion, mc) -> {
			Arrays.fill(cerca, null);
			Arrays.fill(piezas, null);
			nivel = null;
			vale = false;
		});
	}

	/** Una figura que ya se había mirado ha cambiado. */
	public static void cambia() {
		vale = false;
	}

	public static int ahora() {
		return tic;
	}

	/** Las entidades que puede que se vean, en el mismo orden. Las que faltan, el juego no las dibujaría. */
	public static Iterable<Entity> cerca(Object mundo, Iterable<Entity> todas, Frustum pantalla, Vec3 ojo) {
		if (!vale || nivel != mundo || alcance != Entity.getViewScale() || ojo.distanceToSqr(x, y, z) > MARGEN * MARGEN) {
			nivel = mundo;
			repasar(todas, ojo);
		}
		boolean sombras = Sombreadores.enSombras();
		Esqueletos.repasar(sombras);
		return () -> new Iterator<>() {
			private int i = this.sigue(0);

			private int sigue(int i) {
				while (i < cuantas && (cajas[i] != null && !pantalla.isVisible(cajas[i]) || sombras && letreros[i] || piezas[i] != null && piezas[i].sobra(sombras))) {
					i++;
				}
				return i;
			}

			@Override
			public boolean hasNext() {
				return this.i < cuantas;
			}

			@Override
			public Entity next() {
				if (this.i >= cuantas) {
					throw new NoSuchElementException();
				}
				Entity e = cerca[this.i];
				this.i = this.sigue(this.i + 1);
				return e;
			}
		};
	}

	/** Donde buscar un rayo que esté cayendo: si en el último repaso no había ninguno, en ningún sitio. */
	public static Iterable<Entity> rayos(Object mundo, Iterable<Entity> todas) {
		return vale && !tormenta && nivel == mundo ? List.of() : todas;
	}

	private static void repasar(Iterable<Entity> todas, Vec3 ojo) {
		x = ojo.x;
		y = ojo.y;
		z = ojo.z;
		alcance = Entity.getViewScale();
		vale = true;
		tormenta = false;
		int n = 0, antes = cuantas;
		for (Entity e : todas) {
			AABB caja = null;
			if (e instanceof Figura f) {
				if (f.calvoscraft$lejos(x, y, z, MARGEN)) {
					continue;
				}
				caja = f.calvoscraft$caja();
			} else if (e instanceof Interaction && !e.hasCustomName() && !e.isOnFire()) {
				continue; // La zona donde se hace clic no tiene dibujo.
			} else if (e instanceof LightningBolt) {
				tormenta = true;
			}
			if (n == cerca.length) {
				cerca = Arrays.copyOf(cerca, n * 2);
				cajas = Arrays.copyOf(cajas, n * 2);
				letreros = Arrays.copyOf(letreros, n * 2);
				piezas = Arrays.copyOf(piezas, n * 2);
			}
			cerca[n] = e;
			cajas[n] = caja;
			piezas[n] = e instanceof Esqueletos.Movida m ? m.calvoscraft$pieza() : null;
			letreros[n++] = e instanceof Display.TextDisplay;
		}
		cuantas = n;
		if (n < antes) {
			Arrays.fill(cerca, n, antes, null);
			Arrays.fill(piezas, n, antes, null);
		}
	}
}
