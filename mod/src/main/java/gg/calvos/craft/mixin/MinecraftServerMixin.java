package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.Modpack;
import gg.calvos.craft.juego.Novedades;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * El estado que ve la lista de servidores lleva escondidas la versión y la última entrada de las novedades: la web las enseña en /api/estado.
 * Con la versión se comprueba cada despliegue; con las novedades, el launcher sabe cuándo puede mostrar las suyas.
 * Al apagar, Minecraft no guarda el mundo hasta que no le queda ninguna zona por soltar, sin límite de tiempo. Si una se queda a medio cargar,
 * no guardaría nunca: pasado un tiempo de sobra, se deja de esperar y se guarda.
 */
@Mixin(MinecraftServer.class)
abstract class MinecraftServerMixin {
	/** Lo normal son menos de cinco segundos. */
	@Unique
	private static final long CALVOSCRAFT$ESPERA = TimeUnit.SECONDS.toNanos(15);
	@Unique
	private long calvoscraft$desde;

	@Shadow
	public abstract Iterable<ServerLevel> getAllLevels();

	@ModifyExpressionValue(method = "stopServer", at = @At(value = "INVOKE", target = "Ljava/util/stream/Stream;anyMatch(Ljava/util/function/Predicate;)Z"))
	private boolean calvoscraft$guardarSiempre(boolean queda) {
		if (!queda) {
			return false;
		}
		if (calvoscraft$desde == 0) {
			calvoscraft$desde = System.nanoTime();
		}
		if (System.nanoTime() - calvoscraft$desde < CALVOSCRAFT$ESPERA) {
			return true;
		}
		for (ServerLevel nivel : getAllLevels()) {
			if (nivel.getChunkSource().chunkMap.hasWork()) {
				CalvosCraft.LOG.warn("AVISO: quedan zonas sin soltar en {}. Se guarda el mundo sin esperarlas. {}", nivel.dimension().identifier(),
					calvoscraft$resumen((ChunkMapAccessor) nivel.getChunkSource().chunkMap));
			}
		}
		return false;
	}

	@Unique
	private static String calvoscraft$resumen(ChunkMapAccessor mapa) {
		return "Cargadas, " + mapa.calvoscraft$zonas().size() + "; por soltar, " + mapa.calvoscraft$porSoltar().size() + ": "
			+ Stream.concat(mapa.calvoscraft$zonas().values().stream(), mapa.calvoscraft$porSoltar().values().stream()).limit(6)
				.map(z -> z.getPos() + " nivel " + z.getTicketLevel() + ", " + z.getLatestStatus() + (z.isReadyForSaving() ? "" : ", sin terminar")).collect(Collectors.joining("; "));
	}

	@ModifyExpressionValue(
		method = "buildServerStatus",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/network/chat/Component;nullToEmpty(Ljava/lang/String;)Lnet/minecraft/network/chat/Component;")
	)
	private Component calvoscraft$version(Component descripcion) {
		return descripcion.copy().withStyle(estilo -> estilo.withInsertion(Modpack.VERSION + "/" + System.getProperty("calvoscraft.version", "pruebas") + " " + Novedades.id()));
	}
}
