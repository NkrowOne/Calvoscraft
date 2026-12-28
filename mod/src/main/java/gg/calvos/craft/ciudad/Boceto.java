package gg.calvos.craft.ciudad;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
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
	private static final int FIRMA = 0xCA1705;
	/** Datos que acompañan a los bloques: parcelas, portales, rótulos, paseos… */
	public static final JsonObject DATOS = json("ciudad.json");

	private static int radio;
	private static int alto;
	private static int base;
	private static BlockState[] paleta;
	private static int[] indice;
	private static byte[] bloques;
	private static final ThreadLocal<Chunk> ULTIMO = new ThreadLocal<>();

	private record Chunk(int cx, int cz, short[] celdas) {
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

	private static synchronized void cargar() {
		if (paleta != null) {
			return;
		}
		try (DataInputStream d = new DataInputStream(abrir("ciudad.bin"))) {
			if (d.readInt() != FIRMA) {
				throw new IOException("ciudad.bin no es un boceto");
			}
			radio = d.readInt();
			base = d.readInt();
			alto = d.readInt();
			BlockState[] p = new BlockState[d.readInt()];
			for (int i = 0; i < p.length; i++) {
				byte[] t = new byte[d.readUnsignedShort()];
				d.readFully(t);
				p[i] = bloque(new String(t, StandardCharsets.UTF_8));
			}
			int lado = radio / 8;
			indice = new int[lado * lado * 2];
			for (int i = 0; i < indice.length; i++) {
				indice[i] = d.readInt();
			}
			bloques = d.readAllBytes();
			paleta = p;
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	public static BlockState bloque(String texto) {
		try {
			return BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK, texto, false).blockState();
		} catch (CommandSyntaxException e) {
			throw new IllegalStateException("Bloque desconocido: " + texto, e);
		}
	}

	public static int yMin() {
		cargar();
		return base;
	}

	/** Primera altura que ya no está en el boceto. */
	public static int yFin() {
		cargar();
		return base + alto;
	}

	public static boolean cubre(int x, int z) {
		cargar();
		return x >= -radio && x < radio && z >= -radio && z < radio;
	}

	private static Chunk chunk(int cx, int cz) {
		Chunk c = ULTIMO.get();
		if (c != null && c.cx == cx && c.cz == cz) {
			return c;
		}
		int lado = radio / 8;
		int i = ((cx + lado / 2) * lado + cz + lado / 2) * 2;
		byte[] salida = new byte[256 * alto * 2];
		Inflater inflador = new Inflater();
		try {
			inflador.setInput(bloques, indice[i], indice[i + 1]);
			if (inflador.inflate(salida) != salida.length) {
				throw new IllegalStateException("ciudad.bin está incompleto");
			}
		} catch (DataFormatException e) {
			throw new IllegalStateException(e);
		} finally {
			inflador.end();
		}
		short[] celdas = new short[256 * alto];
		ByteBuffer.wrap(salida).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(celdas);
		c = new Chunk(cx, cz, celdas);
		ULTIMO.set(c);
		return c;
	}

	public static BlockState en(int x, int y, int z) {
		if (!cubre(x, z) || y < base || y >= base + alto) {
			return Blocks.AIR.defaultBlockState();
		}
		return paleta[chunk(x >> 4, z >> 4).celdas[((y - base) << 8) + ((z & 15) << 4) + (x & 15)]];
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
