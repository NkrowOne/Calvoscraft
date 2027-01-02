package gg.calvos.craft;

import eu.pb4.polymer.resourcepack.api.PolymerResourcePackUtils;
import gg.calvos.craft.juego.Vitrina;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.fabric.api.networking.v1.context.PacketContext;
import net.minecraft.server.level.ServerPlayer;

/** Los gráficos propios, que reparte Polymer. Aparte para que el mod arranque también sin él. */
public final class PaqueteRecursos {
	/** Se pregunta por cada figura y cada jugador: la lista de mods no cambia con el servidor en marcha. */
	private static final boolean HAY = FabricLoader.getInstance().isModLoaded("polymer-resource-pack");

	private PaqueteRecursos() {
	}

	static void registrar() {
		PolymerResourcePackUtils.addModAssets(CalvosCraft.ID);
		// Estos mods traen dentro sus textos, y las bebidas son todas la misma poción: lo nuestro se pone encima, cuando ya está todo lo suyo.
		PolymerResourcePackUtils.RESOURCE_PACK_AFTER_INITIAL_CREATION_EVENT.register(paquete -> {
			ModContainer nuestro = FabricLoader.getInstance().getModContainer(CalvosCraft.ID).orElseThrow();
			for (String mod : List.of("farmersdelight", "farmers-delight-patch", "polychess", "brewery")) {
				if (FabricLoader.getInstance().isModLoaded(mod.equals("farmers-delight-patch") ? "farmersdelight" : mod)) {
					paquete.addData("assets/" + mod + "/lang/es_es.json", leer(nuestro.findPath("resourcepacks/servidor/data/" + mod + "/lang/es_es.json").orElseThrow()));
				}
			}
			for (String mod : List.of("farmers-delight-patch", "polydecorations")) {
				Path datos = nuestro.findPath("resourcepacks/servidor/data/" + mod).orElseThrow();
				if (FabricLoader.getInstance().isModLoaded(mod.equals("polydecorations") ? mod : "farmersdelight")) {
					try (Stream<Path> dibujos = Files.walk(datos.resolve("textures"))) {
						dibujos.filter(d -> d.toString().endsWith(".png")).forEach(d -> paquete.addData("assets/" + mod + "/" + datos.relativize(d), leer(d)));
					} catch (IOException e) {
						throw new UncheckedIOException(e);
					}
				}
			}
			if (FabricLoader.getInstance().isModLoaded("brewery")) {
				try (Stream<Path> bebidas = Files.list(nuestro.findPath("assets/calvoscraft/models/item/bebida").orElseThrow())) {
					bebidas.forEach(b -> paquete.addData("assets/brewery/items/brewery_drink/" + b.getFileName(),
						("{\"model\":{\"type\":\"minecraft:model\",\"model\":\"calvoscraft:item/bebida/" + b.getFileName().toString().replace(".json", "") + "\"}}").getBytes(StandardCharsets.UTF_8)));
				} catch (IOException e) {
					throw new UncheckedIOException(e);
				}
			}
			// Al final: los mods de muebles añaden los suyos en este mismo momento, algunos detrás del nuestro.
			paquete.addPreFinishTask(Vitrina::preparar);
		});
	}

	private static byte[] leer(Path archivo) {
		try {
			return Files.readAllBytes(archivo);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	/** Si este jugador los ha cargado. Los de Bedrock no los ven nunca. */
	public static boolean tiene(ServerPlayer j) {
		return HAY && Polymer.tiene(j);
	}

	/** Lo mismo, cuando se está preparando algo para enviárselo. */
	public static boolean tiene(PacketContext quien) {
		return HAY && Polymer.tiene(quien);
	}

	private static final class Polymer {
		static boolean tiene(PacketContext quien) {
			return PolymerResourcePackUtils.hasMainPack(quien);
		}


		static boolean tiene(ServerPlayer j) {
			return PolymerResourcePackUtils.hasMainPack(j.connection);
		}
	}
}
