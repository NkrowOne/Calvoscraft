package gg.calvos.craft.cliente;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.QuadInstance;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import com.mojang.renderpearl.api.vertex.VertexFormatElement;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.mixin.BufferBuilderAccessor;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.client.renderer.feature.ItemFeatureRenderer;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import org.joml.Matrix4f;
import org.lwjgl.system.MemoryUtil;

/**
 * Las esculturas de la ciudad y de los juegos, ya convertidas en vértices.
 * El juego vuelve a calcular cada cara de un objeto en cada fotograma, y con sombreadores dos veces: con miles de caras, el procesador no da para más y la gráfica espera.
 * Aquí se calculan una vez, con el mismo código del juego (y de Sodium e Iris, si están), y después se copian enteras: solo cambian el lugar y hacia dónde miran.
 */
public final class Mallas {
	/** Con menos caras no compensa. */
	private static final int MINIMO = 12;
	/** Lo que dura una que no se dibuja, en milisegundos: con sitio de sobra, un minuto, para no rehacerla al darse la vuelta. Y cuánta memoria pueden ocupar entre todas. */
	private static final long CADUCA = 60_000, CON_PRISA = 5000, TOPE = 128L << 20;
	/** Una pieza que hay que dibujar como siempre. */
	private static final Malla NADA = new Malla(List.of(), List.of(), 0, 0, 0, 0);

	private static final Map<Clave, Malla> TODAS = new HashMap<>();
	private static long ocupan, repaso, hora;

	private Mallas() {}

	/** Una vez por fotograma. */
	static void fotograma() {
		hora = System.currentTimeMillis();
	}

	/** La hora de este fotograma. */
	static long ahora() {
		return hora;
	}

	/** @param destino dónde se escribe cada clase de dibujo. @return si la ha puesto; si no, la dibuja el juego */
	public static boolean poner(ItemFeatureRenderer.Submit s, Function<RenderType, VertexConsumer> destino) {
		List<BakedQuad> caras = s.quads();
		if (caras.size() < MINIMO || s.foilType() != ItemStackRenderState.FoilType.NONE) {
			return false;
		}
		Matrix4f m = s.pose().pose();
		float escala = escala(m);
		if (escala <= 0 || !(destino.apply(caras.getFirst().materialInfo().itemRenderType()) instanceof BufferBuilder primero)) {
			return false;
		}
		long ahora = hora;
		if (ahora - repaso > 1000) {
			repaso = ahora;
			long dura = ocupan > TOPE / 2 ? CON_PRISA : CADUCA;
			TODAS.values().removeIf(v -> v.caduca(ahora - dura));
		}
		VertexFormat formato = ((BufferBuilderAccessor) primero).calvoscraft$formato();
		Clave clave = new Clave(caras.getFirst(), caras.get(caras.size() / 2), caras.getLast(), caras.size(), s.lightCoords(), s.overlayCoords(), s.tintLayers(), formato, Sombreadores.pieza());
		Malla malla = TODAS.get(clave);
		if (malla == null) {
			if (ocupan > TOPE) {
				return false;
			}
			malla = hacer(s, formato);
			if (malla == NADA) {
				malla = new Malla(List.of(), List.of(), 0, 0, 0, 0);
			}
			TODAS.put(clave.fija(), malla);
		}
		malla.viva(ahora);
		if (malla.tramos.isEmpty()) {
			return false;
		}
		if (Fijas.poner(malla, m, escala, formato)) {
			Directas.fija(s, malla, Fijas.ultima());
			return true;
		}
		for (Tramo t : malla.tramos) {
			malla.copiar(t, (BufferBuilder) destino.apply(t.clase), m, escala);
		}
		return true;
	}

	/** Cuánto amplía; 0 si además deforma o da la vuelta, que no vale. */
	private static float escala(Matrix4f m) {
		float a = m.m00() * m.m00() + m.m01() * m.m01() + m.m02() * m.m02(), b = m.m10() * m.m10() + m.m11() * m.m11() + m.m12() * m.m12(), c = m.m20() * m.m20() + m.m21() * m.m21() + m.m22() * m.m22();
		float poco = a * 1e-3F;
		boolean vale = Math.abs(a - b) < poco && Math.abs(a - c) < poco && Math.abs(m.m00() * m.m10() + m.m01() * m.m11() + m.m02() * m.m12()) < poco
			&& Math.abs(m.m00() * m.m20() + m.m01() * m.m21() + m.m02() * m.m22()) < poco && Math.abs(m.m10() * m.m20() + m.m11() * m.m21() + m.m12() * m.m22()) < poco && m.determinant3x3() > 0;
		return vale ? (float) Math.sqrt(a) : 0;
	}

	private static Malla hacer(ItemFeatureRenderer.Submit s, VertexFormat formato) {
		int tamano = formato.getVertexSize(), donde = lugar(formato, "Position"), normal = lugar(formato, "Normal"), tangente = lugar(formato, "at_tangent");
		if (donde < 0) {
			return NADA;
		}
		List<BakedQuad> caras = s.quads();
		List<Tramo> tramos = new ArrayList<>();
		List<TextureAtlasSprite> animadas = new ArrayList<>(0);
		int[] hacia = normal < 0 ? null : Suaves.de(caras);
		QuadInstance una = new QuadInstance();
		una.setLightCoords(s.lightCoords());
		una.setOverlayCoords(s.overlayCoords());
		try {
			for (int i = 0, j; i < caras.size(); i = j) {
				RenderType clase = caras.get(i).materialInfo().itemRenderType();
				for (j = i; j < caras.size() && caras.get(j).materialInfo().itemRenderType() == clase; j++) {
					TextureAtlasSprite imagen = caras.get(j).materialInfo().sprite();
					if (imagen.contents().isAnimated() && !animadas.contains(imagen)) {
						if (!Animadas.valen()) {
							return soltar(tramos);
						}
						animadas.add(imagen);
					}
				}
				if (tramos.size() == 8 || !clase.canConsolidateConsecutiveGeometry() || clase.primitiveTopology() != PrimitiveTopology.QUADS) {
					return soltar(tramos);
				}
				try (ByteBufferBuilder memoria = new ByteBufferBuilder((j - i) * 4 * tamano)) {
					BufferBuilder b = new BufferBuilder(memoria, PrimitiveTopology.QUADS, clase.format());
					if (!((BufferBuilderAccessor) b).calvoscraft$formato().equals(formato)) {
						return soltar(tramos);
					}
					PoseStack.Pose quieta = new PoseStack().last();
					for (BakedQuad q : caras.subList(i, j)) {
						una.setColor(color(s.tintLayers(), q));
						b.putBakedQuad(quieta, q, una);
					}
					try (MeshData hecha = b.buildOrThrow()) {
						long datos = MemoryUtil.memAddress(hecha.vertexBuffer());
						if (hacia != null) {
							for (int v = i * 4; v < j * 4; v++) {
								long p = datos + (long) (v - i * 4) * tamano + normal;
								MemoryUtil.memPutInt(p, MemoryUtil.memGetInt(p) & 0xFF000000 | hacia[v]);
							}
						}
						Tramo t = Tramo.de(clase, datos, (j - i) * 4, tamano, donde, normal, tangente, hacia != null);
						if (t == null) {
							return soltar(tramos);
						}
						tramos.add(t);
					}
				}
			}
		} catch (RuntimeException e) {
			CalvosCraft.LOG.warn("Una escultura no se puede preparar y se dibuja como siempre", e);
			return soltar(tramos);
		}
		long bytes = tramos.stream().mapToLong(t -> (long) t.vertices * tamano).sum();
		ocupan += bytes;
		return new Malla(tramos, animadas, tamano, donde, normal, tangente);
	}

	private static Malla soltar(List<Tramo> tramos) {
		tramos.forEach(t -> MemoryUtil.nmemFree(t.datos));
		return NADA;
	}

	private static int color(int[] tintes, BakedQuad q) {
		int cual = q.materialInfo().isTinted() ? q.materialInfo().tintIndex() : -1;
		return cual >= 0 && cual < tintes.length ? tintes[cual] : -1;
	}

	private static int lugar(VertexFormat f, String nombre) {
		VertexFormatElement e = f.contains(nombre) ? f.getElement(nombre) : null;
		return e == null ? -1 : e.offset();
	}

	/** Las caras de un modelo son siempre los mismos objetos mientras no se recarguen los gráficos: con tres y la cuenta basta para reconocerlo. */
	private record Clave(BakedQuad primera, BakedQuad media, BakedQuad ultima, int cuantas, int luz, int capa, int[] tintes, VertexFormat formato, long pieza) {
		/** Con los tintes aparte: la lista del juego se vuelve a usar. */
		Clave fija() {
			return new Clave(this.primera, this.media, this.ultima, this.cuantas, this.luz, this.capa, this.tintes.clone(), this.formato, this.pieza);
		}

		@Override
		public boolean equals(Object o) {
			return o instanceof Clave c && this.primera == c.primera && this.media == c.media && this.ultima == c.ultima && this.cuantas == c.cuantas && this.luz == c.luz && this.capa == c.capa && this.formato == c.formato
				&& this.pieza == c.pieza && Arrays.equals(this.tintes, c.tintes);
		}

		@Override
		public int hashCode() {
			return ((System.identityHashCode(this.primera) * 31 + System.identityHashCode(this.ultima)) * 31 + this.luz) * 31 + Long.hashCode(this.pieza) + System.identityHashCode(this.formato);
		}
	}

	/**
	 * Caras seguidas de la misma clase.
	 * @param datos los vértices tal como los quiere la gráfica @param sitios su lugar en el modelo @param rumbos cada pareja distinta de normal y tangente @param rumbo cuál lleva cada cara o, si es suave, cada vértice
	 */
	record Tramo(RenderType clase, long datos, int vertices, float[] sitios, int[] rumbos, short[] rumbo, boolean suave) {
		static Tramo de(RenderType clase, long origen, int vertices, int tamano, int donde, int normal, int tangente, boolean suave) {
			float[] sitios = new float[vertices * 3];
			short[] rumbo = new short[suave ? vertices : vertices / 4];
			int[] rumbos = new int[8];
			Long2IntOpenHashMap vistos = new Long2IntOpenHashMap();
			vistos.defaultReturnValue(-1);
			long antes = 0;
			int cual = -1;
			for (int v = 0; v < vertices; v++) {
				long p = origen + (long) v * tamano;
				for (int k = 0; k < 3; k++) {
					sitios[v * 3 + k] = MemoryUtil.memGetFloat(p + donde + k * 4);
				}
				int n = normal < 0 ? 0 : MemoryUtil.memGetInt(p + normal), t = tangente < 0 ? 0 : MemoryUtil.memGetInt(p + tangente);
				long rumboDe = (long) n << 32 | t & 0xFFFFFFFFL;
				// Casi siempre es el mismo que el del vértice anterior.
				if (cual < 0 || rumboDe != antes) {
					antes = rumboDe;
					cual = vistos.get(rumboDe);
				}
				if (cual < 0) {
					cual = vistos.size();
					if (cual > Short.MAX_VALUE) {
						return null;
					}
					vistos.put(rumboDe, cual);
					if (cual * 2 == rumbos.length) {
						rumbos = Arrays.copyOf(rumbos, cual * 4);
					}
					rumbos[cual * 2] = n;
					rumbos[cual * 2 + 1] = t;
				}
				if (!suave && v % 4 > 0 && rumbo[v / 4] != cual) {
					return null;
				}
				rumbo[suave ? v : v / 4] = (short) cual;
			}
			rumbos = Arrays.copyOf(rumbos, vistos.size() * 2);
			long bytes = (long) vertices * tamano, datos = MemoryUtil.nmemAllocChecked(bytes);
			MemoryUtil.memCopy(origen, datos, bytes);
			return new Tramo(clase, datos, vertices, sitios, rumbos, rumbo, suave);
		}
	}

	static final class Malla {
		final List<Tramo> tramos;
		/** Las imágenes que se mueven solas: hay que avisar de que siguen a la vista. */
		private final List<TextureAtlasSprite> animadas;
		/** Dónde se la ha visto quieta (ver Fijas). */
		final List<Fijas.Puesta> puestas = new ArrayList<>();
		/** La misma, guardada sin colocar porque no para, y cuántas veces se ha movido. */
		Fijas.Puesta suelta;
		int movida;
		/** Si puede quedarse en la gráfica. */
		static final byte SIN_MIRAR = 0, SI = 1, NO = 2;
		byte fija;
		private final int tamano, donde, normal, tangente;
		long vista;

		Malla(List<Tramo> tramos, List<TextureAtlasSprite> animadas, int tamano, int donde, int normal, int tangente) {
			this.tramos = tramos;
			this.animadas = animadas;
			this.tamano = tamano;
			this.donde = donde;
			this.normal = normal;
			this.tangente = tangente;
		}

		/** Se dibuja en este fotograma. */
		void viva(long ahora) {
			this.vista = ahora;
			for (int i = 0; i < this.animadas.size(); i++) {
				Animadas.vista(this.animadas.get(i));
			}
		}

		boolean caduca(long antesDe) {
			if (this.vista >= antesDe) {
				return false;
			}
			for (Tramo t : this.tramos) {
				ocupan -= (long) t.vertices * this.tamano;
				MemoryUtil.nmemFree(t.datos);
			}
			return true;
		}

		void copiar(Tramo t, BufferBuilder b, Matrix4f m, float escala) {
			BufferBuilderAccessor a = (BufferBuilderAccessor) b;
			int bytes = t.vertices * this.tamano;
			// La cara suelta que hubiera delante se da por terminada antes de seguir.
			a.calvoscraft$cerrar();
			long p = a.calvoscraft$memoria().reserve(bytes);
			a.calvoscraft$vertices(a.calvoscraft$vertices() + t.vertices);
			a.calvoscraft$faltan(0);
			this.escribir(t, p, m, escala);
			// Iris cuenta los vértices de cuatro en cuatro según se cierran, para calcular la luz de cada cara. Se cierra aquí la última cara
			// como lo haría el juego (el cuarto vértice lo cierra lo que venga después): si no, la cuenta se corre y las piezas pequeñas salen oscuras.
			for (int v = 4; v > 0; v--) {
				a.calvoscraft$ultimo(p + bytes - (long) v * this.tamano);
				if (v > 1) {
					a.calvoscraft$cerrar();
				}
			}
		}

		/** Deja en «p» los vértices ya colocados. */
		void escribir(Tramo t, long p, Matrix4f m, float escala) {
			MemoryUtil.memCopy(t.datos, p, (long) t.vertices * this.tamano);
			float xx = m.m00(), xy = m.m01(), xz = m.m02(), yx = m.m10(), yy = m.m11(), yz = m.m12(), zx = m.m20(), zy = m.m21(), zz = m.m22(), ox = m.m30(), oy = m.m31(), oz = m.m32();
			int[] rumbos = new int[t.rumbos.length];
			for (int i = 0; i < rumbos.length; i++) {
				rumbos[i] = girar(t.rumbos[i], m, escala);
			}
			float[] s = t.sitios;
			for (int c = 0, k = 0, cada = t.suave ? 1 : 4; c < t.rumbo.length; c++) {
				int r = t.rumbo[c] * 2, n = rumbos[r], g = rumbos[r + 1];
				for (int v = 0; v < cada; v++, k += 3, p += this.tamano) {
					float x = s[k], y = s[k + 1], z = s[k + 2];
					MemoryUtil.memPutFloat(p + this.donde, xx * x + yx * y + zx * z + ox);
					MemoryUtil.memPutFloat(p + this.donde + 4, xy * x + yy * y + zy * z + oy);
					MemoryUtil.memPutFloat(p + this.donde + 8, xz * x + yz * y + zz * z + oz);
					if (this.normal >= 0) {
						MemoryUtil.memPutInt(p + this.normal, n);
					}
					if (this.tangente >= 0) {
						MemoryUtil.memPutInt(p + this.tangente, g);
					}
				}
			}
		}

		/** Una dirección guardada en tres bytes, girada con la pieza; el cuarto se queda como está. */
		private static int girar(int d, Matrix4f m, float escala) {
			float x = (byte) d / (127 * escala), y = (byte) (d >> 8) / (127 * escala), z = (byte) (d >> 16) / (127 * escala);
			return octeto(m.m00() * x + m.m10() * y + m.m20() * z) | octeto(m.m01() * x + m.m11() * y + m.m21() * z) << 8 | octeto(m.m02() * x + m.m12() * y + m.m22() * z) << 16 | d & 0xFF000000;
		}

		private static int octeto(float v) {
			return Math.round(Math.clamp(v, -1, 1) * 127) & 0xFF;
		}
	}
}
