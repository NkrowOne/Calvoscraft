package gg.calvos.craft.cliente;

import com.mojang.blaze3d.platform.NativeImage;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.red.PielPayload;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.ClientAsset;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;

/** Las skins de quienes juegan en Bedrock, que envía el servidor. Las usa todo lo que dibuja a un jugador: ver PlayerInfoMixin. */
public final class PielesPropias {
	private static final Map<UUID, PlayerSkin> PUESTAS = new HashMap<>();

	private PielesPropias() {
	}

	static void registrar() {
		PayloadTypeRegistry.clientboundPlay().register(PielPayload.TYPE, PielPayload.STREAM_CODEC);
		ClientPlayNetworking.registerGlobalReceiver(PielPayload.TYPE, (p, contexto) -> poner(p));
		ClientPlayConnectionEvents.DISCONNECT.register((c, mc) -> mc.execute(() -> {
			PUESTAS.values().forEach(s -> mc.getTextureManager().release(s.body().texturePath()));
			PUESTAS.clear();
		}));
	}

	private static void poner(PielPayload p) {
		var texturas = Minecraft.getInstance().getTextureManager();
		PlayerSkin antes = PUESTAS.remove(p.quien());
		if (antes != null) {
			texturas.release(antes.body().texturePath());
		}
		if (p.png().length == 0) {
			return;
		}
		try {
			NativeImage i = NativeImage.read(p.png());
			if (i.getWidth() != i.getHeight() || i.getWidth() != 64 && i.getWidth() != 128) {
				i.close();
				return;
			}
			Identifier id = Identifier.fromNamespaceAndPath(CalvosCraft.ID, "pieles/" + p.quien());
			texturas.register(id, new DynamicTexture(id::toString, i));
			PUESTAS.put(p.quien(), PlayerSkin.insecure(new ClientAsset.ResourceTexture(id, id), null, null, p.fina() ? PlayerModelType.SLIM : PlayerModelType.WIDE));
		} catch (IOException e) {
			CalvosCraft.LOG.warn("No se entiende la skin de {}", p.quien(), e);
		}
	}

	/** La de ese jugador, o la que ya tuviera si no juega en Bedrock. */
	public static PlayerSkin de(UUID quien, PlayerSkin si) {
		return PUESTAS.getOrDefault(quien, si);
	}
}
