package gg.calvos.craft.cliente;

import com.mojang.blaze3d.vertex.PoseStack;
import gg.calvos.craft.cliente.Fijas.Grupo;
import gg.calvos.craft.cliente.Fijas.Puesta;
import gg.calvos.craft.cliente.Mallas.Malla;
import gg.calvos.craft.mixin.ItemStackRenderStateAccessor;
import gg.calvos.craft.mixin.LayerRenderStateAccessor;
import java.util.Objects;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.ItemDisplayEntityRenderState;
import net.minecraft.client.renderer.feature.ItemFeatureRenderer;
import net.minecraft.world.entity.Display;

/**
 * El camino corto de las esculturas quietas. Cuando una ya está en la memoria de la gráfica (ver Fijas), el juego seguía calculando en cada fotograma su postura, la ponía en sus listas, las ordenaba y volvía a buscarla.
 * Aquí se recuerda cuál es y, mientras no cambie nada de ella, se le dice directamente a la gráfica.
 */
public final class Directas {
	/** Cada cuántos fotogramas da la vuelta entera, por si ha cambiado algo que aquí no se mira. */
	private static final int REPASO = 200;

	/** Lo que recuerda el dibujo de una figura (ver ItemDisplayEntityRenderStateMixin). */
	public interface Dibujo {
		Sitio calvoscraft$sitio();

		void calvoscraft$sitio(Sitio s);
	}

	/** Un encargo de dibujo del juego, que recuerda de qué figura sale. */
	public interface Pieza {
		Sitio calvoscraft$de();
	}

	/** Dónde estaba y hacia dónde miraba la última vez que dio la vuelta entera. */
	public static final class Sitio {
		private boolean vale;
		private Malla malla;
		private Puesta puesta;
		private int vez;
		private long desde;
		private double x, y, z;
		private float giro, cabeceo, avance;
		/** La pieza de criatura que es, o nulo si es una figura de las demás: esas no están quietas nunca (ver Esqueletos). */
		private Esqueletos.Pieza pieza;

		private boolean es(ItemDisplayEntityRenderState e) {
			return this.x == e.x && this.y == e.y && this.z == e.z && this.giro == e.entityYRot && this.cabeceo == e.entityXRot && this.avance == e.interpolationProgress;
		}
	}

	/** Las de la tanda que se está encargando, y a quién. */
	private static Grupo grupo;
	private static Object quien;
	private static long cuando;
	private static Sitio encargo;

	private Directas() {}

	/** @return si ya está puesta. Si no, la encarga el juego, y hay que llamar después a «fin» */
	public static boolean poner(ItemDisplayEntityRenderState e, Object destino, double x, double y, double z, PoseStack postura) {
		Sitio s = ((Dibujo) e).calvoscraft$sitio();
		if (s == null) {
			s = new Sitio();
			s.vale = sola(e);
			((Dibujo) e).calvoscraft$sitio(s);
		}
		if (!s.vale) {
			if (s.pieza != null) {
				s.pieza.olvidar(); // Brilla o lleva un nombre: que la dibuje el juego.
			}
			return false;
		}
		if (s.pieza != null) {
			s.pieza.encargar(e, capa(e), x, y, z, postura.last().pose());
			encargo = s;
			return false;
		}
		long ahora = Fijas.ahora();
		if (s.malla != null && s.vez == s.puesta.vez && ahora - s.desde < REPASO && s.es(e)) {
			if (grupo == null || quien != destino || cuando != ahora) {
				grupo = new Grupo();
				quien = destino;
				cuando = ahora;
			}
			if (grupo.repetir(s.malla, s.puesta)) {
				s.malla.viva(Mallas.ahora());
				return true;
			}
		}
		s.malla = null;
		s.x = e.x;
		s.y = e.y;
		s.z = e.z;
		s.giro = e.entityYRot;
		s.cabeceo = e.entityXRot;
		s.avance = e.interpolationProgress;
		encargo = s;
		return false;
	}

	public static void fin() {
		encargo = null;
	}

	/** Lo que se dibuja dentro de una ventana, y no en el mundo, lo dibuja siempre el juego. */
	static void aparte(ItemDisplayEntityRenderState e) {
		((Dibujo) e).calvoscraft$sitio(new Sitio());
	}

	/** De quién es lo que se está encargando; nulo si no puede ir directa. */
	public static Sitio encargo() {
		return encargo;
	}

	/** Lo que se acaba de averiguar es de una pieza de una criatura. @param vale si no lleva nada más encima */
	public static void criatura(EntityRenderState estado, Esqueletos.Pieza pieza, boolean vale) {
		if (estado instanceof ItemDisplayEntityRenderState e) {
			Sitio s = new Sitio();
			s.vale = vale && sola(e);
			s.pieza = pieza;
			((Dibujo) e).calvoscraft$sitio(s);
		}
	}

	/** @return de qué pieza de una criatura sale este encargo, o nulo */
	static Esqueletos.Pieza pieza(ItemFeatureRenderer.Submit s) {
		Sitio de = ((Pieza) (Object) s).calvoscraft$de();
		return de == null ? null : de.pieza;
	}

	/** La gráfica ya tiene esta pieza. @param p dónde; nulo si se mueve */
	static void fija(ItemFeatureRenderer.Submit pieza, Malla malla, Puesta p) {
		Sitio s = ((Pieza) (Object) pieza).calvoscraft$de();
		if (s != null && p != null) {
			s.malla = malla;
			s.puesta = p;
			s.vez = p.vez;
			// No todas a la vez.
			s.desde = Fijas.ahora() - (System.identityHashCode(s) & 127);
		}
	}

	/** Lo que encargó «destino». @return nulo si no hay ninguna */
	public static Grupo recoger(Object destino) {
		if (grupo == null || quien != destino) {
			return null;
		}
		Grupo g = grupo;
		boolean vale = cuando == Fijas.ahora() && !g.vacio();
		grupo = null;
		quien = null;
		return vale ? g.cerrar() : null;
	}

	/** Al pasar de tic se hace otro dibujo de la figura: si es igual, conserva el sitio. */
	public static void heredar(EntityRenderState antes, EntityRenderState ahora) {
		if (!(antes instanceof ItemDisplayEntityRenderState a) || !(ahora instanceof ItemDisplayEntityRenderState e)) {
			return;
		}
		Sitio s = ((Dibujo) a).calvoscraft$sitio();
		if (s == null || !s.vale || s.malla == null || a.lightCoords != e.lightCoords || a.renderState != e.renderState || !sola(e)) {
			return;
		}
		LayerRenderStateAccessor una = capa(a), otra = capa(e);
		if (una.calvoscraft$caras() == otra.calvoscraft$caras() && Objects.equals(una.calvoscraft$tintes(), otra.calvoscraft$tintes())) {
			((Dibujo) e).calvoscraft$sitio(s);
		}
	}

	/** Una sola pieza maciza, sin brillo, nombre, fuego ni nada más que dibujar, y que no se vuelve hacia quien la mira. */
	private static boolean sola(ItemDisplayEntityRenderState e) {
		return e.renderState != null && e.renderState.billboardConstraints() == Display.BillboardConstraints.FIXED && e.outlineColor == 0 && !e.displayFireAnimation && e.nameTag == null && e.scoreText == null && e.leashStates == null
			&& e.shadowPieces.isEmpty() && ((ItemStackRenderStateAccessor) e.item).calvoscraft$cuantas() == 1 && capa(e).calvoscraft$caras().translucent().isEmpty();
	}

	private static LayerRenderStateAccessor capa(ItemDisplayEntityRenderState e) {
		return (LayerRenderStateAccessor) ((ItemStackRenderStateAccessor) e.item).calvoscraft$capas()[0];
	}
}
