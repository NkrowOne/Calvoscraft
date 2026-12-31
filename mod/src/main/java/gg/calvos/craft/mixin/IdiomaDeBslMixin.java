package gg.calvos.craft.mixin;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Map;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Los ajustes de BSL, los sombreadores de «Alta calidad», solo vienen en inglés: aquí se añaden en español. Los de otros paquetes no se tocan, porque usan las mismas claves para otras cosas. */
@Pseudo
@Mixin(targets = "net.irisshaders.iris.shaderpack.LanguageMap", remap = false)
abstract class IdiomaDeBslMixin {
	@Shadow
	@Final
	private Map<String, Map<String, String>> translationMaps;

	@Inject(method = "<init>", at = @At("TAIL"), require = 0)
	private void calvoscraft$espanol(Path carpeta, CallbackInfo ci) {
		Map<String, String> ingles = this.translationMaps.get("en_us");
		if (ingles == null || !ingles.getOrDefault("option.ABOUT", "").startsWith("BSL ") || this.translationMaps.containsKey("es_es")) {
			return;
		}
		try (InputStreamReader r = new InputStreamReader(IdiomaDeBslMixin.class.getResourceAsStream("/assets/calvoscraft/sombreadores/bsl.json"), StandardCharsets.UTF_8)) {
			Map<String, String> es = new Gson().fromJson(r, new TypeToken<Map<String, String>>() { }.getType());
			// El nombre lleva la versión: el que diga el paquete.
			es.put("option.ABOUT", ingles.get("option.ABOUT"));
			this.translationMaps.put("es_es", es);
		} catch (Exception e) {
			// Se quedan en inglés.
		}
	}
}
