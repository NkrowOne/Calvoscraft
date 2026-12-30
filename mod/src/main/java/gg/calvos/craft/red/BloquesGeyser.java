package gg.calvos.craft.red;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;
import org.geysermc.geyser.api.block.custom.CustomBlockData;
import org.geysermc.geyser.api.block.custom.CustomBlockPermutation;
import org.geysermc.geyser.api.block.custom.component.BoxComponent;
import org.geysermc.geyser.api.block.custom.component.CustomBlockComponents;
import org.geysermc.geyser.api.block.custom.component.GeometryComponent;
import org.geysermc.geyser.api.block.custom.component.MaterialInstance;
import org.geysermc.geyser.api.event.lifecycle.GeyserDefineCustomBlocksEvent;

/**
 * Los muebles de la ciudad como bloques de Bedrock (muebles_geyser.json, de herramientas/generar_muebles_bedrock.py). No van en custom_mappings porque de ahí Geyser saca
 * las propiedades del bloque de Java, y las del bloque de notas pasan de los 16 valores que admite Bedrock: el juego no dibujaba ninguno.
 */
final class BloquesGeyser {
	/** Cuál de los de su grupo es: la única propiedad. */
	private static final String CUAL = "calvoscraft:cual";

	private BloquesGeyser() {
	}

	static void registrar(GeyserDefineCustomBlocksEvent e) {
		JsonArray grupos;
		try (Reader r = new InputStreamReader(BloquesGeyser.class.getResourceAsStream("/calvoscraft/muebles_geyser.json"), StandardCharsets.UTF_8)) {
			grupos = JsonParser.parseReader(r).getAsJsonArray();
		} catch (IOException x) {
			throw new IllegalStateException(x);
		}
		for (int g = 0; g < grupos.size(); g++) {
			List<JsonObject> muebles = grupos.get(g).getAsJsonArray().asList().stream().map(JsonElement::getAsJsonObject).toList();
			List<CustomBlockPermutation> formas = new ArrayList<>();
			for (int i = 0; i < muebles.size(); i++) {
				formas.add(new CustomBlockPermutation(partes(muebles.get(i)), "q.block_property('" + CUAL + "') == " + i));
			}
			CustomBlockData bloque = CustomBlockData.builder().name("mueble_" + g).components(partes(muebles.getFirst()))
				.intProperty(CUAL, IntStream.range(0, muebles.size()).boxed().toList()).permutations(formas).build();
			e.register(bloque);
			for (int i = 0; i < muebles.size(); i++) {
				e.registerOverride(muebles.get(i).get("java").getAsString(), bloque.blockStateBuilder().intProperty(CUAL, i).build());
			}
		}
	}

	private static CustomBlockComponents partes(JsonObject m) {
		float choca = m.get("choca").getAsFloat();
		JsonArray tacto = m.getAsJsonArray("tacto");
		float ancho = tacto.get(0).getAsFloat();
		CustomBlockComponents.Builder b = CustomBlockComponents.builder()
			.displayName(m.get("nombre").getAsString())
			.geometry(GeometryComponent.builder().identifier(m.get("forma").getAsString()).build())
			.selectionBox(new BoxComponent(-ancho / 2, 0, -ancho / 2, ancho, tacto.get(1).getAsFloat(), ancho))
			.collisionBox(choca == 0 ? BoxComponent.emptyBox() : new BoxComponent(-8, 0, -8, 16, choca, 16))
			.destructibleByMining(Float.MAX_VALUE)
			.lightEmission(m.get("luz").getAsInt())
			.lightDampening(0)
			.placeAir(true);
		m.getAsJsonObject("materiales").entrySet().forEach(q -> b.materialInstance(q.getKey(),
			MaterialInstance.builder().texture(q.getValue().getAsString()).renderMethod("alpha_test").faceDimming(true).ambientOcclusion(false).build()));
		return b.build();
	}
}
