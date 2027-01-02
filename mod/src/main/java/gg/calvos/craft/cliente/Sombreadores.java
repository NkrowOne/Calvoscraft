package gg.calvos.craft.cliente;

import gg.calvos.craft.CalvosCraft;
import net.fabricmc.loader.api.FabricLoader;
import net.irisshaders.iris.api.v0.IrisApi;
import net.irisshaders.iris.shadows.ShadowRenderer;
import net.irisshaders.iris.uniforms.CapturedRenderingState;
import org.joml.Matrix4f;

/** Lo que hay que preguntarle a Iris. Si no está, o cambia por dentro, se responde como si no hubiera sombreadores. */
public final class Sombreadores {
	private static boolean hay = FabricLoader.getInstance().isModLoaded("iris");

	private Sombreadores() {}

	/** Si ahora se está dibujando desde el sol, para saber dónde da la sombra, y no lo que ve el jugador. */
	public static boolean enSombras() {
		if (hay) {
			try {
				return Iris.enSombras();
			} catch (LinkageError e) {
				olvidar(e);
			}
		}
		return false;
	}

	/** Si el jugador tiene alguno puesto. */
	public static boolean puestos() {
		if (hay) {
			try {
				return Iris.puestos();
			} catch (LinkageError e) {
				olvidar(e);
			}
		}
		return false;
	}

	/** Cómo mira el sol al dibujar las sombras: va dentro de la postura de cada cosa. Nulo fuera de las sombras. */
	static Matrix4f sol() {
		if (hay) {
			try {
				return Iris.sol();
			} catch (LinkageError e) {
				olvidar(e);
			}
		}
		return null;
	}

	/** Si los rayos del sol llegan paralelos, como en casi todos los sombreadores, y no desde un punto. */
	static boolean lejos() {
		if (hay) {
			try {
				return Iris.lejos();
			} catch (LinkageError e) {
				olvidar(e);
			}
		}
		return false;
	}

	/** Los números con los que Iris le dice al sombreador qué se dibuja: van dentro de cada vértice. */
	static long pieza() {
		if (hay) {
			try {
				return Iris.pieza();
			} catch (LinkageError e) {
				olvidar(e);
			}
		}
		return 0;
	}

	private static void olvidar(LinkageError e) {
		hay = false;
		CalvosCraft.LOG.warn("Esta versión de Iris no es la que se esperaba", e);
	}

	/** Aparte, para que Java no busque las clases de Iris si no está. */
	private static final class Iris {
		static boolean enSombras() {
			return IrisApi.getInstance().isRenderingShadowPass();
		}

		static boolean puestos() {
			return IrisApi.getInstance().isShaderPackInUse();
		}

		static boolean lejos() {
			return ShadowRenderer.PROJECTION != null && ShadowRenderer.PROJECTION.m33() == 1;
		}

		static Matrix4f sol() {
			return ShadowRenderer.ACTIVE ? ShadowRenderer.MODELVIEW : null;
		}

		static long pieza() {
			CapturedRenderingState c = CapturedRenderingState.INSTANCE;
			return c.getCurrentRenderedEntity() & 0xFFFFL | (c.getCurrentRenderedBlockEntity() & 0xFFFFL) << 16 | (c.getCurrentRenderedItem() & 0xFFFFL) << 32;
		}
	}
}
