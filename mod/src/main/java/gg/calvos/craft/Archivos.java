package gg.calvos.craft;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;

/** Guarda archivos sin dejarlos nunca a medias: si se corta la luz o el proceso, queda el anterior o el nuevo, enteros. */
public final class Archivos {
	private Archivos() {
	}

	public static void escribir(Path archivo, String texto) throws IOException {
		escribir(archivo, texto.getBytes(StandardCharsets.UTF_8));
	}

	public static void escribir(Path archivo, byte[] datos) throws IOException {
		Files.createDirectories(archivo.getParent());
		Path nuevo = archivo.resolveSibling(archivo.getFileName() + ".nuevo");
		try (FileChannel canal = FileChannel.open(nuevo, StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING)) {
			ByteBuffer b = ByteBuffer.wrap(datos);
			while (b.hasRemaining()) {
				canal.write(b);
			}
			// Hasta que no está en el disco no sustituye al anterior.
			canal.force(true);
		}
		Files.move(nuevo, archivo, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
	}
}
