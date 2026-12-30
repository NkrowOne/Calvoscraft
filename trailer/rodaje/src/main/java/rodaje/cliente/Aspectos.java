package rodaje.cliente;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.core.ClientAsset;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;

/** Skins de los actores: van dentro de este mod, con el nombre del actor en minúsculas. */
public final class Aspectos {
	private static final Map<String, Optional<PlayerSkin>> YA = new HashMap<>();

	private Aspectos() {
	}

	public static synchronized PlayerSkin de(String nombre) {
		return YA.computeIfAbsent(Director.sinPeluca(nombre) ? nombre + "_calvo" : nombre, n -> {
			String f = n.toLowerCase(Locale.ROOT);
			if (!Identifier.isValidPath(f) || Aspectos.class.getResource("/assets/rodaje/textures/skins/" + f + ".png") == null) {
				return Optional.empty();
			}
			Identifier id = Identifier.fromNamespaceAndPath("rodaje", "skins/" + f);
			return Optional.of(new PlayerSkin(new ClientAsset.ResourceTexture(id), null, null, PlayerModelType.WIDE, true));
		}).orElse(null);
	}
}
