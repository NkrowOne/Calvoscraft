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
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntArrayList;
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
	/** Con menos caras no compensa, salvo en una criatura: sus piezas van todas juntas. */
	private static final int MINIMO = 12;
	/** Lo que se dedica en cada fotograma, como mucho, a preparar criaturas que acaban de llegar: la cuarta parte de lo que dura, entre estos dos topes, en nanosegundos. */
	private static final long PLAZO = 2_000_000, PLAZO_LENTO = 10_000_000;
	/** Lo que dura una que no se dibuja, en milisegundos: con sitio de sobra, un minuto, para no rehacerla al darse la vuelta. Y cuánta memoria pueden ocupar entre todas. */
	private static final long CADUCA = 60_000, CON_PRISA = 5000, TOPE = 128L << 20;
	/** Una pieza que hay que dibujar como siempre. */
	private static final Malla NADA = new Malla(List.of(), List.of(), null, 0, 0, 0);

	private static final Map<Clave, Malla> TODAS = new HashMap<>();
	private static long ocupan, repaso, hora, empezo, plazo, gastado;
	/** Las caras a la vista de la pieza de criatura que se está escribiendo. Solo la usa el hilo de dibujo. */
	private static int[] vistas = new int[1024];
	/** Lo que puede apartarse el ojo del centro de la cámara, en bloques: al andar se balancea una décima. */
	private static final float BALANCEO = 0.15F;

	private Mallas() {}

	/** Una vez por fotograma. */
	static void fotograma() {
		hora = System.currentTimeMillis();
		long ahora = System.nanoTime();
		plazo = Math.clamp((ahora - empezo) / 4, PLAZO, PLAZO_LENTO);
		empezo = ahora;
		gastado = 0;
	}

	/** La hora de este fotograma. */
	static long ahora() {
		return hora;
	}

	/** @param destino dónde se escribe cada clase de dibujo. @return si la ha puesto; si no, la dibuja el juego */
	public static boolean poner(ItemFeatureRenderer.Submit s, Function<RenderType, VertexConsumer> destino) {
		List<BakedQuad> caras = s.quads();
		Esqueletos.Pieza pieza = Directas.pieza(s);
		if (caras.size() < (pieza == null ? MINIMO : 1) || s.foilType() != ItemStackRenderState.FoilType.NONE) {
			return false;
		}
		if (pieza != null && pieza.lleva()) {
			return pieza.dibujar(destino);
		}
		boolean llega = pieza != null && pieza.llega();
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
			if (llega && gastado > plazo) {
				pieza.falta();
				return true;
			}
			long antes = System.nanoTime();
			malla = hacer(s, formato);
			gastado += System.nanoTime() - antes;
			if (malla == NADA) {
				malla = new Malla(List.of(), List.of(), null, 0, 0, 0);
			}
			TODAS.put(clave.fija(), malla);
		}
		malla.viva(ahora);
		if (malla.tramos.isEmpty()) {
			return llega;
		}
		if (pieza != null) {
			pieza.apuntar(malla);
			if (!llega) {
				mover(malla, m, pieza.natural(), destino);
			}
			return true;
		}
		if (Fijas.poner(malla, m, escala, formato)) {
			Directas.fija(s, malla, Fijas.ultima());
			return true;
		}
		for (Tramo t : malla.tramos) {
			malla.copiar(t, (BufferBuilder) destino.apply(t.clase), m, escala, -1);
		}
		return true;
	}

	/** Dibuja una pieza de una criatura donde toca en este fotograma. @param natural su tamaño cuando ningún gesto la encoge ni la estira @return si sus vértices siguen siendo como los que se piden */
	static boolean mover(Malla malla, Matrix4f m, float natural, Function<RenderType, VertexConsumer> destino) {
		float escala = escala(m);
		if (escala < natural * 0.02F) {
			return true; // Encogida del todo: así se esconde una pieza.
		}
		for (int i = 0; i < malla.tramos.size(); i++) {
			Tramo t = malla.tramos.get(i);
			BufferBuilder b = (BufferBuilder) destino.apply(t.clase);
			if (((BufferBuilderAccessor) b).calvoscraft$formato() != malla.formato) {
				return false;
			}
			if (i == 0 && Fijas.mover(malla, m, natural, malla.formato)) {
				return true;
			}
			malla.copiar(t, b, m, escala, malla.mirar(i, m, escala));
		}
		return true;
	}

	/** Cuánto amplía; 0 si además deforma o da la vuelta, que no vale. */
	static float escala(Matrix4f m) {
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
		return new Malla(tramos, animadas, formato, donde, normal, tangente);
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
	 * @param datos los vértices tal como los quiere la gráfica @param sitios su lugar en el modelo @param rumbos cada dirección distinta @param normales cuál es la normal de cada cara o, si es suave, de cada vértice @param tangentes cuál es la tangente de cada cara
	 */
	record Tramo(RenderType clase, long datos, int vertices, float[] sitios, int[] rumbos, short[] normales, short[] tangentes, boolean suave) {
		static Tramo de(RenderType clase, long origen, int vertices, int tamano, int donde, int normal, int tangente, boolean suave) {
			float[] sitios = new float[vertices * 3];
			short[] normales = new short[suave ? vertices : vertices / 4], tangentes = new short[vertices / 4];
			IntArrayList rumbos = new IntArrayList();
			Int2IntOpenHashMap vistos = new Int2IntOpenHashMap();
			vistos.defaultReturnValue(-1);
			for (int v = 0; v < vertices; v++) {
				long p = origen + (long) v * tamano;
				for (int k = 0; k < 3; k++) {
					sitios[v * 3 + k] = MemoryUtil.memGetFloat(p + donde + k * 4);
				}
				short n = normal < 0 ? 0 : cual(MemoryUtil.memGetInt(p + normal), vistos, rumbos), t = tangente < 0 ? 0 : cual(MemoryUtil.memGetInt(p + tangente), vistos, rumbos);
				if (v % 4 > 0 && (tangentes[v / 4] != t || !suave && normales[v / 4] != n) || rumbos.size() > Short.MAX_VALUE) {
					return null;
				}
				normales[suave ? v : v / 4] = n;
				tangentes[v / 4] = t;
			}
			long bytes = (long) vertices * tamano, datos = MemoryUtil.nmemAllocChecked(bytes);
			MemoryUtil.memCopy(origen, datos, bytes);
			return new Tramo(clase, datos, vertices, sitios, rumbos.toIntArray(), normales, tangentes, suave);
		}

		/** Hacia dónde mira cada cara y a qué distancia pasa del centro del modelo, cuatro números por cara. */
		float[] planos() {
			float[] p = new float[this.vertices], s = this.sitios;
			for (int c = 0, k = 0; k < p.length; c += 12, k += 4) {
				float ax = s[c + 3] - s[c], ay = s[c + 4] - s[c + 1], az = s[c + 5] - s[c + 2], bx = s[c + 6] - s[c], by = s[c + 7] - s[c + 1], bz = s[c + 8] - s[c + 2];
				float x = ay * bz - az * by, y = az * bx - ax * bz, z = ax * by - ay * bx, largo = (float) Math.sqrt(x * x + y * y + z * z);
				if (largo > 0) {
					p[k] = x / largo;
					p[k + 1] = y / largo;
					p[k + 2] = z / largo;
					p[k + 3] = -(p[k] * s[c] + p[k + 1] * s[c + 1] + p[k + 2] * s[c + 2]);
				}
			}
			return p;
		}

		private static short cual(int rumbo, Int2IntOpenHashMap vistos, IntArrayList rumbos) {
			int n = vistos.putIfAbsent(rumbo, rumbos.size());
			if (n < 0) {
				n = rumbos.size();
				rumbos.add(rumbo);
			}
			return (short) n;
		}
	}

	static final class Malla {
		final List<Tramo> tramos;
		/** Las imágenes que se mueven solas: hay que avisar de que siguen a la vista. */
		private final List<TextureAtlasSprite> animadas;
		/** Dónde se la ha visto quieta (ver Fijas). */
		final List<Fijas.Puesta> puestas = new ArrayList<>();
		/** La misma, guardada sin colocar porque no para, una por tamaño; y cuántas veces se ha movido. */
		final List<Fijas.Puesta> sueltas = new ArrayList<>(0);
		int movida;
		/** Cómo son sus vértices: con sombreadores llevan más datos. */
		private final VertexFormat formato;
		private final boolean sombreadores = Sombreadores.puestos();
		/** Si ya se han borrado sus vértices. */
		boolean borrada;
		/** Si puede quedarse en la gráfica. */
		static final byte SIN_MIRAR = 0, SI = 1, NO = 2;
		byte fija;
		private final int tamano, donde, normal, tangente;
		long vista;
		/** El 1 de los giros con números enteros. */
		private static final float UNO = 1 << 16;
		/** Donde se dejan las direcciones de la pieza que se está escribiendo. Solo las usa el hilo de dibujo. */
		private static int[] giradas = new int[4096];
		/** Hacia dónde mira cada cara y a qué distancia pasa del centro del modelo, cuatro números por cara. Solo en las piezas de una criatura. */
		private float[][] planos;

		Malla(List<Tramo> tramos, List<TextureAtlasSprite> animadas, VertexFormat formato, int donde, int normal, int tangente) {
			this.tramos = tramos;
			this.animadas = animadas;
			this.formato = formato;
			this.tamano = formato == null ? 0 : formato.getVertexSize();
			this.donde = donde;
			this.normal = normal;
			this.tangente = tangente;
		}

		/** Se va a dibujar en este fotograma. @return si sigue entera y no se han puesto o quitado los sombreadores desde que se hizo */
		boolean vale() {
			if (this.borrada || this.tramos.isEmpty() || this.sombreadores != Sombreadores.puestos()) {
				return false;
			}
			this.viva(hora);
			return true;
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
			this.borrada = true;
			for (Tramo t : this.tramos) {
				ocupan -= (long) t.vertices * this.tamano;
				MemoryUtil.nmemFree(t.datos);
			}
			return true;
		}

		/**
		 * Busca las caras de una pieza que dan a la cámara o, en las sombras, al sol, y las deja en «vistas».
		 * Las demás, que son la mitad, las tapa la propia figura y la gráfica las descarta: así ni se calculan ni se le envían.
		 * @return cuántas hay
		 */
		int mirar(int cual, Matrix4f m, float escala) {
			if (this.planos == null) {
				this.planos = new float[this.tramos.size()][];
			}
			Tramo t = this.tramos.get(cual);
			int caras = t.vertices / 4, n = 0;
			if (vistas.length < caras) {
				vistas = new int[caras * 2];
			}
			float[] p = this.planos[cual] == null ? this.planos[cual] = t.planos() : this.planos[cual];
			float x, y, z, w, tope;
			if (!t.clase.pipeline().isCull()) {
				x = y = z = w = 0; // Esta clase de dibujo se ve por las dos caras.
				tope = -1;
			} else if (Sombreadores.enSombras() && Sombreadores.lejos()) {
				x = m.m02() / escala;
				y = m.m12() / escala;
				z = m.m22() / escala;
				w = 0;
				tope = -0.02F;
			} else {
				float a = -1 / (escala * escala);
				x = (m.m00() * m.m30() + m.m01() * m.m31() + m.m02() * m.m32()) * a;
				y = (m.m10() * m.m30() + m.m11() * m.m31() + m.m12() * m.m32()) * a;
				z = (m.m20() * m.m30() + m.m21() * m.m31() + m.m22() * m.m32()) * a;
				w = 1;
				tope = -BALANCEO / escala;
			}
			int[] v = vistas;
			for (int c = 0, k = 0; c < caras; c++, k += 4) {
				v[n] = c;
				n += p[k] * x + p[k + 1] * y + p[k + 2] * z + p[k + 3] * w > tope ? 1 : 0;
			}
			return n;
		}

		/** @param vistas cuántas caras hay en «vistas», o -1 si van todas */
		void copiar(Tramo t, BufferBuilder b, Matrix4f m, float escala, int vistas) {
			if (vistas == 0) {
				return;
			}
			BufferBuilderAccessor a = (BufferBuilderAccessor) b;
			int vertices = vistas < 0 ? t.vertices : vistas * 4, bytes = vertices * this.tamano;
			// La cara suelta que hubiera delante se da por terminada antes de seguir.
			a.calvoscraft$cerrar();
			long p = a.calvoscraft$memoria().reserve(bytes);
			a.calvoscraft$vertices(a.calvoscraft$vertices() + vertices);
			a.calvoscraft$faltan(0);
			if (vistas < 0) {
				this.escribir(t, p, m, escala);
			} else {
				this.escribirVistas(t, p, m, escala, vistas);
			}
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
			int[] rumbos = girar(t.rumbos, m, escala);
			float[] s = t.sitios;
			short[] normales = t.normales, tangentes = t.tangentes;
			for (int v = 0, k = 0, cada = t.suave ? 0 : 2; v < t.vertices; v++, k += 3, p += this.tamano) {
				float x = s[k], y = s[k + 1], z = s[k + 2];
				MemoryUtil.memPutFloat(p + this.donde, xx * x + yx * y + zx * z + ox);
				MemoryUtil.memPutFloat(p + this.donde + 4, xy * x + yy * y + zy * z + oy);
				MemoryUtil.memPutFloat(p + this.donde + 8, xz * x + yz * y + zz * z + oz);
				if (this.normal >= 0) {
					MemoryUtil.memPutInt(p + this.normal, rumbos[normales[v >> cada]]);
				}
				if (this.tangente >= 0) {
					MemoryUtil.memPutInt(p + this.tangente, rumbos[tangentes[v >> 2]]);
				}
			}
		}

		/** Lo mismo con las primeras caras de «vistas». Con luz suave casi no hay dos direcciones iguales: cada una se gira al escribir su vértice, y solo las que se ven. */
		private void escribirVistas(Tramo t, long p, Matrix4f m, float escala, int caras) {
			float xx = m.m00(), xy = m.m01(), xz = m.m02(), yx = m.m10(), yy = m.m11(), yz = m.m12(), zx = m.m20(), zy = m.m21(), zz = m.m22(), ox = m.m30(), oy = m.m31(), oz = m.m32(), uno = UNO / escala;
			int gxx = Math.round(xx * uno), gxy = Math.round(xy * uno), gxz = Math.round(xz * uno), gyx = Math.round(yx * uno), gyy = Math.round(yy * uno), gyz = Math.round(yz * uno),
				gzx = Math.round(zx * uno), gzy = Math.round(zy * uno), gzz = Math.round(zz * uno), cada = this.tamano, donde = this.donde, normal = this.normal, tangente = this.tangente;
			int[] v = vistas;
			for (int i = 0, j; i < caras; i = j) {
				for (j = i + 1; j < caras && v[j] == v[j - 1] + 1; j++) {
				}
				// Las caras seguidas, de una vez.
				long de = t.datos + 4L * v[i] * cada, largo = 4L * (j - i) * cada;
				MemoryUtil.memCopy(de, p, largo);
				for (long fin = p + largo; p < fin; ) {
					int hacia = tangente < 0 ? 0 : girar(MemoryUtil.memGetInt(de + tangente), gxx, gxy, gxz, gyx, gyy, gyz, gzx, gzy, gzz);
					for (int k = 0; k < 4; k++, de += cada, p += cada) {
						float x = MemoryUtil.memGetFloat(de + donde), y = MemoryUtil.memGetFloat(de + donde + 4), z = MemoryUtil.memGetFloat(de + donde + 8);
						MemoryUtil.memPutFloat(p + donde, xx * x + yx * y + zx * z + ox);
						MemoryUtil.memPutFloat(p + donde + 4, xy * x + yy * y + zy * z + oy);
						MemoryUtil.memPutFloat(p + donde + 8, xz * x + yz * y + zz * z + oz);
						if (normal >= 0) {
							MemoryUtil.memPutInt(p + normal, girar(MemoryUtil.memGetInt(de + normal), gxx, gxy, gxz, gyx, gyy, gyz, gzx, gzy, gzz));
						}
						if (tangente >= 0) {
							MemoryUtil.memPutInt(p + tangente, hacia);
						}
					}
				}
			}
		}

		/** Gira con la pieza unas direcciones guardadas en tres bytes; el cuarto se queda como está. */
		private static int[] girar(int[] de, Matrix4f m, float escala) {
			int[] a = giradas;
			if (a.length < de.length) {
				giradas = a = new int[de.length * 2];
			}
			float uno = UNO / escala;
			int xx = Math.round(m.m00() * uno), xy = Math.round(m.m01() * uno), xz = Math.round(m.m02() * uno), yx = Math.round(m.m10() * uno), yy = Math.round(m.m11() * uno), yz = Math.round(m.m12() * uno),
				zx = Math.round(m.m20() * uno), zy = Math.round(m.m21() * uno), zz = Math.round(m.m22() * uno);
			for (int i = 0; i < de.length; i++) {
				a[i] = girar(de[i], xx, xy, xz, yx, yy, yz, zx, zy, zz);
			}
			return a;
		}

		/** Con números enteros cuesta varias veces menos que con decimales. */
		private static int girar(int d, int xx, int xy, int xz, int yx, int yy, int yz, int zx, int zy, int zz) {
			int x = (byte) d, y = (byte) (d >> 8), z = (byte) (d >> 16);
			return octeto(xx * x + yx * y + zx * z) | octeto(xy * x + yy * y + zy * z) << 8 | octeto(xz * x + yz * y + zz * z) << 16 | d & 0xFF000000;
		}

		private static int octeto(int v) {
			return Math.max(-127, Math.min(127, v + (1 << 15) >> 16)) & 0xFF;
		}
	}
}
