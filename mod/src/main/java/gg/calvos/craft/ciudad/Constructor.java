package gg.calvos.craft.ciudad;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import gg.calvos.craft.juego.Carteles;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Levanta la ciudad chunk a chunk durante la generación del mundo.
 * Cada columna se decide solo con sus coordenadas, así que no importa en qué orden se generen los chunks.
 */
public final class Constructor {
	private static final int S = Plano.SUELO;
	private static final Map<String, BlockState> CACHE = new ConcurrentHashMap<>();
	private static final Logo LOGO = Logo.leer();
	private static final int LOGO_Z = -56;
	private static final int LOGO_Y = S + 13;
	private static final int BUSTO_Z = 36;
	private static final int PORTAL_X = 46;

	private final WorldGenLevel nivel;
	private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
	private int x;
	private int z;

	private Constructor(WorldGenLevel nivel) {
		this.nivel = nivel;
	}

	/** Chunks en los que la ciudad sustituye a árboles, menas y estructuras naturales. */
	public static boolean ocupa(ChunkPos c) {
		return Plano.radio(c.getMiddleBlockX(), c.getMiddleBlockZ()) < Plano.LLANO;
	}

	/** Margen para que ningún pueblo o mazmorra que nazca al lado meta un pie en la ciudad. */
	public static boolean cercaDeCiudad(ChunkPos c) {
		return Plano.radio(c.getMiddleBlockX(), c.getMiddleBlockZ()) < Plano.MEZCLA;
	}

	public static void construir(WorldGenLevel nivel, ChunkPos chunk) {
		Constructor c = new Constructor(nivel);
		for (int x = chunk.getMinBlockX(); x <= chunk.getMaxBlockX(); x++) {
			for (int z = chunk.getMinBlockZ(); z <= chunk.getMaxBlockZ(); z++) {
				c.x = x;
				c.z = z;
				c.columna();
			}
		}
		for (Plano.Parcela p : Plano.PARCELAS) {
			BlockPos cartel = p.cartel();
			if (chunk.contains(cartel)) {
				nivel.setBlock(cartel, bloque("dark_oak_sign[rotation=0]"), 2);
				Carteles.escribir(nivel, p, null);
			}
		}
		Hologramas.colocar(nivel, chunk);
	}

	public static BlockState bloque(String texto) {
		return CACHE.computeIfAbsent(texto, t -> {
			try {
				return BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK, "minecraft:" + t, false).blockState();
			} catch (CommandSyntaxException e) {
				throw new IllegalStateException("Bloque desconocido: " + t, e);
			}
		});
	}

	private void pon(int y, String b) {
		this.nivel.setBlock(this.pos.set(this.x, y, this.z), bloque(b), 2);
	}

	private void pila(int desde, int hasta, String b) {
		for (int y = desde; y <= hasta; y++) {
			this.pon(y, b);
		}
	}

	/** Ruido estable por coordenada, de 0 a 99. */
	private int azar(int sal) {
		long h = this.x * 341873128712L + this.z * 132897987541L + sal * 42317861L;
		h = (h ^ (h >>> 31)) * 0x9E3779B97F4A7C15L;
		return (int) ((h >>> 40) % 100);
	}

	private void columna() {
		int r = Plano.radio(this.x, this.z);
		if (r >= Plano.MURALLA + 2) {
			this.campo();
			return;
		}
		// Cimientos macizos: sin cuevas ni agua a ras de calle.
		for (int y = S - 8; y < S; y++) {
			this.pon(y, y < S - 3 ? "stone" : "dirt");
		}
		for (int y = S + 1; y < S + 60; y++) {
			if (!this.nivel.getBlockState(this.pos.set(this.x, y, this.z)).isAir()) {
				this.nivel.setBlock(this.pos, Blocks.AIR.defaultBlockState(), 2);
			}
		}
		if (r < Plano.PLAZA) {
			this.plaza();
		} else if (r < Plano.BORDE) {
			if (!Plano.enParcelaLocal(this.x, this.z)) {
				this.calle();
			} else if (Plano.parcelaEn(this.x, this.z) != null) {
				this.pon(S, "grass_block");
			} else {
				this.avenida();
			}
		} else {
			this.muralla(r);
		}
	}

	private void campo() {
		if (this.nivel.getBlockState(this.pos.set(this.x, S, this.z)).is(Blocks.GRASS_BLOCK) && this.nivel.isEmptyBlock(this.pos.set(this.x, S + 1, this.z))) {
			int n = this.azar(1);
			if (n < 14) {
				this.pon(S + 1, "short_grass");
			} else if (n < 16) {
				this.pon(S + 1, "dandelion");
			}
		}
	}

	/** Posición dentro del ancho de la calle (0-7) o -1 si la coordenada no cae en calle. */
	private static int carril(int c) {
		int a = Math.floorMod(c + Plano.CELDA / 2, Plano.CELDA);
		return a < 4 ? a + 4 : a >= 36 ? a - 36 : -1;
	}

	private void calle() {
		int cx = carril(this.x);
		int cz = carril(this.z);
		boolean aceraX = cx == 0 || cx == 7;
		boolean aceraZ = cz == 0 || cz == 7;
		if (cx >= 0 && cz >= 0) {
			if (aceraX && aceraZ) {
				this.pon(S, "polished_andesite");
				this.farola();
				return;
			}
			boolean centro = (cx == 3 || cx == 4) && (cz == 3 || cz == 4);
			this.pon(S, centro ? "chiseled_polished_blackstone" : this.empedrado());
			return;
		}
		boolean acera = cx >= 0 ? aceraX : aceraZ;
		int c = cx >= 0 ? cx : cz;
		int largo = cx >= 0 ? this.z : this.x;
		if (acera) {
			this.pon(S, "polished_andesite");
		} else if ((c == 3 || c == 4) && Math.floorMod(largo, 6) < 2) {
			this.pon(S, "yellow_terracotta");
		} else {
			this.pon(S, this.empedrado());
		}
	}

	private String empedrado() {
		int n = this.azar(2);
		return n < 72 ? "stone_bricks" : n < 86 ? "cracked_stone_bricks" : "cobblestone";
	}

	private void farola() {
		this.pon(S + 1, "polished_blackstone_wall");
		this.pila(S + 2, S + 4, "dark_oak_fence");
		this.pon(S + 5, "lantern");
	}

	/** Bulevar ajardinado que une la plaza con cada puerta. */
	private void avenida() {
		boolean nortesur = Math.abs(this.x) < Plano.CELDA / 2;
		int a = nortesur ? this.x : this.z;
		int largo = nortesur ? this.z : this.x;
		int lado = a < 0 ? -a - 1 : a;
		if (lado <= 5) {
			this.pon(S, lado == 5 ? "polished_blackstone_bricks" : (lado == 0 ? "smooth_sandstone" : this.empedrado()));
			return;
		}
		this.pon(S, "grass_block");
		int paso = Math.floorMod(largo, 16);
		if (lado == 7 && paso == 0) {
			this.farola();
		} else if (lado == 7 && paso >= 7 && paso <= 9) {
			String mira = nortesur ? (a < 0 ? "west" : "east") : (a < 0 ? "north" : "south");
			this.pon(S + 1, "dark_oak_stairs[facing=" + mira + "]");
		} else if (lado >= 9 && lado <= 14) {
			this.arbol(Math.abs(lado - 11), distanciaA(paso, 8));
		}
		if (lado >= 8 && this.nivel.isEmptyBlock(this.pos.set(this.x, S + 1, this.z))) {
			this.flores();
		}
	}

	private static int distanciaA(int paso, int centro) {
		return Math.abs(paso - centro);
	}

	private void arbol(int dx, int dz) {
		if (dx == 0 && dz == 0) {
			this.pila(S + 1, S + 5, "oak_log");
		}
		int d = dx * dx + dz * dz;
		for (int y = S + 5; y <= S + 9; y++) {
			int radio2 = y == S + 9 ? 2 : y == S + 5 ? 5 : 8;
			if (d <= radio2 && this.nivel.isEmptyBlock(this.pos.set(this.x, y, this.z))) {
				this.pon(y, this.azar(y) < 35 ? "flowering_azalea_leaves[persistent=true]" : "azalea_leaves[persistent=true]");
			}
		}
	}

	private void flores() {
		int n = this.azar(3);
		if (n < 18) {
			this.pon(S + 1, "short_grass");
		} else if (n < 23) {
			this.pon(S + 1, "dandelion");
		} else if (n < 26) {
			this.pon(S + 1, "oxeye_daisy");
		} else if (n < 28) {
			this.pon(S + 1, "orange_tulip");
		}
	}

	private void muralla(int r) {
		int e = r - Plano.BORDE;
		int ax = this.x < 0 ? -this.x - 1 : this.x;
		int az = this.z < 0 ? -this.z - 1 : this.z;
		int a = Math.min(ax, az);
		if (a < 6) {
			// Puerta: arco abierto con el paso empedrado.
			this.pon(S, a == 5 ? "polished_blackstone_bricks" : this.empedrado());
			if (e >= 1 && e <= 4) {
				this.pila(S + 9, S + 12, "stone_bricks");
				if (a >= 4) {
					this.pon(S + 8, "stone_bricks");
				}
				if (a == 5) {
					this.pon(S + 7, "stone_bricks");
				}
				this.pon(S + 11, "gold_block");
				if (e == 2 || e == 3) {
					this.pon(S + 13, "polished_blackstone_bricks");
				}
			}
			if (a == 0 && (e == 0 || e == 5)) {
				this.pon(S, "gilded_blackstone");
			}
			return;
		}
		boolean torre = a <= 12;
		int esquina = Math.min(ax, az) - (Plano.BORDE - 4);
		if (esquina >= 0) {
			torre = true;
		}
		this.pon(S, "stone_bricks");
		if (!torre && (e == 0 || e >= 5)) {
			this.pon(S, "coarse_dirt");
			return;
		}
		int alto = torre ? 17 : 8;
		boolean hueco = e >= 2 && e <= 3 && torre;
		for (int y = 1; y <= alto; y++) {
			String b = y <= 2 ? "deepslate_bricks" : y == alto - 1 ? "polished_blackstone_bricks" : this.azar(y) < 12 ? "cracked_stone_bricks" : "stone_bricks";
			if (torre && y == alto - 3) {
				b = hueco ? "ochre_froglight" : "gold_block";
			}
			this.pon(S + y, b);
		}
		int almena = ax > az ? this.z : this.x;
		boolean borde = torre || e == 1 || e == 4;
		if (borde && Math.floorMod(almena, 4) < 2) {
			this.pon(S + alto + 1, "stone_bricks");
		} else if (!torre && e == 2 && Math.floorMod(almena, 16) == 4) {
			this.pon(S + alto + 1, "lantern");
		}
	}

	private void plaza() {
		double cx = this.x + 0.5;
		double cz = this.z + 0.5;
		double r = Math.sqrt(cx * cx + cz * cz);
		if (r > 57) {
			this.jardinPlaza();
		} else {
			int sector = (int) Math.floor((Math.atan2(cz, cx) + Math.PI) / (Math.PI / 12));
			String b = sector % 2 == 0 ? "polished_andesite" : "smooth_stone";
			if (r < 5) {
				b = r < 2 ? "gold_block" : r < 4 ? "polished_blackstone" : "gilded_blackstone";
			} else if (Math.abs(r - 18) < 0.8 || Math.abs(r - 34) < 0.8) {
				b = "yellow_terracotta";
			} else if (Math.abs(r - 20) < 1.0 || Math.abs(r - 55) < 1.6) {
				b = "polished_blackstone_bricks";
			}
			this.pon(S, b);
			int grados = (int) Math.round(Math.toDegrees(Math.atan2(cz, cx)) / 30.0) * 30;
			double lx = 26 * Math.cos(Math.toRadians(grados));
			double lz = 26 * Math.sin(Math.toRadians(grados));
			if (this.x == (int) Math.floor(lx) && this.z == (int) Math.floor(lz) && grados % 90 != 0) {
				this.farola();
			}
		}
		this.muralLogo();
		this.busto();
		this.portal(-1, "yellow_stained_glass");
		this.portal(1, "purple_stained_glass");
	}

	private void jardinPlaza() {
		int ax = this.x < 0 ? -this.x - 1 : this.x;
		int az = this.z < 0 ? -this.z - 1 : this.z;
		// Las cuatro entradas a la plaza siguen empedradas.
		if (Math.min(ax, az) <= 5) {
			this.pon(S, this.empedrado());
			return;
		}
		this.pon(S, "grass_block");
		int dx = Math.abs(ax - 50);
		int dz = Math.abs(az - 50);
		if (dx <= 3 && dz <= 3) {
			this.arbol(dx, dz);
		}
		if (this.nivel.isEmptyBlock(this.pos.set(this.x, S + 1, this.z))) {
			this.flores();
		}
	}

	/** El logotipo oficial, píxel a bloque, sobre cuatro pilares al norte de la plaza. */
	private void muralLogo() {
		int col = this.x + LOGO.ancho() / 2;
		int fondo = this.z - LOGO_Z;
		if (col >= 0 && col < LOGO.ancho() && (fondo == 0 || fondo == -1)) {
			for (int fila = 0; fila < LOGO.filas().size(); fila++) {
				char p = LOGO.filas().get(fila).charAt(col);
				if (p != '.') {
					this.pon(LOGO_Y + LOGO.filas().size() - 1 - fila, fondo == 0 ? LOGO.bloques().get(p) : "polished_blackstone");
				}
			}
		}
		int ax = this.x < 0 ? -this.x - 1 : this.x;
		if ((ax >= 14 && ax <= 16 || ax >= 42 && ax <= 44) && fondo <= 0 && fondo >= -2) {
			for (int y = 1; y < LOGO_Y - S; y++) {
				this.pon(S + y, y <= 2 ? "polished_blackstone_bricks" : y == LOGO_Y - S - 2 ? "gold_block" : "stone_bricks");
			}
		}
	}

	private static double cuadrado(double v) {
		return v * v;
	}

	/** El guerrero del logo de Calvos Inc.: calvo, bigote, armadura y escudo de cristal, mirando al spawn. */
	private void busto() {
		int dx = this.x;
		int dz = this.z - BUSTO_Z;
		int adx = Math.abs(dx);
		double plano = dx * dx + dz * dz;
		if (plano <= 15.5 * 15.5) {
			// Fuente circular alrededor del pedestal.
			if (plano > 13.6 * 13.6) {
				this.pon(S + 1, "polished_blackstone_bricks");
			} else if (plano > 9.5 * 9.5) {
				this.pon(S, "sea_lantern");
				this.pon(S + 1, "water");
			} else {
				this.pila(S, S + 2, "polished_blackstone_bricks");
				if (plano > 8.4 * 8.4) {
					this.pon(S + 3, "gold_block");
				}
			}
		}
		int base = S + 3;
		// Peto y hombreras de plata.
		for (int y = 0; y <= 8; y++) {
			boolean pecho = cuadrado(dx / 8.0) + cuadrado(dz / 5.2) + cuadrado((y - 1) / 7.5) <= 1.0;
			boolean hombrera = cuadrado((adx - 8) / 3.6) + cuadrado(dz / 4.2) + cuadrado((y - 4) / 3.4) <= 1.0;
			if (hombrera) {
				this.pon(base + y, y >= 6 ? "smooth_quartz" : y == 3 ? "blue_concrete" : "iron_block");
			} else if (pecho) {
				boolean gema = dz < 0 && adx + Math.abs(y - 3) <= 2;
				this.pon(base + y, gema ? "diamond_block" : adx == 4 ? "light_gray_concrete" : "iron_block");
			}
		}
		if (plano <= 3.4 * 3.4) {
			this.pila(base + 5, base + 9, "white_terracotta");
		}
		int centro = base + 17;
		for (int y = -9; y <= 10; y++) {
			double ancho = y < -2 ? 7.2 - (-2 - y) * 0.35 : 7.6;
			double cabeza = cuadrado(dx / ancho) + cuadrado(dz / 7.6) + cuadrado(y / 10.2);
			if (cabeza > 1.0) {
				continue;
			}
			boolean cara = dz < 0;
			String b = "white_terracotta";
			if (y >= 5 && dx <= 5 && dx >= 2 && dz <= 0 && dz >= -5) {
				b = "smooth_quartz"; // el brillo de la calva
			}
			if (cara && y <= -5) {
				b = "black_concrete"; // barba
			}
			if (cara && y == -5 && adx <= 1) {
				b = "pink_terracotta"; // boca
			}
			if (cara && adx >= 2 && adx <= 4 && y == 1) {
				b = adx == 3 ? "blue_concrete" : "white_concrete"; // ojos
			}
			// Cejas en V, de enfadado.
			if (cara && adx >= 1 && adx <= 5 && y == (adx <= 2 ? 2 : 3)) {
				b = "black_concrete";
			}
			this.pon(centro + y, b);
		}
		if (adx == 8 && Math.abs(dz) <= 1) {
			this.pila(centro - 2, centro + 1, "white_terracotta");
		}
		if (adx <= 1 && dz == -8 || dx == 0 && dz == -9) {
			this.pila(centro - 2, centro - (dx == 0 ? 0 : 1), "white_terracotta");
		}
		// Bigotazo con las puntas hacia arriba.
		if (adx <= 7 && (dz == -8 && adx <= 5 || dz == -7 && adx >= 3 && adx <= 6 || dz == -6 && adx >= 5 || dz == -5 && adx >= 6)) {
			int punta = adx >= 6 ? 1 : 0;
			this.pila(centro - 4 + (adx >= 5 ? 1 : 0), centro - 3 + punta, "black_concrete");
		}
		this.escudo(dx + 11, dz, base);
		// Corona flotante: la del logo de CalvosCraft.
		double radio = Math.sqrt(plano);
		int corona = centro + 13;
		if (radio >= 4.6 && radio < 6.4) {
			double angulo = Math.toDegrees(Math.atan2(dz, dx)) + 360;
			double diente = Math.abs((angulo % 45) - 22.5) / 22.5;
			int alto = 2 + (int) Math.round(diente * 3);
			this.pila(corona, corona + alto, "gold_block");
			this.pon(corona, "raw_gold_block");
			if (alto == 5 && radio >= 5.4) {
				this.pon(corona + 2, "diamond_block");
			}
		}
	}

	/** Escudo de cristal con grietas, como el del logo. */
	private void escudo(int dx, int dz, int base) {
		if (dz != -8 && dz != -7 || Math.abs(dx) > 6) {
			return;
		}
		int adx = Math.abs(dx);
		for (int y = 0; y <= 17; y++) {
			double mitad = y >= 13 ? 6 - (y - 13) * 1.3 : 6.4 - Math.pow((13 - y) / 13.0, 2.2) * 6.4;
			if (adx > mitad) {
				continue;
			}
			String b;
			if (adx > mitad - 1.3 || y >= 16) {
				b = "iron_block";
			} else if (dz == -7) {
				b = "blue_concrete";
			} else {
				int d = adx + Math.abs(y - 9);
				b = d <= 1 ? "diamond_block" : adx == 0 || adx == Math.abs(y - 9) ? "white_concrete" : (dx + y) % 3 == 0 ? "light_blue_concrete" : "blue_ice";
			}
			this.pon(base + y, b);
		}
	}

	/** Portales de la plaza: oeste = tu parcela, este = mundo salvaje. */
	private void portal(int lado, String cristal) {
		int d = Math.abs(this.x - lado * PORTAL_X);
		int a = this.z < 0 ? -this.z - 1 : this.z;
		if (d > 3 || a > 7 || Integer.signum(this.x) != lado) {
			return;
		}
		this.pon(S, "polished_blackstone_bricks");
		if (d <= 1 && a >= 3 && a <= 4) {
			for (int y = 1; y <= 7; y++) {
				this.pon(S + y, y == 1 || y == 7 ? "gold_block" : "crying_obsidian");
			}
		}
		if (d <= 1 && a <= 2) {
			this.pila(S + 7, S + 8, "crying_obsidian");
			this.pon(S, "gold_block");
			if (a == 0) {
				this.pon(S + 9, "gold_block");
			}
		}
		if (d == 0 && a <= 2) {
			this.pon(S + 6, cristal);
		}
		if (d <= 1 && a == 5) {
			this.pon(S + 1, "polished_blackstone_wall");
			this.pon(S + 2, "lantern");
		}
	}

	/** Lado del portal en el que está el jugador: -1 parcela, 1 salvaje, 0 ninguno. */
	public static int portalEn(double x, double y, double z) {
		if (Math.abs(z) < 3 && y >= S && y < S + 6 && Math.abs(Math.abs(x - 0.5) - PORTAL_X) < 1.0) {
			return x < 0 ? -1 : 1;
		}
		return 0;
	}

	public static BlockPos centroPortal(int lado) {
		return new BlockPos(lado * PORTAL_X, S + 1, 0);
	}

	private record Logo(Map<Character, String> bloques, List<String> filas) {
		int ancho() {
			return this.filas.getFirst().length();
		}

		static Logo leer() {
			Map<Character, String> bloques = new HashMap<>();
			List<String> filas = new ArrayList<>();
			try (BufferedReader r = new BufferedReader(
				new InputStreamReader(Constructor.class.getResourceAsStream("/calvoscraft/logo_bloques.txt"), StandardCharsets.UTF_8)
			)) {
				String l;
				boolean dibujo = false;
				while ((l = r.readLine()) != null) {
					if (l.equals("---")) {
						dibujo = true;
					} else if (dibujo) {
						filas.add(l);
					} else {
						bloques.put(l.charAt(0), l.substring(l.indexOf(':') + 1));
					}
				}
			} catch (IOException e) {
				throw new UncheckedIOException(e);
			}
			return new Logo(bloques, filas);
		}
	}
}
