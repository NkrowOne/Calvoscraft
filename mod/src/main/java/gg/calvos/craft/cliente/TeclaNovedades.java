package gg.calvos.craft.cliente;

import com.mojang.blaze3d.platform.InputConstants;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.mixin.KeyMappingAccessor;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;

/** F1 abre las novedades. En Minecraft oculta la interfaz: eso pasa a F7. Las dos se cambian en Opciones > Controles. */
final class TeclaNovedades {
	private static final KeyMapping NOVEDADES = new KeyMapping("key.calvoscraft.novedades", InputConstants.KEY_F1, CalvosCraftCliente.TECLAS);

	private TeclaNovedades() {
	}

	static void registrar() {
		KeyMappingHelper.registerKeyMapping(NOVEDADES);
		ClientLifecycleEvents.CLIENT_STARTED.register(TeclaNovedades::mudar);
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			while (NOVEDADES.consumeClick()) {
				// En otro servidor no existe: la tecla no hace nada.
				if (mc.getConnection() != null && mc.getConnection().getCommands().getRoot().getChild("novedades") != null) {
					mc.getConnection().sendCommand("novedades");
				}
			}
		});
	}

	/** Con la ventana abierta, la misma tecla la cierra. */
	static boolean es(KeyEvent e) {
		return NOVEDADES.matches(e);
	}

	/** Una sola vez, y solo si seguía en F1: quien la haya cambiado conserva su elección. Después solo se repite si las dos están en F1, porque esa tecla haría ambas cosas a la vez. */
	private static void mudar(Minecraft mc) {
		KeyMapping ocultar = mc.options.keyToggleGui;
		InputConstants.Key f7 = InputConstants.Type.KEYBOARD.getOrCreate(InputConstants.KEY_F7);
		boolean enF1 = ocultar.matches(InputConstants.Type.KEYBOARD.getOrCreate(InputConstants.KEY_F1));
		((KeyMappingAccessor) ocultar).calvoscraft$deSerie(f7);
		Path marca = FabricLoader.getInstance().getConfigDir().resolve("calvoscraft-teclas.txt");
		boolean hecho = Files.exists(marca);
		if (enF1 && (!hecho || NOVEDADES.matches(InputConstants.Type.KEYBOARD.getOrCreate(InputConstants.KEY_F1)))) {
			ocultar.setKey(f7);
			KeyMapping.resetMapping();
			mc.options.save();
		}
		if (hecho) {
			return;
		}
		try {
			Files.writeString(marca, "Ocultar la interfaz ya ha pasado de F1 a F7.\n");
		} catch (IOException e) {
			CalvosCraft.LOG.warn("No se ha podido anotar el cambio de teclas", e);
		}
	}
}
