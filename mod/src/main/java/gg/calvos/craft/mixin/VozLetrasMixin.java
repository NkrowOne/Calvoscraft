package gg.calvos.craft.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/** Las ventanas del chat de voz son azul marino (generar_aspecto_mods.py): sus títulos, escritos en gris oscuro, pasan a blanco. */
@Pseudo
@Mixin(targets = {
	"de.maxhenkel.voicechat.gui.VoiceChatScreenBase", "de.maxhenkel.voicechat.gui.VoiceChatScreen", "de.maxhenkel.voicechat.gui.EnterPasswordScreen", "de.maxhenkel.voicechat.gui.CreateGroupScreen",
	"de.maxhenkel.voicechat.gui.group.JoinGroupScreen", "de.maxhenkel.voicechat.gui.group.GroupScreen", "de.maxhenkel.voicechat.gui.volume.AdjustVolumesScreen", "de.maxhenkel.voicechat.gui.audiodevice.SelectDeviceScreen"
}, remap = false)
abstract class VozLetrasMixin {
	@ModifyConstant(method = "*", constant = @Constant(intValue = 0xFF404040), require = 0)
	private int calvoscraft$letraClara(int gris) {
		return 0xFFF4F7FF;
	}
}
