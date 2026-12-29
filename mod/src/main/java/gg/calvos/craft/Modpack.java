package gg.calvos.craft;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

/**
 * Qué modpack lleva cada jugador. Nuestro mod, en su ordenador, anuncia un canal con la versión en el nombre; por él no viaja nada.
 * La versión cambia sola cuando cambian los mods del modpack o nuestro código de cliente (ver build.gradle).
 */
public record Modpack() implements CustomPacketPayload {
	public static final String VERSION = version();
	public static final CustomPacketPayload.Type<Modpack> CANAL = new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath("calvoscraft", "modpack/" + VERSION));
	public static final StreamCodec<RegistryFriendlyByteBuf, Modpack> CODEC = StreamCodec.unit(new Modpack());

	public enum Estado {
		AL_DIA, VIEJO, NO, NO_PUEDE
	}

	public static Estado de(ServerPlayer j) {
		if (j.getUUID().getMostSignificantBits() == 0) {
			// Bedrock: ahí no hay mods que valgan.
			return Estado.NO_PUEDE;
		}
		var canales = ServerPlayNetworking.getSendable(j);
		if (canales.contains(CANAL.id())) {
			return Estado.AL_DIA;
		}
		// Los primeros modpacks no decían su versión, pero ya traían la voz.
		return canales.stream().anyMatch(c -> c.getNamespace().equals("voicechat") || c.getNamespace().equals("calvoscraft")) ? Estado.VIEJO : Estado.NO;
	}

	private static String version() {
		try (InputStream s = Objects.requireNonNull(Modpack.class.getResourceAsStream("/calvoscraft/modpack.txt"))) {
			return new String(s.readAllBytes(), StandardCharsets.UTF_8).trim();
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	@Override
	public Type<Modpack> type() {
		return CANAL;
	}
}
