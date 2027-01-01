package gg.calvos.craft.cliente;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.cliente.Mallas.Malla;
import gg.calvos.craft.cliente.Mallas.Tramo;
import java.nio.IntBuffer;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.DynamicGpuData;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.StagedVertexBuffer;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

/**
 * Las esculturas que no se mueven, guardadas en la memoria de la gráfica.
 * Mallas las copia enteras en cada fotograma. Aquí, las que llevan un rato en el mismo sitio se suben una vez, colocadas respecto a un ancla, y después solo se le dice a la gráfica cuáles dibujar.
 * Sin sombreadores, la niebla del juego se calcula con el vértice sin mover y saldría mal: por eso llevan su propio programa (core/escultura.vsh), que lo mueve antes. El cristal no vale, porque hay que ordenarlo.
 */
public final class Fijas {
	/** Cuántas veces seguidas hay que verla quieta, menos si es de las que nunca se han movido, y cuántos bytes se suben como mucho en cada fotograma. */
	private static final int QUIETA = 30, QUIETA_SIEMPRE = 4, SUBIDA = 4 << 20;
	private static final int PRIMERO = 16 << 20, TOPE = 128 << 20;
	/** Cuánto se conserva un almacén que no se usa, en milisegundos: al quitar o poner los sombreadores, el anterior ya no sirve. */
	private static final long SIN_USO = 300_000;
	/** Vértices que se dibujan de una vez: hasta aquí bastan los índices cortos. */
	private static final int JUNTOS = 60000;
	/** Cuántas veces tiene que moverse una pieza para guardarla suelta, y desde cuántos vértices compensa. Cada una es una orden aparte, y con sombreadores cada orden cuesta unas cinco veces más. */
	private static final int INQUIETA = 20, GRANDE = 120, GRANDE_SOMBREADORES = 320;
	/** En cuántos tamaños a la vez se guarda una suelta: una máscara puesta y la misma en la mano son dos. */
	private static final int TAMANOS = 4;
	/** Lo que puede bailar una pieza sin contar como movida, en bloques, y a cuánto del ancla se empieza de nuevo. */
	private static final double POCO = 2e-3, LEJOS = 1024;

	private static final RenderPipeline PROGRAMA = RenderPipeline.builder(RenderPipelines.ITEM_SNIPPET).withLocation(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "pipeline/escultura"))
		.withVertexShader(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "core/escultura")).withShaderDefine("ALPHA_CUTOUT", 0.1F).withColorTargetState(ColorTargetState.DEFAULT).build();

	private static final Vector4f BLANCO = new Vector4f(1);
	private static final Vector3f QUIETO = new Vector3f();
	private static final Matrix4f IGUAL = new Matrix4f();

	private static final Map<VertexFormat, Almacen> ALMACENES = new HashMap<>();
	/** Los que se han quedado pequeños: puede que la gráfica aún los esté usando. */
	private static final ArrayDeque<Viejo> VIEJOS = new ArrayDeque<>();
	private static Grupo actual;
	private static long fotograma;
	private static int subido;
	private static boolean lleno;
	/** Dónde está la última que se ha dibujado con lo que ya tiene la gráfica. */
	private static Puesta ultima;

	private Fijas() {}

	/** Al arrancar, para que el juego prepare el programa con los suyos. */
	public static void registrar() {
		RenderPipelines.registerOptional(PROGRAMA);
	}

	/** Una vez por fotograma. */
	public static void fotograma() {
		fotograma++;
		subido = 0;
		Mallas.fotograma();
		while (!VIEJOS.isEmpty() && VIEJOS.peek().desde < fotograma - 8) {
			VIEJOS.poll().memoria.close();
		}
		ALMACENES.values().forEach(Almacen::repasar);
	}

	/** Empieza un grupo de objetos. @param ordenados si hay que respetar el orden: entonces no se guarda nada */
	public static void empezar(boolean ordenados) {
		actual = ordenados ? null : new Grupo();
	}

	/** @return lo que hay que dibujar del grupo que acaba, o nulo */
	public static Grupo acabar() {
		Grupo g = actual;
		actual = null;
		return g == null || g.almacen == null ? null : g.cerrar();
	}

	/** @return dónde está la que se acaba de poner, o nulo si se mueve */
	static Puesta ultima() {
		return ultima;
	}

	static long ahora() {
		return fotograma;
	}

	/** @return si la dibujará la gráfica con lo que ya tiene */
	static boolean poner(Malla malla, Matrix4f m, float escala, VertexFormat formato) {
		Grupo g = actual;
		ultima = null;
		if (g == null || !g.vale(formato) || !apta(malla, formato)) {
			return false;
		}
		Matrix4f aqui = g.inversa == null ? m : g.inversa.mul(m, g.cuenta);
		double x = g.ojo.x + aqui.m30(), y = g.ojo.y + aqui.m31(), z = g.ojo.z + aqui.m32();
		Puesta esta = null, libre = null;
		for (Puesta p : malla.puestas) {
			if (p.es(aqui, x, y, z, escala)) {
				esta = p;
				break;
			}
			if (p.vista < fotograma - (p.almacen == null ? 2 : 600)) {
				libre = p;
			}
		}
		if (esta == null) {
			if (libre == null) {
				libre = new Puesta();
				malla.puestas.add(libre);
			}
			libre.estrenar(aqui, x, y, z);
			return malla.movida++ > INQUIETA && suelta(malla, m, escala, formato, g);
		}
		esta.vista = fotograma;
		if (esta.almacen == null || esta.tanda != esta.almacen.tanda) {
			if (esta.veces++ < (malla.movida > INQUIETA ? QUIETA : QUIETA_SIEMPRE) || subido > SUBIDA || !ALMACENES.computeIfAbsent(formato, Almacen::new).guardar(malla, esta, escala, g)) {
				// Con sombreadores, la que se mueve pasa por aquí al dibujarla por segunda vez en el mismo fotograma.
				return malla.movida > INQUIETA && suelta(malla, m, escala, formato, g);
			}
		}
		if (g.almacen != null && g.almacen != esta.almacen) {
			return false;
		}
		g.almacen = esta.almacen;
		g.poner(malla, esta);
		ultima = esta;
		return true;
	}

	/** Una pieza de una criatura (ver Esqueletos): no para nunca, así que no se mira si sigue donde estaba. @param natural su tamaño cuando ningún gesto la encoge ni la estira @return si la dibujará la gráfica con lo que ya tiene */
	static boolean mover(Malla malla, Matrix4f m, float natural, VertexFormat formato) {
		Grupo g = actual;
		return g != null && g.vale(formato) && apta(malla, formato) && suelta(malla, m, natural, formato, g);
	}

	/** Si puede quedarse en la gráfica. Se mira una vez. */
	private static boolean apta(Malla malla, VertexFormat formato) {
		if (malla.fija == Malla.SIN_MIRAR) {
			boolean propio = !conSombreadores(formato);
			malla.fija = Malla.SI;
			for (Tramo t : malla.tramos) {
				if (t.clase().hasBlending() || t.clase().sortOnUpload() || propio && t.clase().pipeline() != RenderPipelines.ITEM_CUTOUT) {
					malla.fija = Malla.NO;
				}
			}
		}
		return malla.fija == Malla.SI;
	}

	/** La tangente la añaden los sombreadores. */
	private static boolean conSombreadores(VertexFormat formato) {
		return formato.contains("at_tangent");
	}

	/** Una pieza que se mueve, como la noria o el brazo de una criatura: se guarda sin colocar, y cada fotograma solo se le dice a la gráfica dónde va. @param escala con qué tamaño se guarda */
	private static boolean suelta(Malla malla, Matrix4f m, float escala, VertexFormat formato, Grupo g) {
		Puesta p = null, vieja = null;
		for (Puesta s : malla.sueltas) {
			if (s.mide(escala)) {
				p = s;
				break;
			}
			if (vieja == null || s.vista < vieja.vista) {
				vieja = s;
			}
		}
		if (p == null) {
			if (vieja == null) {
				int vertices = 0;
				for (Tramo t : malla.tramos) {
					vertices += t.vertices();
				}
				if (vertices < (conSombreadores(formato) ? GRANDE_SOMBREADORES : GRANDE)) {
					return false;
				}
			}
			if (malla.sueltas.size() < TAMANOS) {
				malla.sueltas.add(p = new Puesta());
			} else if (vieja.vista < fotograma - 600) {
				p = vieja;
				p.almacen = null;
			} else {
				return false;
			}
		}
		Almacen a = ALMACENES.computeIfAbsent(formato, Almacen::new);
		if (p.almacen == null || p.tanda != p.almacen.tanda) {
			// En el propio ancla, solo con su tamaño: así las caras miran hacia donde dice el modelo.
			p.estrenar(new Matrix4f().scaling(escala), a.x, a.y, a.z);
			if (subido > SUBIDA || !a.guardar(malla, p, escala, g)) {
				return false;
			}
		}
		p.vista = fotograma;
		if (g.almacen != null && g.almacen != a) {
			return false;
		}
		g.almacen = a;
		Matrix4f giro = new Matrix4f(m).scale(1 / escala);
		for (int i = 0; i < p.desde.length; i++) {
			Tramo t = malla.tramos.get(i);
			g.sueltas.computeIfAbsent(t.clase(), c -> new ArrayList<>()).add(new Suelta(p.desde[i], t.vertices(), giro));
		}
		return true;
	}

	/** Una parte del almacén que se dibuja con su propio giro. */
	private record Suelta(int desde, int vertices, Matrix4f giro) {}

	/** Las de una misma clase: solo la primera lo lleva todo; de las demás basta con decir dónde van. */
	private record Sueltas(PreparedRenderType clase, List<Suelta> piezas, GpuBufferSlice[] sitios) {}

	/** Un sitio en el que está, o ha estado, una escultura. */
	static final class Puesta {
		private final Matrix4f giro = new Matrix4f();
		private double x, y, z;
		private int veces;
		private long vista;
		private Almacen almacen;
		private int tanda;
		private int[] desde;
		private int bytes;
		/** Cuántas veces ha cambiado de sitio. */
		int vez;

		void estrenar(Matrix4f m, double x, double y, double z) {
			this.giro.set(m).setTranslation(0, 0, 0);
			this.x = x;
			this.y = y;
			this.z = z;
			this.veces = 0;
			this.vista = fotograma;
			this.almacen = null;
			this.vez++;
		}

		/** Si se guardó con ese tamaño. Solo para las sueltas, que no llevan giro. */
		boolean mide(float escala) {
			return Math.abs(this.giro.m00() - escala) < escala * 1e-3F;
		}

		boolean es(Matrix4f m, double x, double y, double z, float escala) {
			float poco = escala * 1e-4F;
			Matrix4f g = this.giro;
			return Math.abs(x - this.x) < POCO && Math.abs(y - this.y) < POCO && Math.abs(z - this.z) < POCO && Math.abs(m.m00() - g.m00()) < poco && Math.abs(m.m01() - g.m01()) < poco && Math.abs(m.m02() - g.m02()) < poco
				&& Math.abs(m.m10() - g.m10()) < poco && Math.abs(m.m11() - g.m11()) < poco && Math.abs(m.m12() - g.m12()) < poco && Math.abs(m.m20() - g.m20()) < poco && Math.abs(m.m21() - g.m21()) < poco
				&& Math.abs(m.m22() - g.m22()) < poco;
		}
	}

	/**
	 * La memoria de la gráfica para una clase de vértice. Se llena por orden. Cuando no cabe más, la gráfica copia lo guardado en otra el doble de grande; si ya es la mayor, solo lo último que se ha visto.
	 * No se vacía nunca con algo a la vista: volver a subirlo de golpe se nota como un tirón al andar por la ciudad.
	 */
	private static final class Almacen {
		private final int tamano;
		private final boolean tangente;
		private GpuBuffer memoria;
		/** Lo que tiene guardado, para saber qué dejar cuando no cabe más. */
		private final Set<Puesta> dentro = new HashSet<>();
		private int bytes, tanda = 1;
		private long usados, espera, pide, visto;
		private double x, y, z;

		Almacen(VertexFormat formato) {
			this.tamano = formato.getVertexSize();
			this.tangente = formato.contains("at_tangent");
		}

		boolean guardar(Malla malla, Puesta p, float escala, Grupo g) {
			long hacen = 0;
			for (Tramo t : malla.tramos) {
				hacen += (long) t.vertices() * this.tamano;
			}
			if (this.memoria == null || this.usados + hacen > this.bytes || g.ojo.distanceToSqr(this.x, this.y, this.z) > LEJOS * LEJOS) {
				this.pide = Math.max(this.pide, hacen);
				return false;
			}
			ByteBufferPropio b = new ByteBufferPropio((int) hacen);
			try {
				Matrix4f m = new Matrix4f(p.giro).setTranslation((float) (p.x - this.x), (float) (p.y - this.y), (float) (p.z - this.z));
				int[] desde = new int[malla.tramos.size()];
				long donde = 0;
				for (int i = 0; i < desde.length; i++) {
					Tramo t = malla.tramos.get(i);
					desde[i] = (int) ((this.usados + donde) / this.tamano);
					malla.escribir(t, b.lugar + donde, m, escala);
					donde += (long) t.vertices() * this.tamano;
				}
				RenderSystem.getDevice().createCommandEncoder().writeToBuffer(this.memoria.slice(this.usados, hacen), MemoryUtil.memByteBuffer(b.lugar, (int) hacen));
				p.desde = desde;
				p.bytes = (int) hacen;
				p.almacen = this;
				p.tanda = this.tanda;
				this.dentro.add(p);
			} finally {
				b.soltar();
			}
			this.usados += hacen;
			subido += (int) hacen;
			return true;
		}

		/** Entre dos fotogramas, si algo no cabía. Si ya no puede crecer y todo está a la vista, espera, para no estar siempre subiendo. */
		void repasar() {
			if (this.memoria != null && !lleno && Mallas.ahora() - this.visto > SIN_USO) {
				this.vaciar();
				this.jubilar();
				this.memoria = null;
				this.bytes = 0;
			}
			if (this.pide == 0 || lleno) {
				return;
			}
			Vec3 ojo = Minecraft.getInstance().gameRenderer.mainCamera().position();
			boolean nada = this.memoria == null || ojo.distanceToSqr(this.x, this.y, this.z) > LEJOS * LEJOS;
			if (!nada && fotograma < this.espera) {
				return;
			}
			long falta = this.pide, cabe = Math.max(this.bytes, PRIMERO);
			this.pide = 0;
			List<Puesta> quedan = null;
			while (cabe < TOPE && cabe < (nada ? 0 : this.usados) + falta) {
				cabe *= 2;
			}
			if (!nada && cabe == this.bytes) {
				quedan = this.recientes();
				if (quedan == null) {
					this.espera = fotograma + 1200;
					return;
				}
			}
			GpuBuffer otra;
			try {
				long bytes = cabe;
				otra = RenderSystem.getDevice().createBuffer(() -> "Esculturas de CalvosCraft", GpuBuffer.USAGE_VERTEX | GpuBuffer.USAGE_COPY_DST | GpuBuffer.USAGE_COPY_SRC, bytes);
			} catch (RuntimeException e) {
				// Una gráfica con poca memoria: se queda con lo que ya tenía, y el resto se copia como antes.
				lleno = true;
				CalvosCraft.LOG.warn("La gráfica no tiene más sitio para las esculturas", e);
				return;
			}
			if (nada) {
				this.vaciar();
				this.x = Math.floor(ojo.x);
				this.y = Math.floor(ojo.y);
				this.z = Math.floor(ojo.z);
			} else if (quedan == null) {
				RenderSystem.getDevice().createCommandEncoder().copyToBuffer(this.memoria.slice(0, this.usados), otra.slice(0, this.usados));
			} else {
				this.pasar(quedan, otra);
			}
			this.jubilar();
			this.bytes = (int) cabe;
			this.memoria = otra;
			this.visto = Mallas.ahora();
		}

		/** Nada de lo que había vale ya: se sube otra vez según se vea. */
		private void vaciar() {
			this.tanda++;
			this.usados = 0;
			this.dentro.clear();
		}

		private void jubilar() {
			if (this.memoria != null) {
				VIEJOS.add(new Viejo(this.memoria, fotograma));
			}
		}

		/** Lo último que se ha visto, hasta tres cuartas partes del sitio. @return nulo si se quedaría fuera algo que está a la vista */
		private List<Puesta> recientes() {
			List<Puesta> todas = new ArrayList<>(this.dentro);
			todas.removeIf(p -> p.almacen != this || p.tanda != this.tanda);
			todas.sort(Comparator.comparingLong(p -> -p.vista));
			long van = 0;
			int n = 0;
			while (n < todas.size() && van + todas.get(n).bytes <= this.bytes / 4 * 3L) {
				van += todas.get(n++).bytes;
			}
			return n < todas.size() && todas.get(n).vista > fotograma - 60 ? null : new ArrayList<>(todas.subList(0, n));
		}

		/** Pasa a la otra memoria solo estas, juntas. Las copia la gráfica: no se vuelve a subir nada. */
		private void pasar(List<Puesta> quedan, GpuBuffer otra) {
			quedan.sort(Comparator.comparingInt(p -> p.desde[0]));
			this.dentro.removeAll(new HashSet<>(quedan));
			this.dentro.forEach(p -> {
				if (p.almacen == this) {
					p.almacen = null;
				}
			});
			this.dentro.clear();
			this.dentro.addAll(quedan);
			long van = 0;
			for (int i = 0, j; i < quedan.size(); i = j) {
				long empieza = (long) quedan.get(i).desde[0] * this.tamano, acaba = empieza;
				for (j = i; j < quedan.size() && (long) quedan.get(j).desde[0] * this.tamano == acaba; j++) {
					acaba += quedan.get(j).bytes;
				}
				int corre = (int) ((empieza - van) / this.tamano);
				for (Puesta p : quedan.subList(i, j)) {
					for (int k = 0; k < p.desde.length; k++) {
						p.desde[k] -= corre;
					}
				}
				RenderSystem.getDevice().createCommandEncoder().copyToBuffer(this.memoria.slice(empieza, acaba - empieza), otra.slice(van, acaba - empieza));
				van += acaba - empieza;
			}
			this.usados = van;
		}
	}

	private record Viejo(GpuBuffer memoria, long desde) {}

	private record ByteBufferPropio(long lugar) {
		ByteBufferPropio(int bytes) {
			this(MemoryUtil.nmemAllocChecked(bytes));
		}

		void soltar() {
			MemoryUtil.nmemFree(this.lugar);
		}
	}

	/** Qué partes del almacén se dibujan: dónde empieza cada una y cuántos vértices tiene. */
	private static final class Trozos {
		private long[] lista = new long[16];
		private int cuantos;
		private PreparedRenderType clase;

		void poner(int desde, int vertices) {
			if (this.cuantos == this.lista.length) {
				this.lista = Arrays.copyOf(this.lista, this.cuantos * 2);
			}
			this.lista[this.cuantos++] = (long) desde << 32 | vertices;
		}

		/** Junta las que van seguidas: menos órdenes para la gráfica. @return los vértices de la mayor */
		int juntar() {
			Arrays.sort(this.lista, 0, this.cuantos);
			int n = 0, mayor = 0;
			for (int i = 0; i < this.cuantos; i++) {
				int desde = (int) (this.lista[i] >> 32), van = (int) this.lista[i];
				if (n > 0) {
					int antes = (int) (this.lista[n - 1] >> 32), iban = (int) this.lista[n - 1];
					if (antes + iban == desde && iban + van <= JUNTOS) {
						this.lista[n - 1] += van;
						mayor = Math.max(mayor, iban + van);
						continue;
					}
				}
				this.lista[n++] = this.lista[i];
				mayor = Math.max(mayor, van);
			}
			this.cuantos = n;
			return mayor;
		}
	}

	/** Lo que se dibuja de una vez, desde el jugador o desde el sol. */
	public static final class Grupo {
		private final Map<RenderType, Trozos> clases = new IdentityHashMap<>();
		private final Map<RenderType, List<Suelta>> sueltas = new IdentityHashMap<>();
		private final List<Sueltas> listas = new ArrayList<>();
		private final Vec3 ojo = Minecraft.getInstance().gameRenderer.mainCamera().position();
		private final Matrix4f sol = Sombreadores.sol(), inversa = this.sol == null ? null : new Matrix4f(this.sol).invertAffine(), cuenta = new Matrix4f();
		private Almacen almacen;
		private GpuBuffer memoria;
		/** El programa propio solo sirve sin sombreadores, y si el juego ha podido prepararlo. */
		private final boolean propio = !Sombreadores.puestos() && RenderSystem.getCompiledPipelineNullable(PROGRAMA) != null;

		boolean vale(VertexFormat formato) {
			return this.propio != formato.contains("at_tangent");
		}

		/** Una que ya se sabe dónde está. @return si sigue en la gráfica y cabe en este grupo */
		boolean repetir(Malla malla, Puesta p) {
			if (p.almacen == null || p.tanda != p.almacen.tanda || this.propio == p.almacen.tangente || this.almacen != null && this.almacen != p.almacen) {
				return false;
			}
			this.almacen = p.almacen;
			this.poner(malla, p);
			p.vista = fotograma;
			return true;
		}

		boolean vacio() {
			return this.almacen == null;
		}

		void poner(Malla malla, Puesta p) {
			for (int i = 0; i < p.desde.length; i++) {
				Tramo t = malla.tramos.get(i);
				Trozos trozos = this.clases.get(t.clase());
				if (trozos == null) {
					this.clases.put(t.clase(), trozos = new Trozos());
				}
				trozos.poner(p.desde[i], t.vertices());
			}
		}

		Grupo cerrar() {
			this.memoria = this.almacen.memoria;
			this.almacen.visto = Mallas.ahora();
			if (this.propio) {
				Vector3f mueve = new Vector3f((float) (this.almacen.x - this.ojo.x), (float) (this.almacen.y - this.ojo.y), (float) (this.almacen.z - this.ojo.z));
				GpuBufferSlice sitio = sitio(mueve, new Matrix4f());
				this.clases.forEach((clase, trozos) -> {
					indices(trozos.juntar());
					trozos.clase = propia(clase.prepare(), sitio);
				});
				this.sueltas.forEach((clase, piezas) -> {
					GpuBufferSlice[] sitios = sitios(piezas, true);
					this.listas.add(new Sueltas(propia(clase.prepare(), sitios[0]), piezas, sitios));
				});
				return this;
			}
			Matrix4fStack pila = RenderSystem.getModelViewStack();
			pila.pushMatrix();
			if (this.sol != null) {
				pila.mul(this.sol);
			}
			pila.translate((float) (this.almacen.x - this.ojo.x), (float) (this.almacen.y - this.ojo.y), (float) (this.almacen.z - this.ojo.z));
			this.clases.forEach((clase, trozos) -> {
				indices(trozos.juntar());
				trozos.clase = clase.prepare();
			});
			pila.popMatrix();
			this.sueltas.forEach((clase, piezas) -> {
				// Su giro ya cuenta con el sol.
				GpuBufferSlice[] sitios = sitios(piezas, false);
				pila.pushMatrix();
				pila.mul(piezas.getFirst().giro);
				this.listas.add(new Sueltas(clase.prepare(), piezas, sitios));
				pila.popMatrix();
			});
			return this;
		}

		private static void indices(int vertices) {
			RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS).getBuffer(vertices / 4 * 6);
		}

		/** Lo que el programa propio necesita saber: cuánto mover y, en el sitio de la textura, que aquí no se usa, cómo girar. */
		private static GpuBufferSlice sitio(Vector3f mueve, Matrix4f giro) {
			return RenderSystem.getDynamicUniforms().writeTransform(RenderSystem.getModelViewMatrixCopy(), BLANCO, mueve, giro);
		}

		/** Dónde va cada una, en un solo viaje a la gráfica. */
		private static GpuBufferSlice[] sitios(List<Suelta> piezas, boolean propio) {
			Matrix4f vista = RenderSystem.getModelViewMatrixCopy();
			DynamicGpuData.Transform[] todos = new DynamicGpuData.Transform[piezas.size()];
			int mayor = 0;
			for (int i = 0; i < todos.length; i++) {
				Suelta p = piezas.get(i);
				mayor = Math.max(mayor, p.vertices);
				todos[i] = propio ? new DynamicGpuData.Transform(vista, BLANCO, QUIETO, p.giro) : new DynamicGpuData.Transform(vista.mul(p.giro, new Matrix4f()), BLANCO, QUIETO, IGUAL);
			}
			indices(mayor);
			return RenderSystem.getDynamicUniforms().writeTransforms(todos);
		}

		private static PreparedRenderType propia(PreparedRenderType p, GpuBufferSlice sitio) {
			return new PreparedRenderType(p.name(), PROGRAMA, null, sitio, p.scissorState(), p.textures());
		}

		public void dibujar(RenderPass pasada) {
			this.clases.values().forEach(t -> this.dibujar(t, pasada));
			for (Sueltas s : this.listas) {
				this.empezar(s.clase, s.piezas.getFirst().desde, s.piezas.getFirst().vertices, pasada);
				for (int i = 1; i < s.sitios.length; i++) {
					Suelta p = s.piezas.get(i);
					pasada.setUniform("DynamicTransforms", s.sitios[i]);
					pasada.drawIndexed(p.vertices / 4 * 6, 1, 0, p.desde, 0);
				}
			}
		}

		/** La primera deja puesto todo lo demás: textura, programa y memoria. */
		private void empezar(PreparedRenderType clase, int desde, int vertices, RenderPass pasada) {
			clase.drawFromBuffer(new StagedVertexBuffer.ExecuteInfo(this.memoria, null, RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS).type(), desde, 0, vertices / 4 * 6, PrimitiveTopology.QUADS), pasada);
		}

		private void dibujar(Trozos t, RenderPass pasada) {
			this.empezar(t.clase, (int) (t.lista[0] >> 32), (int) t.lista[0], pasada);
			int quedan = t.cuantos - 1;
			if (quedan > 1 && quedan <= 1024 && RenderSystem.getDevice().getDeviceInfo().features().multiDrawDirectSeparate()) {
				// Las demás, en una sola orden. Vulkan no sabe.
				try (MemoryStack pila = MemoryStack.stackPush()) {
					IntBuffer cuantos = pila.mallocInt(quedan), desde = pila.mallocInt(quedan);
					for (int i = 1; i < t.cuantos; i++) {
						cuantos.put((int) t.lista[i] / 4 * 6);
						desde.put((int) (t.lista[i] >> 32));
					}
					pasada.multiDrawIndexed(pila.callocPointer(quedan), cuantos.flip(), desde.flip(), quedan);
				}
				return;
			}
			for (int i = 1; i < t.cuantos; i++) {
				pasada.drawIndexed((int) t.lista[i] / 4 * 6, 1, 0, (int) (t.lista[i] >> 32), 0);
			}
		}
	}
}
