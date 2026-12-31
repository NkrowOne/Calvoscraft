package gg.calvos.craft.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Las filas de las listas del chat de voz (grupos, volúmenes y micrófonos), del gris de serie al azul de sus ventanas. Son opacos, porque tapan la lupa del dibujo, y van un poco por encima de TARJETA (herramientas/generar_contenedores.py). */
@Pseudo
@Mixin(targets = {
	"de.maxhenkel.voicechat.gui.group.JoinGroupEntry", "de.maxhenkel.voicechat.gui.group.GroupEntry", "de.maxhenkel.voicechat.gui.volume.VolumeEntry", "de.maxhenkel.voicechat.gui.audiodevice.AudioDeviceEntry"
}, remap = false)
abstract class VozFilasMixin {
	@ModifyArg(method = "*", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;fill(IIIII)V"), index = 4, require = 0)
	private int calvoscraft$filaAzul(int color) {
		return switch (color) {
			case 0xFF4A4A4A -> 0xFF293D64;
			case 0xFF5A5A5A -> 0xFF3A507A;
			case 0xFF282828 -> 0xFF2E5C9C;
			default -> color;
		};
	}
}
