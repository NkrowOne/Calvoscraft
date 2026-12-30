package gg.calvos.craft.ciudad;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.VegetationBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * El campo que se ve al salir de la ciudad: el camino que une las puertas, las arboledas, las lagunas, las praderas y las rocas.
 *
 * En un mundo nuevo ya sale así del dibujo. En los que ya existían, el terreno de fuera es el suyo, con sus montes: aquí se lleva el dibujo
 * a ese relieve. En los dos casos se sigue plantando más allá, hasta donde acaba la franja en la que los jugadores no pueden construir.
 * Lo que se cambia queda apuntado en {@link Contorno}, que es quien lo pone.
 */
final class Alrededores {
	/** Cuánto se suaviza el terreno a cada lado del camino. */
	private static final int TALUD = 5;
	private static final int VUELTAS = 160;
	/** Hasta dónde sube lo que no es un árbol: rocas, bancos, faroles. */
	private static final int ENSERES = 7;
	/** Más allá del dibujo, un árbol como mucho en cada cuadro de este lado. */
	private static final int CUADRO = 6;
	/** Pasos de hoja en hoja desde el tronco: más lejos, la hoja era de un árbol que ya no está. */
	private static final int COPA = 6;
	private static final int ALTURA_DE_ABETOS = 92;
	private static final Set<Block> TIERRAS = Set.of(Blocks.GRASS_BLOCK, Blocks.DIRT, Blocks.PODZOL, Blocks.MOSS_BLOCK, Blocks.COARSE_DIRT, Blocks.DIRT_PATH);
	private static final Set<Block> ROCAS = Set.of(Blocks.STONE, Blocks.ANDESITE, Blocks.TUFF, Blocks.MOSSY_COBBLESTONE);
	private static final Set<Block> ORILLAS = Set.of(Blocks.SAND, Blocks.GRAVEL, Blocks.MOSS_BLOCK);
	private static final Block[] FLORES = {Blocks.OXEYE_DAISY, Blocks.CORNFLOWER, Blocks.POPPY, Blocks.ALLIUM, Blocks.AZURE_BLUET, Blocks.DANDELION};
	private static final String[][] BOSQUES = {{"roble", "florido"}, {"abedul", "roble"}, {"abeto"}, {"otono", "chopo"}, {"cerezo", "florido"}, {"roble", "abedul"}};

	/** Un árbol de muestra: sus bloques, contados desde el pie. */
	private record Muestra(String clase, int alto, int[] sitios, BlockState[] bloques) {
	}

	private final Contorno campo;
	private final List<Muestra> muestras = new ArrayList<>();
	private final JsonObject datos = Boceto.json("alrededores.json");
	/** Altura final del suelo en cada columna del dibujo de fuera, o 0. */
	private final int[] suelo;
	/** Orilla o fondo de una laguna que en este terreno no cabe. */
	private final boolean[] seco;

	Alrededores(Contorno campo) {
		this.campo = campo;
		this.suelo = new int[campo.ajeno.length];
		this.seco = new boolean[campo.ajeno.length];
		BlockState[] estados = this.datos.getAsJsonArray("estados").asList().stream().map(e -> Boceto.bloque(e.getAsString())).toArray(BlockState[]::new);
		for (JsonElement e : this.datos.getAsJsonArray("muestras")) {
			JsonObject o = e.getAsJsonObject();
			int[] v = numeros(o.getAsJsonArray("bloques"));
			int[] sitios = new int[v.length / 4 * 3];
			BlockState[] bloques = new BlockState[v.length / 4];
			for (int i = 0; i < bloques.length; i++) {
				System.arraycopy(v, 4 * i, sitios, 3 * i, 3);
				bloques[i] = estados[v[4 * i + 3]];
			}
			this.muestras.add(new Muestra(o.get("clase").getAsString(), o.get("alto").getAsInt(), sitios, bloques));
		}
	}

	private static int[] numeros(JsonArray a) {
		return a.asList().stream().mapToInt(JsonElement::getAsInt).toArray();
	}

	/** Las columnas de fuera de la muralla que tienen dibujo y se pueden cambiar. */
	private boolean dibujada(int x, int z) {
		return Boceto.cubre(x, z) && this.campo.libre(x, z);
	}

	@FunctionalInterface
	private interface Columna {
		void ver(int x, int z, int i);
	}

	private void recorrer(Columna f) {
		for (int x = this.campo.x0 + 1; x < this.campo.x0 + this.campo.ancho - 1; x++) {
			for (int z = this.campo.z0 + 1; z < this.campo.z0 + this.campo.largo - 1; z++) {
				if (this.dibujada(x, z)) {
					f.ver(x, z, this.campo.columna(x, z));
				}
			}
		}
	}

	// --- El dibujo de fuera -------------------------------------------------------------------------------

	/** Altura del suelo en el dibujo, sin contar las rocas. */
	private static int cota(int x, int z) {
		int y = Plano.SUELO;
		while (TIERRAS.contains(Boceto.en(x, y + 1, z).getBlock()) && TIERRAS.contains(Boceto.en(x, y, z).getBlock())) {
			y++;
		}
		return y;
	}

	/** El camino, las losas de las puertas y las rotondas. */
	private static boolean firme(int x, int z) {
		BlockState b = Boceto.en(x, Plano.SUELO, z);
		return !b.isAir() && !b.is(Blocks.GRASS_BLOCK) && !b.is(Blocks.DIRT) && !b.is(Blocks.PODZOL) && !ORILLAS.contains(b.getBlock()) && !ROCAS.contains(b.getBlock()) && b.getFluidState().isEmpty();
	}

	/** Donde sigue la nieve que hubiera: ni en el camino, ni en las lagunas, ni bajo las rocas. */
	private boolean nieve(int x, int z) {
		BlockState b = Boceto.en(x, Plano.SUELO, z);
		return this.campo.nevado[this.campo.columna(x, z)] && (b.is(Blocks.GRASS_BLOCK) || b.is(Blocks.DIRT) || b.is(Blocks.PODZOL));
	}

	/** Quita lo que crecía donde ahora va el dibujo: los árboles que tenían ahí el pie, con toda su copa, y las plantas. */
	void limpiar() {
		Contorno c = this.campo;
		Contorno.Vistos vistos = c.new Vistos();
		c.recorrer((x, y, z, b) -> {
			if (b != Contorno.TRONCO || !vistos.ver(x, y, z)) {
				return;
			}
			Contorno.Pila p = new Contorno.Pila();
			p.meter(x, y, z);
			c.extender(p, vistos, v -> v == Contorno.TRONCO, true, Contorno.BAJO);
			int pie = 0;
			boolean deOtro = false;
			for (int i = 0; i < p.n; i += 3) {
				pie = p.v[i + 1] < p.v[pie + 1] ? i : pie;
				deOtro |= c.ajeno[c.columna(p.v[i], p.v[i + 2])];
			}
			if (!deOtro && this.dibujada(p.v[pie], p.v[pie + 2])) {
				c.quitar(p);
			}
		});
		// Las hojas que se quedan son las que aún tienen un tronco cerca.
		Contorno.Vistos vivas = c.new Vistos();
		Contorno.Pila p = new Contorno.Pila();
		c.recorrer((x, y, z, b) -> {
			if (b == Contorno.TRONCO && c.queda(x, y, z) == Contorno.TRONCO && vivas.ver(x, y, z)) {
				p.meter(x, y, z);
			}
		});
		int desde = 0;
		for (int paso = 0; paso < COPA; paso++) {
			int hasta = p.n;
			for (int i = desde; i < hasta; i += 3) {
				for (int[] d : Contorno.SEIS) {
					c.probar(p, vivas, v -> v == Contorno.HOJAS, p.v[i] + d[0], p.v[i + 1] + d[1], p.v[i + 2] + d[2], Contorno.BAJO);
				}
			}
			desde = hasta;
		}
		c.recorrer((x, y, z, b) -> {
			if (b == Contorno.HOJAS && c.libre(x, z) && (Boceto.cubre(x, z) || Boceto.cubre(x - COPA, z) || Boceto.cubre(x + COPA, z) || Boceto.cubre(x, z - COPA) || Boceto.cubre(x, z + COPA)) && vivas.ver(x, y, z)
				|| b == Contorno.PLANTA && this.dibujada(x, z) && !this.nieve(x, z)) {
				c.poner(x, y, z, Contorno.NADA);
			}
		});
	}

	/** El suelo: llano de lado a lado del camino, con las laderas tendidas a los dos lados, y las lomas del dibujo. */
	void allanar() {
		Contorno c = this.campo;
		int[] habia = new int[this.suelo.length];
		for (int x = c.x0; x < c.x0 + c.ancho; x++) {
			for (int z = c.z0; z < c.z0 + c.largo; z++) {
				habia[c.columna(x, z)] = Plano.enCiudad(x, z) ? Plano.SUELO : c.suelo(x, z);
			}
		}
		boolean[] fijo = new boolean[this.suelo.length];
		float[] h = new float[this.suelo.length];
		for (int i = 0; i < h.length; i++) {
			h[i] = habia[i];
		}
		this.recorrer((x, z, i) -> fijo[i] = habia[i] > 0 && firme(x, z));
		// Las lagunas solo caben donde el terreno es llano.
		int[] charcos = numeros(this.datos.getAsJsonArray("charcos"));
		for (int n = 0; n < charcos.length; n += 3) {
			boolean cabe = true;
			for (int pasada = 0; pasada < 2; pasada++) {
				for (int dx = -charcos[n + 2]; dx <= charcos[n + 2]; dx++) {
					for (int dz = -charcos[n + 2]; dz <= charcos[n + 2]; dz++) {
						int x = charcos[n] + dx, z = charcos[n + 1] + dz;
						BlockState b = Boceto.cubre(x, z) ? Boceto.en(x, Plano.SUELO, z) : Blocks.GRASS_BLOCK.defaultBlockState();
						boolean suyo = b.isAir() || !b.getFluidState().isEmpty() || b.is(Blocks.LILY_PAD) || ORILLAS.contains(b.getBlock());
						if (!suyo) {
							continue;
						}
						if (pasada == 0) {
							cabe &= this.dibujada(x, z) && Math.abs(habia[c.columna(x, z)] - Plano.SUELO) <= 1;
						} else if (c.dentro(x, z)) {
							fijo[c.columna(x, z)] = cabe && habia[c.columna(x, z)] > 0;
							this.seco[c.columna(x, z)] = !cabe;
						}
					}
				}
			}
		}
		// El camino sigue la ladera poco a poco, sin escalones de lado a lado.
		this.recorrer((x, z, i) -> {
			if (fijo[i]) {
				float suma = 0;
				int n = 0;
				for (int k = 0; k < 49; k++) {
					int v = habia[c.columna(x + k / 7 - 3 < c.x0 ? x : x + k / 7 - 3, z + k % 7 - 3)];
					if (v > 0) {
						suma += v;
						n++;
					}
				}
				h[i] = Boceto.en(x, Plano.SUELO, z).isAir() || n == 0 ? Plano.SUELO : suma / n;
			}
		});
		for (int vuelta = 0; vuelta < 12; vuelta++) {
			float[] v = h.clone();
			this.recorrer((x, z, i) -> {
				if (fijo[i]) {
					float suma = v[i];
					int n = 1;
					for (int k = 0; k < 4; k++) {
						int j = c.columna(x + Contorno.SEIS[k][0], z + Contorno.SEIS[k][2]);
						if (fijo[j] || Plano.enCiudad(x + Contorno.SEIS[k][0], z + Contorno.SEIS[k][2])) {
							suma += v[j];
							n++;
						}
					}
					h[i] = suma / n;
				}
			});
		}
		boolean[] talud = new boolean[this.suelo.length];
		this.recorrer((x, z, i) -> {
			for (int k = 0; !fijo[i] && !talud[i] && k < (2 * TALUD + 1) * (2 * TALUD + 1); k++) {
				int dx = x + k / (2 * TALUD + 1) - TALUD, dz = z + k % (2 * TALUD + 1) - TALUD;
				talud[i] = habia[i] > 0 && c.dentro(dx, dz) && fijo[c.columna(dx, dz)];
			}
		});
		for (int vuelta = 0; vuelta < VUELTAS; vuelta++) {
			this.recorrer((x, z, i) -> {
				if (talud[i]) {
					float suma = 0;
					int n = 0;
					for (int j : new int[] {i - 1, i + 1, i - c.largo, i + c.largo}) {
						if (habia[j] > 0) {
							suma += h[j];
							n++;
						}
					}
					h[i] = n == 0 ? h[i] : suma / n;
				}
			});
		}
		this.recorrer((x, z, i) -> {
			if (habia[i] == 0 || h[i] < Contorno.BAJO + 8 || h[i] > Contorno.BAJO + Contorno.ALTO - 24) {
				c.camino[i] = false;
				return;
			}
			int y = Math.round(h[i]) + (this.seco[i] ? 0 : cota(x, z) - Plano.SUELO);
			this.suelo[i] = y;
			if (y != habia[i] || c.camino[i]) {
				c.rehacer(x, y, z);
			}
			// Lo que ya tiene su propio suelo no se viste de hierba ni de roca.
			c.camino[i] = fijo[i] || !this.seco[i] && ROCAS.contains(Boceto.en(x, Plano.SUELO, z).getBlock());
		});
	}

	/** Todo lo que no es un árbol. */
	void dibujar() {
		Contorno c = this.campo;
		boolean[] roto = this.partidos();
		this.recorrer((x, z, i) -> {
			int y = this.suelo[i];
			if (y == 0) {
				return;
			}
			if (Boceto.en(x, Plano.SUELO, z).isAir() || Boceto.en(x, Plano.SUELO, z).is(Blocks.LILY_PAD)) {
				for (int yy = Plano.SUELO - 6; yy <= Plano.SUELO + 1 && !this.seco[i]; yy++) {
					c.poner(x, yy, z, Boceto.en(x, yy, z));
				}
				return;
			}
			int cota = cota(x, z);
			BlockState cima = Boceto.en(x, cota, z);
			if (!cima.is(Blocks.GRASS_BLOCK) && !(this.seco[i] && ORILLAS.contains(cima.getBlock()))) {
				c.poner(x, y, z, cima);
			}
			byte pisa = c.queda(x, y, z);
			boolean nieve = this.nieve(x, z);
			if (nieve && pisa == Contorno.HIERBA && c.queda(x, y + 1, z) == Contorno.AIRE) {
				c.poner(x, y, z, Blocks.GRASS_BLOCK.defaultBlockState().setValue(BlockStateProperties.SNOWY, true));
				c.poner(x, y + 1, z, Blocks.SNOW.defaultBlockState());
			}
			boolean fertil = pisa == Contorno.HIERBA || cima.is(Blocks.PODZOL) || cima.is(Blocks.MOSS_BLOCK) || cima.is(Blocks.SAND);
			for (int k = 1; k <= ENSERES; k++) {
				BlockState b = Boceto.en(x, cota + k, z);
				if (b.isAir() || b.is(BlockTags.LOGS) || b.is(BlockTags.LEAVES) && k > 2 || roto[i] && mueble(b)) {
					continue;
				}
				boolean planta = b.getBlock() instanceof VegetationBlock || b.is(Blocks.SUGAR_CANE);
				if (planta && (!fertil || nieve || this.seco[i])) {
					break;
				}
				c.poner(x, y + k, z, b);
			}
		});
		int[] pies = numeros(this.datos.getAsJsonArray("arboles"));
		List<Muestra> abetos = this.muestras.stream().filter(m -> m.clase.equals("abeto")).toList();
		for (int n = 0; n < pies.length; n += 4) {
			if (this.dibujada(pies[n], pies[n + 1])) {
				Muestra m = this.muestras.get(pies[n + 2]);
				if (c.nevado[c.columna(pies[n], pies[n + 1])] && !m.clase.equals("abeto")) {
					m = abetos.get(n / 4 % abetos.size());
				}
				this.plantar(pies[n], this.suelo[c.columna(pies[n], pies[n + 1])], pies[n + 1], m, pies[n + 3]);
			}
		}
	}

	/** Las columnas de los bancos y mesas que en una cuesta quedarían partidos, como escalones sueltos: esos no se ponen. */
	private boolean[] partidos() {
		Contorno c = this.campo;
		boolean[] visto = new boolean[this.suelo.length], roto = new boolean[this.suelo.length];
		this.recorrer((x0, z0, i0) -> {
			if (visto[i0] || !mueble(Boceto.en(x0, cota(x0, z0) + 1, z0))) {
				return;
			}
			List<int[]> piezas = new ArrayList<>(List.of(new int[] {x0, z0}));
			visto[i0] = true;
			boolean llano = true;
			for (int n = 0; n < piezas.size(); n++) {
				int x = piezas.get(n)[0], z = piezas.get(n)[1];
				llano &= this.suelo[c.columna(x, z)] == this.suelo[i0];
				for (Direction d : Direction.Plane.HORIZONTAL) {
					int bx = x + d.getStepX(), bz = z + d.getStepZ();
					if (!Boceto.cubre(bx, bz) || !mueble(Boceto.en(bx, cota(bx, bz) + 1, bz))) {
						continue;
					}
					if (!c.dentro(bx, bz) || !this.dibujada(bx, bz)) {
						llano = false; // Le falta un trozo.
					} else if (!visto[c.columna(bx, bz)]) {
						visto[c.columna(bx, bz)] = true;
						piezas.add(new int[] {bx, bz});
					}
				}
			}
			if (!llano || this.suelo[i0] == 0) {
				piezas.forEach(q -> roto[c.columna(q[0], q[1])] = true);
			}
		});
		return roto;
	}

	private static boolean mueble(BlockState b) {
		return b.is(Blocks.SPRUCE_STAIRS) || b.is(Blocks.SPRUCE_SLAB);
	}

	private void plantar(int x, int suelo, int z, Muestra m, int giro) {
		Contorno c = this.campo;
		if (suelo <= Contorno.BAJO + 4 || suelo + m.alto + 6 >= Contorno.BAJO + Contorno.ALTO) {
			return;
		}
		for (int i = 0; i < m.bloques.length; i++) {
			int dx = m.sitios[3 * i], dz = m.sitios[3 * i + 2];
			for (int g = 0; g < giro; g++) {
				int t = dx;
				dx = -dz;
				dz = t;
			}
			int bx = x + dx, y = suelo + 1 + m.sitios[3 * i + 1], bz = z + dz;
			if (!c.dentro(bx, bz) || !c.libre(bx, bz)) {
				continue;
			}
			BlockState b = m.bloques[i];
			if (b.is(BlockTags.LEAVES)) {
				byte hay = c.queda(bx, y, bz);
				if ((hay == Contorno.AIRE || hay == Contorno.PLANTA) && y > c.suelo(bx, bz) + 2) {
					c.ponerSiLibre(bx, y, bz, b);
				}
			} else {
				c.poner(bx, y, bz, b.rotate(Rotation.values()[giro]));
			}
		}
	}

	// --- Más allá del dibujo --------------------------------------------------------------------------------

	/** Bosquecillos y claros con flores sobre el terreno del mundo, dejando sitio a los árboles que ya haya. */
	void seguir() {
		Contorno c = this.campo;
		boolean[] tronco = new boolean[this.suelo.length];
		c.recorrer((x, y, z, b) -> {
			if (b == Contorno.TRONCO && c.queda(x, y, z) == Contorno.TRONCO) {
				tronco[c.columna(x, z)] = true;
			}
		});
		int fin = Plano.MURALLA + Contorno.FRANJA;
		for (int cx = Math.floorDiv(c.x0, CUADRO); cx <= Math.floorDiv(c.x0 + c.ancho, CUADRO); cx++) {
			for (int cz = Math.floorDiv(c.z0, CUADRO); cz <= Math.floorDiv(c.z0 + c.largo, CUADRO); cz++) {
				int x = cx * CUADRO + (int) (Contorno.azar(cx, 0, cz, 31) * (CUADRO - 1)), z = cz * CUADRO + (int) (Contorno.azar(cx, 0, cz, 32) * (CUADRO - 1));
				if (!this.fuera(x, z)) {
					continue;
				}
				float bosque = Contorno.ruido(x, 0, z, 24.0F, 33);
				// Al final se va aclarando, sin marcar una línea.
				float cuantos = (bosque > 0.48F ? 0.9F : 0.14F) * Math.min(1, (fin - Plano.radio(x, z)) / 14.0F);
				int y = c.suelo(x, z);
				if (Contorno.azar(cx, 0, cz, 34) > cuantos || !this.crece(x, y, z) || this.cerca(tronco, x, z, 4)) {
					continue;
				}
				String[] clases = c.nevado[c.columna(x, z)] || y > ALTURA_DE_ABETOS + 8 * Contorno.azar(cx, 0, cz, 35) ? BOSQUES[2] : BOSQUES[(int) (Contorno.azar(Math.floorDiv(x, 46), 0, Math.floorDiv(z, 46), 36) * BOSQUES.length)];
				String clase = clases[(int) (Contorno.azar(cx, 0, cz, 37) * clases.length)];
				List<Muestra> l = this.muestras.stream().filter(m -> m.clase.equals(clase) && (bosque > 0.48F ? m.alto < 11 || clase.equals("abeto") : true)).toList();
				this.plantar(x, y, z, l.get((int) (Contorno.azar(cx, 0, cz, 38) * l.size())), (int) (Contorno.azar(cx, 0, cz, 39) * 4));
				tronco[c.columna(x, z)] = true;
			}
		}
		for (int x = c.x0 + 1; x < c.x0 + c.ancho - 1; x++) {
			for (int z = c.z0 + 1; z < c.z0 + c.largo - 1; z++) {
				int y = this.fuera(x, z) ? c.suelo(x, z) : 0;
				if (y == 0 || c.queda(x, y, z) != Contorno.HIERBA || c.queda(x, y + 1, z) != Contorno.AIRE) {
					continue;
				}
				float suerte = Contorno.azar(x, 0, z, 41), prado = Contorno.ruido(x, 0, z, 9.0F, 42);
				if (prado > 0.62F && suerte < 0.45F) {
					c.ponerSiLibre(x, y + 1, z, FLORES[(int) (Contorno.ruido(x, 0, z, 30.0F, 43) * 0.999F * FLORES.length)].defaultBlockState());
				} else if (suerte < 0.24F) {
					c.ponerSiLibre(x, y + 1, z, Blocks.SHORT_GRASS.defaultBlockState());
				} else if (suerte < 0.27F) {
					c.ponerSiLibre(x, y + 1, z, Blocks.FERN.defaultBlockState());
				}
			}
		}
	}

	/** La franja que queda entre el final del dibujo y el final de la zona en la que no se puede construir. */
	private boolean fuera(int x, int z) {
		return this.campo.dentro(x, z) && !Boceto.cubre(x, z) && Plano.radio(x, z) < Plano.MURALLA + Contorno.FRANJA && this.campo.libre(x, z);
	}

	private boolean crece(int x, int y, int z) {
		if (y == 0 || this.campo.queda(x, y, z) != Contorno.HIERBA) {
			return false;
		}
		for (int k = 1; k <= 7; k++) {
			byte b = this.campo.queda(x, y + k, z);
			if (b != Contorno.AIRE && b != Contorno.PLANTA) {
				return false;
			}
		}
		for (int k = 0; k < 4; k++) {
			int v = this.campo.suelo(x + Contorno.SEIS[k][0], z + Contorno.SEIS[k][2]);
			if (v == 0 || Math.abs(v - y) > 2 || Contorno.agua(this.campo.queda(x + 2 * Contorno.SEIS[k][0], v + 1, z + 2 * Contorno.SEIS[k][2]))) {
				return false;
			}
		}
		return true;
	}

	private boolean cerca(boolean[] v, int x, int z, int lejos) {
		for (int dx = -lejos; dx <= lejos; dx++) {
			for (int dz = -lejos; dz <= lejos; dz++) {
				if (this.campo.dentro(x + dx, z + dz) && v[this.campo.columna(x + dx, z + dz)]) {
					return true;
				}
			}
		}
		return false;
	}
}
