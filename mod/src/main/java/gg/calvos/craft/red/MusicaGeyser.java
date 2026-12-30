package gg.calvos.craft.red;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.juego.Musica;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import org.geysermc.geyser.api.GeyserApi;
import org.geysermc.geyser.api.connection.GeyserConnection;
import org.geysermc.geyser.api.event.bedrock.SessionLoadResourcePacksEvent;
import org.geysermc.geyser.api.pack.PackCodec;
import org.geysermc.geyser.api.pack.ResourcePack;
import org.geysermc.geyser.api.pack.option.ResourcePackOption;

/** Da a cada jugador de Bedrock, al entrar, las canciones de {@link Musica}: un paquete por canción, que su dispositivo guarda para la próxima vez. */
final class MusicaGeyser implements Musica.Reparto {
	private final GeyserApi geyser;
	private final Map<UUID, ResourcePack> paquetes = new ConcurrentHashMap<>();
	/** Las que ha recibido cada conexión: las que lleguen después no puede oírlas hasta volver a entrar. */
	private final Map<GeyserConnection, Set<UUID>> dadas = new WeakHashMap<>();

	MusicaGeyser(GeyserApi geyser) {
		this.geyser = geyser;
	}

	void entra(SessionLoadResourcePacksEvent e) {
		Map<UUID, Path> canciones = Musica.paquetes();
		Set<UUID> suyas = ConcurrentHashMap.newKeySet();
		canciones.forEach((id, archivo) -> {
			try {
				e.register(this.paquetes.computeIfAbsent(id, x -> ResourcePack.create(PackCodec.path(archivo))), new ResourcePackOption<?>[0]);
				suyas.add(id);
			} catch (RuntimeException x) {
				CalvosCraft.LOG.warn("No se puede enviar a Bedrock la canción {}", id, x);
			}
		});
		this.paquetes.keySet().retainAll(canciones.keySet());
		synchronized (this.dadas) {
			this.dadas.put(e.connection(), suyas);
		}
	}

	@Override
	public boolean tiene(UUID jugador, UUID cancion) {
		GeyserConnection c = this.geyser.connectionByUuid(jugador);
		synchronized (this.dadas) {
			return c != null && this.dadas.getOrDefault(c, Set.of()).contains(cancion);
		}
	}
}
