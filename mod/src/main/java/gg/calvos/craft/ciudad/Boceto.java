package gg.calvos.craft.ciudad;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.zip.DataFormatException;
import java.util.zip.Inflater;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * La ciudad tal y como sale de herramientas/ciudad: un bloque por posición, comprimido por chunks.
 * Se descomprime solo el chunk que haga falta.
 */
public final class Boceto {
	/** La primera forma del archivo, un cuadrado; la guardan los mundos de antes de que la ciudad creciera hacia el norte. */
	private static final int CUADRADO = 0xCA1705;
	/** La segunda, la de los mundos de antes de que creciera hacia el sur. */
	private static final int SIN_SUR = 0xCA1706;
	private static final int FIRMA = 0xCA1707;
	/** Datos que acompañan a los bloques: parcelas, portales, rótulos, paseos… */
	public static final JsonObject DATOS = json("ciudad.json");

	private static Dibujo actual;

	/** Un ciudad.bin abierto: el de esta versión, o el que se guardó con el mundo. */
	static final class Dibujo {
		private final int radio;
		/** Hasta dónde llega hacia el norte y hacia el sur, que puede ser más que hacia los lados. */
		private final int norte;
		private final int sur;
		private final int base;
		private final int alto;
		private final BlockState[] paleta;
		private final int[] indice;
		private final byte[] bloques;
		private final ThreadLocal<Chunk> ultimo = new ThreadLocal<>();

		private record Chunk(int cx, int cz, short[] celdas) {
		}

		/** @param estricto si un bloque que ya no existe, o que ha cambiado de variantes, es un error, o basta con dejarlo en null */
		Dibujo(byte[] archivo, boolean estricto) {
			try (DataInputStream d = new DataInputStream(new ByteArrayInputStream(archivo))) {
				int firma = d.readInt();
				if (firma != FIRMA && firma != SIN_SUR && firma != CUADRADO) {
					throw new IOException("ciudad.bin no es un boceto");
				}
				this.radio = d.readInt();
				this.norte = firma == CUADRADO ? this.radio : d.readInt();
				this.sur = firma == FIRMA ? d.readInt() : this.radio;
				this.base = d.readInt();
				this.alto = d.readInt();
				this.paleta = new BlockState[d.readInt()];
				for (int i = 0; i < this.paleta.length; i++) {
					byte[] t = new byte[d.readUnsignedShort()];
					d.readFully(t);
					String texto = new String(t, StandardCharsets.UTF_8);
					try {
						this.paleta[i] = bloque(texto);
					} catch (IllegalStateException e) {
						if (estricto) {
							throw e;
						}
					}
				}
				this.indice = new int[(this.radio >> 3) * this.largo() * 2];
				for (int i = 0; i < this.indice.length; i++) {
					this.indice[i] = d.readInt();
				}
				this.bloques = d.readAllBytes();
			} catch (IOException e) {
				throw new UncheckedIOException(e);
			}
		}

		boolean cubre(int x, int z) {
			return x >= -this.radio && x < this.radio && z >= -this.norte && z < this.sur;
		}

		int radio() {
			return this.radio;
		}

		/** Hasta dónde llega por ese lado. */
		int llega(Plano.Lado lado) {
			return lado == Plano.Lado.NORTE ? this.norte : this.sur;
		}

		/** La altura más baja del dibujo. */
		int base() {
			return this.base;
		}

		/** Chunks de norte a sur. */
		private int largo() {
			return this.norte + this.sur >> 4;
		}

		private Chunk chunk(int cx, int cz) {
			Chunk c = this.ultimo.get();
			if (c != null && c.cx == cx && c.cz == cz) {
				return c;
			}
			int i = ((cx + (this.radio >> 4)) * this.largo() + cz + (this.norte >> 4)) * 2;
			byte[] salida = new byte[256 * this.alto * 2];
			Inflater inflador = new Inflater();
			try {
				inflador.setInput(this.bloques, this.indice[i], this.indice[i + 1]);
				if (inflador.inflate(salida) != salida.length) {
					throw new IllegalStateException("ciudad.bin está incompleto");
				}
			} catch (DataFormatException e) {
				throw new IllegalStateException(e);
			} finally {
				inflador.end();
			}
			short[] celdas = new short[256 * this.alto];
			ByteBuffer.wrap(salida).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(celdas);
			c = new Chunk(cx, cz, celdas);
			this.ultimo.set(c);
			return c;
		}

		BlockState en(int x, int y, int z) {
			if (!this.cubre(x, z) || y < this.base || y >= this.base + this.alto) {
				return Blocks.AIR.defaultBlockState();
			}
			return this.paleta[this.chunk(x >> 4, z >> 4).celdas[((y - this.base) << 8) + ((z & 15) << 4) + (x & 15)]];
		}
	}

	/** La ciudad de esta versión, para dibujarla en un plano (cliente/DesdeElAire.java). No cambia con lo que guarde el mundo, y lo que este juego no conozca queda en null. */
	public static final class Copia {
		private final Dibujo dibujo = new Dibujo(archivo(), false);

		/** Cada bloque distinto, una sola vez. */
		public BlockState[] paleta() {
			return this.dibujo.paleta;
		}

		/** La altura más baja. */
		public int base() {
			return this.dibujo.base;
		}

		/** Cuántas alturas hay. */
		public int alto() {
			return this.dibujo.alto;
		}

		/** Los bloques de un chunk, por su sitio en la paleta: primero la altura, después z y después x. */
		public short[] chunk(int cx, int cz) {
			return this.dibujo.chunk(cx, cz).celdas;
		}
	}

	private Boceto() {
	}

	private static InputStream abrir(String nombre) {
		return Objects.requireNonNull(Boceto.class.getResourceAsStream("/calvoscraft/" + nombre), nombre);
	}

	public static JsonObject json(String nombre) {
		try (InputStreamReader r = new InputStreamReader(abrir(nombre), StandardCharsets.UTF_8)) {
			return JsonParser.parseReader(r).getAsJsonObject();
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	static byte[] archivo() {
		try (InputStream e = abrir("ciudad.bin")) {
			return e.readAllBytes();
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private static synchronized Dibujo dibujo() {
		if (actual == null) {
			actual = new Dibujo(archivo(), true);
		}
		return actual;
	}

	/** Cambia el dibujo por el que se guardó con el mundo; con null, vuelve el de esta versión. */
	static synchronized void usar(Dibujo otro) {
		actual = otro;
	}

	public static BlockState bloque(String texto) {
		try {
			return BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK, texto, false).blockState();
		} catch (CommandSyntaxException e) {
			throw new IllegalStateException("Bloque desconocido: " + texto, e);
		}
	}

	public static int yMin() {
		return dibujo().base;
	}

	/** Primera altura que ya no está en el boceto. */
	public static int yFin() {
		return dibujo().base + dibujo().alto;
	}

	public static boolean cubre(int x, int z) {
		return dibujo().cubre(x, z) && (Plano.Lado.NORTE.hecho() || z >= -dibujo().radio) && (Plano.Lado.SUR.hecho() || z < dibujo().radio);
	}

	static int radio() {
		return dibujo().radio;
	}

	static int llega(Plano.Lado lado) {
		return dibujo().llega(lado);
	}

	public static BlockState en(int x, int y, int z) {
		BlockState b = dibujo().en(x, y, z);
		return b == null ? Blocks.AIR.defaultBlockState() : b;
	}

	/** Si en el dibujo de la ciudad hay fuego aquí. */
	public static boolean fuego(net.minecraft.core.BlockPos p) {
		return cubre(p.getX(), p.getZ()) && p.getY() >= yMin() && en(p.getX(), p.getY(), p.getZ()).is(net.minecraft.tags.BlockTags.FIRE);
	}

	/** Altura a la que se pisa cerca de {@code y}. */
	public static int pisar(int x, int y, int z) {
		for (int j = y + 3; j > y - 6; j--) {
			if (!en(x, j - 1, z).getCollisionShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, net.minecraft.core.BlockPos.ZERO).isEmpty()
				&& en(x, j, z).getCollisionShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, net.minecraft.core.BlockPos.ZERO).isEmpty()) {
				return j;
			}
		}
		return y;
	}
}
