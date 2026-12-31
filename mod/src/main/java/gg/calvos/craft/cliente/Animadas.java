package gg.calvos.craft.cliente;

import gg.calvos.craft.CalvosCraft;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;

/** Sodium solo mueve las imágenes que alguien ha dibujado en ese fotograma. Las de una escultura ya preparada no pasan por el juego: hay que avisarle. */
final class Animadas {
	private static MethodHandle avisar = buscar();

	private Animadas() {}

	static void vista(TextureAtlasSprite imagen) {
		if (avisar != null) {
			try {
				avisar.invoke(imagen);
			} catch (Throwable e) {
				CalvosCraft.LOG.warn("Sodium no deja avisar de las imágenes que se mueven", e);
				avisar = null;
			}
		}
	}

	/** @return si una escultura con imágenes que se mueven se puede preparar: sin Sodium se mueven todas siempre */
	static boolean valen() {
		return avisar != null || !FabricLoader.getInstance().isModLoaded("sodium");
	}

	private static MethodHandle buscar() {
		if (!FabricLoader.getInstance().isModLoaded("sodium")) {
			return null;
		}
		try {
			Class<?> util = Class.forName("net.caffeinemc.mods.sodium.api.texture.SpriteUtil");
			return MethodHandles.publicLookup().findVirtual(util, "markSpriteActive", MethodType.methodType(void.class, TextureAtlasSprite.class)).bindTo(util.getField("INSTANCE").get(null));
		} catch (ReflectiveOperationException | LinkageError e) {
			CalvosCraft.LOG.warn("Este Sodium no dice cómo avisar de las imágenes que se mueven: esas esculturas se dibujan como siempre", e);
			return null;
		}
	}
}
