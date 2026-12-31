package gg.calvos.craft.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Las filas de las listas del chat de voz (grupos, volúmenes y micrófonos), del gris de serie a un velo claro o azul que toma el tono de la ventana que hay detrás. */
@Pseudo
@Mixin(targets = {
	"de.maxhenkel.voicechat.gui.group.JoinGroupEntry", "de.maxhenkel.voicechat.gui.group.GroupEntry", "de.maxhenkel.voicechat.gui.volume.VolumeEntry", "de.maxhenkel.voicechat.gui.audiodevice.AudioDeviceEntry"
}, remap = false)
abstract class VozFilasMixin {
	@ModifyArg(method = "*", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;fill(IIIII)V"), index = 4, require = 0)
	private int calvoscraft$filaAzul(int color) {
		return switch (color) {
			case 0xFF4A4A4A -> 0x0CA4BAE4;
			case 0xFF5A5A5A -> 0x28A4BAE4;
			case 0xFF282828 -> 0xFF1C3F75;
			default -> color;
		};
	}
}
