package gg.calvos.craft.cliente;

import com.mojang.blaze3d.platform.NativeImage;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.Boceto;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.util.Util;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Vector3fc;

/**
 * La ciudad vista desde el aire, un poco desde el sur: el suelo, los tejados y las fachadas, bloque a bloque, con los colores de sus texturas y las sombras de la mañana.
 * Se dibuja en segundo plano la primera vez que hace falta, con lo mismo con lo que se construye la ciudad, y se guarda mientras no se cierre el juego.
 */
final class DesdeElAire {
	/** Los puntos que mide un bloque en el dibujo, de lado y de alto. */
	private static final int LADO = 2, ALTO = 1;
	/** Lo que se dibuja, en bloques: la ciudad y un poco de lo que la rodea. En chunks enteros. */
	private static final int OESTE = -240, ESTE = 240, NORTE = -352, SUR = 512;
	/** Cuántos puntos del grande hace cada uno del pequeño. */
	private static final int MENOS = 8;
	private static final int ANCHO = (ESTE - OESTE) * LADO;
	private static final Identifier GRANDE = Identifier.fromNamespaceAndPath(CalvosCraft.ID, "ciudad_desde_el_aire"), CHICO = Identifier.fromNamespaceAndPath(CalvosCraft.ID, "ciudad_desde_el_aire_chica");

	private static boolean pedido, listo;
	/** Lo que mide de alto, y la altura más alta de la ciudad. */
	private static int alto, techo;

	private DesdeElAire() {
	}

	/** @return si ya se puede ver. La primera vez lo pide. */
	static boolean hay() {
		if (!pedido) {
			pedido = true;
			Minecraft mc = Minecraft.getInstance();
			Util.backgroundExecutor().execute(() -> {
				try {
					Boceto.Copia c = new Boceto.Copia();
					int[] puntos = dibujar(c, colores(mc, c.paleta()));
					int filas = puntos.length / ANCHO;
					NativeImage grande = imagen(puntos, ANCHO, filas), chico = imagen(menos(puntos, filas), ANCHO / MENOS, filas / MENOS);
					mc.execute(() -> {
						mc.getTextureManager().register(GRANDE, new DynamicTexture(GRANDE::toString, grande));
						mc.getTextureManager().register(CHICO, new DynamicTexture(CHICO::toString, chico));
						alto = filas;
						techo = c.base() + c.alto();
						listo = true;
					});
				} catch (RuntimeException e) {
					CalvosCraft.LOG.warn("No se ha podido dibujar la ciudad desde el aire", e);
				}
			});
		}
		return listo;
	}

	// ---- Los colores ----

	/** Cómo se ve un bloque: los cuatro cuartos de arriba, las dos mitades del lado sur y qué cuartos ocupa. */
	private record Aspecto(int[] arriba, int[] lado, int cuartos, int alto, boolean tapa, boolean sombra, int alfa) {
	}

	private static Aspecto[] colores(Minecraft mc, BlockState[] paleta) {
		Map<Identifier, int[]> texturas = new HashMap<>();
		Aspecto[] r = new Aspecto[paleta.length];
		for (int i = 0; i < r.length; i++) {
			r[i] = paleta[i] == null ? null : aspecto(mc, paleta[i], texturas);
		}
		return r;
	}

	private static Aspecto aspecto(Minecraft mc, BlockState s, Map<Identifier, int[]> texturas) {
		if (s.isAir() || s.is(Blocks.BARRIER) || s.is(Blocks.LIGHT) || !BuiltInRegistries.BLOCK.getKey(s.getBlock()).getNamespace().equals("minecraft")) {
			return null;
		}
		if (s.getBlock() instanceof LiquidBlock) {
			int c = s.is(Blocks.LAVA) ? 0xFFE8681C : 0xFF3F74D2;
			int[] q = {c, c, c, c};
			return new Aspecto(q, q, 15, ALTO, false, false, s.is(Blocks.LAVA) ? 255 : 196);
		}
		List<BlockStateModelPart> partes = new ArrayList<>();
		mc.getModelManager().getBlockStateModelSet().get(s).collectParts(RandomSource.create(7), partes);
		BakedQuad arriba = cara(partes, Direction.UP), lado = cara(partes, Direction.SOUTH);
		VoxelShape forma = s.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
		int mapa = s.getMapColor(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).col;
		if (arriba == null && lado == null && (mapa == 0 || forma.isEmpty())) {
			return null;
		}
		int[] a = puntos(mc, s, arriba == null ? lado : arriba, texturas, mapa), b = puntos(mc, s, lado == null ? arriba : lado, texturas, mapa);
		AABB m = forma.isEmpty() ? new AABB(.3, 0, .3, .7, .5, .7) : forma.bounds();
		int cuartos = 0;
		for (int k = 0; k < 4; k++) {
			double x = (k & 1) * .5, z = (k >> 1) * .5;
			if ((Math.min(m.maxX, x + .5) - Math.max(m.minX, x)) * (Math.min(m.maxZ, z + .5) - Math.max(m.minZ, z)) > .1 && m.maxX > x && m.minX < x + .5 && m.maxZ > z && m.minZ < z + .5) {
				cuartos |= 1 << k;
			}
		}
		if (arriba == null || cuartos == 0) { // Flores, hierba y demás: un punto.
			cuartos = 1;
		}
		int lleno = (ARGB.alpha(a[0]) + ARGB.alpha(a[1]) + ARGB.alpha(a[2]) + ARGB.alpha(a[3])) / 4;
		boolean tapa = s.isSolidRender(), hojas = !tapa && lleno > 130;
		return new Aspecto(a, new int[] {mezcla(b[0], b[2]), mezcla(b[1], b[3])}, cuartos, m.maxY > .55 ? ALTO : 0, tapa, tapa || hojas && cuartos == 15 && m.maxY > .9, tapa || hojas || cuartos != 15 ? 255 : Math.max(84, lleno));
	}

	/** La más grande de las que miran hacia ahí. */
	private static BakedQuad cara(List<BlockStateModelPart> partes, Direction d) {
		BakedQuad mejor = null;
		float mide = 0;
		for (BlockStateModelPart p : partes) {
			for (Direction de : new Direction[] {d, null}) {
				for (BakedQuad q : p.getQuads(de)) {
					if (q.direction() == d) {
						Vector3fc uno = q.position0(), otro = q.position2();
						float suyo = d == Direction.UP ? Math.abs((uno.x() - otro.x()) * (uno.z() - otro.z())) : Math.abs((uno.x() - otro.x()) * (uno.y() - otro.y()));
						if (mejor == null || suyo > mide) {
							mejor = q;
							mide = suyo;
						}
					}
				}
			}
		}
		return mejor;
	}

	/** El color de cada cuarto de esa cara; en la opacidad, lo llena que está. */
	private static int[] puntos(Minecraft mc, BlockState s, BakedQuad q, Map<Identifier, int[]> texturas, int mapa) {
		if (q == null) {
			int c = 0xFF000000 | mapa;
			return new int[] {c, c, c, c};
		}
		int[] t = texturas.computeIfAbsent(q.materialInfo().sprite().contents().name(), n -> cuartos(mc, n, mapa)).clone();
		BlockTintSource tinte = q.materialInfo().isTinted() ? mc.getBlockColors().getTintSource(s, q.materialInfo().tintIndex()) : null;
		if (tinte != null) {
			int c = 0xFF000000 | tinte.color(s);
			for (int k = 0; k < 4; k++) {
				t[k] = ARGB.multiply(t[k], c);
			}
		}
		return t;
	}

	private static int[] cuartos(Minecraft mc, Identifier cual, int mapa) {
		int[] r = new int[4];
		Arrays.fill(r, 0xFF000000 | mapa);
		Resource f = mc.getResourceManager().getResource(cual.withPath(t -> "textures/" + t + ".png")).orElse(null);
		if (f == null) {
			return r;
		}
		try (InputStream e = f.open(); NativeImage i = NativeImage.read(e)) {
			int lado = Math.min(i.getWidth(), i.getHeight()), medio = lado / 2;
			for (int k = 0; k < 4; k++) {
				long rojo = 0, verde = 0, azul = 0, lleno = 0;
				for (int y = 0; y < medio; y++) {
					for (int x = 0; x < medio; x++) {
						int c = i.getPixel((k & 1) * medio + x, (k >> 1) * medio + y), a = ARGB.alpha(c);
						rojo += (long) a * ARGB.red(c);
						verde += (long) a * ARGB.green(c);
						azul += (long) a * ARGB.blue(c);
						lleno += a;
					}
				}
				r[k] = lleno == 0 ? mapa & 0xFFFFFF : ARGB.color((int) (lleno / Math.max(1, medio * medio)), (int) (rojo / lleno), (int) (verde / lleno), (int) (azul / lleno));
			}
			// Un cuarto sin nada coge el color de otro.
			for (int k = 0; k < 4; k++) {
				if (ARGB.alpha(r[k]) == 0) {
					r[k] = Arrays.stream(r).filter(c -> ARGB.alpha(c) > 0).findFirst().orElse(0xFF000000 | mapa);
				}
			}
		} catch (IOException e) {
			CalvosCraft.LOG.warn("No se ha podido leer {}", cual, e);
		}
		return r;
	}

	private static int mezcla(int a, int b) {
		return ARGB.srgbLerp(.5F, a, b);
	}

	// ---- El dibujo ----

	private static int[] dibujar(Boceto.Copia c, Aspecto[] q) {
		int ancho = ESTE - OESTE, largo = SUR - NORTE, altos = c.alto();
		// Hasta dónde llega lo macizo en cada columna: es lo que da sombra.
		short[] cima = new short[ancho * largo];
		recorrer((cx, cz) -> {
			short[] a = c.chunk(cx, cz);
			for (int n = 0; n < 256; n++) {
				int y = altos - 1;
				while (y > 0 && !(q[a[(y << 8) + n]] != null && q[a[(y << 8) + n]].sombra)) {
					y--;
				}
				cima[((cz << 4) + (n >> 4) - NORTE) * ancho + (cx << 4) + (n & 15) - OESTE] = (short) y;
			}
		});
		int[] r = new int[ancho * LADO * (largo * LADO + altos * ALTO)];
		recorrer((cx, cz) -> {
			short[] a = c.chunk(cx, cz);
			for (int z = 0; z < 16; z++) { // De lejos a cerca y de abajo arriba: lo que está delante tapa lo demás.
				for (int y = 0; y < altos; y++) {
					for (int x = 0; x < 16; x++) {
						int n = (y << 8) + (z << 4) + x;
						Aspecto b = q[a[n]];
						if (b == null) {
							continue;
						}
						Aspecto sobre = y + 1 < altos ? q[a[n + 256]] : null, delante = z < 15 ? q[a[n + 16]] : null;
						boolean arriba = sobre == null || !sobre.tapa, lado = b.alto > 0 && (delante == null || !delante.tapa);
						if (arriba || lado) {
							bloque(r, ancho, cima, b, (cx << 4) + x - OESTE, (cz << 4) + z - NORTE, y, altos, arriba, lado);
						}
					}
				}
			}
		});
		return r;
	}

	private interface Chunk {
		void en(int cx, int cz);
	}

	private static void recorrer(Chunk que) {
		for (int cx = OESTE >> 4; cx < ESTE >> 4; cx++) {
			for (int cz = NORTE >> 4; cz < SUR >> 4; cz++) {
				que.en(cx, cz);
			}
		}
	}

	private static void bloque(int[] r, int ancho, short[] cima, Aspecto b, int x, int z, int y, int altos, boolean arriba, boolean lado) {
		int columna = z * ancho + x, px = x * LADO, py = z * LADO + (altos - 1 - y) * ALTO + ALTO - b.alto;
		// Lo alto, un poco más claro.
		float luz = Mth.clamp(.96F + (y - 20) * .004F, .9F, 1.12F), sol = cima[columna] > y ? .56F : alSol(cima, ancho, x, z, y) ? 1 : .68F;
		if (arriba) {
			for (int k = 0; k < 4; k++) {
				if ((b.cuartos >> k & 1) == 0) {
					continue;
				}
				int dx = k & 1, dz = k >> 1;
				float rincon = 1;
				if (mas(cima, ancho, x + 2 * dx - 1, z, y)) {
					rincon *= .88F;
				}
				if (mas(cima, ancho, x, z + 2 * dz - 1, y)) {
					rincon *= .88F;
				}
				poner(r, (py + dz) * ancho * LADO + px + dx, b.arriba[k], luz * sol * rincon, b.alfa);
			}
		}
		if (lado) {
			for (int dx = 0; dx < LADO; dx++) {
				if ((b.cuartos >> dx & 5) != 0) {
					poner(r, (py + LADO) * ancho * LADO + px + dx, b.lado[dx], luz * (sol < .6F ? .5F : .74F), b.alfa);
				}
			}
		}
	}

	/** Si junto a esa columna hay algo más alto. */
	private static boolean mas(short[] cima, int ancho, int x, int z, int y) {
		return x >= 0 && x < ancho && z >= 0 && z < SUR - NORTE && cima[z * ancho + x] > y;
	}

	/** El sol viene del oeste, algo del norte, a media altura. */
	private static boolean alSol(short[] cima, int ancho, int x, int z, int y) {
		for (int k = 1; k <= 22; k++) {
			if (mas(cima, ancho, x - k, z - k / 2, y + k)) {
				return false;
			}
		}
		return true;
	}

	private static void poner(int[] r, int donde, int color, float luz, int alfa) {
		int c = ARGB.color(255, Math.min(255, Math.round(ARGB.red(color) * luz)), Math.min(255, Math.round(ARGB.green(color) * luz)), Math.min(255, Math.round(ARGB.blue(color) * luz)));
		r[donde] = alfa >= 255 || r[donde] == 0 ? c : ARGB.srgbLerp(alfa / 255F, r[donde], c);
	}

	/** El mismo, mucho más pequeño: cada punto, la media de los suyos. */
	private static int[] menos(int[] grande, int filas) {
		int w = ANCHO / MENOS, h = filas / MENOS;
		int[] r = new int[w * h];
		for (int y = 0; y < h; y++) {
			for (int x = 0; x < w; x++) {
				int rojo = 0, verde = 0, azul = 0, n = 0;
				for (int k = 0; k < MENOS * MENOS; k++) {
					int c = grande[(y * MENOS + k / MENOS) * ANCHO + x * MENOS + k % MENOS];
					if (c != 0) {
						rojo += ARGB.red(c);
						verde += ARGB.green(c);
						azul += ARGB.blue(c);
						n++;
					}
				}
				r[y * w + x] = n == 0 ? 0 : ARGB.color(255, rojo / n, verde / n, azul / n);
			}
		}
		return r;
	}

	private static NativeImage imagen(int[] puntos, int w, int h) {
		NativeImage i = new NativeImage(w, h, false);
		for (int n = 0; n < w * h; n++) {
			i.setPixel(n % w, n / w, puntos[n]);
		}
		return i;
	}

	// ---- Lo que se ve ----

	/** Lo más que se puede acercar el borde del dibujo al del hueco, para que no se vea lo que hay fuera. */
	private static float dentro(float centro, float medio, float total) {
		return total <= 2 * medio ? total / 2 : Mth.clamp(centro, medio, total - medio);
	}

	/** Un sitio de la ciudad, en puntos del dibujo. */
	static float u(float x) {
		return (x - OESTE) * LADO;
	}

	static float v(float y, float z) {
		return (z - NORTE) * LADO + (techo - y) * ALTO;
	}

	/** Desde dónde se mira: el punto del dibujo que queda en el centro y cuánto mide cada uno en la pantalla, en unidades del Pintor. */
	record Vista(float u, float v, float zoom) {
		/** La que enseña ese hueco sin salirse del dibujo. */
		Vista en(float w, float h) {
			return new Vista(dentro(this.u, w / 2 / this.zoom, ANCHO), dentro(this.v, h / 2 / this.zoom, alto), this.zoom);
		}

		/** Dónde cae un punto del dibujo, desde el centro del hueco. */
		float x(float u) {
			return (u - this.u) * this.zoom;
		}

		float y(float v) {
			return (v - this.v) * this.zoom;
		}
	}

	/** La ciudad en ese hueco, que ya está recortado. */
	static void pintar(Pintor p, Vista q, float x, float y, float w, float h) {
		p.lamina(GRANDE, x + w / 2 + q.x(0), y + h / 2 + q.y(0), ANCHO, alto, q.zoom, 0xFFFFFFFF);
	}

	/** Lo ancho que queda el plano pequeño con ese alto. */
	static float ancho(float h) {
		return h * ANCHO / alto;
	}

	/** La ciudad entera. */
	static void entera(Pintor p, float x, float y, float h, int color) {
		p.lamina(CHICO, x, y, ANCHO / MENOS, alto / MENOS, h * MENOS / alto, color);
	}

	/** En la ciudad entera, dónde cae un punto del dibujo. */
	static float chico(float q, float h) {
		return q * h / alto;
	}
}
