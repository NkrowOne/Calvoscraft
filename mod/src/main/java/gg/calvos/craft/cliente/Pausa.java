package gg.calvos.craft.cliente;

import java.util.Set;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.network.chat.Component;

/** El menú de Escape, sin los dos iconos que llevan a la web de Mojang (informar de un error y enviar una opinión): los fallos del servidor se cuentan en Discord. */
final class Pausa {
	private static final Set<Component> FUERA = Set.of(Component.translatable("menu.reportBugs"), Component.translatable("menu.sendFeedback"));

	private Pausa() {
	}

	static void registrar() {
		ScreenEvents.AFTER_INIT.register((mc, pantalla, ancho, alto) -> {
			if (!(pantalla instanceof PauseScreen)) {
				return;
			}
			var botones = Screens.getWidgets(pantalla);
			var fila = botones.stream().filter(b -> FUERA.contains(b.getMessage())).findFirst().map(b -> b.getY());
			if (fila.isEmpty() || !botones.removeIf(b -> FUERA.contains(b.getMessage()))) {
				return;
			}
			// Los que quedan en esa fila se centran.
			var resto = botones.stream().filter(b -> b.getY() == fila.get() && b.getWidth() <= 20).toList();
			int x = (ancho - (resto.size() * 24 - 4)) / 2;
			for (var b : resto) {
				b.setX(x);
				x += 24;
			}
		});
	}
}
