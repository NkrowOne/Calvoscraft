package gg.calvos.craft;

import java.io.BufferedOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.DigestOutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.function.Supplier;
import java.util.stream.Stream;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.util.Util;
import org.apache.commons.io.file.PathUtils;

/**
 * Los planos de las estructuras de los mods son de versiones anteriores del juego, que los pone al día cada vez que los
 * lee: son miles, y poner uno al día cuesta más que construirlo. Aquí se guardan ya puestos al día.
 */
public final class Plantillas {
	private static final Path RAIZ = FabricLoader.getInstance().getGameDir().resolve("cache/plantillas");
	private static Path carpeta;

	private Plantillas() {
	}

	/** Una carpeta por versión del juego: las de antes no valen. */
	private static synchronized Path carpeta() throws IOException {
		if (carpeta == null) {
			String version = Integer.toString(SharedConstants.getCurrentVersion().dataVersion().version());
			Files.createDirectories(RAIZ.resolve(version));
			try (Stream<Path> hay = Files.list(RAIZ)) {
				for (Path otra : hay.filter(c -> !c.getFileName().toString().equals(version)).toList()) {
					PathUtils.delete(otra);
				}
			}
			carpeta = RAIZ.resolve(version);
		}
		return carpeta;
	}

	/** @param plano tal como viene en el mod @param alDia lo pone al día; se llama solo si no se había hecho ya */
	public static CompoundTag leer(CompoundTag plano, int version, Supplier<CompoundTag> alDia) {
		if (version == SharedConstants.getCurrentVersion().dataVersion().version()) {
			return alDia.get();
		}
		Path archivo;
		try {
			archivo = carpeta().resolve(huella(plano) + ".nbt");
			if (Files.exists(archivo)) {
				try (var e = Files.newInputStream(archivo)) {
					return NbtIo.readCompressed(e, NbtAccounter.unlimitedHeap());
				}
			}
		} catch (IOException | RuntimeException e) {
			CalvosCraft.LOG.warn("No se puede usar la copia de una estructura", e);
			return alDia.get();
		}
		CompoundTag nuevo = alDia.get();
		CompoundTag copia = nuevo.copy();
		Util.ioPool().execute(() -> guardar(archivo, copia));
		return nuevo;
	}

	private static String huella(CompoundTag plano) throws IOException {
		try {
			MessageDigest cuenta = MessageDigest.getInstance("SHA-256");
			try (DataOutputStream s = new DataOutputStream(new BufferedOutputStream(new DigestOutputStream(OutputStream.nullOutputStream(), cuenta)))) {
				NbtIo.write(plano, s);
			}
			return HexFormat.of().formatHex(cuenta.digest(), 0, 16);
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}

	private static void guardar(Path archivo, CompoundTag plano) {
		try {
			Path nuevo = Files.createTempFile(archivo.getParent(), "", ".parte");
			try (OutputStream s = Files.newOutputStream(nuevo)) {
				NbtIo.writeCompressed(plano, s);
			}
			Files.move(nuevo, archivo, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
		} catch (IOException e) {
			CalvosCraft.LOG.warn("No se puede guardar la copia de una estructura", e);
		}
	}
}
